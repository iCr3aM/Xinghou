package com.xinghou.core.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/**
 * 场景参考素材登记：真实授权图像用于离线参考、许可与溯源，并作为 API<33 / 着色器不可用 /
 * STATIC 档的写实回退底图；API 33+ 动态档仍由 ShaderScene 的 AGSL 程序化渲染。
 * 映射保留 body.id / SceneKind 两级，未登记底图的地球城镇走柔光程序化回退。
 *
 * 参考清单与 license/credit 记录在
 * core/data/src/main/assets/offline/scenes/manifest.json。
 */
data class ScenePlateSpec(
    val id: String,
    val baseAsset: String,
    val variantAssets: Map<String, String> = emptyMap(),
)

object ScenePlates {
    private val earthEverest = ScenePlateSpec(
        id = "earth_everest",
        baseAsset = "offline/scenes/earth_everest_day.webp",
        variantAssets = mapOf(
            "day" to "offline/scenes/earth_everest_day.webp",
            "dusk" to "offline/scenes/earth_everest_dusk.webp",
            "night" to "offline/scenes/earth_everest_night.webp",
        ),
    )
    private val bhSgrA = ScenePlateSpec(
        id = "bh_sgr_a",
        baseAsset = "offline/scenes/bh_sgr_a_base.webp",
    )
    private val bhM87 = ScenePlateSpec(
        id = "bh_m87",
        baseAsset = "offline/scenes/bh_m87_base.webp",
    )
    private val marsJezero = ScenePlateSpec(
        id = "mars_jezero",
        baseAsset = "offline/scenes/mars_jezero_base.webp",
    )
    private val moonApolloSurface = ScenePlateSpec(
        id = "moon_apollo_surface",
        baseAsset = "offline/scenes/moon_apollo_surface_base.webp",
    )
    private val mercuryMessenger = ScenePlateSpec(
        id = "mercury_messenger",
        baseAsset = "offline/scenes/mercury_messenger_base.webp",
    )
    private val venusVenera13 = ScenePlateSpec(
        id = "venus_venera13",
        baseAsset = "offline/scenes/venus_venera13_base.webp",
    )
    private val jupiterJuno = ScenePlateSpec(
        id = "jupiter_juno",
        baseAsset = "offline/scenes/jupiter_juno_base.webp",
    )
    private val saturnEquinox = ScenePlateSpec(
        id = "saturn_equinox",
        baseAsset = "offline/scenes/saturn_equinox_base.webp",
    )
    private val uranusVoyager = ScenePlateSpec(
        id = "uranus_voyager",
        baseAsset = "offline/scenes/uranus_voyager_base.webp",
    )
    private val neptuneVoyager = ScenePlateSpec(
        id = "neptune_voyager",
        baseAsset = "offline/scenes/neptune_voyager_base.webp",
    )
    private val plutoNewHorizons = ScenePlateSpec(
        id = "pluto_newhorizons",
        baseAsset = "offline/scenes/pluto_newhorizons_base.webp",
    )
    private val sunSdoAia = ScenePlateSpec(
        id = "sun_sdo_aia",
        baseAsset = "offline/scenes/sun_sdo_aia_base.webp",
    )
    private val deepseaNoaa = ScenePlateSpec(
        id = "deepsea_noaa",
        baseAsset = "offline/scenes/deepsea_noaa_base.webp",
    )
    private val exoRockyKepler452b = ScenePlateSpec(
        id = "exo_rocky_kepler452b",
        baseAsset = "offline/scenes/exo_rocky_kepler452b_base.webp",
    )
    private val exoHotJupiterEso = ScenePlateSpec(
        id = "exo_hot_jupiter_eso",
        baseAsset = "offline/scenes/exo_hot_jupiter_eso_base.webp",
    )
    private val exoSubNeptuneK218b = ScenePlateSpec(
        id = "exo_subneptune_k218b",
        baseAsset = "offline/scenes/exo_subneptune_k218b_base.webp",
    )
    private val snRemnantCrab = ScenePlateSpec(
        id = "sn_remnant_crab",
        baseAsset = "offline/scenes/sn_remnant_crab_base.webp",
    )
    private val snProgenitorSn1987a = ScenePlateSpec(
        id = "sn_progenitor_sn1987a",
        baseAsset = "offline/scenes/sn_progenitor_sn1987a_base.webp",
    )
    private val magnetarEso = ScenePlateSpec(
        id = "magnetar_eso",
        baseAsset = "offline/scenes/magnetar_eso_base.webp",
    )
    private val titanMethaneLake = ScenePlateSpec(
        id = "titan_methane_lake",
        baseAsset = "offline/scenes/titan_methane_lake_base.webp",
    )
    private val ioGalileo = ScenePlateSpec(
        id = "io_galileo",
        baseAsset = "offline/scenes/io_galileo_base.webp",
    )
    private val enceladusCassini = ScenePlateSpec(
        id = "enceladus_cassini",
        baseAsset = "offline/scenes/enceladus_cassini_base.webp",
    )
    private val hotJupiterEso = ScenePlateSpec(
        id = "hot_jupiter_eso",
        baseAsset = "offline/scenes/hot_jupiter_eso_base.webp",
    )
    private val lava55Cance = ScenePlateSpec(
        id = "lava_55cance",
        baseAsset = "offline/scenes/lava_55cance_base.webp",
    )
    private val galaxyMilkyWay = ScenePlateSpec(
        id = "galaxy_milkyway",
        baseAsset = "offline/scenes/galaxy_milkyway_base.webp",
    )

