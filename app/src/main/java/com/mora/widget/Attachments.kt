package com.mora.widget

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File

/** Pièce jointe : [file] est son nom dans le dossier de Mora, [name] celui affiché. */
data class Attachment(val file: String, val mime: String, val name: String) {
    val isImage get() = mime.startsWith("image/")

    fun toJson(): JSONObject = JSONObject().put("file", file).put("mime", mime).put("name", name)

    companion object {
        fun from(json: JSONObject?): Attachment? {
            val file = json?.optString("file").orEmpty()
            if (file.isEmpty()) return null
            return Attachment(file, json!!.optString("mime"), json.optString("name"))
        }
    }
}

/**
 * Les copies attendent dans le cache, puis passent dans les fichiers de l'app à
 * l'envoi. Elles y restent tant que la conversation les mentionne.
 */
object Attachments {
    /** Gemini limite une requête à 20 Mo, encodage compris. */
    private const val MAX_BYTES = 10 * 1024 * 1024
    private const val MAX_IMAGE_SIDE = 1600
    private val FILE_NAME = Regex("\\d+\\.[a-z0-9]{1,8}")
    private val TYPES = listOf("image/", "text/", "audio/", "video/")

    private fun pendingDir(context: Context) = File(context.cacheDir, "pending").apply { mkdirs() }
    private fun sentDir(context: Context) = File(context.filesDir, "attachments").apply { mkdirs() }

    /** Le fichier d'une pièce jointe envoyée ou en attente. */
    fun file(context: Context, name: String): File? {
        if (!FILE_NAME.matches(name)) return null
        return listOf(sentDir(context), pendingDir(context)).map { File(it, name) }.firstOrNull { it.isFile }
    }

    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun keep(context: Context, attachment: Attachment) {
        val source = File(pendingDir(context), attachment.file)
        if (source.isFile) source.renameTo(File(sentDir(context), attachment.file))
    }

    fun discard(context: Context, attachment: Attachment) {
        File(pendingDir(context), attachment.file).delete()
    }

    /** Supprime les fichiers que la conversation ne mentionne plus. */
    fun prune(context: Context, referenced: Set<String>) {
        sentDir(context).listFiles().orEmpty().filter { it.name !in referenced }.forEach { it.delete() }
    }

    class Result(val attachment: Attachment?, val error: Int = 0)

    /** Copie le fichier choisi. Bloquant : à appeler hors du thread principal. */
    fun import(context: Context, uri: Uri): Result = try {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: uri.lastPathSegment ?: "file"
        val mime = resolver.getType(uri) ?: "image/jpeg"
        when {
            mime.startsWith("image/") -> Result(importImage(context, uri, name))
            mime != "application/pdf" && TYPES.none { mime.startsWith(it) } ->
                Result(null, R.string.attach_unsupported)
            else -> {
                val extension = name.substringAfterLast('.', "bin").lowercase()
                    .filter { it in 'a'..'z' || it in '0'..'9' }.take(8).ifEmpty { "bin" }
                val target = File(pendingDir(context), "${System.currentTimeMillis()}.$extension")
                var total = 0
                resolver.openInputStream(uri)!!.use { input ->
                    target.outputStream().use { output ->
                        val chunk = ByteArray(64 * 1024)
                        while (total <= MAX_BYTES) {
                            val read = input.read(chunk)
                            if (read < 0) break
                            output.write(chunk, 0, read)
                            total += read
                        }
                    }
                }
                if (total > MAX_BYTES) {
                    target.delete()
                    Result(null, R.string.attach_too_big)
                } else {
                    Result(Attachment(target.name, mime, name))
                }
            }
        }
    } catch (_: Exception) {
        Result(null, R.string.attach_failed)
    }

    // Réduite et redressée : une photo d'appareil dépasse largement ce qu'il faut.
    private fun importImage(context: Context, uri: Uri, name: String): Attachment {
        val bitmap = decode(context, { context.contentResolver.openInputStream(uri)!! }, MAX_IMAGE_SIDE)
        val target = File(pendingDir(context), "${System.currentTimeMillis()}.jpg")
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return Attachment(target.name, "image/jpeg", name)
    }

    private fun decode(context: Context, open: () -> java.io.InputStream, maxSide: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        val largest = maxOf(bounds.outWidth, bounds.outHeight)
        val options = BitmapFactory.Options().apply {
            inSampleSize = Integer.highestOneBit((largest / maxSide).coerceAtLeast(1))
        }
        val decoded = open().use { BitmapFactory.decodeStream(it, null, options) }!!
        val rotation = when (
            open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val scale = (maxSide.toFloat() / maxOf(decoded.width, decoded.height)).coerceAtMost(1f)
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation)
        }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }

    fun thumbnail(context: Context, name: String, side: Int): Bitmap? = try {
        file(context, name)?.let { file -> decode(context, { file.inputStream() }, side) }
    } catch (_: Exception) {
        null
    }
}

/**
 * Menu « appareil photo, photos, fichiers ». Aucune autorisation n'est demandée :
 * ce sont les applications du téléphone qui donnent accès à un élément précis.
 */
class AttachmentPicker(
    private val activity: Activity,
    /** Appelé quand le choix est terminé ou annulé (null). */
    private val onResult: (Attachment?) -> Unit,
) {
    private var cameraFile: File? = null

    fun show() {
        val choices = arrayOf(
            activity.getString(R.string.attach_camera),
            activity.getString(R.string.attach_photos),
            activity.getString(R.string.attach_files),
        )
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.attach)
            .setItems(choices) { _, which ->
                when (which) {
                    0 -> openCamera()
                    1 -> open(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), REQUEST_PICK)
                    else -> open(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), REQUEST_PICK)
                }
            }
            .setOnCancelListener { onResult(null) }
            .show()
    }

    private fun openCamera() {
        val file = File(File(activity.cacheDir, "pending").apply { mkdirs() }, "camera.jpg")
        cameraFile = file
        val uri = Attachments.uri(activity, file)
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            .putExtra(MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(null, uri)
        open(intent, REQUEST_CAMERA)
    }

    private fun open(intent: Intent, requestCode: Int) {
        if (requestCode == REQUEST_PICK) intent.addCategory(Intent.CATEGORY_OPENABLE)
        try {
            activity.startActivityForResult(intent, requestCode)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.attach_failed, Toast.LENGTH_LONG).show()
            onResult(null)
        }
    }

    /** Retourne false si le résultat ne concerne pas les pièces jointes. */
    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        val uri = when (requestCode) {
            REQUEST_PICK -> data?.data
            REQUEST_CAMERA -> cameraFile?.let { Attachments.uri(activity, it) }
            else -> return false
        }
        if (resultCode != Activity.RESULT_OK || uri == null) {
            onResult(null)
            return true
        }
        val context = activity.applicationContext
        Thread {
            val result = Attachments.import(context, uri)
            if (requestCode == REQUEST_CAMERA) cameraFile?.delete()
            activity.runOnUiThread {
                if (result.error != 0) Toast.makeText(context, result.error, Toast.LENGTH_LONG).show()
                onResult(result.attachment)
            }
        }.start()
        return true
    }

    fun save(state: Bundle) = state.putString("camera_file", cameraFile?.path)

    fun restore(state: Bundle?) {
        cameraFile = state?.getString("camera_file")?.let(::File)
    }

    private companion object {
        const val REQUEST_PICK = 20
        const val REQUEST_CAMERA = 21
    }
}
