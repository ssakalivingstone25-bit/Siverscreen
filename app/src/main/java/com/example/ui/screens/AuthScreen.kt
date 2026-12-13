package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.layout.Spacer
import com.example.ui.components.WrappingFlowRow
import com.example.ui.components.FestiveSnowAndSparklesCanvas
import com.example.ui.components.FestiveTwinklingLightsStrand
import com.example.ui.components.TermsOfServiceSheet
import com.example.ui.components.WhatsAppSupportWidget
import com.example.util.FestiveSeasonHelper
import com.example.util.PrivacyPolicyHelper
import com.example.util.WhatsAppSupportHelper
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.auth.GoogleSignInButton
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorOnContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Crown

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showTermsSheet by remember { mutableStateOf(false) }
    val festiveSeason = remember { FestiveSeasonHelper.getCurrentSeason() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Full-bleed atmospheric cinema banner across the upper stage
        Image(
            painter = painterResource(id = R.drawable.img_auth_cinema_banner),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(430.dp)
                .align(Alignment.TopCenter)
        )

        // Cinematic dark vignette blending smoothly into the slate canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(460.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            PrimaryBackground.copy(alpha = 0.55f),
                            PrimaryBackground.copy(alpha = 0.94f),
                            PrimaryBackground
                        )
                    )
                )
        )

        if (festiveSeason.isFestive) {
            FestiveSnowAndSparklesCanvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .align(Alignment.TopCenter),
                flakeCount = 22,
                sparkleCount = 10,
                alphaScale = 0.78f,
                seed = 1201
            )
            FestiveTwinklingLightsStrand(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .height(24.dp)
                    .align(Alignment.TopCenter),
                bulbCount = 12,
                alphaScale = 0.85f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Spacer(modifier = Modifier.height(210.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GoldContainer.copy(alpha = 0.92f),
                        border = BorderStroke(
                            1.dp,
                            SubtleGold
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Image(
                                painter = painterResource(id = R.drawable.img_app_icon),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = PrimaryGold
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = stringResource(R.string.auth_headline),
                    style = MaterialTheme.typography.displaySmall,
                    color = PrimaryText
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.auth_subheadline),
                    style = MaterialTheme.typography.bodyLarge,
                    color = SecondaryText
                )

                Spacer(modifier = Modifier.height(28.dp))

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CardSurface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(PrimaryGold, LiveGreen)
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = GoldContainer,
                            border = BorderStroke(1.dp, SubtleGold)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Crown,
                                    contentDescription = null,
                                    tint = GoldHighlight,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = stringResource(R.string.auth_trial_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    letterSpacing = 0.8.sp,
                                    color = GoldHighlight
                                )
                            }
                        }

                        if (errorMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ErrorContainer,
                                border = BorderStroke(
                                    1.dp,
                                    ErrorRed.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ErrorOnContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        GoogleSignInButton(
                            onAuthSuccess = {
                                errorMessage = null
                                onAuthSuccess()
                            },
                            onAuthError = { msg -> errorMessage = msg }
                        )

                        Text(
                            text = stringResource(R.string.auth_card_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )

                        WrappingFlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalSpacing = 0.dp,
                            verticalSpacing = 2.dp,
                            centerRows = true
                        ) {
                            Text(
                                text = "By continuing, you agree to our ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.action_terms_of_service),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline
                                ),
                                modifier = Modifier
                                    .clickable { showTermsSheet = true }
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                    .testTag("auth_terms_of_service_link")
                            )
                            Text(
                                text = " & ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.action_privacy_policy),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline
                                ),
                                modifier = Modifier
                                    .clickable { PrivacyPolicyHelper.openPrivacyPolicy(context) }
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                    .testTag("auth_privacy_policy_link")
                            )
                        }
                    }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
        WhatsAppSupportWidget(
            onClick = { WhatsAppSupportHelper.openSupportChat(context) },
            onPublishInquiryClick = { WhatsAppSupportHelper.openPublishInquiryChat(context) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 12.dp, end = 16.dp)
                .testTag("auth_whatsapp_support_widget")
        )
    }

    if (showTermsSheet) {
        TermsOfServiceSheet(onDismiss = { showTermsSheet = false })
    }
}
