package com.valdo.mochyremote.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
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

// covers come from youtube's image servers, or from the computer itself for a local file, and a handful are kept
object Covers {
    private val cache = LruCache<String, Cover>(24)

    // youtube hands out small thumbnails; the same picture is asked for big enough to fill the remote's screen
    fun sized(url: String): String = when {
        url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
            url.replace(Regex("=w\\d+-h\\d+[^/]*$"), "=w720-h720-l90-rj").replace(Regex("=s\\d+[^/]*$"), "=s720")
        else -> url
    }

    suspend fun load(url: String): Cover? {
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val connection = URL(sized(url)).openConnection() as HttpURLConnection
                connection.connectTimeout = 4_000
                connection.readTimeout = 8_000
                val bytes = try {
                    connection.inputStream.use { it.readBytes() }
                } finally {
                    connection.disconnect()
                }
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
                Cover(bitmap.asImageBitmap(), tintOf(bitmap)).also { cache.put(url, it) }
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
fun rememberCover(url: String?): Cover? {
    var cover by remember(url) { mutableStateOf<Cover?>(null) }
    LaunchedEffect(url) {
        cover = url?.let { Covers.load(it) }
    }
    return cover
}
