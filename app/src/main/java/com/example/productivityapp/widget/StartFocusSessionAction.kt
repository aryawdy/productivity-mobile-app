package com.example.productivityapp.widget

import android.content.Context
import android.widget.Toast
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.example.productivityapp.R
import com.example.productivityapp.service.FocusSessionController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One-tap Focus Session start from the widget -- fixed duration since Glance
 * has no dialog/dropdown support for a picker like DashboardScreen's. Mirrors
 * ToggleHabitAction's shape (a small ActionCallback delegating to the same
 * controller the app itself uses, no duplicated business logic).
 */
class StartFocusSessionAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val started = FocusSessionController.start(context, WIDGET_FOCUS_SESSION_MINUTES)
        if (!started) {
            // Same failure message as DashboardScreen's picker -- missing
            // overlay/accessibility permission means nothing was started.
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    context.getString(R.string.focus_session_permissions_required),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    companion object {
        const val WIDGET_FOCUS_SESSION_MINUTES = 25
    }
}
