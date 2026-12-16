package uz.assistent.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import uz.assistent.app.MainActivity
import uz.assistent.app.R

class UzAssistentWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_uz_assistent)
            views.setOnClickPendingIntent(R.id.widget_ask_bar, launchIntent(context, 101, ACTION_HOME))
            views.setOnClickPendingIntent(R.id.widget_btn_chat, launchIntent(context, 102, ACTION_CHAT))
            views.setOnClickPendingIntent(R.id.widget_btn_voice, launchIntent(context, 103, ACTION_VOICE))
            views.setOnClickPendingIntent(R.id.widget_btn_image, launchIntent(context, 104, ACTION_CREATIVE))
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    private fun launchIntent(context: Context, requestCode: Int, actionType: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_WIDGET_ACTION, actionType)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val EXTRA_WIDGET_ACTION = "uz_widget_action"
        const val ACTION_HOME = "home"
        const val ACTION_CHAT = "chat"
        const val ACTION_VOICE = "voice"
        const val ACTION_CREATIVE = "creative"
    }
}
