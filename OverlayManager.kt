package pl.komunikaty

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Wyświetla komunikaty jako okno nad wszystkimi aplikacjami (po kolei, jeśli przyjdzie kilka). */
class OverlayManager(
    private val ctx: Context,
    private val onAck: (Message) -> Unit,
) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val queue = ArrayDeque<Message>()
    private var current: View? = null
    private var notifId = 100

    fun show(m: Message) {
        queue.addLast(m)
        if (current == null) showNext()
    }

    fun dismissAll() {
        queue.clear()
        current?.let { v -> runCatching { wm.removeView(v) } }
        current = null
    }

    private fun showNext() {
        while (true) {
            val m = queue.removeFirstOrNull() ?: return
            alert()
            if (Settings.canDrawOverlays(ctx)) {
                try {
                    addOverlay(m)
                    return
                } catch (e: Exception) {
                    // np. system odrzucił okno – pokażemy zwykłe powiadomienie
                }
            }
            fallbackNotification(m)
        }
    }

    private fun dp(x: Int) = (x * ctx.resources.displayMetrics.density).toInt()

    private fun addOverlay(m: Message) {
        val urgent = m.priority >= 5
        val root = FrameLayout(ctx).apply { setBackgroundColor(0xCC000000.toInt()) }

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
                if (urgent) setStroke(dp(4), 0xFFDC2626.toInt())
            }
            elevation = dp(8).toFloat()
        }

        val title = TextView(ctx).apply {
            text = if (urgent) "⚠ ${m.title}" else m.title
            setTextColor(if (urgent) 0xFFB91C1C.toInt() else 0xFF111111.toInt())
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
        }
        val time = TextView(ctx).apply {
            text = SimpleDateFormat("HH:mm, dd.MM.yyyy", Locale.getDefault()).format(Date(m.time * 1000))
            setTextColor(0xFF666666.toInt())
            textSize = 13f
            setPadding(0, dp(4), 0, dp(12))
        }
        val body = TextView(ctx).apply {
            text = m.text
            setTextColor(0xFF222222.toInt())
            textSize = 18f
            setLineSpacing(0f, 1.15f)
        }
        val maxBodyHeight = (ctx.resources.displayMetrics.heightPixels * 0.55).toInt()
        val scroll = MaxHeightScrollView(ctx, maxBodyHeight).apply { addView(body) }

        val button = Button(ctx).apply {
            text = "OK, przeczytałem"
            textSize = 18f
            setOnClickListener { dismiss(root, m) }
        }

        card.addView(title)
        card.addView(time)
        card.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(
            button,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(16) }
        )
        root.addView(
            card,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
                .apply { setMargins(dp(20), dp(20), dp(20), dp(20)) }
        )

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        wm.addView(root, lp)
        current = root
    }

    private fun dismiss(v: View, m: Message) {
        runCatching { wm.removeView(v) }
        current = null
        onAck(m)
        showNext()
    }

    /** Wybudza ekran, odtwarza dźwięk powiadomienia i wibruje. */
    @Suppress("DEPRECATION")
    private fun alert() {
        runCatching {
            ctx.getSystemService(PowerManager::class.java)
                .newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "komunikaty:wake"
                )
                .acquire(10_000)
        }
        runCatching {
            RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
        }
        runCatching {
            val vib: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
                ctx.getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                ctx.getSystemService(Vibrator::class.java)
            }
            vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1))
        }
    }

    /** Gdy brak uprawnienia do nakładki – zwykłe powiadomienie. */
    private fun fallbackNotification(m: Message) {
        val n = Notification.Builder(ctx, ListenerService.CH_MESSAGES)
            .setContentTitle(m.title)
            .setContentText(m.text)
            .setStyle(Notification.BigTextStyle().bigText(m.text))
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setAutoCancel(true)
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(notifId++, n) }
    }
}

/** ScrollView z ograniczoną wysokością – długi tekst przewija się, a przycisk zostaje widoczny. */
class MaxHeightScrollView(ctx: Context, private val maxHeight: Int) : ScrollView(ctx) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST))
    }
}
