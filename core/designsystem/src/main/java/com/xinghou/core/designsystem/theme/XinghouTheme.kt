package com.xinghou.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.xinghouColors

/**
 * 深色沉浸主色板，取自 docs/ui_reference/xiaomi_weather/09-12 四张参考截图
 * 的视觉采样与 token 归纳；不是小米官方色值。
 */
object XinghouTokens {
    val SceneFallbackTop = Color(0xFF141A2F)
    val SceneFallbackMid = Color(0xFF1A1F39)
    val SceneFallbackBottom = Color(0xFF171C32)

    val ContentTop = Color(0xFF1A213C)
    val ContentMid = Color(0xFF151B35)
    val ContentBottom = Color(0xFF0D1226)

    /** 参考图卡片为深蓝灰半透明，叠加在内容底色上。 */
    val CardTint = Color(0xB32A3152)
    val CardStroke = Color(0x1FFFFFFF)
    val PillTint = Color(0x24FFFFFF)
    val HeaderScrim = Color(0xDB1D2541)

    val TextPrimary = Color(0xF2FFFFFF)
    val TextSecondary = Color(0xB8FFFFFF)
    val TextTertiary = Color(0x80FFFFFF)

    val AccentGreen = Color(0xFFCDE3A6)
    val AccentYellow = Color(0xFFF1D77D)
    val AccentOrange = Color(0xFFF0B16E)
    val IconSun = Color(0xFFF6C453)
    val IconCloud = Color(0xFFE8ECF6)
    val IconCloudShade = Color(0xFFC3CEE3)
    val IconSunHighlight = Color(0xFFFFE7A8)
    val IconDust = Color(0xFFD9A86C)
    val IconRain = Color(0xFFADD8F5)

    val GlassFill = Color.White.copy(alpha = 0.08f)
    val GlassStroke = Color.White.copy(alpha = 0.12f)
    val GlassDivider = Color.White.copy(alpha = 0.08f)
    val PillFill = Color.White.copy(alpha = 0.14f)
    val ScrimDialog = Color(0x99080C1A)

    val MetricWater = Color(0xFF9AD4F0)
    val MetricRadiation = Color(0xFFF1D77D)
    val MetricDust = Color(0xFFE0B17A)
    val MetricTemperature = Color(0xFFF0B16E)
    val MetricAir = Color(0xFFCDE3A6)

    val HeaderBlurTop = Color(0xF21B233E)
    val HeaderBlurMid = Color(0xD91D2541)
    val HeaderBlurBottom = Color(0x80151B35)
    val HeaderHazeBackground = Color(0xB31B233E)
    val HeaderHazeTint = Color(0x991D2541)

    /** 吸顶栏遮盖强度：haze tint 与叠加强化 scrim 的 alpha，保证下层文字不透出。 */
    val HeaderHazeTintAlpha = 0.85f
    val HeaderScrimOverlayTop = 0.45f
    val HeaderScrimOverlayMid = 0.40f
    val HeaderScrimOverlayBottom = 0.22f

    /** 管理页天气底图上方的可读性 scrim alpha（顶部透出场景、底部压稳列表）。 */
    val ManageSceneScrimTopAlpha = 0.72f
    val ManageSceneScrimMidAlpha = 0.88f
    val ManageSceneScrimBottomAlpha = 0.97f

    val SearchFill = Color.White.copy(alpha = 0.10f)
    val SearchFillMuted = Color.White.copy(alpha = 0.09f)
    val ManageCardBackdrop = Color(0xFF141824)
    val ManageCardStroke = Color.White.copy(alpha = 0.14f)
    val RemoveFill = Color(0xCCD9534F)
    val RemoveDisabled = Color.White.copy(alpha = 0.12f)
    val PillSavedFill = Color.White.copy(alpha = 0.18f)
    val PillSavedStroke = Color.White.copy(alpha = 0.55f)
    val SceneCardScrimEdge = Color.Black.copy(alpha = 0.34f)
    val SceneCardScrimMid = Color.Black.copy(alpha = 0.20f)
    val SceneCardScrimTop = Color.Black.copy(alpha = 0.40f)
    val SceneCardScrimBottom = Color.Black.copy(alpha = 0.40f)

    // 统一间距刻度：业务页面与组件的 padding / spacer / 尺寸一律引用此处。
    val Space0 = 0.dp
    val Space1 = 1.dp
    val Space2 = 2.dp
    val Space3 = 3.dp
    val Space4 = 4.dp
    val Space5 = 5.dp
    val Space6 = 6.dp
    val Space7 = 7.dp
    val Space8 = 8.dp
    val Space9 = 9.dp
    val Space10 = 10.dp
    val Space12 = 12.dp
    val Space14 = 14.dp
    val Space15 = 15.dp
    val Space16 = 16.dp
    val Space18 = 18.dp
    val Space20 = 20.dp
    val Space22 = 22.dp
    val Space24 = 24.dp
    val Space25 = 25.dp
    val Space26 = 26.dp
    val Space28 = 28.dp
    val Space30 = 30.dp
    val Space32 = 32.dp
    val Space34 = 34.dp
    val Space36 = 36.dp
    val Space40 = 40.dp
    val Space42 = 42.dp
    val Space44 = 44.dp
    val Space46 = 46.dp
    val Space48 = 48.dp
    val Space52 = 52.dp
    val Space56 = 56.dp
    val Space60 = 60.dp
    val Space64 = 64.dp
    val Space76 = 76.dp
    val Space84 = 84.dp
    val Space92 = 92.dp

