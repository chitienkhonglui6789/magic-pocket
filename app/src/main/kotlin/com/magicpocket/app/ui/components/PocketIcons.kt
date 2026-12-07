package com.magicpocket.app.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.magicpocket.app.R
import com.magicpocket.domain.model.PocketKind

object PocketIcons {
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
}
