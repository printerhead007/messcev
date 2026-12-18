package pl.komunikaty

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class Message(
    val id: String,
    val title: String,
    val text: String,
    val time: Long,
    val priority: Int = 3,
    val local: Boolean = false,
)

/**
 * Usługa działająca stale w tle: trzyma połączenie WebSocket z serwerem ntfy
 * i pokazuje każdy odebrany komunikat nad wszystkimi aplikacjami.
 */
class ListenerService : Service() {

    companion object {
        const val ACTION_START = "pl.komunikaty.START"
        const val ACTION_TEST = "pl.komunikaty.TEST"
        const val CH_SERVICE = "service"
        const val CH_MESSAGES = "messages"
        private const val NOTIF_ID = 1
        private const val WATCHDOG_MS = 60_000L
        private const val STALE_MS = 150_000L          // ntfy wysyła „keepalive” co ~45 s
        private const val ANNOUNCE_MS = 60 * 60_000L   // zgłoszenie urządzenia do listy co godzinę

        @Volatile
        var status: String = "zatrzymane"

        fun start(ctx: Context, action: String = ACTION_START) {
            ctx.startForegroundService(Intent(ctx, ListenerService::class.java).setAction(action))
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val wsClient = OkHttpClient.Builder()
        .pingInterval(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val httpClient = wsClient.newBuilder()
        .pingInterval(0, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private lateinit var prefs: Prefs
    private lateinit var overlay: OverlayManager
    private var socket: WebSocket? = null
    private var generation = 0
    private var attempt = 0
    private var running = false
    private var netCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var lastEventAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        overlay = OverlayManager(this) { sendAck(it) }
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat("Łączenie…")
        if (!prefs.isConfigured) {
            status = "brak konfiguracji"
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            connect()
            registerNetworkCallback()
            main.postDelayed(watchdog, WATCHDOG_MS)
            main.post(announcer)
        }
        if (intent?.action == ACTION_TEST) {
            overlay.show(
                Message(
                    id = "test",
                    title = "Komunikat testowy",
                    text = "Jeśli widzisz to okno nad innymi aplikacjami, wszystko działa poprawnie.",
                    time = System.currentTimeMillis() / 1000,
                    local = true,
                )
            )
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        status = "zatrzymane"
        main.removeCallbacksAndMessages(null)
        generation++
        socket?.close(1000, null)
        socket = null
        netCallback?.let {
            runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) }
        }
        overlay.dismissAll()
        super.onDestroy()
    }

    // ---------- połączenie ----------

    private fun connect() {
        socket?.cancel()
        socket = null
        val gen = ++generation
        val since = prefs.lastId
        val url = prefs.server + "/" + prefs.subscribedTopics().joinToString(",") + "/ws" +
            (if (since.isNotEmpty()) "?since=$since" else "")

        val request = try {
            Request.Builder().url(url).build()
        } catch (e: IllegalArgumentException) {
            updateStatus("Błędny adres serwera")
            return
        }

        updateStatus("Łączenie…")
        lastEventAt = System.currentTimeMillis()
        socket = wsClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                lastEventAt = System.currentTimeMillis()
                main.post {
                    if (gen == generation) {
                        attempt = 0
                        updateStatus("Połączono – czekam na komunikaty")
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                lastEventAt = System.currentTimeMillis()
                main.post { if (gen == generation) handleEvent(text) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                main.post { if (gen == generation) scheduleReconnect("Brak połączenia") }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                main.post { if (gen == generation) scheduleReconnect("Połączenie zamknięte") }
            }
        })
    }

    private fun handleEvent(text: String) {
        val j = try { JSONObject(text) } catch (e: Exception) { return }
        if (j.optString("event") != "message") return
        val id = j.optString("id")
        if (id.isNotEmpty()) prefs.lastId = id
        overlay.show(
            Message(
                id = id,
                title = j.optString("title").ifBlank { "Komunikat" },
                text = j.optString("message"),
                time = j.optLong("time", System.currentTimeMillis() / 1000),
                priority = j.optInt("priority", 3),
            )
        )
    }

    private val reconnectRunnable = Runnable { if (running) connect() }

    private fun scheduleReconnect(reason: String) {
        socket = null
        if (!running) return
        val delay = (1000L shl attempt.coerceAtMost(6)).coerceAtMost(60_000L)
        attempt++
        updateStatus("$reason – ponowna próba za ${delay / 1000} s")
        main.removeCallbacks(reconnectRunnable)
        main.postDelayed(reconnectRunnable, delay)
    }

    /** Jeśli od dawna nic nie przyszło (nawet keepalive), połączenie jest martwe – łączymy od nowa. */
    private val watchdog = object : Runnable {
        override fun run() {
            if (!running) return
            if (socket != null && System.currentTimeMillis() - lastEventAt > STALE_MS) {
                main.removeCallbacks(reconnectRunnable)
                connect()
            }
            main.postDelayed(this, WATCHDOG_MS)
        }
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                main.post {
                    if (running && socket == null) {
                        attempt = 0
                        main.removeCallbacks(reconnectRunnable)
                        connect()
                    }
                }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb); netCallback = cb }
    }

    // ---------- lista urządzeń i potwierdzenia ----------

    private val announcer = object : Runnable {
        override fun run() {
            if (!running) return
            publish(
                prefs.topicRegistry(), "urzadzenie",
                JSONObject().put("n", prefs.name).put("g", prefs.group)
            )
            main.postDelayed(this, ANNOUNCE_MS)
        }
    }

    private fun sendAck(m: Message) {
        if (m.local) return
        publish(
            prefs.topicAcks(), "potwierdzenie",
            JSONObject().put("n", prefs.name).put("g", prefs.group).put("id", m.id).put("t", m.title)
        )
    }

    private fun publish(topic: String, title: String, payload: JSONObject) {
        val body = JSONObject()
            .put("topic", topic)
            .put("title", title)
            .put("message", payload.toString())
            .toString()
        val request = try {
            Request.Builder()
                .url(prefs.server + "/")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
        } catch (e: IllegalArgumentException) {
            return
        }
        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) { response.close() }
        })
    }

    // ---------- powiadomienia ----------

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_SERVICE, "Usługa odbierania", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_MESSAGES, "Komunikaty", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun buildNotification(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CH_SERVICE)
            .setContentTitle("Komunikaty – odbieranie włączone")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun startForegroundCompat(text: String) {
        val n = buildNotification(text)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun updateStatus(s: String) {
        status = s
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(s)) }
    }
}
