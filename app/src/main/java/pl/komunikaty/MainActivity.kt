package pl.komunikaty

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Ekran konfiguracji: klucz, nazwa urządzenia, grupa i uprawnienia. */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var col: LinearLayout
    private lateinit var etServer: EditText
    private lateinit var etKey: EditText
    private lateinit var etName: EditText
    private lateinit var etGroup: EditText
    private lateinit var tvTopics: TextView
    private lateinit var tvOverlay: TextView
    private lateinit var tvBattery: TextView
    private var tvNotif: TextView? = null
    private lateinit var tvService: TextView

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(32))
        }
        val scroll = ScrollView(this).apply { addView(col) }
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val top: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                top = i.top; bottom = i.bottom
            } else {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            v.setPadding(0, top, 0, bottom)
            insets
        }
        setContentView(scroll)

        header("Komunikaty", 24f)
        text("Wpisz ten sam klucz co na stronie nadawczej, nadaj urządzeniu nazwę i przyznaj uprawnienia poniżej.")

        header("1. Konfiguracja")
        label("Klucz (min. 8 znaków)")
        etKey = field("np. firma-k8x2q9m4", prefs.key)
        label("Nazwa tego urządzenia")
        etName = field("np. kasa-1", prefs.name)
        label("Grupa (opcjonalnie)")
        etGroup = field("np. magazyn", prefs.group)
        label("Serwer")
        etServer = field(Prefs.DEFAULT_SERVER, prefs.server).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        tvTopics = text("")

        header("2. Uprawnienia")
        tvOverlay = text("")
        button("Zezwól na wyświetlanie nad aplikacjami") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        tvBattery = text("")
        button("Wyłącz optymalizację baterii") { requestBatteryExemption() }
        if (Build.VERSION.SDK_INT >= 33) {
            tvNotif = text("")
            button("Zezwól na powiadomienia") {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
        }

        header("3. Uruchomienie")
        button("Zapisz i uruchom odbieranie") { saveAndStart() }
        button("Pokaż komunikat testowy") {
            if (!prefs.enabled) toast("Najpierw zapisz i uruchom odbieranie")
            else ListenerService.start(this, ListenerService.ACTION_TEST)
        }
        button("Zatrzymaj odbieranie") {
            prefs.enabled = false
            stopService(Intent(this, ListenerService::class.java))
            refresh()
        }
        tvService = text("")
        button("Odśwież stan") { refresh() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }

    private fun saveAndStart() {
        val key = Prefs.slug(etKey.text.toString())
        val name = Prefs.slug(etName.text.toString())
        val group = Prefs.slug(etGroup.text.toString())
        val server = etServer.text.toString().trim().trimEnd('/').ifEmpty { Prefs.DEFAULT_SERVER }

        when {
            key.length < 8 -> return toast("Klucz musi mieć co najmniej 8 znaków")
            key.length > 24 -> return toast("Klucz może mieć najwyżej 24 znaki")
            name.isEmpty() -> return toast("Podaj nazwę urządzenia")
            name.length > 24 || group.length > 24 -> return toast("Nazwa i grupa mogą mieć najwyżej 24 znaki")
            !server.startsWith("http://") && !server.startsWith("https://") ->
                return toast("Adres serwera musi zaczynać się od https://")
        }

        if (key != prefs.key || name != prefs.name || group != prefs.group || server != prefs.server) {
            prefs.lastId = ""
        }
        prefs.key = key
        prefs.name = name
        prefs.group = group
        prefs.server = server
        prefs.enabled = true

        etKey.setText(key); etName.setText(name); etGroup.setText(group); etServer.setText(server)

        stopService(Intent(this, ListenerService::class.java))
        ListenerService.start(this)
        toast("Zapisano – odbieranie uruchomione")
        col.postDelayed({ refresh() }, 1500)
        refresh()

        if (!Settings.canDrawOverlays(this)) {
            toast("Pamiętaj: zezwól na wyświetlanie nad aplikacjami")
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun refresh() {
        tvOverlay.text = if (Settings.canDrawOverlays(this))
            "✅ Wyświetlanie nad aplikacjami: włączone"
        else
            "❌ Wyświetlanie nad aplikacjami: WYŁĄCZONE"

        val pm = getSystemService(PowerManager::class.java)
        tvBattery.text = if (pm.isIgnoringBatteryOptimizations(packageName))
            "✅ Optymalizacja baterii: wyłączona"
        else
            "❌ Optymalizacja baterii: włączona (system może zatrzymać aplikację)"

        tvNotif?.text = if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
            "✅ Powiadomienia: dozwolone"
        else
            "❌ Powiadomienia: niedozwolone"

        tvService.text = "Stan: " + if (prefs.enabled) ListenerService.status else "odbieranie wyłączone"

        tvTopics.text = if (prefs.isConfigured)
            "Urządzenie „${prefs.name}”" + (if (prefs.group.isNotEmpty()) ", grupa „${prefs.group}”" else "") +
                ".\nOdbiera komunikaty: do wszystkich" +
                (if (prefs.group.isNotEmpty()) ", do grupy" else "") + " i tylko do tego urządzenia."
        else ""
    }

    // ---------- proste elementy interfejsu ----------

    private fun header(t: String, size: Float = 18f) = TextView(this).apply {
        text = t
        textSize = size
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(20), 0, dp(6))
    }.also { col.addView(it) }

    private fun label(t: String) = TextView(this).apply {
        text = t
        textSize = 13f
        setPadding(0, dp(10), 0, 0)
    }.also { col.addView(it) }

    private fun text(t: String) = TextView(this).apply {
        text = t
        textSize = 15f
        setPadding(0, dp(6), 0, dp(4))
    }.also { col.addView(it) }

    private fun field(hint: String, value: String) = EditText(this).apply {
        this.hint = hint
        setText(value)
        isSingleLine = true
    }.also { col.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }

    private fun button(t: String, onClick: () -> Unit) = Button(this).apply {
        text = t
        setOnClickListener { onClick() }
    }.also { col.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }

    private fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    }
}
