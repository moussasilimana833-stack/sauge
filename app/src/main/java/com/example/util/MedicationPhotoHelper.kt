package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Local offline storage & decoding helper for optional medication box/pill photos.
 * All images are downsampled and persisted privately in app internal storage (filesDir/med_photos).
 */
object MedicationPhotoHelper {

    private const val MAX_DIM = 512
    private val bitmapCache = LruCache<String, ImageBitmap>(40)

    fun createTempCameraFile(context: Context): File {
        val dir = File(context.cacheDir, "camera_temp").apply { mkdirs() }
        return File(dir, "capture_${UUID.randomUUID()}.jpg")
    }

    fun getUriForFile(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /** Copies and downsamples a photo from a Uri (Photo Picker or Camera) into app internal storage. */
    suspend fun savePhotoFromUri(context: Context, sourceUri: Uri): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val destDir = File(context.filesDir, "med_photos").apply { mkdirs() }
                val destFile = File(destDir, "med_${UUID.randomUUID()}.jpg")

                val tempCopy = File(context.cacheDir, "camera_temp").apply { mkdirs() }
                    .let { File(it, "tmp_${UUID.randomUUID()}.jpg") }
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(tempCopy).use { output -> input.copyTo(output) }
                } ?: return@runCatching null

                val bitmap = decodeSampledBitmap(tempCopy.absolutePath, MAX_DIM)
                tempCopy.delete()
                if (bitmap == null) return@runCatching null

                FileOutputStream(destFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                bitmap.recycle()
                destFile.absolutePath
            }.getOrNull()
        }

    /** Saves a photo already captured into a local temp file into permanent app storage. */
    suspend fun savePhotoFromFile(context: Context, sourceFile: File): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!sourceFile.exists() || sourceFile.length() == 0L) return@runCatching null
                val destDir = File(context.filesDir, "med_photos").apply { mkdirs() }
                val destFile = File(destDir, "med_${UUID.randomUUID()}.jpg")

                val bitmap = decodeSampledBitmap(sourceFile.absolutePath, MAX_DIM)
                sourceFile.delete()
                if (bitmap == null) return@runCatching null

                FileOutputStream(destFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                bitmap.recycle()
                destFile.absolutePath
            }.getOrNull()
        }

    fun deletePhotoFile(path: String?) {
        if (path.isNullOrBlank()) return
        bitmapCache.remove(path)
        runCatching { File(path).takeIf { it.exists() }?.delete() }
    }

    suspend fun loadBitmap(path: String): ImageBitmap? = withContext(Dispatchers.IO) {
        bitmapCache.get(path)?.let { return@withContext it }
        val file = File(path)
        if (!file.exists()) return@withContext null
        runCatching {
            BitmapFactory.decodeFile(path)?.asImageBitmap()?.also {
                bitmapCache.put(path, it)
            }
        }.getOrNull()
    }

    private fun decodeSampledBitmap(path: String, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sample = 1
        while (rawW / sample > maxDim * 2 || rawH / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeFile(path, opts) ?: return null

        val rotationDegrees = runCatching {
            when (ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)

        val scale = (maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat()).coerceAtMost(1f)
        val matrix = Matrix().apply {
            if (rotationDegrees != 0f) postRotate(rotationDegrees)
            if (scale < 1f) postScale(scale, scale)
        }
        return if (rotationDegrees != 0f || scale < 1f) {
            val transformed = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (transformed != decoded) decoded.recycle()
            transformed
        } else {
            decoded
        }
    }
}

/**
 * Circular avatar showing the medication photo when available, or a clean icon fallback.
 */
@Composable
fun MedicationPhotoCircle(
    photoPath: String?,
    fallbackIcon: ImageVector,
    contentDescription: String?,
    size: Dp = 48.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    iconSize: Dp = 23.dp,
    modifier: Modifier = Modifier
) {
    var image by remember(photoPath) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(photoPath) {
        image = if (!photoPath.isNullOrBlank()) {
            MedicationPhotoHelper.loadBitmap(photoPath)
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        val loaded = image
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}
