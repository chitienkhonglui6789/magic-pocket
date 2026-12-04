package com.magicpocket.app.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.domain.model.PocketKind

object CategoryIcons {
    @DrawableRes
    fun drawableFor(iconKey: String): Int =
        when (iconKey) {
            "restaurant" -> R.drawable.ic_cat_restaurant
            "coffee" -> R.drawable.ic_cat_coffee
            "commute" -> R.drawable.ic_cat_commute
            "home" -> R.drawable.ic_cat_home
            "receipt" -> R.drawable.ic_cat_receipt
            "shopping" -> R.drawable.ic_cat_shopping
            "movie" -> R.drawable.ic_cat_movie
            "health" -> R.drawable.ic_cat_health
            "school" -> R.drawable.ic_cat_school
            "payments" -> R.drawable.ic_cat_payments
            "card_giftcard" -> R.drawable.ic_cat_card_giftcard
            "add_circle" -> R.drawable.ic_cat_add_circle
            else -> R.drawable.ic_cat_more
        }

    @DrawableRes
    fun drawableForPocket(kind: PocketKind): Int =
        when (kind) {
            PocketKind.CASH -> R.drawable.ic_pocket_cash
            PocketKind.BANK -> R.drawable.ic_pocket_bank
            PocketKind.EWALLET -> R.drawable.ic_pocket_ewallet
            PocketKind.CARD -> R.drawable.ic_pocket_card
            PocketKind.OTHER -> R.drawable.ic_pocket_other
        }

    @StringRes
    fun labelForPocketKind(kind: PocketKind): Int =
        when (kind) {
            PocketKind.CASH -> R.string.pocket_kind_cash
            PocketKind.BANK -> R.string.pocket_kind_bank
            PocketKind.EWALLET -> R.string.pocket_kind_ewallet
            PocketKind.CARD -> R.string.pocket_kind_card
            PocketKind.OTHER -> R.string.pocket_kind_other
        }

    @Composable
    fun colorForIndex(colorIndex: Int): Color {
        val palette = LocalSemanticColors.current.categoryPalette
        val safeIdx = ((colorIndex % palette.size) + palette.size) % palette.size
        return palette[safeIdx]
    }
}
