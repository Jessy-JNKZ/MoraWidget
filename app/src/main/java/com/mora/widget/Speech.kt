package com.mora.widget

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast

/**
 * Dictée par la reconnaissance vocale du téléphone : elle affiche sa propre
 * fenêtre et ne demande aucune autorisation micro à Mora.
 */
object Speech {
    /** Retourne false si le téléphone n'a pas de reconnaissance vocale. */
    fun start(activity: Activity, requestCode: Int): Boolean {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, activity.getString(R.string.speak))
        return try {
            activity.startActivityForResult(intent, requestCode)
            true
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.no_speech, Toast.LENGTH_LONG).show()
            false
        }
    }

    /** Texte reconnu, ou null si la dictée a été annulée. */
    fun result(resultCode: Int, data: Intent?): String? =
        if (resultCode != Activity.RESULT_OK) null
        else data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
}
