package com.voidnullvalue.icseelocal.video

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream

/** JPEG extracted from archived MAIN-STREAM video, not camera-native alarm JPEG. */
object EventFramePhotoStore {
    fun extractFrame(context: Context, videoUri: String, target: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            if (videoUri.startsWith("content:")) retriever.setDataSource(context, Uri.parse(videoUri))
            else retriever.setDataSource(videoUri)
            val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return false
            try {
                target.parentFile?.mkdirs()
                FileOutputStream(target).use { require(frame.compress(Bitmap.CompressFormat.JPEG, 96, it)) }
                true
            } finally {
                frame.recycle()
            }
        } catch (_: Exception) {
            target.delete()
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun saveJpeg(context: Context, source: File, cameraName: String, eventTime: String): Result<String> = runCatching {
        require(source.isFile && source.length() > 0) { "No hay una fotografía preparada para guardar." }
        val camera = cameraName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(36)
        val stamp = eventTime.replace(Regex("[^0-9]"), "").take(14)
        val filename = "evento_${camera}_${stamp}_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/iCSeeLocalControl")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("No se pudo crear una fotografía en la galería.")
            try {
                resolver.openOutputStream(uri)?.use { dest -> source.inputStream().use { it.copyTo(dest) } }
                    ?: error("No se pudo escribir el archivo JPEG.")
                resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                uri.toString()
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "iCSeeLocalControl")
            require(dir.isDirectory || dir.mkdirs()) { "No se pudo crear la carpeta de fotos." }
            File(dir, filename).also { source.copyTo(it) }.absolutePath
        }
    }
}
