package com.phoenixsiva.cleanscan.ui.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.phoenixsiva.cleanscan.data.storage.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private object ThumbnailCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(4096, 24576)
    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
}

@Composable
fun LocalFileImage(
    path: String?,
    maxDimension: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallback: @Composable () -> Unit = {}
) {
    val fileStamp = path?.let {
        val file = File(it)
        if (file.exists()) "${it}_${file.lastModified()}_$maxDimension" else null
    }

    val imageBitmap: ImageBitmap? by produceState<ImageBitmap?>(
        initialValue = fileStamp?.let { ThumbnailCache.get(it)?.asImageBitmap() },
        key1 = fileStamp
    ) {
        if (path == null || fileStamp == null) {
            value = null
            return@produceState
        }
        val cached = ThumbnailCache.get(fileStamp)
        if (cached != null && !cached.isRecycled) {
            value = cached.asImageBitmap()
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            ImageProcessor.decodeSampledBitmap(path, maxDimension)?.let { bitmap ->
                ThumbnailCache.put(fileStamp, bitmap)
                bitmap.asImageBitmap()
            }
        }
    }

    val bitmap = imageBitmap
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        fallback()
    }
}
