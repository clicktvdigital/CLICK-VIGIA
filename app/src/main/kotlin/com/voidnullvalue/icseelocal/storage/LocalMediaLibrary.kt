package com.voidnullvalue.icseelocal.storage

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream

data class LocalMediaItem(
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val dateTakenMs: Long,
    val isVideo: Boolean,
)

/**
 * Lists snapshots and downloaded/live recordings saved under the app's
 * Pictures/Movies `iCSeeLocalControl` folders.
 */
object LocalMediaLibrary {
    private const val SUBDIR = "iCSeeLocalControl"

    fun listAll(context: Context): List<LocalMediaItem> {
        val photos = listImages(context)
        val videos = listVideos(context)
        return (photos + videos).sortedByDescending { it.dateTakenMs }
    }

    /**
     * Newest gallery snapshot for [displayName], matching SnapshotCapture's
     * `icsee_${safeName}_…` filename prefix. Returns null when none exist.
     */
    fun latestImageForCamera(context: Context, displayName: String): LocalMediaItem? {
        val safe = displayName.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val prefix = "icsee_${safe}_"
        return listImages(context)
            .filter { it.displayName.startsWith(prefix) }
            .maxByOrNull { it.dateTakenMs }
    }

    /**
     * Small cached preview for Guardados. Originals remain untouched at their full
     * resolution; only this cache is reduced to keep scrolling and heap use light.
     */
    fun thumbnailFor(context: Context, item: LocalMediaItem, targetPx: Int = 320): File? {
        val dir = File(context.cacheDir, "saved_media_thumbs").also { it.mkdirs() }
        val key = item.uri.hashCode().toUInt().toString(16)
        val out = File(dir, "${if (item.isVideo) "v" else "i"}_$key.jpg")
        if (out.exists() && out.length() > 0L) return out

        val bitmap = if (item.isVideo) {
            videoFrame(context, item.uri, targetPx)
        } else {
            imagePreview(context, item.uri, targetPx)
        } ?: return null

        return try {
            FileOutputStream(out).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            bitmap.recycle()
            out.takeIf { it.length() > 0L }
        } catch (_: Throwable) {
            runCatching { bitmap.recycle() }
            runCatching { out.delete() }
            null
        }
    }

    private fun videoFrame(context: Context, uriText: String, targetPx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(uriText)
            if (uriText.startsWith("content:")) retriever.setDataSource(context, uri)
            else retriever.setDataSource(uri.path ?: uriText.removePrefix("file://"))
            val raw = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
            scaleDown(raw, targetPx)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun imagePreview(context: Context, uriText: String, targetPx: Int): Bitmap? {
        return try {
            val uri = Uri.parse(uriText)
            if (uriText.startsWith("content:")) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, targetPx)
                }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            } else {
                val path = uri.path ?: uriText.removePrefix("file://")
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
                    inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, targetPx)
                })
            }?.let { scaleDown(it, targetPx) }
        } catch (_: Throwable) {
            null
        }
    }

    private fun sampleFor(width: Int, height: Int, targetPx: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while (maxOf(width, height) / (sample * 2) >= targetPx) sample *= 2
        return sample.coerceAtLeast(1)
    }

    private fun scaleDown(bitmap: Bitmap, targetPx: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= targetPx || maxSide <= 0) return bitmap
        val scale = targetPx.toFloat() / maxSide.toFloat()
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun listImages(context: Context): List<LocalMediaItem> {
        val out = ArrayList<LocalMediaItem>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.RELATIVE_PATH,
            )
            val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            val args = arrayOf("%$SUBDIR%")
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection, selection, args,
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    out += LocalMediaItem(
                        uri = uri.toString(),
                        displayName = c.getString(nameCol) ?: "photo",
                        mimeType = c.getString(mimeCol) ?: "image/jpeg",
                        dateTakenMs = c.getLong(dateCol) * 1000L,
                        isVideo = false,
                    )
                }
            }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), SUBDIR)
            dir.listFiles()?.filter { it.isFile && it.extension.lowercase() in listOf("jpg", "jpeg", "png") }
                ?.sortedByDescending { it.lastModified() }
                ?.forEach { f ->
                    out += LocalMediaItem(
                        uri = Uri.fromFile(f).toString(),
                        displayName = f.name,
                        mimeType = "image/jpeg",
                        dateTakenMs = f.lastModified(),
                        isVideo = false,
                    )
                }
        }
        return out
    }

    private fun listVideos(context: Context): List<LocalMediaItem> {
        val out = ArrayList<LocalMediaItem>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.RELATIVE_PATH,
            )
            val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
            val args = arrayOf("%$SUBDIR%")
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection, selection, args,
                "${MediaStore.Video.Media.DATE_ADDED} DESC",
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    out += LocalMediaItem(
                        uri = uri.toString(),
                        displayName = c.getString(nameCol) ?: "video",
                        mimeType = c.getString(mimeCol) ?: "video/mp4",
                        dateTakenMs = c.getLong(dateCol) * 1000L,
                        isVideo = true,
                    )
                }
            }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), SUBDIR)
            dir.listFiles()?.filter { it.isFile && it.extension.lowercase() == "mp4" }
                ?.sortedByDescending { it.lastModified() }
                ?.forEach { f ->
                    out += LocalMediaItem(
                        uri = Uri.fromFile(f).toString(),
                        displayName = f.name,
                        mimeType = "video/mp4",
                        dateTakenMs = f.lastModified(),
                        isVideo = true,
                    )
                }
        }
        return out
    }
}
