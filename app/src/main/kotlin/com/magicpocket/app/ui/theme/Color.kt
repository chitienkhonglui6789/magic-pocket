package com.magicpocket.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Brand & Warm Stone Tokens (SPEC.md §1.3)
val GoldCoinLight = Color(0xFF8C6200)
val OnGoldCoinLight = Color(0xFFFFFFFF)
val GoldCoinContainerLight = Color(0xFFF6E7BD)
val OnGoldCoinContainerLight = Color(0xFF362500)

val GoldCoinDark = Color(0xFFF0C44D)
val OnGoldCoinDark = Color(0xFF3E2C00)
val GoldCoinContainerDark = Color(0xFF5A4200)
val OnGoldCoinContainerDark = Color(0xFFFFE59E)

val WarmStoneLight = Color(0xFFFAF8F4)
val WarmStoneContainerLight = Color(0xFFF3EFE7)
val WarmStoneHighLight = Color(0xFFEBE6DC)
val WarmInkLight = Color(0xFF1E1B16)
val WarmMutedInkLight = Color(0xFF665F54)
val WarmOutlineLight = Color(0xFFD0C8B8)

val WarmStoneDark = Color(0xFF161410)
val WarmStoneContainerDark = Color(0xFF221F19)
val WarmStoneHighDark = Color(0xFF2D2921)
val WarmInkDark = Color(0xFFF2EDE4)
val WarmMutedInkDark = Color(0xFFB5ADA0)
val WarmOutlineDark = Color(0xFF4B453B)

val LightFallbackColorScheme =
    lightColorScheme(
        primary = GoldCoinLight,
        onPrimary = OnGoldCoinLight,
        primaryContainer = GoldCoinContainerLight,
        onPrimaryContainer = OnGoldCoinContainerLight,
        secondary = Color(0xFF6D5D3F),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFF4E1BE),
        onSecondaryContainer = Color(0xFF251A05),
        tertiary = Color(0xFF3F6652),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFC2ECD4),
        onTertiaryContainer = Color(0xFF002113),
        background = WarmStoneLight,
        onBackground = WarmInkLight,
        surface = WarmStoneLight,
        onSurface = WarmInkLight,
        surfaceVariant = WarmStoneContainerLight,
        onSurfaceVariant = WarmMutedInkLight,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7F4EE),
        surfaceContainer = WarmStoneContainerLight,
        surfaceContainerHigh = WarmStoneHighLight,
        surfaceContainerHighest = Color(0xFFE3DDD2),
        outline = WarmOutlineLight,
        outlineVariant = Color(0xFFE5DFD3),
        error = Color(0xFFB33B2A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFADAD4),
        onErrorContainer = Color(0xFF410E08),
    )

val DarkFallbackColorScheme =
    darkColorScheme(
        primary = GoldCoinDark,
        onPrimary = OnGoldCoinDark,
        primaryContainer = GoldCoinContainerDark,
        onPrimaryContainer = OnGoldCoinContainerDark,
        secondary = Color(0xFFD8C5A2),
        onSecondary = Color(0xFF3B2F17),
        secondaryContainer = Color(0xFF53452B),
        onSecondaryContainer = Color(0xFFF5E1BE),
        tertiary = Color(0xFFA6D0B8),
        onTertiary = Color(0xFF103726),
        tertiaryContainer = Color(0xFF274E3B),
        onTertiaryContainer = Color(0xFFC2ECD4),
        background = WarmStoneDark,
        onBackground = WarmInkDark,
        surface = WarmStoneDark,
        onSurface = WarmInkDark,
        surfaceVariant = WarmStoneContainerDark,
        onSurfaceVariant = WarmMutedInkDark,
        surfaceContainerLowest = Color(0xFF110F0C),
        surfaceContainerLow = Color(0xFF1B1813),
        surfaceContainer = WarmStoneContainerDark,
        surfaceContainerHigh = WarmStoneHighDark,
        surfaceContainerHighest = Color(0xFF38332A),
        outline = WarmOutlineDark,
        outlineVariant = Color(0xFF3A342B),
        error = Color(0xFFF28B7D),
        onError = Color(0xFF56150E),
        errorContainer = Color(0xFF7B241A),
        onErrorContainer = Color(0xFFFADAD4),
    )

@Immutable
data class SemanticColors(
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val warningNeutral: Color,
    val noSpend: Color,
    val suggestionBorder: Color,
    val categoryPalette: List<Color>,
)

val LightSemanticColors =
    SemanticColors(
        income = Color(0xFF23724F),
        expense = Color(0xFF2C2620),
        transfer = Color(0xFF496280),
        warningNeutral = Color(0xFF945800),
        noSpend = Color(0xFF2D7A58),
        suggestionBorder = Color(0xFFB38000),
        categoryPalette =
            listOf(
                Color(0xFFC86D44), // 0: Ăn uống
                Color(0xFF8C5A3C), // 1: Cà phê
                Color(0xFF3E6E8F), // 2: Đi lại
                Color(0xFF6B6E4B), // 3: Nhà ở
                Color(0xFF7A5D96), // 4: Hóa đơn
                Color(0xFFB3637E), // 5: Mua sắm
                Color(0xFF4B7C78), // 6: Giải trí
                Color(0xFF38825E), // 7: Sức khỏe
                Color(0xFF5A6BA3), // 8: Học tập
                Color(0xFF7A7368), // 9: Khác
            ),
    )

val DarkSemanticColors =
    SemanticColors(
        income = Color(0xFF7AD6A8),
        expense = Color(0xFFF2EDE4),
        transfer = Color(0xFF9EC2EB),
        warningNeutral = Color(0xFFF2B84B),
        noSpend = Color(0xFF7AD6A8),
        suggestionBorder = Color(0xFFF0C44D),
        categoryPalette =
            listOf(
                Color(0xFFE7956E),
                Color(0xFFC29073),
                Color(0xFF7FB3D9),
                Color(0xFFA9AC83),
                Color(0xFFB496D0),
                Color(0xFFDA8FA8),
                Color(0xFF81B8B3),
                Color(0xFF74C29A),
                Color(0xFF93A5DA),
                Color(0xFFABA397),
            ),
    )
