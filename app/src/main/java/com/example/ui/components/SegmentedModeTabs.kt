package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.LiveGreenText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold

data class SilverScreenModeTab(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val badgeText: String? = null,
    val isLiveBadge: Boolean = false,
    val testTag: String
)

@Composable
fun SilverScreenModeTabs(
    tabs: List<SilverScreenModeTab>,
    selectedTabId: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SecondaryBackground,
        border = BorderStroke(1.dp, CharcoalBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = tab.id == selectedTabId
                val thumbShape = RoundedCornerShape(10.dp)
                val containerColor = if (selected) PrimaryGold else Color.Transparent
                val contentColor = if (selected) PrimaryBackground else SecondaryText

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(thumbShape)
                        .background(containerColor)
                        .then(
                            if (selected) {
                                Modifier.border(
                                    width = 1.dp,
                                    color = PrimaryGold,
                                    shape = thumbShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onSelectTab(tab.id) }
                        .testTag(tab.testTag),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = if (tabs.size >= 3) 4.dp else 10.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(if (tabs.size >= 4) 11.dp else 13.dp)
                        )
                        Spacer(modifier = Modifier.width(if (tabs.size >= 4) 3.dp else 5.dp))
                        Text(
                            text = tab.label,
                            style = if (tabs.size >= 4) {
                                MaterialTheme.typography.labelSmall
                            } else {
                                MaterialTheme.typography.labelMedium
                            },
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        val badgeText = tab.badgeText
                        val showBadge = !badgeText.isNullOrBlank() && (tabs.size <= 3 || tab.isLiveBadge)
                        if (showBadge && badgeText != null) {
                            Spacer(modifier = Modifier.width(if (tabs.size >= 3) 3.dp else 6.dp))
                            val badgeBg = when {
                                selected && tab.isLiveBadge -> LiveGreenContainer
                                selected -> PrimaryBackground.copy(alpha = 0.16f)
                                tab.isLiveBadge -> LiveGreenContainer
                                else -> CardSurface
                            }
                            val badgeFg = when {
                                selected && tab.isLiveBadge -> LiveGreenText
                                selected -> PrimaryBackground
                                tab.isLiveBadge -> LiveGreen
                                else -> PrimaryGold
                            }
                            val badgeBorder = when {
                                tab.isLiveBadge -> LiveGreen.copy(alpha = 0.65f)
                                selected -> PrimaryBackground.copy(alpha = 0.25f)
                                else -> SubtleGold.copy(alpha = 0.45f)
                            }
                            Surface(
                                shape = CircleShape,
                                color = badgeBg,
                                border = BorderStroke(0.75.dp, badgeBorder)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = if (tabs.size >= 3) 4.dp else 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
