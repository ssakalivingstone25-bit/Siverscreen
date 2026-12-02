package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.theme.WhatsAppGreenDeep
import com.example.ui.theme.WhatsAppOnGreen
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Brands
import compose.icons.fontawesomeicons.brands.Whatsapp

/**
 * Clickable WhatsApp icon widget that launches real-time support chat
 * without displaying the support phone number anywhere in the UI.
 */
@Composable
fun WhatsAppSupportWidget(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val supportDescription = stringResource(R.string.cd_whatsapp_support)
    Surface(
        onClick = onClick,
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
}
