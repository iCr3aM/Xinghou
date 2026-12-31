package com.xinghou.core.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class CatalogCodecTest {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun assetFile(name: String): File {
        val moduleDir = System.getProperty("xinghou.module.dir")?.let(::File)
        val candidates = buildList {
            if (moduleDir != null) add(File(moduleDir, "src/main/assets/$name"))
            var dir: File? = File("").absoluteFile
            while (dir != null) {
                add(File(dir, "src/main/assets/$name"))
                add(File(dir, "core/data/src/main/assets/$name"))
                dir = dir.parentFile
            }
        }
        return candidates.firstOrNull { it.isFile } ?: error("找不到目录资源 $name")
    }

    private fun mergedCatalog(): CatalogDto {
        val base = parseCatalogJson(json, assetFile(CatalogAssetLoader.CATALOG_ASSET_PATH).readText())
        val special = parseCatalogJson(json, assetFile(CatalogAssetLoader.SPECIAL_CATALOG_ASSET_PATH).readText())
        return mergeCatalogs(base, special)
    }

    @Test
    fun binaryRoundTripPreservesWholeMergedCatalog() {
        val merged = mergedCatalog()
        val bytes = CatalogCodec.encode(merged)
        val decoded = CatalogCodec.decode(bytes)
        assertNotNull(decoded)
        assertEquals(merged, decoded)
        assertEquals(139, decoded!!.bodies.size)
        val bytesAgain = CatalogCodec.encode(decoded)
        assertEquals(bytes.toList(), bytesAgain.toList())
        // 二进制体积应明显小于格式化 JSON。
        val jsonBytes = assetFile(CatalogAssetLoader.CATALOG_ASSET_PATH).length() +
            assetFile(CatalogAssetLoader.SPECIAL_CATALOG_ASSET_PATH).length()
        assertEquals(true, bytes.size < jsonBytes)
    }

    @Test
    fun corruptedOrTruncatedCacheReturnsNullForJsonFallback() {
        val merged = mergedCatalog()
        val bytes = CatalogCodec.encode(merged)
        assertNull(CatalogCodec.decode(ByteArray(0)))
        assertNull(CatalogCodec.decode("not-a-catalog".toByteArray()))
        assertNull(CatalogCodec.decode(bytes.copyOf(bytes.size / 2)))
        assertNull(CatalogCodec.decode(bytes.copyOf(8)))
    }
}
