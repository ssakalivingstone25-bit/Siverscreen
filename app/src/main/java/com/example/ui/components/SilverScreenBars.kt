package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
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
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CinemaBrandFontFamily
import com.example.ui.theme.CopperTertiary
import com.example.ui.theme.EmeraldMatch
import com.example.ui.theme.WhatsAppGreen
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Brands
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.brands.Whatsapp
import compose.icons.fontawesomeicons.regular.Compass
import compose.icons.fontawesomeicons.regular.Heart
import compose.icons.fontawesomeicons.regular.Newspaper
import compose.icons.fontawesomeicons.solid.Compass
import compose.icons.fontawesomeicons.solid.Heart
import compose.icons.fontawesomeicons.solid.Microphone
import compose.icons.fontawesomeicons.solid.MicrophoneAlt
import compose.icons.fontawesomeicons.solid.Newspaper
import compose.icons.fontawesomeicons.solid.Search
import compose.icons.fontawesomeicons.solid.SignInAlt
import compose.icons.fontawesomeicons.solid.SignOutAlt
import compose.icons.fontawesomeicons.solid.FileAlt
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.ShieldAlt
import compose.icons.fontawesomeicons.solid.Camera
import compose.icons.fontawesomeicons.solid.Video
import com.example.util.PrivacyPolicyHelper
import com.example.util.WhatsAppSupportHelper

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
    SEARCH(
        route = "search",
        labelRes = R.string.nav_search,
        selectedIcon = FontAwesomeIcons.Solid.Search,
        unselectedIcon = FontAwesomeIcons.Solid.Search,
        testTag = "nav_search"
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
    onOpenCast: () -> Unit = {},
    onOpenScreenRecorder: () -> Unit = {},
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showProfileMenu by remember { mutableStateOf(false) }
    var showTermsSheet by remember { mutableStateOf(false) }
    val castState by SilverScreenCastManager.state.collectAsStateWithLifecycle()

    Column(modifier = modifier) {
        TopAppBar(
            windowInsets = WindowInsets.statusBars,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            ),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(
                            0.75.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_app_icon),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(9.dp))
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                                    append("SILVER")
                                }
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                                    append("SCREEN")
                                }
                            },
                            fontFamily = CinemaBrandFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            lineHeight = 20.sp,
                            letterSpacing = 1.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "KIBANDA & CINEMA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                letterSpacing = 1.6.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = onOpenScreenRecorder,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("top_bar_screen_record_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Camera,
                        contentDescription = "In-App Screen & Region Recorder",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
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
                        tint = if (castState.connectedRouteName != null) {
                            EmeraldMatch
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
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
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (!isSignedIn) {
                    OutlinedButton(
                        onClick = onSignInClick,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("top_bar_sign_in_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.SignInAlt,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.action_sign_in),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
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
                                    .clip(CircleShape),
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
                        onDismissRequest = { showProfileMenu = false }
                    ) {
                        if (isSignedIn) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Text(
                                    text = userDisplayName?.takeIf { it.isNotBlank() } ?: "SilverScreen Member",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!userEmail.isNullOrBlank()) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                MembershipStatusPill(
                                    entitlementState = entitlementState,
                                    modifier = Modifier.testTag("profile_membership_pill")
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = { Text(text = "Membership & Free Trial") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onOpenMembershipDetails()
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_privacy_policy),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    PrivacyPolicyHelper.openPrivacyPolicy(context)
                                },
                                modifier = Modifier.testTag("profile_privacy_policy_item")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_terms_of_service),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.FileAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    showTermsSheet = true
                                },
                                modifier = Modifier.testTag("profile_terms_of_service_item")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_whatsapp_support),
                                        color = MaterialTheme.colorScheme.onSurface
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
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            if (isCuratorAdmin) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.action_studio_publish),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = FontAwesomeIcons.Solid.Video,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    onClick = {
                                        showProfileMenu = false
                                        onOpenStudioClick()
                                    }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_sign_out),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.SignOutAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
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
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Guest Mode",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                MembershipStatusPill(
                                    entitlementState = entitlementState,
                                    modifier = Modifier.testTag("profile_membership_pill")
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_sign_in),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.SignInAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onSignInClick()
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = { Text(text = "Membership & Free Trial") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onOpenMembershipDetails()
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_privacy_policy),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    PrivacyPolicyHelper.openPrivacyPolicy(context)
                                },
                                modifier = Modifier.testTag("profile_privacy_policy_item")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_terms_of_service),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.FileAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    showTermsSheet = true
                                },
                                modifier = Modifier.testTag("profile_terms_of_service_item")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_whatsapp_support),
                                        color = MaterialTheme.colorScheme.onSurface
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
                        }
                    }
                }
            }
        )
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
            thickness = 0.5.dp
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
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(34.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = (userDisplayName?.firstOrNull() ?: 'S').uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimary,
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
    Column(modifier = modifier) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), thickness = 0.5.dp)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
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
                            modifier = Modifier.size(18.dp)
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
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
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
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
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
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
