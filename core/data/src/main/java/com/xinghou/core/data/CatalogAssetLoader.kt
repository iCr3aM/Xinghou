package com.xinghou.core.data

import android.content.Context
import android.util.Log
import kotlinx.serialization.json.Json
import java.io.File

internal object CatalogAssetLoader {
    private const val TAG = "XinghouCatalog"
    const val CATALOG_ASSET_PATH = "offline/catalog_v10.json"
    const val SPECIAL_CATALOG_ASSET_PATH = "offline/catalog_special_v11.json"
    private const val CACHE_PREFIX = "catalog_cache_"
    private const val CACHE_FORMAT = 1

    fun load(context: Context, json: Json): CatalogDto {
        val startNanos = System.nanoTime()
        val cacheFile = cacheFile(context)
        readCache(cacheFile)?.let {
            Log.i(TAG, "catalog binary cache hit ${(System.nanoTime() - startNanos) / 1_000_000}ms")
            return it
        }
        val base = loadAsset(context, json, CATALOG_ASSET_PATH) ?: error("Missing catalog asset")
        val special = loadAsset(context, json, SPECIAL_CATALOG_ASSET_PATH, required = false)
        val merged = mergeCatalogs(base, special)
        writeCache(cacheFile, merged)
        Log.i(TAG, "catalog JSON parsed ${(System.nanoTime() - startNanos) / 1_000_000}ms, cache written")
        return merged
    }

    /** 缓存文件名绑定应用安装时间/版本：升级后自动失效，不会读到旧结构缓存。 */
    private fun cacheFile(context: Context): File {
        val app = context.applicationContext
        val stamp = runCatching {
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            "${info.lastUpdateTime}_${info.longVersionCode}"
        }.getOrDefault("0")
        return File(app.filesDir, "$CACHE_PREFIX${CACHE_FORMAT}_$stamp.bin")
    }

    private fun readCache(file: File): CatalogDto? {
        if (!file.isFile) return null
        return runCatching {
            CatalogCodec.decode(file.readBytes())?.takeIf { it.bodies.isNotEmpty() }
        }.getOrNull().also { hit ->
            if (hit == null) runCatching { file.delete() }
        }
    }

    private fun writeCache(file: File, catalog: CatalogDto) {
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeBytes(CatalogCodec.encode(catalog))
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) tmp.delete()
            // 清理升级遗留的旧缓存文件。
            file.parentFile?.listFiles()
                ?.filter { it.name.startsWith(CACHE_PREFIX) && it.name != file.name }
                ?.forEach { it.delete() }
        }.onFailure { Log.w(TAG, "写入目录缓存失败", it) }
    }

    private fun loadAsset(
        context: Context,
        json: Json,
        path: String,
        required: Boolean = true,
    ): CatalogDto? {
        val raw = runCatching {
            context.applicationContext.assets
                .open(path)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.onFailure { Log.w(TAG, "读取目录资源失败: $path", it) }.getOrNull()
        if (raw == null) {
            if (required) error("Missing catalog asset: $path")
            return null
        }
        return runCatching { parseCatalogJson(json, raw) }
            .onFailure { Log.w(TAG, "目录 JSON 解析失败: $path", it) }
            .getOrNull()
    }
}

/** 纯 Kotlin JSON 字符串解析：不依赖 Context 与 Android Log，可直接在 JVM 单测调用。 */
internal fun parseCatalogJson(json: Json, raw: String): CatalogDto =
    json.decodeFromString(CatalogDto.serializer(), raw)

/** 合并基础目录与特殊目录；特殊目录缺失时仅返回基础目录。 */
internal fun mergeCatalogs(base: CatalogDto, special: CatalogDto?): CatalogDto =
    if (special == null) base else base.copy(bodies = base.bodies + special.bodies)

internal fun parseHexColor(hex: String): Long {
    val clean = hex.trim().removePrefix("#")
    val value = clean.toLong(16)
    return when (clean.length) {
        6 -> 0xFF000000L or value
        8 -> value
        else -> error("Unsupported color format: $hex")
    }
}
