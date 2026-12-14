package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.model.TrialEntitlementState
import com.example.player.SilverScreenCastManager
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CinemaBrandFontFamily
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.MutedText
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import com.example.ui.theme.WhatsAppGreen
import com.example.util.PrivacyPolicyHelper
import com.example.util.WhatsAppSupportHelper
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Brands
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.brands.Whatsapp
import compose.icons.fontawesomeicons.regular.Compass
import compose.icons.fontawesomeicons.regular.Heart
import compose.icons.fontawesomeicons.regular.Newspaper
import compose.icons.fontawesomeicons.regular.Star
import compose.icons.fontawesomeicons.solid.Cog
import compose.icons.fontawesomeicons.solid.Compass
import compose.icons.fontawesomeicons.solid.FileAlt
import compose.icons.fontawesomeicons.solid.Heart
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.Microphone
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Newspaper
import compose.icons.fontawesomeicons.solid.ShieldAlt
import compose.icons.fontawesomeicons.solid.SignInAlt
import compose.icons.fontawesomeicons.solid.SignOutAlt
import compose.icons.fontawesomeicons.solid.Star
import compose.icons.fontawesomeicons.solid.Video

enum class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DISCOVER(
        route = "discover",
        labelRes = R.string.nav_discover,
        selectedIcon = FontAwesomeIcons.Solid.Compass,
        unselectedIcon = FontAwesomeIcons.Regular.Compass,
        testTag = "nav_discover"
    ),
    KIDS(
        route = "kids",
        labelRes = R.string.nav_kids,
        selectedIcon = FontAwesomeIcons.Solid.Star,
        unselectedIcon = FontAwesomeIcons.Regular.Star,
        testTag = "nav_kids"
    ),
    NEWS(
        route = "news",
        labelRes = R.string.nav_news,
        selectedIcon = FontAwesomeIcons.Solid.Newspaper,
        unselectedIcon = FontAwesomeIcons.Regular.Newspaper,
        testTag = "nav_news"
    ),
    VJS(
        route = "vjs",
        labelRes = R.string.nav_vjs,
        selectedIcon = FontAwesomeIcons.Solid.MicrophoneAlt,
        unselectedIcon = FontAwesomeIcons.Solid.Microphone,
        testTag = "nav_vjs"
    ),
    FAVORITES(
        route = "favorites",
        labelRes = R.string.nav_favorites,
        selectedIcon = FontAwesomeIcons.Solid.Heart,
        unselectedIcon = FontAwesomeIcons.Regular.Heart,
        testTag = "nav_favorites"
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SilverScreenTopBar(
    isSignedIn: Boolean,
    userDisplayName: String?,
    userEmail: String?,
    userPhotoUrl: String?,
    isCuratorAdmin: Boolean = false,
    entitlementState: TrialEntitlementState = TrialEntitlementState.Guest,
    onOpenStudioClick: () -> Unit = {},
    onOpenMembershipDetails: () -> Unit = {},
    onOpenParentalControls: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onOpenCast: () -> Unit = {},
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showProfileMenu by remember { mutableStateOf(false) }
    var showTermsSheet by remember { mutableStateOf(false) }
    val castState by SilverScreenCastManager.state.collectAsStateWithLifecycle()

    Column(modifier = modifier.background(SecondaryBackground)) {
        TopAppBar(
            windowInsets = WindowInsets.statusBars,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = SecondaryBackground,
                titleContentColor = PrimaryText
            ),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isSignedIn) 10.dp else 8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = GoldContainer,
                        border = BorderStroke(1.2.dp, PrimaryGold.copy(alpha = 0.72f)),
                        modifier = Modifier.size(if (isSignedIn) 38.dp else 34.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_app_icon),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(if (isSignedIn) 38.dp else 34.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = PrimaryText)) {
                                    append("SILVER")
                                }
                                withStyle(SpanStyle(color = PrimaryGold)) {
                                    append("SCREEN")
                                }
                            },
                            fontFamily = CinemaBrandFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isSignedIn) 18.sp else 16.sp,
                            lineHeight = if (isSignedIn) 20.sp else 18.sp,
                            letterSpacing = if (isSignedIn) 1.6.sp else 0.9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(LiveGreen)
                            )
                            Text(
                                text = "CINEMA & LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    letterSpacing = 1.6.sp
                                ),
                                color = SecondaryText,
                                maxLines = 1
                            )
                        }
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = onOpenCast,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("top_bar_cast_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Video,
                        contentDescription = if (castState.connectedRouteName != null) {
                            "Casting to ${castState.connectedRouteName}"
                        } else {
                            "Cast to Smart TV"
                        },
                        tint = if (castState.connectedRouteName != null) LiveGreen else PrimaryGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onOpenParentalControls,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("top_bar_parental_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Lock,
                        contentDescription = "Parental Controls & Kids Mode",
                        tint = SecondaryText,
                        modifier = Modifier.size(17.dp)
                    )
                }
                if (!isSignedIn) {
                    OutlinedButton(
                        onClick = onSignInClick,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, SubtleGold),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = CardSurface,
                            contentColor = PrimaryGold
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("top_bar_sign_in_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.SignInAlt,
                            contentDescription = null,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_sign_in),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                }

                Box {
                    IconButton(
                        onClick = { showProfileMenu = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("profile_menu_button")
                    ) {
                        if (isSignedIn && !userPhotoUrl.isNullOrBlank()) {
                            SubcomposeAsyncImage(
                                model = userPhotoUrl,
                                contentDescription = "User profile",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, SubtleGold, CircleShape),
                                error = {
                                    UserInitialAvatar(userDisplayName = userDisplayName)
                                }
                            )
                        } else if (isSignedIn) {
                            UserInitialAvatar(userDisplayName = userDisplayName)
                        } else {
                            UserInitialAvatar(userDisplayName = "Guest")
                        }
                    }

                    DropdownMenu(
                        expanded = showProfileMenu,
                        onDismissRequest = { showProfileMenu = false },
                        containerColor = ElevatedSurface
                    ) {
                        if (isSignedIn) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Text(
                                    text = userDisplayName?.takeIf { it.isNotBlank() } ?: "SilverScreen Member",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PrimaryText
                                )
                                if (!userEmail.isNullOrBlank()) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryText
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                MembershipStatusPill(
                                    entitlementState = entitlementState,
                                    modifier = Modifier.testTag("profile_membership_pill")
                                )
                            }
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = { Text(text = "App Settings & Cache", color = PrimaryText) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Cog,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onOpenAppSettings()
                                },
                                modifier = Modifier.testTag("profile_settings_item")
                            )
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = { Text(text = "Membership & Free Trial", color = PrimaryText) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onOpenMembershipDetails()
                                }
                            )
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_privacy_policy),
                                        color = PrimaryText
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    PrivacyPolicyHelper.openPrivacyPolicy(context)
                                },
                                modifier = Modifier.testTag("profile_privacy_policy_item")
                            )
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_terms_of_service),
                                        color = PrimaryText
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.FileAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    showTermsSheet = true
                                },
                                modifier = Modifier.testTag("profile_terms_of_service_item")
                            )
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_whatsapp_support),
                                        color = PrimaryText
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Brands.Whatsapp,
                                        contentDescription = null,
                                        tint = WhatsAppGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    WhatsAppSupportHelper.openSupportChat(context)
                                },
                                modifier = Modifier.testTag("profile_whatsapp_support_item")
                            )
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = stringResource(R.string.action_whatsapp_publish_content),
                                            color = PrimaryGold,
                                            fontWeight = FontWeight.SemiBold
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
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    WhatsAppSupportHelper.openPublishInquiryChat(context)
                                },
                                modifier = Modifier.testTag("profile_whatsapp_publish_item")
                            )
                            HorizontalDivider(color = CharcoalBorder)
                            if (isCuratorAdmin) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.action_studio_publish),
                                            color = PrimaryGold,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Video,
                                            contentDescription = null,
                                            tint = PrimaryGold,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    onClick = {
                                        showProfileMenu = false
                                        onOpenStudioClick()
                                    }
                                )
                                HorizontalDivider(color = CharcoalBorder)
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_sign_out),
                                        color = ErrorRed
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.SignOutAlt,
                                        contentDescription = null,
                                        tint = ErrorRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onSignOutClick()
                                }
                            )
                        } else {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Text(
                                    text = "SilverScreen Visitor",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PrimaryText
                                )
                                Text(
                                    text = "Guest Mode",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                MembershipStatusPill(
                                    entitlementState = entitlementState,
                                    modifier = Modifier.testTag("profile_membership_pill")
                                )
                            }
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_sign_in),
                                        color = PrimaryGold,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.SignInAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onSignInClick()
                                }
                            )
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = { Text(text = "App Settings & Cache", color = PrimaryText) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Cog,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onOpenAppSettings()
                                },
                                modifier = Modifier.testTag("profile_settings_item_guest")
                            )
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = { Text(text = "Membership & Free Trial", color = PrimaryText) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onOpenMembershipDetails()
                                }
                            )
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_privacy_policy),
                                        color = PrimaryText
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    PrivacyPolicyHelper.openPrivacyPolicy(context)
                                },
                                modifier = Modifier.testTag("profile_privacy_policy_item")
                            )
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_terms_of_service),
                                        color = PrimaryText
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.FileAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    showTermsSheet = true
                                },
                                modifier = Modifier.testTag("profile_terms_of_service_item")
                            )
                            HorizontalDivider(color = CharcoalBorder)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_whatsapp_support),
                                        color = PrimaryText
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Brands.Whatsapp,
                                        contentDescription = null,
                                        tint = WhatsAppGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    WhatsAppSupportHelper.openSupportChat(context)
                                },
                                modifier = Modifier.testTag("profile_whatsapp_support_item")
                            )
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = stringResource(R.string.action_whatsapp_publish_content),
                                            color = PrimaryGold,
                                            fontWeight = FontWeight.SemiBold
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
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    WhatsAppSupportHelper.openPublishInquiryChat(context)
                                },
                                modifier = Modifier.testTag("profile_whatsapp_publish_item_guest")
                            )
                        }
                    }
                }
            }
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            PrimaryGold.copy(alpha = 0.75f),
                            LiveGreen.copy(alpha = 0.85f),
                            PrimaryGold.copy(alpha = 0.25f)
                        )
                    )
                )
        )
    }

    if (showTermsSheet) {
        TermsOfServiceSheet(onDismiss = { showTermsSheet = false })
    }
}

