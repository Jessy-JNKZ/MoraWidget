package com.mora.widget

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.os.PersistableBundle

/** Envoi d'un message : le seul chemin, pour le widget comme pour l'app. */
object MoraChat {
    const val JOB_REPLY = 1
    const val EXTRA_REQUEST_ID = "request_id"

    /** Retourne false si une réponse est déjà en cours. */
    @Synchronized
    fun send(context: Context, text: String, fromWidget: Boolean, attachment: Attachment? = null): Boolean {
        val app = context.applicationContext
        if (MoraStore.isThinking(app)) return false

        val requestId = System.currentTimeMillis()
        attachment?.let { Attachments.keep(app, it) }
        MoraStore.append(app, ChatMessage(ChatMessage.ROLE_USER, text, attachment = attachment))
        MoraStore.setThinkingId(app, requestId)
        MoraStore.setSlot(app, Slot.THINKING)
        if (fromWidget) MoraStore.setMode(app, MoraWidget.MODE_SPLIT)
        // Si la requête se perd, ce réveil retire l'anneau.
        MoraWidget.scheduleIdleReset(app, MoraStore.THINKING_TIMEOUT_MS + 1_000)
        MoraWidget.updateAllWidgets(app)

        // Hors ligne, le job attendrait le réseau sans rien dire : on répond tout de suite.
        if (app.getSystemService(ConnectivityManager::class.java).activeNetwork == null) {
            finish(app, requestId, app.getString(R.string.network_error), Slot.ERROR)
        } else {
            schedule(app, requestId, fromWidget)
        }
        return true
    }

    // Un job, et non un simple thread : il survit à la fermeture de la saisie.
    private fun schedule(context: Context, requestId: Long, fromWidget: Boolean) {
        // Avec la voix : un service au premier plan, démarré tant que l'app est à l'écran.
        if (MoraStore.voice(context).enabled) {
            val intent = Intent(context, MoraVoiceService::class.java)
                .putExtra(EXTRA_REQUEST_ID, requestId)
                .putExtra(MoraVoiceService.EXTRA_FROM_WIDGET, fromWidget)
            try {
                context.startForegroundService(intent)
                return
            } catch (_: IllegalStateException) {
                // Démarrage refusé : réponse écrite seulement.
            }
        }

        val scheduler = context.getSystemService(JobScheduler::class.java)
        fun job() = JobInfo.Builder(JOB_REPLY, ComponentName(context, MoraJobService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setExtras(PersistableBundle().apply {
                putLong(EXTRA_REQUEST_ID, requestId)
                putInt("from_widget", if (fromWidget) 1 else 0)
            })

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val expedited = job().setExpedited(true).build()
            if (scheduler.schedule(expedited) == JobScheduler.RESULT_SUCCESS) return
        }
        scheduler.schedule(job().setOverrideDeadline(0).build())
    }

    /**
     * Exécuté hors du thread principal. Retourne la réponse de Mora, ou null en
     * cas d'erreur ou de requête abandonnée.
     */
    fun reply(context: Context, requestId: Long, fromWidget: Boolean): String? {
        if (MoraStore.thinkingId(context) != requestId) return null

        val apiKey = MoraStore.apiKey(context)
        if (apiKey.isBlank()) {
            finish(context, requestId, context.getString(R.string.no_api_key), Slot.ERROR)
            return null
        }

        val prompt = MoraStore.systemPrompt(context) + if (fromWidget) " " + context.getString(R.string.widget_hint) else ""
        try {
            val messages = conversationContext(MoraStore.history(context))
            val answer = Gemini.generate(context, apiKey, prompt, messages)
            finish(context, requestId, answer.text, answer.emotion)
            return answer.text
        } catch (e: Gemini.ApiException) {
            finish(context, requestId, context.getString(R.string.api_error, e.code), Slot.ERROR)
        } catch (_: Exception) {
            finish(context, requestId, context.getString(R.string.network_error), Slot.ERROR)
        }
        return null
    }

    @Synchronized
    private fun finish(context: Context, requestId: Long, text: String, slot: Slot) {
        val isError = slot == Slot.ERROR
        // La conversation a pu être effacée pendant l'appel.
        if (MoraStore.thinkingId(context) != requestId) return
        MoraStore.append(context, ChatMessage(ChatMessage.ROLE_MORA, text, isError))
        MoraStore.setThinkingId(context, 0L)
        MoraStore.setSlot(context, slot)
        MoraWidget.updateAllWidgets(context)
        MoraWidget.scheduleIdleReset(context)
    }
}
