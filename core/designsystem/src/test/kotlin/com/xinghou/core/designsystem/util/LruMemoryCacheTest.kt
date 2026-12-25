package com.xinghou.core.designsystem.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class LruMemoryCacheTest {

    @Test
    fun evictsLeastRecentlyUsedAfterAccessRefreshesOrder() {
        val cache = LruMemoryCache<String, Int>(3)
        cache.put("a", 1)
        cache.put("b", 2)
        cache.put("c", 3)
        assertEquals(1, cache.get("a"))
        cache.put("d", 4)
        assertNull(cache.get("b"))
        assertEquals(1, cache.get("a"))
        assertEquals(3, cache.get("c"))
        assertEquals(4, cache.get("d"))
        assertEquals(3, cache.size)
    }

    @Test
    fun putExistingKeyRefreshesWithoutGrowing() {
        val cache = LruMemoryCache<String, Int>(2)
        cache.put("a", 1)
        cache.put("b", 2)
        cache.put("a", 10)
        cache.put("c", 3)
        assertNull(cache.get("b"))
        assertEquals(10, cache.get("a"))
        assertEquals(3, cache.get("c"))
        assertEquals(2, cache.size)
    }

    @Test
    fun clearEmptiesCacheAndMissingKeyReturnsNull() {
        val cache = LruMemoryCache<String, Int>(2)
        cache.put("a", 1)
        assertNull(cache.get("missing"))
        cache.clear()
        assertEquals(0, cache.size)
        assertNull(cache.get("a"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroCapacityThrows() {
        LruMemoryCache<String, Int>(0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeCapacityThrows() {
        LruMemoryCache<String, Int>(-1)
    }

    @Test
    fun concurrentAccessNeverThrowsAndKeepsSizeBounded() {
        val cache = LruMemoryCache<Int, Int>(64)
        val pool = Executors.newFixedThreadPool(4)
        val start = CountDownLatch(1)
        val errors = Collections.synchronizedList(mutableListOf<Throwable>())
        repeat(4) { thread ->
            pool.execute {
                start.await()
                try {
                    repeat(500) { i ->
                        val key = (thread * 31 + i) % 100
                        cache.put(key, i)
                        cache.get((key + 7) % 100)
                        if (i % 50 == 0) cache.clear()
                    }
                } catch (t: Throwable) {
                    errors += t
                }
            }
        }
        start.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS))
        assertTrue(errors.toString(), errors.isEmpty())
        assertTrue(cache.size in 0..64)
    }
}
