package dev.pioogle.discover.data

/** Mała pamięć „adres → (ETag, odpowiedź)” dla warunkowych zapytań (If-None-Match). Najstarsze wpisy wypadają. */
class EtagCache<T>(private val capacity: Int = 24) {
    private val map = object : LinkedHashMap<String, Pair<String, T>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<String, T>>?) = size > capacity
    }

    @Synchronized fun etag(url: String): String? = map[url]?.first
    @Synchronized fun body(url: String): T? = map[url]?.second
    @Synchronized fun put(url: String, etag: String?, value: T) {
        if (etag.isNullOrBlank()) map.remove(url) else map[url] = etag to value
    }
    @Synchronized fun clear() = map.clear()
}
