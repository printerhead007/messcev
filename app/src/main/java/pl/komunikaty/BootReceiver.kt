package pl.komunikaty

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Po restarcie telefonu (lub aktualizacji aplikacji) automatycznie wznawia odbieranie. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        if (prefs.enabled && prefs.isConfigured) {
            runCatching { ListenerService.start(context) }
        }
    }
}
