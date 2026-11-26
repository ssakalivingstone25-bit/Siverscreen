package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AppUpdateInfo
import com.example.ui.theme.AmberPrimary
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowCircleDown
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.ShieldAlt
import compose.icons.fontawesomeicons.solid.UserShield

@Composable
fun AppUpdateDialog(
    updateInfo: AppUpdateInfo,
    currentVersionName: String,
    isAdminBypass: Boolean = false,
    isSignedIn: Boolean = false,
    isDisablingMandatory: Boolean = false,
    onRequestAdminSignIn: (() -> Unit)? = null,
    onDisableMandatoryLock: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val effectiveMandatory = updateInfo.isMandatory && !isAdminBypass
    val isDirectApkLink = updateInfo.updateUrl.trim().lowercase().contains(".apk")

    AlertDialog(
        onDismissRequest = {
            if (!effectiveMandatory) onDismiss()
        },
        modifier = modifier.testTag("app_update_dialog"),
        icon = {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ArrowCircleDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "New Update Available!",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "v${updateInfo.latestVersionName} (You have v$currentVersionName)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isAdminBypass) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = AmberPrimary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.UserShield,
                                contentDescription = null,
                                tint = AmberPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (updateInfo.isMandatory) {
                                    "Admin Mode: Regular users see a mandatory update lock, but you can dismiss anytime or pause the lock below."
                                } else {
                                    "Admin Preview: You can continue into Studio or test the download link."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Text(
                    text = "A new version of SilverScreen is ready. Update now to enjoy the latest movie streams, live Ugandan & world TV, and enhancements.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (updateInfo.changelog.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "What's New:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = updateInfo.changelog,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (isDirectApkLink) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.ShieldAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "If Play Protect pauses a direct APK install, tap \"More details\" → \"Scan app\" or \"Install anyway\" to verify the signed release.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val raw = updateInfo.updateUrl.trim()
                        val safeUrl = when {
                            raw.startsWith("https://", ignoreCase = true) -> raw
                            raw.startsWith("http://", ignoreCase = true) -> "https://" + raw.substring(7)
                            else -> "https://$raw"
                        }
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            android.widget.Toast.makeText(
                                context,
                                "Unable to open update link. Please check your browser.",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        if (!effectiveMandatory) onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_update_confirm_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Download,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Update Now")
                }

                if (isAdminBypass && updateInfo.isMandatory && onDisableMandatoryLock != null) {
                    OutlinedButton(
                        onClick = onDisableMandatoryLock,
                        enabled = !isDisablingMandatory,
                        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_update_disable_mandatory_button")
                    ) {
                        if (isDisablingMandatory) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                                color = AmberPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Turning Off Force Lock...")
                        } else {
                            Text("Turn Off Force Lock for All Users", color = AmberPrimary)
                        }
                    }
                }
            }
        },
        dismissButton = when {
            !effectiveMandatory -> {
                {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_update_dismiss_button")
                    ) {
                        Text(if (isAdminBypass) "Continue as Admin" else "Remind Me Later")
                    }
                }
            }
            !isSignedIn && onRequestAdminSignIn != null -> {
                {
                    TextButton(
                        onClick = onRequestAdminSignIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_update_admin_signin_button")
                    ) {
                        Text("App Owner / Admin? Sign In to Bypass")
                    }
                }
            }
            else -> null
        }
    )
}