    /** 按目的地 body.id 精确覆盖底图；未登记的天体回退 SceneKind 共用底图。 */
    private val byBodyId: Map<String, ScenePlateSpec> = mapOf(
        "earth_everest" to earthEverest,
        "bh_sgr_a" to bhSgrA,
        "bh_m87" to bhM87,
    )

    /**
     * 按 SceneKind 取共用底图。EARTH_NIGHT_CLOUD 不在此列：地球各城市/山地
     * 动态档保留 AGSL 写实天空，回退/STATIC 走柔光程序化天空（仅珠峰用真实底图），
     * 避免所有地球目的地共用一张雪山照。
     * BLACK_HOLE 共用 Sgr A* 底图兜底（其余黑洞目的地本就应逐个登记）。
     */
    private val bySceneKind: Map<SceneKind, ScenePlateSpec> = mapOf(
        SceneKind.MARS_TWILIGHT to marsJezero,
        SceneKind.MOON_NIGHT to moonApolloSurface,
        SceneKind.MERCURY_SOLAR to mercuryMessenger,
        SceneKind.VENUS_CLOUD to venusVenera13,
        SceneKind.JUPITER_BANDS to jupiterJuno,
        SceneKind.SATURN_RINGS to saturnEquinox,
        SceneKind.URANUS_BANDS to uranusVoyager,
        SceneKind.NEPTUNE_BANDS to neptuneVoyager,
        SceneKind.PLUTO_ICE to plutoNewHorizons,
        SceneKind.SUN_PHOTOSPHERE to sunSdoAia,
        SceneKind.DEEP_SEA to deepseaNoaa,
        SceneKind.EXO_ROCKY to exoRockyKepler452b,
        SceneKind.EXO_HOT_JUPITER to exoHotJupiterEso,
        SceneKind.EXO_SUB_NEPTUNE to exoSubNeptuneK218b,
        SceneKind.BLACK_HOLE to bhSgrA,
        SceneKind.SUPERNOVA_REMNANT to snRemnantCrab,
        SceneKind.SUPERNOVA_PROGENITOR to snProgenitorSn1987a,
        SceneKind.MAGNETAR to magnetarEso,
        SceneKind.TITAN to titanMethaneLake,
        SceneKind.IO to ioGalileo,
        SceneKind.ENCELADUS to enceladusCassini,
        SceneKind.HOT_JUPITER to hotJupiterEso,
        SceneKind.LAVA_PLANET to lava55Cance,
        SceneKind.GALAXY to galaxyMilkyWay,
    )

    /** body.id 精确覆盖优先，其次 SceneKind 共用底图；都未登记时走 AGSL/程序化场景。 */
    fun resolve(body: CelestialBody): ScenePlateSpec? =
        byBodyId[body.id] ?: bySceneKind[body.scene.kind]
}

