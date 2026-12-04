package com.magicpocket.app.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.magicpocket.app.R
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.parser.MoneyFormatter

@Composable
fun MoneyText(
    money: Money,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    prefix: String = "",
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = 1,
) {
    val formatted =
        prefix +
            if (compact) {
                MoneyFormatter.formatCompact(money)
            } else {
                MoneyFormatter.formatFull(money)
            }
    val baseSpeechText = MoneyFormatter.formatVietnameseWords(money)
    val speechText =
        when {
            (prefix == "−" || prefix == "-") && !money.isNegative -> {
                stringResource(R.string.cd_money_minus_format, baseSpeechText)
            }

            prefix == "+" && !money.isNegative -> {
                stringResource(R.string.cd_money_plus_format, baseSpeechText)
            }

            else -> {
                baseSpeechText
            }
        }
    val tabularStyle = style.copy(fontFeatureSettings = "tnum")

    Text(
        text = formatted,
        modifier =
            modifier.semantics {
                contentDescription = speechText
            },
        style = tabularStyle,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