@Composable
private fun UserInitialAvatar(userDisplayName: String?) {
    Surface(
        shape = CircleShape,
        color = PrimaryGold,
        border = BorderStroke(1.dp, SubtleGold),
        modifier = Modifier.size(34.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = (userDisplayName?.firstOrNull() ?: 'S').uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = PrimaryBackground,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SilverScreenBottomBar(
    currentRoute: String?,
    onNavigate: (TopDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.background(SecondaryBackground)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            CharcoalBorder,
                            PrimaryGold.copy(alpha = 0.55f),
                            LiveGreen.copy(alpha = 0.55f),
                            CharcoalBorder
                        )
                    )
                )
        )
        NavigationBar(
            containerColor = SecondaryBackground,
            contentColor = PrimaryText,
            windowInsets = WindowInsets.navigationBars
        ) {
            TopDestination.entries.forEach { dest ->
                val selected = currentRoute == dest.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { onNavigate(dest) },
                    modifier = Modifier.testTag(dest.testTag),
                    icon = {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = stringResource(dest.labelRes),
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(dest.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PrimaryGold,
                        selectedTextColor = PrimaryGold,
                        indicatorColor = GoldContainer,
                        unselectedIconColor = MutedText,
                        unselectedTextColor = SecondaryText
                    )
                )
            }
        }
    }
}

@Composable
fun SilverScreenNavRail(
    currentRoute: String?,
    onNavigate: (TopDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationRail(
        modifier = modifier.windowInsetsPadding(WindowInsets.navigationBars),
        containerColor = SecondaryBackground,
        contentColor = PrimaryText
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        TopDestination.entries.forEach { dest ->
            val selected = currentRoute == dest.route
            NavigationRailItem(
                selected = selected,
                onClick = { onNavigate(dest) },
                modifier = Modifier.testTag("${dest.testTag}_rail"),
                icon = {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = stringResource(dest.labelRes),
                        modifier = Modifier.size(19.dp)
                    )
                },
                label = {
                    Text(
                        text = stringResource(dest.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = PrimaryGold,
                    selectedTextColor = PrimaryGold,
                    indicatorColor = GoldContainer,
                    unselectedIconColor = MutedText,
                    unselectedTextColor = SecondaryText
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
