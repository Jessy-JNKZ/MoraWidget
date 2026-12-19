package com.mora.widget

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.PersistableBundle

/** Envoi d'un message : le seul chemin, pour le widget comme pour l'app. */
object MoraChat {
    const val JOB_REPLY = 1
    const val EXTRA_REQUEST_ID = "request_id"

    // Demandes de création : Mora répond avec son animation "creation".
    private val CREATION_REQUEST =
        Regex("\\b(crée|créer|invente|imagine|génère|écris|compose|dessine)", RegexOption.IGNORE_CASE)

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

        // Hors ligne, le job attendrait le réseau sans rien dire : on répond tout de suite.
        if (app.getSystemService(ConnectivityManager::class.java).activeNetwork == null) {
            finish(app, requestId, "Erreur réseau, Commander.", true)
        } else {
            schedule(app, requestId, fromWidget)
        }
        return true
    }

    // Un job, et non un simple thread : il survit à la fermeture de la saisie.
    private fun schedule(context: Context, requestId: Long, fromWidget: Boolean) {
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
            val messages = conversationContext(MoraStore.history(context))
            finish(context, requestId, Gemini.generate(apiKey, prompt, messages), false)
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
        val question = MoraStore.history(context).lastOrNull { it.isUser }?.text.orEmpty()
        val mood = when {
            isError -> "idle"
            CREATION_REQUEST.containsMatchIn(question) -> "creation"
            else -> "celebration"
        }
        MoraStore.setAvatar(context, mood)
        MoraWidget.updateAllWidgets(context)
        MoraWidget.scheduleIdleReset(context)
    }
}
