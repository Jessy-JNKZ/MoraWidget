package com.mora.widget

import android.app.job.JobParameters
import android.app.job.JobService
import kotlin.concurrent.thread

class MoraJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (params.jobId == MoraWidget.JOB_IDLE) {
            MoraWidget.onIdleTimeout(applicationContext)
            return false
        }
        if (params.jobId == MoraWidget.JOB_WAKE_END) {
            MoraWidget.onWakingEnd(applicationContext)
            return false
        }
        val requestId = params.extras.getLong(MoraChat.EXTRA_REQUEST_ID)
        val fromWidget = params.extras.getInt("from_widget") == 1
        thread {
            MoraChat.reply(applicationContext, requestId, fromWidget)
            jobFinished(params, false)
        }
        return true
    }

    // Interrompu par le système : on relance (l'identifiant évite les doublons).
    override fun onStopJob(params: JobParameters): Boolean = true
}