/** 按太阳高度角选择 day/dusk/night 变体；无变体时回退底图。 */
private fun ScenePlateSpec.assetFor(body: CelestialBody): String {
    if (variantAssets.isEmpty()) return baseAsset
    val elevation = body.solarElevationDeg
    val variant = when {
        elevation > 8.0 -> "day"
        elevation >= -6.0 -> "dusk"
        else -> "night"
    }
    return variantAssets[variant] ?: baseAsset
}

/** IO 线程解码 + 进程内 LruCache，避免主线程解码卡顿与重复解码。 */
private object ScenePlateCache {
    private const val MAX_CACHE_KB = 48 * 1024
    private const val MAX_DECODE_DIM = 2048

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    suspend fun load(context: Context, assetPath: String): ImageBitmap? =
        withContext(Dispatchers.IO) {
            cache.get(assetPath)?.asImageBitmap() ?: runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.assets.open(assetPath).use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1024) {
                    sample *= 2
                }
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bitmap = context.assets.open(assetPath).use {
                    BitmapFactory.decodeStream(it, null, options)
                }
                if (bitmap != null) {
                    cache.put(assetPath, bitmap)
                    bitmap.asImageBitmap()
                } else {
                    null
                }
            }.getOrNull()
        }
}

/**
 * 底图场景层：ContentScale.Crop 铺满 Hero（占屏 48%，即第一人称近场视角），
 * 底图未解码完成时用场景色板兜底，避免黑屏闪烁。
 */
@Composable
fun ScenePlateLayer(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
    layers: Int = 2,
    phaseProvider: (() -> Float)? = null,
) {
    val spec = remember(body.id, body.scene.kind) { ScenePlates.resolve(body) } ?: return
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    val asset = remember(spec, body.solarElevationDeg) { spec.assetFor(body) }
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = asset) {
        value = ScenePlateCache.load(context, asset)
    }
    Box(modifier = modifier.fillMaxSize()) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(listOf(palette.top, palette.mid, palette.bottom)),
                    ),
            )
        }
        ScenePlateDynamics(
            body = body,
            palette = palette,
            phase = phase,
            layers = layers,
            modifier = Modifier.fillMaxSize(),
            phaseProvider = phaseProvider,
        )
    }
}

/**
 * 底图之上的动态层：只做光照分级与氛围（顶部光晕、底部暗角、
 * 珠峰雨雪粒子、黑洞呼吸微光），全部用 Compose Canvas 实现，
 * 不生成假的山脊、圆环或小球，地形与天体结构一律来自真实底图；
 * 层数由 SceneTier.layerCount 控制，低档只减层数不换风格。
 */
@Composable
private fun ScenePlateDynamics(
    body: CelestialBody,
    palette: HeroPalette,
    phase: Float,
    layers: Int,
    modifier: Modifier = Modifier,
    phaseProvider: (() -> Float)? = null,
) {
    Canvas(modifier = modifier) {
        val p = phaseProvider?.invoke() ?: phase
        // 所有底图共用：随太阳高度角的轻微光照分级，与底图自然衔接
        val daylight = ((body.solarElevationDeg + 6.0) / 12.0).coerceIn(0.0, 1.0).toFloat()
        drawTopLightGrade(daylight)
        when {
            body.scene.kind == SceneKind.EARTH_NIGHT_CLOUD && body.id == "earth_everest" ->
                drawEverestDynamics(body, palette, p, layers)
            body.scene.kind == SceneKind.BLACK_HOLE ->
                drawBlackHoleGlow(palette, p)
            else -> drawAmbientDrift(palette, p, layers)
        }
        // 底缘向下淡出的暗角，帮助 Hero 融入内容区渐变
        drawBottomFade()
    }
}

/** 柔光团绘制由 SceneFallback.kt 的 drawSoftGlow 提供（ScenePlate 与 SoftSkyScene 共用）。 */

private fun plateRnd(i: Int, salt: Int): Float {
    val x = ((i * 1103515245 + salt * 12345) ushr 8) and 0xFFFF
    return x / 65535f
}

private fun plateMod(x: Float, m: Float): Float = ((x % m) + m) % m

