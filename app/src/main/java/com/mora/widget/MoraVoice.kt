package com.mora.widget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.widget.Toast
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class VoiceSettings(val enabled: Boolean, val name: String, val style: String)

/** Voix prédéfinies de Gemini TTS. */
val GEMINI_VOICES = listOf(
    "Kore", "Zephyr", "Puck", "Charon", "Fenrir", "Leda", "Orus", "Aoede", "Callirrhoe", "Autonoe",
    "Enceladus", "Iapetus", "Umbriel", "Algieba", "Despina", "Erinome", "Algenib", "Rasalgethi",
    "Laomedeia", "Achernar", "Alnilam", "Schedar", "Gacrux", "Pulcherrima", "Achird",
    "Zubenelgenubi", "Sadachbia", "Sadaltager", "Sulafat", "Vindemiatrix",
)

/** Synthèse et lecture d'une réponse. Une nouvelle demande interrompt la précédente. */
object MoraSpeaker {
    private val generation = AtomicInteger()
    private var player: MediaPlayer? = null
    private var finished: CountDownLatch? = null

    @Synchronized
    fun stop() {
        generation.incrementAndGet()
        player?.release()
        player = null
        finished?.countDown()
    }

    /** Bloquant : à appeler hors du thread principal. */
    fun speak(context: Context, apiKey: String, text: String, voice: VoiceSettings) {
        stop()
        val mine = generation.get()
        try {
            val audio = Gemini.speak(apiKey, text, voice.name, voice.style)
            val file = File(context.cacheDir, "mora_voice.wav")
            val done = CountDownLatch(1)
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val audioManager = context.getSystemService(AudioManager::class.java)
            val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .build()

            synchronized(this) {
                if (generation.get() != mine) return
                file.writeBytes(audio)
                audioManager.requestAudioFocus(focus)
                finished = done
                player = MediaPlayer().apply {
                    setAudioAttributes(attributes)
                    setDataSource(file.path)
                    setOnCompletionListener { done.countDown() }
                    setOnErrorListener { _, _, _ -> done.countDown(); true }
                    prepare()
                    start()
                }
            }
            done.await()
            audioManager.abandonAudioFocusRequest(focus)
            synchronized(this) { if (generation.get() == mine) stop() }
        } catch (e: Exception) {
            if (generation.get() != mine) return
            val reason = (e as? Gemini.ApiException)?.code?.toString() ?: e.javaClass.simpleName
            context.mainExecutorCompat {
                Toast.makeText(context, context.getString(R.string.voice_error, reason), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun Context.mainExecutorCompat(block: () -> Unit) {
        android.os.Handler(mainLooper).post(block)
    }
}

/**
 * Service au premier plan : sans lui, Android coupe le son d'une app qui n'est
 * plus à l'écran, ce qui est le cas après la saisie depuis le widget.
 */
class MoraVoiceService : Service() {
    private var latestStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        startInForeground()

        if (intent == null || intent.action == ACTION_STOP) {
            MoraSpeaker.stop()
            stopSelf()
            return START_NOT_STICKY
        }

        val requestId = intent.getLongExtra(MoraChat.EXTRA_REQUEST_ID, 0L)
        val fromWidget = intent.getBooleanExtra(EXTRA_FROM_WIDGET, false)
        MoraSpeaker.stop()
        thread {
            val answer = MoraChat.reply(applicationContext, requestId, fromWidget)
            val voice = MoraStore.voice(applicationContext)
            // "Arrêter" ou un nouveau message pendant l’attente annulent la lecture.
            if (startId == latestStartId && answer != null && voice.enabled) {
                MoraSpeaker.speak(applicationContext, MoraStore.apiKey(applicationContext), answer, voice)
            }
            // Un message plus récent garde le service en vie.
            if (startId == latestStartId) stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun startInForeground() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.voice_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, MoraVoiceService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.voice_working))
            .addAction(Notification.Action.Builder(null, getString(R.string.voice_stop), stop).build())
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(1, notification)
        }
    }

    companion object {
        const val EXTRA_FROM_WIDGET = "from_widget"
        private const val ACTION_STOP = "com.mora.widget.ACTION_STOP_VOICE"
        private const val CHANNEL = "voice"
    }
}
