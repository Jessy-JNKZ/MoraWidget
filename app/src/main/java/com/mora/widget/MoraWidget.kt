package com.mora.widget

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast

class MoraWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateAllWidgets(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, options: Bundle,
    ) {
        updateAllWidgets(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_MODE -> {
                val currentMode = MoraStore.mode(context)
                val nextMode = when (currentMode) {
                    MODE_IDLE -> MODE_SPLIT
                    MODE_SPLIT -> MODE_IDLE
                    MODE_FULL_TEXT -> MODE_SPLIT
                    else -> MODE_SPLIT
                }
                MoraStore.setMode(context, nextMode)
                if (!MoraStore.isThinking(context)) {
                    if (currentMode == MODE_IDLE) MoraStore.setAvatar(context, "reveil")
                    else if (nextMode == MODE_IDLE) MoraStore.setAvatar(context, "idle")
                }
                if (nextMode != MODE_IDLE) {
                    scheduleIdleReset(context)
                } else {
                    if (!MoraStore.isThinking(context)) cancelIdleReset(context)
                }
                updateAllWidgets(context)
            }
            ACTION_CLEAR -> confirmClear(context)
            ACTION_EXPAND_TEXT -> {
                MoraStore.setMode(context, MODE_FULL_TEXT)
                scheduleIdleReset(context)
                updateAllWidgets(context)
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_MODE = "com.mora.widget.ACTION_TOGGLE_MODE"
        const val ACTION_EXPAND_TEXT = "com.mora.widget.ACTION_EXPAND_TEXT"
        const val ACTION_CLEAR = "com.mora.widget.ACTION_CLEAR"
        private const val CLEAR_CONFIRM_MS = 5_000L
        private const val KEY_CLEAR_ARMED = "clear_armed_at"

        const val MODE_IDLE = 0       // Mora centrée seule
        const val MODE_SPLIT = 1      // Mora à gauche + bulles à droite
        const val MODE_FULL_TEXT = 2  // Bulles pleine largeur

        private const val IDLE_TIMEOUT_MS = 30_000L // 30 secondes
        const val JOB_IDLE = 2

        fun resolveAvatarLayout(name: String?): Int = when (name) {
            "travail" -> R.layout.avatar_travail
            "idle" -> R.layout.avatar_idle
            "reveil" -> R.layout.avatar_reveil
            "creation" -> R.layout.avatar_creation
            else -> R.layout.avatar_celebration
        }

        // JobScheduler plutôt qu'AlarmManager : une alarme inexacte peut arriver
        // bien après le délai, une alarme exacte demande une autorisation.
        fun scheduleIdleReset(context: Context, delayMs: Long = IDLE_TIMEOUT_MS) {
            val job = JobInfo.Builder(JOB_IDLE, ComponentName(context, MoraJobService::class.java))
                .setMinimumLatency(delayMs)
                .setOverrideDeadline(delayMs + 5_000)
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }

        fun cancelIdleReset(context: Context) {
            context.getSystemService(JobScheduler::class.java).cancel(JOB_IDLE)
        }

        fun onIdleTimeout(context: Context) {
            if (MoraStore.isThinking(context)) {
                scheduleIdleReset(context)
            } else {
                MoraStore.setMode(context, MODE_IDLE)
                MoraStore.setAvatar(context, "idle")
                updateAllWidgets(context)
            }
        }

        // Deux touches, pour qu'un geste accidentel n'efface rien.
        private fun confirmClear(context: Context) {
            val prefs = MoraStore.prefs(context)
            val now = SystemClock.elapsedRealtime()
            if (now - prefs.getLong(KEY_CLEAR_ARMED, -CLEAR_CONFIRM_MS) in 0 until CLEAR_CONFIRM_MS) {
                prefs.edit().remove(KEY_CLEAR_ARMED).apply()
                MoraStore.clearHistory(context)
                updateAllWidgets(context)
            } else {
                prefs.edit().putLong(KEY_CLEAR_ARMED, now).apply()
                Toast.makeText(context, R.string.clear_confirm, Toast.LENGTH_SHORT).show()
            }
        }

        private fun visibleIf(visible: Boolean) = if (visible) View.VISIBLE else View.GONE

        private fun setChatList(context: Context, views: RemoteViews, widgetId: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Limité : toute la liste passe d'un coup entre les processus.
                val messages = widgetMessages(context).takeLast(30)
                views.setRemoteAdapter(R.id.mora_widget_list, chatItems(context, messages))
                views.setScrollPosition(R.id.mora_widget_list, messages.lastIndex)
            } else {
                val serviceIntent = Intent(context, MoraWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                }
                @Suppress("DEPRECATION")
                views.setRemoteAdapter(R.id.mora_widget_list, serviceIntent)
            }
        }

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MoraWidget::class.java))
            val mode = MoraStore.mode(context)
            val isThinking = MoraStore.isThinking(context)
            val avatarLayout = resolveAvatarLayout(MoraStore.avatar(context))

            val inputPending = PendingIntent.getActivity(
                context, 1,
                Intent(context, InputActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val appPending = PendingIntent.getActivity(
                context, 2,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val settingsPending = PendingIntent.getActivity(
                context, 3,
                Intent(context, MainActivity::class.java).apply {
                    putExtra("open_settings", true)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val togglePending = PendingIntent.getBroadcast(
                context, 4,
                Intent(context, MoraWidget::class.java).apply { action = ACTION_TOGGLE_MODE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val clearPending = PendingIntent.getBroadcast(
                context, 6,
                Intent(context, MoraWidget::class.java).apply { action = ACTION_CLEAR },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val expandTemplatePending = PendingIntent.getBroadcast(
                context, 5,
                Intent(context, MoraWidget::class.java).apply { action = ACTION_EXPAND_TEXT },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            val portrait =
                context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE

            for (id in ids) {
                // Taille réelle du widget (0 tant que le lanceur ne l'a pas donnée).
                val options = manager.getAppWidgetOptions(id)
                val width = options.getInt(
                    if (portrait) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
                    else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                )
                val height = options.getInt(
                    if (portrait) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
                    else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                )
                val narrow = width in 1 until 250
                val short = height in 1 until 220
                // Étroit : pas la place pour deux colonnes. Mora pendant la réflexion, sinon le texte.
                val showAvatar = mode != MODE_FULL_TEXT && !(narrow && mode == MODE_SPLIT && !isThinking)
                val showHistory = mode != MODE_IDLE && !(narrow && mode == MODE_SPLIT && isThinking)

                val views = RemoteViews(context.packageName, R.layout.mora_widget).apply {
                    removeAllViews(R.id.mora_widget_avatar)
                    addView(R.id.mora_widget_avatar, RemoteViews(context.packageName, avatarLayout))
                    setChatList(context, this, id)
                    setPendingIntentTemplate(R.id.mora_widget_list, expandTemplatePending)

                    setViewVisibility(
                        R.id.mora_thinking_ring,
                        if (isThinking) View.VISIBLE else View.GONE
                    )

                    setViewVisibility(R.id.mora_widget_avatar_wrap, visibleIf(showAvatar))
                    setViewVisibility(R.id.mora_widget_history_wrap, visibleIf(showHistory))
                    setViewVisibility(R.id.mora_widget_input_bar, visibleIf(!short))
                    setViewVisibility(R.id.mora_widget_write, visibleIf(short))
                    setOnClickPendingIntent(R.id.mora_widget_write, inputPending)

                    setOnClickPendingIntent(R.id.mora_widget_input_bar, inputPending)
                    setOnClickPendingIntent(R.id.mora_widget_avatar, appPending)
                    setOnClickPendingIntent(R.id.mora_widget_settings, settingsPending)
                    setOnClickPendingIntent(R.id.mora_widget_toggle, togglePending)
                    setViewVisibility(R.id.mora_widget_clear, visibleIf(showHistory && !narrow))
                    setOnClickPendingIntent(R.id.mora_widget_clear, clearPending)
                }

                manager.updateAppWidget(id, views)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    @Suppress("DEPRECATION")
                    manager.notifyAppWidgetViewDataChanged(id, R.id.mora_widget_list)
                }
            }
        }
    }
}