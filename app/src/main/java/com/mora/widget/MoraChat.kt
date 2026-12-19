package com.mora.widget

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PersistableBundle

/** Envoi d'un message : le seul chemin, pour le widget comme pour l'app. */
object MoraChat {
    const val JOB_REPLY = 1
    const val EXTRA_REQUEST_ID = "request_id"

    private const val WIDGET_HINT = " Réponds en 2 à 3 phrases maximum, pour tenir dans un widget."

    /** Retourne false si une réponse est déjà en cours. */
    @Synchronized
    fun send(context: Context, text: String, fromWidget: Boolean): Boolean {
        val app = context.applicationContext
        if (MoraStore.isThinking(app)) return false

        val requestId = System.currentTimeMillis()
        MoraStore.append(app, ChatMessage(ChatMessage.ROLE_USER, text))
        MoraStore.setThinkingId(app, requestId)
        MoraStore.setAvatar(app, "travail")
        if (fromWidget) MoraStore.setMode(app, MoraWidget.MODE_SPLIT)
        // Si la requête se perd, ce réveil retire l'anneau.
        MoraWidget.scheduleIdleReset(app, MoraStore.THINKING_TIMEOUT_MS + 1_000)
        MoraWidget.updateAllWidgets(app)

        schedule(app, requestId, fromWidget)
        return true
    }

    // Un job, et non un simple thread : il survit à la fermeture de la saisie.
    private fun schedule(context: Context, requestId: Long, fromWidget: Boolean) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        fun job() = JobInfo.Builder(JOB_REPLY, ComponentName(context, MoraJobService::class.java))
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

    /** Exécuté par [MoraJobService], hors du thread principal. */
    fun reply(context: Context, requestId: Long, fromWidget: Boolean) {
        if (MoraStore.thinkingId(context) != requestId) return

        val apiKey = MoraStore.apiKey(context)
        if (apiKey.isBlank()) {
            finish(context, requestId, "Clé API manquante, Commander. Enregistre-la dans les paramètres (⚙).", true)
            return
        }

        val prompt = MoraStore.systemPrompt(context) + if (fromWidget) WIDGET_HINT else ""
        try {
            val question = MoraStore.history(context).last { it.isUser }
            finish(context, requestId, Gemini.generate(apiKey, prompt, listOf(question)), false)
        } catch (e: Gemini.ApiException) {
            finish(context, requestId, "Erreur API (${e.code}), Commander.", true)
        } catch (_: Exception) {
            finish(context, requestId, "Erreur réseau, Commander.", true)
        }
    }

    @Synchronized
    private fun finish(context: Context, requestId: Long, text: String, isError: Boolean) {
        // La conversation a pu être effacée pendant l'appel.
        if (MoraStore.thinkingId(context) != requestId) return
        MoraStore.append(context, ChatMessage(ChatMessage.ROLE_MORA, text, isError))
        MoraStore.setThinkingId(context, 0L)
        MoraStore.setAvatar(context, if (isError) "idle" else "celebration")
        MoraWidget.updateAllWidgets(context)
        MoraWidget.scheduleIdleReset(context)
    }
}
