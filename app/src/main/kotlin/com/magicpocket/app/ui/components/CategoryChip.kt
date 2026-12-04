package com.magicpocket.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.domain.model.Category

@Composable
fun CategoryChip(
    category: Category,
    isSelected: Boolean,
    isSuggested: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticColors.current
    val categoryColor = CategoryIcons.colorForIndex(category.colorIndex)
    val haptic = rememberAppHapticPerformer()

    val suggestedLabel = stringResource(R.string.cd_category_suggested)

    val containerColor =
        when {
            isSelected -> categoryColor.copy(alpha = 0.20f)
            isSuggested -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        }

    val border =
        when {
            isSelected -> BorderStroke(1.5.dp, categoryColor)
            isSuggested -> BorderStroke(1.5.dp, semanticColors.suggestionBorder)
            else -> null
        }

    Surface(
        onClick = {
            haptic.perform(AppHapticType.KEY_TAP)
            onClick()
        },
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = border,
        modifier =
            modifier
                .defaultMinSize(minHeight = 48.dp)
                .semantics {
                    selected = isSelected
                    contentDescription = category.name
                    if (isSuggested && !isSelected) {
                        stateDescription = suggestedLabel
                    }
                },
    ) {
        Box {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(CategoryIcons.drawableFor(category.iconKey)),
                    contentDescription = null,
                    tint = categoryColor,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (isSuggested && !isSelected) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(semanticColors.suggestionBorder),
                )
            }
        }
    }
}
