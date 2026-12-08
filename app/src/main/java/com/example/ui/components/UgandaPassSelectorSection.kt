package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MembershipPassIntent
import com.example.model.MobileMoneyNetwork
import com.example.model.UgandaPassPlan
import com.example.model.UgandaPhoneValidator
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.MobileAlt
import compose.icons.fontawesomeicons.solid.Wallet

@Composable
fun UgandaPassSelectorSection(
    isSignedIn: Boolean,
    activePassIntent: MembershipPassIntent?,
    isSubmitting: Boolean,
    feedbackMessage: String?,
    onSubmitPassIntent: (UgandaPassPlan, MobileMoneyNetwork, String) -> Unit,
    onCancelPassIntent: (String) -> Unit,
    onRequestSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPlan by remember { mutableStateOf(UgandaPassPlan.WEEKEND_KIBANDA) }
    var selectedNetwork by remember { mutableStateOf(MobileMoneyNetwork.MTN_MOMO) }
    var phoneInput by remember { mutableStateOf("") }
    var phoneError by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Wallet,
                    contentDescription = null,
                    tint = PrimaryGold,
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "UGANDA MICRO-PASSES (UGX)",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldHighlight
                    )
                    Text(
                        text = "MTN MoMo & Airtel Money checkout arriving soon",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
            }

            if (activePassIntent != null &&
                activePassIntent.status == MembershipPassIntent.STATUS_PENDING_GATEWAY
            ) {
                val netName = MobileMoneyNetwork.fromCode(activePassIntent.network)?.displayName
                    ?: activePassIntent.network
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = LiveGreenContainer,
                    border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("active_pass_intent_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Clock,
                                contentDescription = null,
                                tint = LiveGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Pass Reserved • Pending Gateway Launch",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = LiveGreen
                            )
                        }
                        Text(
                            text = "${activePassIntent.planLabel} (UGX ${activePassIntent.amountUgx}) via $netName • ${
                                UgandaPhoneValidator.formatLocalDisplay(activePassIntent.phoneNumber)
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = PrimaryText
                        )
                        Text(
                            text = "No payment was charged. Once our Mobile Money payment gateway is connected, we'll enable instant USSD push checkout for your reserved pass.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { onCancelPassIntent(activePassIntent.id) },
                                enabled = !isSubmitting,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("cancel_pass_intent_button")
                            ) {
                                Text(
                                    text = "Cancel Reservation",
                                    color = ErrorRed
                                )
                            }
                        }
                    }
                }
            }

            // 3 UGX Micro-Pass Tier Cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UgandaPassPlan.entries.forEach { plan ->
                    val isSelected = selectedPlan == plan
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) GoldContainer else SecondaryBackground,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) PrimaryGold else CharcoalBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedPlan = plan }
                            .testTag("ugx_plan_${plan.code}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = plan.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryText
                                    )
                                    plan.badgeText?.let { badge ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (isSelected) PrimaryGold else GoldContainer
                                        ) {
                                            Text(
                                                text = badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isSelected) PrimaryBackground else PrimaryGold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = plan.durationLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = plan.formattedPrice,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isSelected) GoldHighlight else PrimaryText
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.CheckCircle,
                                        contentDescription = "Selected pass",
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Mobile Money Network Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MobileMoneyNetwork.entries.forEach { network ->
                    val selected = selectedNetwork == network
                    OutlinedButton(
                        onClick = { selectedNetwork = network },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) PrimaryGold else CharcoalBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("momo_network_${network.code}")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = network.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) GoldHighlight else PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = network.prefixHint,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = SecondaryText,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Ugandan Phone Number Input
            OutlinedTextField(
                value = phoneInput,
                onValueChange = { raw ->
                    phoneInput = raw
                    phoneError = null
                    UgandaPhoneValidator.detectSuggestedNetwork(raw)?.let { suggested ->
                        selectedNetwork = suggested
                    }
                },
                label = { Text("${selectedNetwork.displayName} Number") },
                placeholder = { Text("0772 123 456 or +25670...") },
                leadingIcon = {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.MobileAlt,
                        contentDescription = null,
                        tint = PrimaryGold,
                        modifier = Modifier.size(16.dp)
                    )
                },
                isError = phoneError != null,
                supportingText = {
                    Text(
                        text = phoneError
                            ?: "Used to reserve your ${selectedPlan.title} (${selectedPlan.formattedPrice}) when Mobile Money launches.",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("momo_phone_input")
            )

            if (!feedbackMessage.isNullOrBlank()) {
                Text(
                    text = feedbackMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiveGreen,
                    fontWeight = FontWeight.Medium
                )
            }

            Button(
                onClick = {
                    if (!isSignedIn) {
                        onRequestSignIn()
                        return@Button
                    }
                    val normalized = UgandaPhoneValidator.normalizeOrNull(phoneInput)
                    if (normalized == null) {
                        phoneError = "Enter a valid Ugandan number (e.g. 0772123456 or +256701234567)."
                    } else {
                        phoneError = null
                        onSubmitPassIntent(selectedPlan, selectedNetwork, normalized)
                    }
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryGold,
                    contentColor = PrimaryBackground
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("submit_ugx_pass_intent_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = PrimaryBackground,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Saving Reservation...", fontWeight = FontWeight.Bold)
                } else {
                    Text(
                        text = if (isSignedIn) {
                            "Reserve ${selectedPlan.title} (${selectedPlan.formattedPrice})"
                        } else {
                            "Sign In to Reserve ${selectedPlan.formattedPrice} Pass"
                        },
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
