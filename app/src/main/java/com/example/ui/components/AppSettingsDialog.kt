package com.example.ui.components

import android.content.Context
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DownloadScheduleMode
import com.example.data.remote.formatByteCount
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bell
import compose.icons.fontawesomeicons.solid.Cog
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.Lock
import compose.icons.fontawesomeicons.solid.ShieldAlt
import compose.icons.fontawesomeicons.solid.TrashAlt
import java.io.File

object AppCacheHelper {
    fun calculateAppCacheBytes(context: Context): Long {
        var total = 0L
        listOfNotNull(context.cacheDir, context.externalCacheDir, context.codeCacheDir).forEach { dir ->
            total += directorySize(dir)
        }
        return total
    }

    fun clearAppCache(context: Context): Long {
        val before = calculateAppCacheBytes(context)
        listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
            deleteChildren(dir)
        }
        return before
    }

    private fun directorySize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var sum = 0L
        file.listFiles()?.forEach { child ->
            sum += directorySize(child)
        }
        return sum
    }

    private fun deleteChildren(dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { child ->
            runCatching {
                if (child.isDirectory) {
                    deleteChildren(child)
                }
                child.delete()
            }
        }
    }
}

@Composable
fun AppSettingsDialog(
    autoDataSaverOnMobileData: Boolean,
    downloadScheduleMode: DownloadScheduleMode,
    autoMatchAlertsEnabled: Boolean,
    offlineDownloadsBytes: Long,
    onToggleAutoDataSaver: (Boolean) -> Unit,
    onSelectDownloadScheduleMode: (DownloadScheduleMode) -> Unit,
    onToggleAutoMatchAlerts: () -> Unit,
    onOpenFootballRadar: () -> Unit,
    onOpenParentalControls: () -> Unit,
    onOpenDownloadsLibrary: () -> Unit,
    onCacheCleared: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var cacheBytes by remember { mutableLongStateOf(AppCacheHelper.calculateAppCacheBytes(context)) }
    var cacheClearedBanner by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("app_settings_dialog"),
        containerColor = CardSurface,
        titleContentColor = PrimaryText,
        textContentColor = SecondaryText,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Cog,
                    contentDescription = null,
                    tint = PrimaryGold,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "SilverScreen Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryText
                    )
                    Text(
                        text = "Data Saver, Goal Radar, Parental Lock & Storage",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryText
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Data Saver & Download Schedule
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(1.dp, CharcoalBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mobile Data Saver (360p)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryText
                                )
                                Text(
                                    text = "Auto-reduce video quality on cellular data",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryText
                                )
                            }
                            Switch(
                                checked = autoDataSaverOnMobileData,
                                onCheckedChange = onToggleAutoDataSaver,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PrimaryBackground,
                                    checkedTrackColor = PrimaryGold
                                )
                            )
                        }

                        Text(
                            text = "Offline Download Schedule",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryGold,
                            fontWeight = FontWeight.Bold
                        )
                        WrappingFlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalSpacing = 6.dp,
                            verticalSpacing = 6.dp
                        ) {
                            DownloadScheduleMode.entries.forEach { mode ->
                                val selected = mode == downloadScheduleMode
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectDownloadScheduleMode(mode) },
                                    label = {
                                        Text(
                                            text = mode.shortLabel,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GoldContainer,
                                        selectedLabelColor = PrimaryGold,
                                        containerColor = CardSurface,
                                        labelColor = SecondaryText
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = CharcoalBorder,
                                        selectedBorderColor = PrimaryGold
                                    )
                                )
                            }
                        }
                    }
                }

                // Live Goal Radar
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(1.dp, CharcoalBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Bell,
                                    contentDescription = null,
                                    tint = LiveGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Column {
                                    Text(
                                        text = "4s Live Goal Radar",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryText
                                    )
                                    Text(
                                        text = "Real-time goal alerts even when app is closed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SecondaryText
                                    )
                                }
                            }
                            Switch(
                                checked = autoMatchAlertsEnabled,
                                onCheckedChange = { onToggleAutoMatchAlerts() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PrimaryBackground,
                                    checkedTrackColor = LiveGreen
                                )
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenFootballRadar()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SubtleGold),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Configure Leagues & Test Alert",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrimaryGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Parental Controls
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenParentalControls()
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SubtleGold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("settings_parental_controls_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Lock,
                        contentDescription = null,
                        tint = PrimaryGold,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Parental Controls & Kids PIN",
                        style = MaterialTheme.typography.labelLarge,
                        color = PrimaryGold,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                HorizontalDivider(color = CharcoalBorder)

                // Storage & Cache Management
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(1.dp, CharcoalBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "App Cache",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryText
                                )
                                Text(
                                    text = if (cacheClearedBanner) "Cache cleared (${formatByteCount(cacheBytes)})"
                                    else "Cached images & buffers: ${formatByteCount(cacheBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (cacheClearedBanner) LiveGreen else SecondaryText
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val cleared = AppCacheHelper.clearAppCache(context)
                                    cacheBytes = AppCacheHelper.calculateAppCacheBytes(context)
                                    cacheClearedBanner = true
                                    onCacheCleared(cleared)
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, SubtleGold),
                                modifier = Modifier.testTag("settings_clear_cache_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.TrashAlt,
                                    contentDescription = null,
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Clear Cache",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrimaryGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        HorizontalDivider(color = CharcoalBorder)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Offline Downloads Storage",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryText
                                )
                                Text(
                                    text = "Saved media on device: ${formatByteCount(offlineDownloadsBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryText
                                )
                            }
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenDownloadsLibrary()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryGold,
                                    contentColor = PrimaryBackground
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("settings_open_downloads_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Manage",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = PrimaryGold, fontWeight = FontWeight.Bold)
            }
        }
    )
}
