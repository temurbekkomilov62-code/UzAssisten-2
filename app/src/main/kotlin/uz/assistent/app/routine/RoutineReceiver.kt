package uz.assistent.app.routine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import uz.assistent.data.routines.RoutineStore

/** AlarmManager signali kelganda fon agenti xizmatini ishga tushiradi. */
class RoutineReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RoutineStore.ACTION_RUN_ROUTINE) return
        val id = intent.getStringExtra(RoutineStore.EXTRA_ROUTINE_ID) ?: return
        val service = Intent(context, BackgroundAgentService::class.java).apply {
            action = BackgroundAgentService.ACTION_RUN
            putExtra(RoutineStore.EXTRA_ROUTINE_ID, id)
        }
        runCatching { ContextCompat.startForegroundService(context, service) }
            .onFailure { Log.w("RoutineReceiver", "Fon agenti ishga tushmadi: ${it.javaClass.simpleName}") }
    }
}
