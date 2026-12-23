package com.xinghou.core.data

import android.content.Context
import kotlinx.serialization.json.Json

internal object CatalogAssetLoader {
    const val CATALOG_ASSET_PATH = "offline/catalog_v10.json"
    const val SPECIAL_CATALOG_ASSET_PATH = "offline/catalog_special_v11.json"

    fun load(context: Context, json: Json): CatalogDto {
        val base = loadAsset(context, json, CATALOG_ASSET_PATH) ?: error("Missing catalog asset")
        val special = loadAsset(context, json, SPECIAL_CATALOG_ASSET_PATH, required = false)
        if (special == null) return base
        return base.copy(bodies = base.bodies + special.bodies)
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
        }.getOrNull()
        if (raw == null) {
            if (required) error("Missing catalog asset: $path")
            return null
        }
        return runCatching { json.decodeFromString(CatalogDto.serializer(), raw) }.getOrNull()
    }
}

internal fun parseHexColor(hex: String): Long {
    val clean = hex.trim().removePrefix("#")
    val value = clean.toLong(16)
    return when (clean.length) {
        6 -> 0xFF000000L or value
        8 -> value
        else -> error("Unsupported color format: $hex")
    }
}