    // 图形描边与点位：Canvas 图标统一引用，避免逐个写魔法数。
    val GlyphStrokeThin = 1.2.dp
    val GlyphStroke = 1.4.dp
    val GlyphStrokeBold = 1.6.dp
    val GlyphStrokeHeavy = 1.8.dp
    val GlyphStrokeExtra = 2.2.dp
    val GlyphDot = 1.4.dp
    val GlyphDotLarge = 1.7.dp
    val GlyphDotSmall = 1.2.dp
    val GlyphDotRadius = 2.4.dp
    val GlyphHalo = 3.0.dp

    // 首页 Hero 与卡片布局阈值
    val HeroMinHeight = 380.dp
    val HeroMaxHeight = 560.dp
    val HeroCompactThreshold = 420.dp
    val HeroTempSlot = 148.dp
    val HeroTempSlotCompact = 116.dp
    val HeroContentInset = 48.dp
    val HeroContentMinWidth = 200.dp
    val HeroBottomFadeHeight = 110.dp
    val HeroTopPadding = 16.dp
    val HeroTopPaddingCompact = 10.dp
    val HeroTitleRowHeight = 30.dp
    val HeroDescriptorRowHeight = 18.dp
    val HeroStatusRowHeight = 30.dp
    val HeroPillRowHeight = 34.dp
    val HeroSwipeThreshold = 56.dp

    /** 首页列表底部预留 = Dock 高度 × max(fontScale,1) + 余量，保证 200% 字体滚动到底不被 Dock 遮挡。 */
    val DockReserveHeight = 80.dp
    val ListBottomPaddingMargin = 48.dp
    val PillHorizontalPadding = 12.dp
    val PillIconSize = 14.dp
    val ForecastRowHeight = 40.dp
    val ForecastGlyphSize = 22.dp
    val ForecastTimeWidth = 42.dp
    val ForecastConditionWidth = 60.dp
    val ForecastTempWidth = 46.dp

    /** 320dp 紧凑 3 日卡列宽：压缩固定列保证范围条 ≥ 行宽 25%，且 200% 字体下条件一行不截断。 */
    val ForecastCompactLabelWidth = 30.dp
    val ForecastCompactConditionWidth = 58.dp
    val ForecastCompactGlyphSize = 16.dp
    val ForecastCompactTempWidth = 34.dp
    val ForecastCompactRowGap = 3.dp
    val HourlyGlyphSize = 22.dp

    /** 24 小时卡：时间行与温度行之间的独立曲线带，随 fontScale 放大。 */
    val HourlyTimeRowHeight = 18.dp
    val HourlyCurveBandHeight = 36.dp
    val DetailTitleRowHeight = 18.dp
    val DetailValueRowHeight = 44.dp
    val DetailMeterRowHeight = 36.dp
    val DetailValueMinWidth = 48.dp
    val AdviceTileIconSize = 32.dp
    val SheetMinHeight = 480.dp
    val SheetMaxHeightFraction = 0.94f
    val SheetHeaderHeight = 56.dp
    val SheetBottomPadding = 20.dp
    val AdviceSheetBottomPadding = 26.dp
    val AdviceDetailIconSize = 32.dp
    val DockButtonSize = 52.dp
    val DockPillHeight = 44.dp
    val DockDotHeight = 6.dp
    val DockDotWidth = 6.dp
    val DockDotActiveWidth = 18.dp
    val DockCanvasWidth = 8.dp
    val DockCanvasHeight = 12.dp
    val DockMenuGlyphSize = 22.dp
    val CloseGlyphSize = 15.dp
    val GlassBorder = 1.dp
    val TempRangeBarHeight = 6.dp

    const val HeroHeightFraction = LayoutTokens.heroHeightFraction
    val TopBlurBarHeight = LayoutTokens.topBlurBarHeight
    val BlurRadius = 28.dp
    val CardCorner = LayoutTokens.cardCorner
    val PageHorizontalPadding = LayoutTokens.pageHorizontalPadding
    val DockHorizontalPadding = 16.dp
    val HeroTextInset = 24.dp
    val CardInnerPadding = LayoutTokens.cardInnerPadding
    val CardSpacing = LayoutTokens.cardSpacing
    val GridGap = 8.dp
    val SheetTopCorner = 32.dp
    val SheetCardCorner = 28.dp
    val TileCorner = 18.dp
    val PillCorner = 20.dp
    val SearchHeight = 46.dp
    val SearchCorner = 23.dp
    val TopBarHeight = 54.dp
    val IconButtonSize = 36.dp
    val SheetCloseSize = 40.dp
    val ManageCardHeight = 112.dp
    val ManageSceneWidth = 120.dp
    val HeroPillGap = 16.dp
    val AddPillHeight = 52.dp
    val TileHeight = 90.dp
    val DetailCardHeight = 148.dp