private fun DrawScope.drawTopLightGrade(daylight: Float) {
    val h = size.height
    // 白天轻微暖光压顶，夜间冷蓝压暗；强度低，只作光照氛围
    val dayScrim = Color(0x1AFFE9C4)
    val nightScrim = Color(0x33101830)
    drawRect(
        brush = Brush.verticalGradient(
            listOf(if (daylight > 0.5f) dayScrim else nightScrim, Color.Transparent),
            startY = 0f,
            endY = h * 0.55f,
        ),
        size = Size(size.width, h * 0.55f),
    )
}

private fun DrawScope.drawBottomFade() {
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color.Transparent, Color(0x55101426)),
            startY = h * 0.72f,
            endY = h,
        ),
        topLeft = Offset(0f, h * 0.72f),
        size = Size(size.width, h * 0.28f),
    )
}

/**
 * 通用氛围层：极低透明度的柔光漂移，给静态真实底图一点"活着"的感觉；
 * 只有色斑微光，不改变底图的结构。
 */
private fun DrawScope.drawAmbientDrift(palette: HeroPalette, phase: Float, layers: Int) {
    val w = size.width
    val h = size.height
    val count = layers.coerceIn(1, 3)
    repeat(count) { layer ->
        val cx = plateMod(phase * w * (0.04f + layer * 0.03f) + plateRnd(layer, 61) * w, w * 1.3f) - w * 0.15f
        val cy = h * (0.20f + layer * 0.14f)
        val rx = w * (0.50f + plateRnd(layer, 67) * 0.32f) * 0.5f
        val ry = h * (0.08f + plateRnd(layer, 71) * 0.04f) * 0.5f
        drawSoftGlow(
            color = palette.accentEnd,
            center = Offset(cx + rx, cy + ry),
            radiusX = rx,
            radiusY = ry,
            alpha = 0.10f - layer * 0.025f,
        )
    }
}

private fun DrawScope.drawEverestDynamics(
    body: CelestialBody,
    palette: HeroPalette,
    phase: Float,
    layers: Int,
) {
    val w = size.width
    val h = size.height
    val condition = body.condition
    if (condition.contains("雪")) {
        repeat(26) { i ->
            val x = plateMod(plateRnd(i, 79) * w + phase * w * 0.35f, w)
            val y = plateMod(plateRnd(i, 83) * h + phase * h * 0.9f, h * 0.86f)
            val radius = (1.0f + plateRnd(i, 89) * 1.6f) * w / 400f
            val twinkle = 0.55f + 0.45f * sin((phase * 2.0 * PI + i).toFloat())
            drawCircle(
                color = Color(0xE6F4F8FF),
                radius = radius,
                center = Offset(x, y),
                alpha = 0.42f * twinkle + 0.18f,
            )
        }
    }
    // 低层云霭：随时间缓慢横移的柔和高层雾带，不遮挡山脊主体
    val haze = if (condition.contains("雨") || condition.contains("雪") || condition.contains("雾")) 0.30f else 0.14f
    val count = layers.coerceIn(1, 3)
    repeat(count) { layer ->
        val cx = plateMod(phase * w * (0.05f + layer * 0.03f) + plateRnd(layer, 41) * w, w * 1.3f) - w * 0.15f
        val cy = h * (0.12f + layer * 0.10f)
        val rx = w * (0.62f + plateRnd(layer, 47) * 0.30f) * 0.5f
        val ry = h * (0.07f + plateRnd(layer, 53) * 0.04f) * 0.5f
        drawSoftGlow(
            color = Color(0xFFB9C6E0),
            center = Offset(cx + rx, cy + ry),
            radiusX = rx,
            radiusY = ry,
            alpha = haze * (1f - layer * 0.35f),
        )
    }
    // 底缘暗角由共用 drawBottomFade 绘制，珠峰动态层不再重复
}

/** 黑洞底图的光照动态：吸积光环呼吸式微光，不改变底图结构。 */
private fun DrawScope.drawBlackHoleGlow(
    palette: HeroPalette,
    phase: Float,
) {
    val w = size.width
    val h = size.height
    val breath = 0.5f + 0.5f * sin((phase * 2.0 * PI).toFloat())
    val center = Offset(w * 0.5f, h * 0.52f)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(palette.accentEnd.copy(alpha = 0.10f + 0.08f * breath), Color.Transparent),
            center = center,
            radius = w * 0.42f,
        ),
        radius = w * 0.42f,
        center = center,
    )
}
