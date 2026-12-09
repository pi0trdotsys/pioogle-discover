package dev.pioogle.discover.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.net.HttpURLConnection
import java.net.URL

/** Prosty loader miniatur: pobiera, zmniejsza (inSampleSize) i trzyma w pamieci. Wywoluj z watku w tle. */
object ImageLoader {
    private const val USER_AGENT = "PioogleDiscover-Android/0.1"
    private const val MAX_BYTES = 4 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Zwraca null, gdy adres nie jest obrazem (np. embed YouTube) albo pobranie sie nie uda. */
    fun load(url: String, targetWidth: Int): Bitmap? {        val key = "$url@$targetWidth"
        cache.get(key)?.let { return it }
        val bytes = runCatching { download(url) }.getOrNull() ?: return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        cache.put(key, bmp)
        return bmp
    }

    /** Czysci pamiec podreczna miniatur (uzywane przez „Wyczysc cache”). */
    fun clear() {
        cache.evictAll()
    }

    private fun download(url: String): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val type = conn.contentType.orEmpty()
            if (type.isNotEmpty() && !type.startsWith("image/")) error("not an image: $type")
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            conn.inputStream.use { input ->
                while (out.size() < MAX_BYTES) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
            }
            return out.toByteArray()
        } finally {
            conn.disconnect()
        }
    }
}
