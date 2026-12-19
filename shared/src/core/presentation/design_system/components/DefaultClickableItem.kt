package de.franzsw.ststutor.core.presentation.design_system.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun DefaultClickableItem(
    modifier: Modifier = Modifier,
    iconColor: Color? = null,
    icon: ImageVector?,
    description: String,
    onClick: (Boolean?) -> Unit,
    hasSwitch: Boolean = false,
    isSelected: Boolean = false,
    hasDivider: Boolean = true,
    maxLines: Int = 1,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = modifier
                .fillMaxWidth()
                .clickable(enabled = !hasSwitch) { onClick(null) }
                .padding(16.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
        //            modifier = modifier.padding(8.dp),
                    tint = iconColor ?: MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = description,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .then(if (hasSwitch || trailingContent != null) Modifier.weight(1f) else Modifier)
                    .padding(horizontal = 16.dp)
            )

            when {
                hasSwitch -> {
                    Switch(
                        checked = isSelected,
                        onCheckedChange = onClick
                    )
                }
                trailingContent != null -> {
                    trailingContent()
                }
                else -> {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        if (hasDivider) HorizontalDivider(Modifier.padding(horizontal = 8.dp))
    }
}