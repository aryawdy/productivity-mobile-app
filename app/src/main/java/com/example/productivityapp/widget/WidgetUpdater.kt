package com.example.productivityapp.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll

/**
 * Single entry point every trigger (service poll, habit edits, settings
 * changes, midnight rollover, app resume) calls to push a widget refresh,
 * instead of each call site instantiating/updating the widget itself.
 */
object WidgetUpdater {

    suspend fun refresh(context: Context) {
        val hasInstances = GlanceAppWidgetManager(context)
            .getGlanceIds(TodayWidget::class.java)
            .isNotEmpty()
        if (!hasInstances) return
        TodayWidget().updateAll(context)
    }
}
