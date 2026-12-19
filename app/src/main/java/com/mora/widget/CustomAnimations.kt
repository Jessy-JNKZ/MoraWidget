@file:Suppress("DEPRECATION") // Movie reste le seul moyen natif d'extraire les images d'un GIF.

package com.mora.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/**
 * Animations importées par l'utilisateur. Contrairement à celles livrées, leurs
 * images voyagent jusqu'au lanceur sous forme de bitmaps : on en garde peu et
 * petites (20 × 240 px ≈ 4,6 Mo, loin de la limite des RemoteViews).
 */
object CustomAnimations {
    private const val FRAMES = 20
    private const val SIZE = 240
    private const val MAX_BYTES = 15 * 1024 * 1024
    private const val MAX_COUNT = 10
    private const val MIN_FREE_BYTES = 50L * 1024 * 1024
    private val ID = Regex("custom_\\d+")

    class Info(val id: String, val name: String)

    private fun root(context: Context) = File(context.filesDir, "animations")

    private fun directory(context: Context, id: String): File? =
        if (ID.matches(id)) File(root(context), id).takeIf { it.isDirectory } else null

    fun list(context: Context): List<Info> =
        root(context).listFiles().orEmpty()
            .filter { ID.matches(it.name) && File(it, "name").isFile }
            .sortedBy { it.name }
            .map { Info(it.name, File(it, "name").readText()) }

    fun gif(context: Context, id: String): File? = directory(context, id)?.let { File(it, "source.gif") }

    fun frames(context: Context, id: String): List<Bitmap> {
        val directory = directory(context, id) ?: return emptyList()
        return (0 until FRAMES).mapNotNull { BitmapFactory.decodeFile(File(directory, "$it.png").path) }
    }

    fun frameDuration(context: Context, id: String): Int =
        directory(context, id)?.let { File(it, "interval").readText().toIntOrNull() } ?: 250

    fun delete(context: Context, id: String) {
        directory(context, id)?.deleteRecursively()
    }

    /** Bloquant. Retourne null en cas de succès, sinon le message d'erreur à afficher. */
    fun import(context: Context, uri: Uri): Int? {
        if (list(context).size >= MAX_COUNT) return R.string.import_full
        if (context.filesDir.usableSpace < MIN_FREE_BYTES) return R.string.import_no_space

        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            while (buffer.size() <= MAX_BYTES) {
                val read = input.read(chunk)
                if (read < 0) break
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        } ?: return R.string.import_invalid
        if (bytes.size > MAX_BYTES) return R.string.import_too_big

        val movie = Movie.decodeByteArray(bytes, 0, bytes.size)
        if (movie == null || movie.width() <= 0 || movie.duration() <= 0) return R.string.import_invalid
        if (movie.width() > 1024 || movie.height() > 1024) return R.string.import_too_big

        val directory = File(root(context), "custom_${System.currentTimeMillis()}")
        directory.mkdirs()
        return try {
            writeFrames(movie, directory)
            File(directory, "source.gif").writeBytes(bytes)
            File(directory, "interval").writeText((movie.duration() / FRAMES).coerceAtLeast(40).toString())
            // Écrit en dernier : une animation sans nom est incomplète et ignorée.
            File(directory, "name").writeText(displayName(context, uri))
            null
        } catch (_: Exception) {
            directory.deleteRecursively()
            R.string.import_invalid
        }
    }

    private fun writeFrames(movie: Movie, directory: File) {
        val source = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
        val sourceCanvas = Canvas(source)
        val scale = SIZE.toFloat() / maxOf(movie.width(), movie.height())

        // Même fondu radial que les animations livrées.
        val mask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = RadialGradient(
                SIZE / 2f, SIZE / 2f, SIZE / 2f,
                intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                floatArrayOf(0f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        repeat(FRAMES) { index ->
            source.eraseColor(Color.TRANSPARENT)
            movie.setTime(index * movie.duration() / FRAMES)
            movie.draw(sourceCanvas, 0f, 0f)

            val frame = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frame)
            canvas.save()
            canvas.translate((SIZE - movie.width() * scale) / 2, (SIZE - movie.height() * scale) / 2)
            canvas.scale(scale, scale)
            canvas.drawBitmap(source, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
            canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), mask)

            File(directory, "$index.png").outputStream().use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
            frame.recycle()
        }
    }

    private fun displayName(context: Context, uri: Uri): String {
        val name = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        return name?.substringBeforeLast('.')?.take(40)?.ifBlank { null } ?: "GIF"
    }
}
