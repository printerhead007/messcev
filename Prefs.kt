package pl.komunikaty

import android.content.Context
import java.text.Normalizer

/** Ustawienia aplikacji i nazwy kanałów ntfy (muszą zgadzać się ze stroną nadawczą). */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("komunikaty", Context.MODE_PRIVATE)

    var server: String
        get() = sp.getString("server", DEFAULT_SERVER) ?: DEFAULT_SERVER
        set(v) = sp.edit().putString("server", v).apply()

    var key: String
        get() = sp.getString("key", "") ?: ""
        set(v) = sp.edit().putString("key", v).apply()

    var name: String
        get() = sp.getString("name", "") ?: ""
        set(v) = sp.edit().putString("name", v).apply()

    var group: String
        get() = sp.getString("group", "") ?: ""
        set(v) = sp.edit().putString("group", v).apply()

    /** ID ostatniego odebranego komunikatu – po utracie połączenia pobieramy to, co przyszło w międzyczasie. */
    var lastId: String
        get() = sp.getString("lastId", "") ?: ""
        set(v) = sp.edit().putString("lastId", v).apply()

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    val isConfigured: Boolean
        get() = slug(key).length >= 8 && slug(name).isNotEmpty()

    fun topicAll() = "${slug(key)}-wszyscy"
    fun topicDevice() = "${slug(key)}-urz-${slug(name)}"
    fun topicGroup(): String? = slug(group).takeIf { it.isNotEmpty() }?.let { "${slug(key)}-grupa-$it" }
    fun topicRegistry() = "${slug(key)}-rejestr"
    fun topicAcks() = "${slug(key)}-potwierdzenia"
    fun subscribedTopics(): List<String> = listOfNotNull(topicAll(), topicGroup(), topicDevice())

    companion object {
        const val DEFAULT_SERVER = "https://ntfy.sh"

        /** Zamienia tekst na bezpieczną nazwę: małe litery bez polskich znaków, cyfry, „-” i „_”. */
        fun slug(s: String): String {
            val lower = s.lowercase().replace("ł", "l")
            return Normalizer.normalize(lower, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .replace(Regex("[^a-z0-9_-]+"), "-")
                .trim('-')
        }
    }
}
