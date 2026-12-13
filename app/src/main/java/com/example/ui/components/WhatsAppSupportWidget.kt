package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.theme.WhatsAppGreenDeep
import com.example.ui.theme.WhatsAppOnGreen
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Brands
import compose.icons.fontawesomeicons.brands.Whatsapp

/**
 * Clickable WhatsApp icon widget that launches real-time support chat
 * (or opens a compact menu for Support & Post Your Content inquiries when
 * [onPublishInquiryClick] is provided) without displaying any phone number in the UI.
 */
@Composable
fun WhatsAppSupportWidget(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onPublishInquiryClick: (() -> Unit)? = null
) {
    val supportDescription = stringResource(R.string.cd_whatsapp_support)
    var showMenu by remember { mutableStateOf(false) }

    Box {
        Surface(
            onClick = {
                if (onPublishInquiryClick != null) {
                    showMenu = true
                } else {
                    onClick()
                }
            },
            shape = CircleShape,
            color = WhatsAppGreen,
            contentColor = WhatsAppOnGreen,
            shadowElevation = 8.dp,
            tonalElevation = 4.dp,
            border = BorderStroke(1.5.dp, WhatsAppOnGreen.copy(alpha = 0.28f)),
            modifier = modifier
                .size(52.dp)
                .minimumInteractiveComponentSize()
                .semantics {
                    role = Role.Button
                    contentDescription = supportDescription
                }
                .testTag("whatsapp_support_widget")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(WhatsAppGreen, WhatsAppGreenDeep)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Brands.Whatsapp,
                    contentDescription = null,
                    tint = WhatsAppOnGreen,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        if (onPublishInquiryClick != null) {
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                containerColor = CardSurface,
                border = BorderStroke(1.dp, CharcoalBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("whatsapp_contact_menu")
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.action_whatsapp_support),
                            color = PrimaryText,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = FontAwesomeIcons.Brands.Whatsapp,
                            contentDescription = null,
                            tint = WhatsAppGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onClick()
                    },
                    modifier = Modifier.testTag("whatsapp_menu_support")
                )
                HorizontalDivider(color = CharcoalBorder)
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = stringResource(R.string.action_whatsapp_publish_content),
                                color = PrimaryGold,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.subtitle_whatsapp_publish_content),
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = FontAwesomeIcons.Brands.Whatsapp,
                            contentDescription = null,
                            tint = LiveGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onPublishInquiryClick()
                    },
                    modifier = Modifier.testTag("whatsapp_menu_publish_content")
                )
            }
        }
    }
}
