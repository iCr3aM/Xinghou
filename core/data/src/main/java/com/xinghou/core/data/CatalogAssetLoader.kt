package com.xinghou.core.data

import android.content.Context
import kotlinx.serialization.json.Json

internal object CatalogAssetLoader {
    const val CATALOG_ASSET_PATH = "offline/catalog_v10.json"

    fun load(context: Context, json: Json): CatalogDto {
        val raw = context.applicationContext.assets
            .open(CATALOG_ASSET_PATH)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        return json.decodeFromString(CatalogDto.serializer(), raw)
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