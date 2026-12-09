package com.ian.deskclockwidgets.widget

import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.ian.deskclockwidgets.data.ActiveToolKind
import com.ian.deskclockwidgets.data.ClockToolsRepository

/**
 * 桌面 Widget 膠囊旁的零跳轉「暫停／繼續」快捷按鈕 Callback（支援計時器與碼錶，免開 APP 直接操作）。
 */
class ToggleWidgetToolAction : ActionCallback {

    companion object {
        private const val TAG = "ToggleWidgetToolAction"
        val PARAM_TOOL_KIND = ActionParameters.Key<String>("tool_kind")
        val PARAM_ENTITY_ID = ActionParameters.Key<String>("entity_id")
    }

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val kindName = parameters[PARAM_TOOL_KIND] ?: return
        val entityId = parameters[PARAM_ENTITY_ID].orEmpty()
        val repo = ClockToolsRepository(context.applicationContext)

        try {
            when (kindName) {
                ActiveToolKind.STOPWATCH.name -> {
                    repo.toggleStopwatch()
                }
                ActiveToolKind.TIMER.name -> {
                    if (entityId.isNotBlank()) {
                        repo.toggleTimer(entityId)
                    } else {
                        val fallbackTimer = repo.getTimers().firstOrNull { it.isActiveForBadge }
                        if (fallbackTimer != null) {
                            repo.toggleTimer(fallbackTimer.id)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to toggle widget tool ($kindName / $entityId)", e)
        }
    }
}
