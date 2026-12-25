package com.xinghou.core.designsystem.util

/** 纯 Kotlin 有界 LRU 缓存（访问序 LinkedHashMap + 同步保护），供缩略图解码缓存复用。 */
class LruMemoryCache<K, V>(private val maxEntries: Int) {
    private val lock = Any()
    private val map = LinkedHashMap<K, V>(maxEntries.coerceAtLeast(1), 0.75f, true)

    init {
        if (maxEntries <= 0) throw IllegalArgumentException("maxEntries must be positive: $maxEntries")
    }

    fun get(key: K): V? = synchronized(lock) { map[key] }

    fun put(key: K, value: V) {
        synchronized(lock) {
            map[key] = value
            while (map.size > maxEntries) {
                val iterator = map.entries.iterator()
                if (iterator.hasNext()) {
                    iterator.next()
                    iterator.remove()
                } else {
                    break
                }
            }
        }
    }

    val size: Int
        get() = synchronized(lock) { map.size }

    fun clear() {
        synchronized(lock) { map.clear() }
    }
}
