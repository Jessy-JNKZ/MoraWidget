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
import android.os.Handler
import android.os.Looper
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
            Intent.ACTION_LOCALE_CHANGED -> updateAllWidgets(context)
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
                    if (currentMode == MODE_IDLE) MoraStore.setSlot(context, Slot.WAKING)
                    else if (nextMode == MODE_IDLE) MoraStore.setSlot(context, Slot.REST)
                }
                if (nextMode != MODE_IDLE) {
                    scheduleIdleReset(context)
                } else {
                    if (!MoraStore.isThinking(context)) cancelIdleReset(context)
                }
                updateAllWidgets(context)
                if (MoraStore.slot(context) == Slot.WAKING) endWakingLater(context)
            }
            ACTION_CLEAR -> confirmClear(context)
            ACTION_EXPAND_TEXT -> {
                MoraStore.setMode(context, MODE_FULL_TEXT)
                scheduleIdleReset(context)
                updateAllWidgets(context)
            }
        }
    }

    // Un ViewFlipper boucle sans fin : on le remplace par le repos à la fin du
    // premier passage. Surtout pas de goAsync() : tant que le récepteur n'a pas
    // fini, Android met en attente les appuis suivants sur le widget.
    private fun endWakingLater(context: Context) {
        val app = context.applicationContext
        val delay = wakingMs(app)
        Handler(Looper.getMainLooper()).postDelayed({
            // Replié puis rouvert entre-temps : le réveil en cours a son propre délai.
            if (MoraStore.slot(app) != Slot.WAKING) {
                app.getSystemService(JobScheduler::class.java).cancel(JOB_WAKE_END)
                onWakingEnd(app)
            }
        }, delay + 20)
        // Secours si le processus est gelé ou arrêté avant le délai.
        val job = JobInfo.Builder(JOB_WAKE_END, ComponentName(app, MoraJobService::class.java))
            .setMinimumLatency(delay + 1_000)
            .setOverrideDeadline(delay + 3_000)
            .build()
        app.getSystemService(JobScheduler::class.java).schedule(job)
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

        const val JOB_IDLE = 2
        const val JOB_WAKE_END = 3

        /** Sous la limite de 10 s d'un récepteur. */
        const val MAX_WAKING_MS = 9_000L

        /**
         * Durée d'un passage de l'animation de réveil. Sans dernière image
         * prolongée, on coupe une image plus tôt pour ne pas reboucler.
         */
        fun wakingMs(context: Context): Long {
            val style = Appearance.widget(context)
            val id = style.animationId(Slot.WAKING)
            val frames = CustomAnimations.frames(context, id)
            val builtIn = BuiltInAnimation.find(id) ?: BuiltInAnimation.REPOS
            val (count, frameMs) =
                if (frames.isNotEmpty()) frames.size - 1 to CustomAnimations.frameDuration(context, id)
                else if (builtIn.holdsLastFrame) builtIn.frameCount to builtIn.frameMs
                else builtIn.frameCount - 1 to builtIn.frameMs
            val interval = frameMs * 100L / style.speed
            return (count * interval).coerceIn(500L, MAX_WAKING_MS)
        }

        // JobScheduler plutôt qu'AlarmManager : une alarme inexacte peut arriver
        // bien après le délai, une alarme exacte demande une autorisation.
        fun scheduleIdleReset(
            context: Context,
            delayMs: Long = Appearance.widget(context).idleDelay * 1_000L,
        ) {
            if (delayMs <= 0) return cancelIdleReset(context)
            val job = JobInfo.Builder(JOB_IDLE, ComponentName(context, MoraJobService::class.java))
                .setMinimumLatency(delayMs)
                .setOverrideDeadline(delayMs + 5_000)
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }

        fun cancelIdleReset(context: Context) {
            context.getSystemService(JobScheduler::class.java).cancel(JOB_IDLE)
        }

        fun onWakingEnd(context: Context) {
            // Fondu seulement si rien d'autre n'a changé pendant le réveil.
            val uneventful =
                MoraStore.slot(context) == Slot.REST && MoraStore.mode(context) == MODE_SPLIT
            updateAllWidgets(context, fadeFromWaking = uneventful)
        }

        fun onIdleTimeout(context: Context) {
            if (MoraStore.isThinking(context)) {
                scheduleIdleReset(context)
            } else if (Appearance.widget(context).idleDelay == 0) {
                updateAllWidgets(context) // retire seulement un anneau périmé
            } else {
                MoraStore.setMode(context, MODE_IDLE)
                MoraStore.setSlot(context, Slot.REST)
                updateAllWidgets(context)
            }
        }

        // Deux touches, pour qu'un geste accidentel n'efface rien.
        private fun confirmClear(context: Context) {
            val prefs = MoraStore.prefs(context)
            val now = SystemClock.elapsedRealtime()
            if (now - prefs.getLong(KEY_CLEAR_ARMED, -CLEAR_CONFIRM_MS) in 0 until CLEAR_CONFIRM_MS) {
                prefs.edit().remove(KEY_CLEAR_ARMED).apply()
                MoraSpeaker.stop()
                MoraStore.clearHistory(context)
                updateAllWidgets(context)
            } else {
                prefs.edit().putLong(KEY_CLEAR_ARMED, now).apply()
                Toast.makeText(context, R.string.clear_confirm, Toast.LENGTH_SHORT).show()
            }
        }

        // L'image de départ du fondu est celle du réveil livré : une animation
        // importée à sa place passe à la suite sans transition.
        private fun fadeFromWaking(context: Context, target: RemoteViews): RemoteViews {
            val waking = Appearance.widget(context).animationId(Slot.WAKING)
            if (waking != BuiltInAnimation.REVEIL.id) return target
            return RemoteViews(context.packageName, R.layout.transition_reveil).apply {
                removeAllViews(R.id.mora_transition_target)
                addView(R.id.mora_transition_target, target)
                setInt(R.id.mora_transition, "setDisplayedChild", 1)
            }
        }

        private fun avatarViews(context: Context, animationId: String, speed: Int): RemoteViews {
            val frames = CustomAnimations.frames(context, animationId)
            if (frames.isNotEmpty()) {
                val interval = CustomAnimations.frameDuration(context, animationId) * 100 / speed
                return RemoteViews(context.packageName, R.layout.avatar_custom).apply {
                    removeAllViews(R.id.mora_flipper)
                    frames.forEach { frame ->
                        val image = RemoteViews(context.packageName, R.layout.avatar_frame)
                        image.setImageViewBitmap(R.id.mora_frame, frame)
                        addView(R.id.mora_flipper, image)
                    }
                    setInt(R.id.mora_flipper, "setFlipInterval", interval)
                }
            }
            // Animation livrée, ou repli si celle importée a été supprimée.
            val animation = BuiltInAnimation.find(animationId) ?: BuiltInAnimation.REPOS
            return RemoteViews(context.packageName, animation.layout).apply {
                setInt(R.id.mora_flipper, "setFlipInterval", animation.frameMs * 100 / speed)
            }
        }

        private fun applyStyle(context: Context, views: RemoteViews, style: WidgetStyle) = with(views) {
            setImageViewResource(
                R.id.mora_widget_bg,
                if (style.background != null) R.drawable.widget_bg_solid else R.drawable.widget_bg
            )
            setInt(R.id.mora_widget_bg, "setColorFilter", style.background ?: 0)
            // La couleur du thème est déjà translucide ; une couleur choisie ne l'est pas.
            val opacity = style.opacity ?: if (style.background != null) 90 else 100
            setInt(R.id.mora_widget_bg, "setImageAlpha", opacity * 255 / 100)

            color(context, R.id.mora_widget_hint, "setTextColor", style.text, R.color.text_secondary)
            listOf(R.id.mora_widget_write, R.id.mora_widget_clear, R.id.mora_widget_toggle, R.id.mora_widget_settings,
                R.id.mora_widget_mic, R.id.mora_widget_attach)
                .forEach { color(context, it, "setColorFilter", style.text, R.color.text_secondary) }
            tint(R.id.mora_widget_buttons, "setBackgroundTintList", style.background)
            tint(R.id.mora_widget_input_bar, "setBackgroundTintList", style.background)
            tint(R.id.mora_widget_send, "setBackgroundTintList", style.accent, R.color.accent)
            tint(R.id.mora_thinking_ring, "setIndeterminateTintList", style.accent, R.color.accent)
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

        fun updateAllWidgets(context: Context, fadeFromWaking: Boolean = false) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MoraWidget::class.java))
            val mode = MoraStore.mode(context)
            val isThinking = MoraStore.isThinking(context)
            val style = Appearance.widget(context)
            val animationId = style.animationId(MoraStore.slot(context))

            val inputPending = PendingIntent.getActivity(
                context, 1,
                Intent(context, InputActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val micPending = PendingIntent.getActivity(
                context, 7,
                Intent(context, InputActivity::class.java).apply {
                    putExtra(InputActivity.EXTRA_VOICE, true)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val attachPending = PendingIntent.getActivity(
                context, 8,
                Intent(context, InputActivity::class.java).apply {
                    putExtra(InputActivity.EXTRA_ATTACH, true)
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

            // Une liste ne transmet pas les appuis sur son fond : le panneau les reçoit.
            val expandPending = PendingIntent.getBroadcast(
                context, 9,
                Intent(context, MoraWidget::class.java).apply { action = ACTION_EXPAND_TEXT },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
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
                    val avatar = avatarViews(context, animationId, style.speed)
                    addView(
                        R.id.mora_widget_avatar,
                        if (fadeFromWaking) fadeFromWaking(context, avatar) else avatar
                    )
                    setChatList(context, this, id)
                    applyStyle(context, this, style)
                    setPendingIntentTemplate(R.id.mora_widget_list, expandTemplatePending)
                    setOnClickPendingIntent(R.id.mora_widget_history_wrap, expandPending)

                    setViewVisibility(
                        R.id.mora_thinking_ring,
                        visibleIf(isThinking && style.ring)
                    )

                    setViewVisibility(R.id.mora_widget_avatar_wrap, visibleIf(showAvatar))
                    setViewVisibility(R.id.mora_widget_history_wrap, visibleIf(showHistory))
                    setViewVisibility(R.id.mora_widget_avatar_spacer, visibleIf(showAvatar && showHistory))
                    setViewVisibility(R.id.mora_widget_text_spacer, visibleIf(showAvatar && showHistory))
                    setViewVisibility(R.id.mora_widget_input_bar, visibleIf(!short))
                    setViewVisibility(R.id.mora_widget_write, visibleIf(short))
                    setOnClickPendingIntent(R.id.mora_widget_write, inputPending)

                    setOnClickPendingIntent(R.id.mora_widget_input_bar, inputPending)
                    setOnClickPendingIntent(R.id.mora_widget_mic, micPending)
                    setOnClickPendingIntent(R.id.mora_widget_attach, attachPending)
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