package com.valdo.mochyremote.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

// a cover and the colour the screen takes from it
@Immutable
class Cover(val image: ImageBitmap, val tint: Color)

// covers come from youtube's image servers, from the computer itself for a local file, or inside the library for a
// playlist's own picture; a good handful are kept, since lists show many small ones
object Covers {
    private val cache = LruCache<String, Cover>(160)
    private val YoutubeSize = Regex("=w\\d+-h\\d+[^/]*$")
    private val YoutubeSquare = Regex("=s\\d+[^/]*$")

    // youtube hands out small thumbnails; the same picture is asked for at the size it's shown
    fun sized(url: String, px: Int): String = when {
        url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
            url.replace(YoutubeSize, "=w$px-h$px-l90-rj").replace(YoutubeSquare, "=s$px")
        else -> url
    }

    // px is how big it's shown: the full screen cover asks for a big one, a row in a list for a small one
    suspend fun load(url: String, px: Int = 720): Cover? {
        val key = "$px|$url"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes = if (url.startsWith("data:")) {
                    Base64.decode(url.substringAfter(','), Base64.DEFAULT)
                } else {
                    val connection = URL(sized(url, px)).openConnection() as HttpURLConnection
                    connection.connectTimeout = 4_000
                    connection.readTimeout = 8_000
                    try {
                        connection.inputStream.use { it.readBytes() }
                    } finally {
                        connection.disconnect()
                    }
                }
                // a big picture shown small is decoded small, so a long list doesn't fill the phone's memory
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: return@runCatching null
                Cover(bitmap.asImageBitmap(), tintOf(bitmap)).also { cache.put(key, it) }
            }.getOrNull()
        }
    }

    // the cover's most colourful tone, weighted so a black frame or a white logo doesn't win, kept dark enough for white text
    private fun tintOf(bitmap: Bitmap): Color {
        val small = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
        var r = 0.0
        var g = 0.0
        var b = 0.0
        var total = 0.0
        val hsv = FloatArray(3)
        for (y in 0 until small.height) for (x in 0 until small.width) {
            val pixel = small.getPixel(x, y)
            AndroidColor.colorToHSV(pixel, hsv)
            val weight = 0.05 + hsv[1] * hsv[1] * (if (hsv[2] in 0.18f..0.95f) 1.0 else 0.2)
            r += AndroidColor.red(pixel) * weight
            g += AndroidColor.green(pixel) * weight
            b += AndroidColor.blue(pixel) * weight
            total += weight
        }
        if (small != bitmap) small.recycle()
        AndroidColor.RGBToHSV((r / total).toInt(), (g / total).toInt(), (b / total).toInt(), hsv)
        hsv[1] = (hsv[1] * 1.15f).coerceAtMost(0.85f)
        hsv[2] = hsv[2].coerceIn(0.28f, 0.55f)
        return Color(AndroidColor.HSVToColor(hsv))
    }
}

// the cover for a url, null while it loads or when there is none
@Composable
fun rememberCover(url: String?, px: Int = 720): Cover? {
    var cover by remember(url, px) { mutableStateOf<Cover?>(null) }
    LaunchedEffect(url, px) {
        cover = url?.let { Covers.load(it, px) }
    }
    return cover
}
