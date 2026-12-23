package com.xinghou.core.domain.destinations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturedDestinationsTest {

    @Test
    fun featured_list_is_small_and_covers_defaults() {
        assertTrue("推荐目的地数量应保持精简: ${FeaturedDestinations.Ids.size}", FeaturedDestinations.Ids.size in 10..20)
        assertEquals(FeaturedDestinations.Ids.size, FeaturedDestinations.Ids.distinct().size)
        SavedDestinations.DefaultIds.forEach { id ->
            assertTrue("默认目的地应包含在推荐列表: $id", id in FeaturedDestinations.Ids)
        }
    }
}
