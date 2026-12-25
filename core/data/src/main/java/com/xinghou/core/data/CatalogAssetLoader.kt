package com.xinghou.core.data

import android.content.Context
import android.util.Log
import kotlinx.serialization.json.Json

internal object CatalogAssetLoader {
    private const val TAG = "XinghouCatalog"
    const val CATALOG_ASSET_PATH = "offline/catalog_v10.json"
    const val SPECIAL_CATALOG_ASSET_PATH = "offline/catalog_special_v11.json"

    fun load(context: Context, json: Json): CatalogDto {
        val base = loadAsset(context, json, CATALOG_ASSET_PATH) ?: error("Missing catalog asset")
        val special = loadAsset(context, json, SPECIAL_CATALOG_ASSET_PATH, required = false)
        return mergeCatalogs(base, special)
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