    /** 15 日 Sheet 卡片：目标占屏约 60–62%（LayoutTokens.fifteenDayCardHeightFraction）。 */
    const val SheetCardHeightFraction = LayoutTokens.fifteenDayCardHeightFraction
    val DayCurveBandHeight = 120.dp
    val DayColumnInnerPadding = 2.dp
    val DayCurveReserveTop = 28.dp
    val DayCurveReserveBottom = 26.dp
    val DaySlotTop = 14.dp
    val DaySlotLabel = 22.dp
    val DaySlotDate = 16.dp
    val DaySlotGap = 6.dp
    val DaySlotDayGlyph = 28.dp
    val DaySlotDayCondition = 18.dp
    val DaySlotNightCondition = 18.dp
    val DaySlotNightGlyph = 26.dp
    val DaySlotAqi = 22.dp
    val DayHighlightHorizontal = 4.dp
    val DayHighlightVertical = 6.dp
    val DaySlotWind = 24.dp
    val DaySlotBottom = 12.dp
    val Hairline = 1.dp
    val PillHeight = 32.dp
    val CardButtonHeight = 46.dp
    val ManageTempWidth = 92.dp
    val HourlyVisibleColumns = 5
    val DayVisibleColumns = 5
}

/**
 * 统一字体层级：同层级元素同字号，避免逐项缩字造成一行内大小不一。
 * 所有界面文案字号必须引用本 token，不得在业务组件内写裸 sp。
 */
object XinghouType {
    val HeroTitle = 22.sp
    val HeroDescriptor = 13.sp
    val HeroStatus = 18.sp
    val HeroTempMax = 148f
    val HeroTempCompactMax = 110f
    val PageTitle = 20.sp
    val SheetTitle = 19.sp
    val SectionTitle = 15.sp
    val CardTitle = 16.sp
    val Body = 14.sp
    val Compact = 13.sp
    val Secondary = 12.sp
    val Micro = 11.sp
    val DetailValue = 28.sp
    val AdviceTitle = 26.sp
    val HourlyTime = 12.sp
    val HourlyTemp = 12.sp
    val HourlyTempCompact = 11.sp
    val DayTemp = 15.sp
    val DayTempCompact = 13.sp
    val DayWind = 11.sp
    val ForecastLabel = 15.sp
    val ForecastCondition = 13.sp
    val ForecastTemp = 12.sp
    val AddPill = 14.sp
    val ManageTemp = 26.sp
    val ManageRange = 12.sp
    val Footer = 12.sp
}

/** 统一行高 token，保证固定槽位内文字不越界遮挡相邻图标。 */
object XinghouLineHeight {
    val HeroTitle = 28.sp
    val SheetTitle = 24.sp
    val PageTitle = 26.sp
    val SectionTitle = 20.sp
    val CardTitle = 20.sp
    val Body = 20.sp
    val Compact = 18.sp
    val Secondary = 16.sp
    val Micro = 14.sp
    val DetailValue = 32.sp
    val AdviceTitle = 32.sp
    val HourlyTime = 15.sp
    val HourlyTemp = 16.sp
    val DayTemp = 19.sp
    val DayWind = 14.sp
}

/** 统一数字字形：等宽数字，避免温度变化导致宽度跳动。 */
val TabularNumbers = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")

val LocalMotionEnabled = staticCompositionLocalOf { true }

private val XinghouDarkColors = darkColorScheme(
    primary = XinghouTokens.AccentYellow,
    onPrimary = Color(0xFF1B1A15),
    background = XinghouTokens.ContentBottom,
    onBackground = XinghouTokens.TextPrimary,
    surface = Color(0xFF1E2547),
    onSurface = XinghouTokens.TextPrimary,
)

@Composable
fun XinghouTheme(
    motionEnabled: Boolean = true,
    sceneAccent: Color? = null,
    content: @Composable () -> Unit,
) {
    val colors = xinghouColors(sceneAccent)
    val scheme = XinghouDarkColors.copy(
        primary = colors.accentFunctional,
        onPrimary = colors.onAccent,
        background = colors.canvas,
        onBackground = colors.inkPrimary,
        surface = colors.plate,
        onSurface = colors.inkPrimary,
    )
    CompositionLocalProvider(
        LocalMotionEnabled provides motionEnabled,
        LocalXinghouColors provides colors,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(),
            content = content,
        )
    }
}