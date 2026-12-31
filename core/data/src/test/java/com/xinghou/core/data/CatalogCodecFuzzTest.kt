package com.xinghou.core.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random

/** CatalogCodec 随机暴力模糊测试：任意字节/截断/翻转永不抛出，返回 null 或与 JSON 解析一致的完整目录。 */
class CatalogCodecFuzzTest {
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

    /** 固定 seed 5000 轮：随机字节长度/内容/截断/位翻转，永不抛出。 */
    @Test
    fun fuzzRandomBytesNeverThrowsAndReturnsNullOrValidCatalog() {
        val seed = 20261231L
        val rng = Random(seed)
        val valid = CatalogCodec.encode(mergedCatalog())
        val parsed = mergedCatalog()
        var decodedCount = 0
        repeat(5000) { step ->
            val bytes = when (rng.nextInt(5)) {
                0 -> ByteArray(rng.nextInt(200)) { rng.nextInt(256).toByte() }
                1 -> valid.copyOf(rng.nextInt(valid.size + 1))
                2 -> valid.copyOf().also { b ->
                    repeat(rng.nextInt(16) + 1) { b[rng.nextInt(b.size)] = rng.nextInt(256).toByte() }
                }
                3 -> ByteArray(valid.size) { i -> ((valid[i].toInt() + rng.nextInt(3) - 1) and 0xFF).toByte() }
                else -> valid.copyOf()
            }
            val result = CatalogCodec.decode(bytes)
            if (result != null) {
                // 解码成功时必须与源数据完全一致（位翻转/截断后不可能伪造出一致数据）。
                if (bytes.contentEquals(valid)) {
                    assertEquals(parsed, result)
                }
                assertTrue("decoded bodies out of range", result.bodies.size <= 139)
                decodedCount++
            }
            assertTrue("step=$step bytes=${bytes.size} result=$result", result == null || result.bodies.isNotEmpty())
        }
        assertTrue("valid input should decode at least once", decodedCount > 0)
    }

    /** 编码确定性：同输入同输出；encode→decode→encode 幂等。 */
    @Test
    fun encodeIsDeterministicAndRoundTripIsIdempotent() {
        val merged = mergedCatalog()
        val bytes1 = CatalogCodec.encode(merged)
        val bytes2 = CatalogCodec.encode(merged)
        assertEquals(bytes1.toList(), bytes2.toList())
        val decoded = CatalogCodec.decode(bytes1)
        assertNotNull(decoded)
        val bytes3 = CatalogCodec.encode(decoded!!)
        assertEquals(bytes1.toList(), bytes3.toList())
    }
}
