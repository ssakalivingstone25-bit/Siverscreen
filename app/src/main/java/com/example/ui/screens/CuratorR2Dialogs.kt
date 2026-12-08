package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.remote.ApkMetadataInspector
import com.example.data.remote.InspectedApkInfo
import com.example.data.remote.R2BucketObject
import com.example.data.remote.R2Config
import com.example.data.remote.R2UploadState
import com.example.data.remote.R2UploadTarget
import com.example.data.remote.formatByteCount
import com.example.model.AppUpdateInfo
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorOnContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenContainer
import com.example.ui.theme.PrimaryBackground
import com.example.ui.theme.PrimaryGold
import com.example.ui.theme.PrimaryText
import com.example.ui.theme.SecondaryBackground
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SubtleGold
import com.example.ui.viewmodel.R2StudioState
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.ArrowCircleDown
import compose.icons.fontawesomeicons.solid.BroadcastTower
import compose.icons.fontawesomeicons.solid.CheckCircle
import compose.icons.fontawesomeicons.solid.CloudUploadAlt
import compose.icons.fontawesomeicons.solid.Edit
import compose.icons.fontawesomeicons.solid.ExclamationTriangle
import compose.icons.fontawesomeicons.solid.ExternalLinkAlt
import compose.icons.fontawesomeicons.solid.Eye
import compose.icons.fontawesomeicons.solid.EyeSlash
import compose.icons.fontawesomeicons.solid.Film
import compose.icons.fontawesomeicons.solid.Search
import compose.icons.fontawesomeicons.solid.SyncAlt
import compose.icons.fontawesomeicons.solid.Times
import compose.icons.fontawesomeicons.solid.Trash
import kotlinx.coroutines.launch

@Composable
fun R2ConnectionCard(
    r2State: R2StudioState,
    onOpenConfig: () -> Unit,
    onOpenBucketBrowser: () -> Unit,
    onOpenCloudflareR2: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = r2State.isConnected
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(
            1.dp,
            if (isConnected) LiveGreen.copy(alpha = 0.55f)
            else CharcoalBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        imageVector = if (isConnected) {
                            FontAwesomeIcons.Solid.CheckCircle
                        } else {
                            FontAwesomeIcons.Solid.CloudUploadAlt
                        },
                        contentDescription = null,
                        tint = if (isConnected) LiveGreen else PrimaryGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isConnected) {
                            "Cloudflare R2 Connected"
                        } else {
                            "Direct R2 Movie Uploader"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = PrimaryText
                    )
                }

                if (isConnected) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LiveGreenContainer
                    ) {
                        Text(
                            text = r2State.config?.normalizedBucketName.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = LiveGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                text = if (isConnected) {
                    "Upload 1 GB – 2+ GB .mp4 movies straight from your phone (bypasses the 300 MB browser cap) or pick existing videos from your R2 bucket."
                } else {
                    "Connect your Cloudflare R2 bucket once to upload large movies (>300 MB) straight from your phone and auto-fill https://pub-...r2.dev links."
                },
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenConfig,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConnected) ElevatedSurface else PrimaryGold,
                        contentColor = if (isConnected) PrimaryText else PrimaryBackground
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("studio_configure_r2_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isConnected) "R2 Settings" else "Connect R2 Bucket", maxLines = 1)
                }

                if (isConnected) {
                    OutlinedButton(
                        onClick = onOpenBucketBrowser,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SubtleGold),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("studio_browse_r2_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.Film,
                            contentDescription = null,
                            tint = PrimaryGold,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Browse Bucket",
                            color = PrimaryGold,
                            maxLines = 1
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onOpenCloudflareR2,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CharcoalBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("studio_open_cloudflare_r2")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.ExternalLinkAlt,
                            contentDescription = null,
                            tint = PrimaryGold,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("R2 Dashboard", color = PrimaryText)
                    }
                }
            }
        }
    }
}

@Composable
fun R2UploadProgressCard(
    uploadState: R2UploadState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (uploadState) {
        R2UploadState.Idle -> Unit
        is R2UploadState.Preparing -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, SubtleGold),
                modifier = modifier.fillMaxWidth()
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
                        Text(
                            text = "Preparing ${uploadState.target.label}: ${uploadState.fileName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PrimaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onCancel) {
                            Text("Cancel", color = SecondaryText)
                        }
                    }
                    LinearProgressIndicator(
                        color = PrimaryGold,
                        trackColor = ElevatedSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        is R2UploadState.Uploading -> {
            val pct = (uploadState.progressFraction * 100f).toInt().coerceIn(0, 100)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, SubtleGold),
                modifier = modifier.fillMaxWidth()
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
                                text = "Uploading ${uploadState.fileName} ($pct%)",
                                style = MaterialTheme.typography.labelLarge,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatByteCount(uploadState.uploadedBytes)} / ${formatByteCount(uploadState.totalBytes)} • Part ${uploadState.partNumber}/${uploadState.totalParts}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("studio_cancel_r2_upload")
                        ) {
                            Text("Cancel", color = SecondaryText)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { uploadState.progressFraction },
                        color = PrimaryGold,
                        trackColor = ElevatedSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        is R2UploadState.Completed -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = LiveGreenContainer,
                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.55f)),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.CheckCircle,
                        contentDescription = null,
                        tint = LiveGreen,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${uploadState.target.label} uploaded: ${uploadState.fileName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PrimaryText
                    )
                }
            }
        }
        is R2UploadState.Failed -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ErrorContainer,
                border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.6f)),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ExclamationTriangle,
                        contentDescription = null,
                        tint = ErrorRed,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = uploadState.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorOnContainer
                    )
                }
            }
        }
    }
}

@Composable
fun R2ConfigDialog(
    initialConfig: R2Config?,
    r2State: R2StudioState,
    onOpenCloudflareR2: () -> Unit,
    onOpenR2Tokens: () -> Unit,
    onSaveAndTest: (R2Config) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    var accountIdOrEndpoint by remember(initialConfig) {
        mutableStateOf(initialConfig?.accountIdOrEndpoint.orEmpty())
    }
    var bucketName by remember(initialConfig) {
        mutableStateOf(initialConfig?.bucketName.orEmpty())
    }
    var accessKeyId by remember(initialConfig) {
        mutableStateOf(initialConfig?.accessKeyId.orEmpty())
    }
    var secretAccessKey by remember(initialConfig) {
        mutableStateOf(initialConfig?.secretAccessKey.orEmpty())
    }
    var publicBaseUrl by remember(initialConfig) {
        mutableStateOf(initialConfig?.publicBaseUrl.orEmpty())
    }
    var showSecret by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(PrimaryBackground),
            color = PrimaryBackground
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .background(SecondaryBackground)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Times,
                                contentDescription = "Close",
                                tint = PrimaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Connect Cloudflare R2",
                            style = MaterialTheme.typography.titleLarge,
                            color = PrimaryText
                        )
                    }

                    Button(
                        onClick = {
                            onSaveAndTest(
                                R2Config(
                                    accountIdOrEndpoint = accountIdOrEndpoint,
                                    bucketName = bucketName,
                                    accessKeyId = accessKeyId,
                                    secretAccessKey = secretAccessKey,
                                    publicBaseUrl = publicBaseUrl
                                )
                            )
                        },
                        enabled = !r2State.isLoadingBucket,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryGold,
                            contentColor = PrimaryBackground
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("studio_r2_save_connect_button")
                    ) {
                        if (r2State.isLoadingBucket) {
                            CircularProgressIndicator(
                                color = PrimaryBackground,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text("Save & Connect", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "One-Time Setup (Saved securely on your device)",
                                style = MaterialTheme.typography.titleSmall,
                                color = PrimaryText
                            )
                            Text(
                                text = "1. Open Bucket → Settings → Public Development URL → Enable (type 'allow') to get your https://pub-...r2.dev link.\n" +
                                    "2. Open R2 → Manage R2 API Tokens → Create API Token (Object Read & Write) to copy Access Key ID & Secret.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = onOpenCloudflareR2) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ExternalLinkAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open R2 Buckets", color = PrimaryGold)
                                }
                                TextButton(onClick = onOpenR2Tokens) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.ExternalLinkAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open R2 API Tokens", color = PrimaryGold)
                                }
                            }
                        }
                    }

                    if (!r2State.connectionNotice.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (r2State.isConnectionError) ErrorContainer else LiveGreenContainer,
                            border = BorderStroke(
                                1.dp,
                                if (r2State.isConnectionError) {
                                    ErrorRed.copy(alpha = 0.6f)
                                } else {
                                    LiveGreen.copy(alpha = 0.55f)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = r2State.connectionNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (r2State.isConnectionError) ErrorOnContainer else PrimaryText,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = accountIdOrEndpoint,
                        onValueChange = { accountIdOrEndpoint = it },
                        label = { Text("Cloudflare Account ID or S3 Endpoint URL *") },
                        placeholder = { Text("https://<account_id>.r2.cloudflarestorage.com") },
                        supportingText = { Text("Paste either your 32-char Account ID or the S3 API URL from Bucket → Settings.") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_r2_account_input")
                    )

                    OutlinedTextField(
                        value = bucketName,
                        onValueChange = { bucketName = it },
                        label = { Text("Bucket Name *") },
                        placeholder = { Text("silverscreen-movies") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_r2_bucket_input")
                    )

                    OutlinedTextField(
                        value = publicBaseUrl,
                        onValueChange = { publicBaseUrl = it },
                        label = { Text("Public r2.dev Base URL *") },
                        placeholder = { Text("https://pub-xxxxxxxxxxxxxxxx.r2.dev") },
                        supportingText = { Text("From Bucket → Settings → Public Development URL.") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_r2_public_url_input")
                    )

                    OutlinedTextField(
                        value = accessKeyId,
                        onValueChange = { accessKeyId = it },
                        label = { Text("R2 Access Key ID *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_r2_access_key_input")
                    )

                    OutlinedTextField(
                        value = secretAccessKey,
                        onValueChange = { secretAccessKey = it },
                        label = { Text("R2 Secret Access Key *") },
                        singleLine = true,
                        visualTransformation = if (showSecret) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showSecret = !showSecret }) {
                                Icon(
                                    imageVector = if (showSecret) {
                                        FontAwesomeIcons.Solid.EyeSlash
                                    } else {
                                        FontAwesomeIcons.Solid.Eye
                                    },
                                    contentDescription = if (showSecret) "Hide secret" else "Show secret",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_r2_secret_key_input")
                    )

                    if (initialConfig?.isComplete == true) {
                        OutlinedButton(
                            onClick = {
                                onDisconnect()
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ErrorRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Trash,
                                contentDescription = null,
                                tint = ErrorRed,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Disconnect Saved R2 Credentials",
                                color = ErrorRed
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
fun R2BucketBrowserDialog(
    r2State: R2StudioState,
    onRefresh: () -> Unit,
    onSelectObject: (R2BucketObject) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var onlyVideos by remember { mutableStateOf(true) }

    val filteredObjects = remember(r2State.bucketObjects, search, onlyVideos) {
        val query = search.trim().lowercase()
        r2State.bucketObjects.filter { obj ->
            val typeMatch = !onlyVideos || obj.isPlayableMediaFile
            val queryMatch = query.isBlank() || obj.key.lowercase().contains(query)
            typeMatch && queryMatch
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(PrimaryBackground),
            color = PrimaryBackground
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .background(SecondaryBackground)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Times,
                                contentDescription = "Close",
                                tint = PrimaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "Pick Movie from R2 Bucket",
                                style = MaterialTheme.typography.titleMedium,
                                color = PrimaryText
                            )
                            Text(
                                text = r2State.config?.normalizedBucketName.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefresh,
                        enabled = !r2State.isLoadingBucket,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        if (r2State.isLoadingBucket) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = PrimaryGold,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                contentDescription = "Refresh bucket",
                                tint = PrimaryText,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search filename in R2...") },
                        leadingIcon = {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Search,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onlyVideos = true }) {
                            Text(
                                text = "Videos Only",
                                fontWeight = if (onlyVideos) FontWeight.Bold else FontWeight.Normal,
                                color = if (onlyVideos) PrimaryGold else SecondaryText
                            )
                        }
                        TextButton(onClick = { onlyVideos = false }) {
                            Text(
                                text = "All Files",
                                fontWeight = if (!onlyVideos) FontWeight.Bold else FontWeight.Normal,
                                color = if (!onlyVideos) PrimaryGold else SecondaryText
                            )
                        }
                    }
                }

                if (filteredObjects.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (r2State.isLoadingBucket) {
                                "Loading files from Cloudflare R2..."
                            } else {
                                "No matching files found in this R2 bucket yet. Upload a video directly from the editor or tap Refresh."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryText
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .windowInsetsPadding(WindowInsets.navigationBars),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredObjects.distinctBy { it.key }, key = { it.key }) { obj ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = CardSurface),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectObject(obj) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Film,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = obj.fileName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = PrimaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${obj.formattedSize} • ${obj.key}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "Use",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PrimaryGold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppUpdateManagerCard(
    appUpdateInfo: AppUpdateInfo?,
    onOpenPublishDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CharcoalBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        imageVector = FontAwesomeIcons.Solid.ArrowCircleDown,
                        contentDescription = null,
                        tint = PrimaryGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Over-The-Air (OTA) Updates",
                        style = MaterialTheme.typography.titleSmall,
                        color = PrimaryText
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = GoldContainer
                ) {
                    Text(
                        text = "Active: v${appUpdateInfo?.latestVersionName ?: BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PrimaryGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "When you build a new version or submit to Amazon Appstore, publish the update URL here. All existing viewers will immediately receive an in-app update prompt with 1-tap download without you resending APKs manually!",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryText
            )

            Button(
                onClick = onOpenPublishDialog,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryGold,
                    contentColor = PrimaryBackground
                ),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("studio_broadcast_update_button")
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.BroadcastTower,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Broadcast New App Version to Viewers", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun PublishUpdateDialog(
    initialInfo: AppUpdateInfo?,
    isPublishing: Boolean,
    r2State: R2StudioState,
    onUploadApkToR2: (Uri, onUploaded: (String) -> Unit) -> Unit,
    onCancelR2Upload: () -> Unit,
    onOpenR2Config: () -> Unit,
    onPublish: (
        latestVersionCode: Long,
        latestVersionName: String,
        updateUrl: String,
        changelog: String,
        isMandatory: Boolean,
        apkSha256: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var installedApkSha256 by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        installedApkSha256 = ApkMetadataInspector.computeInstalledApkSha256(context.applicationContext)
    }

    val installedCode = BuildConfig.VERSION_CODE.toLong()
    val installedName = BuildConfig.VERSION_NAME
    val shouldPreferInstalledVersion = initialInfo == null || installedCode > initialInfo.latestVersionCode

    var versionCodeText by remember(initialInfo) {
        mutableStateOf(
            if (shouldPreferInstalledVersion) installedCode.toString()
            else initialInfo?.latestVersionCode?.toString() ?: installedCode.toString()
        )
    }
    var versionName by remember(initialInfo) {
        mutableStateOf(
            if (shouldPreferInstalledVersion) installedName
            else initialInfo?.latestVersionName?.takeIf { it.isNotBlank() } ?: installedName
        )
    }
    var apkSha256 by remember(initialInfo) {
        mutableStateOf(initialInfo?.apkSha256.orEmpty())
    }
    LaunchedEffect(installedApkSha256, initialInfo) {
        if (shouldPreferInstalledVersion && apkSha256.isBlank() && installedApkSha256.isNotBlank()) {
            apkSha256 = installedApkSha256
        }
    }

    var updateUrl by remember(initialInfo) {
        mutableStateOf(
            initialInfo?.updateUrl?.takeIf { it.isNotBlank() }
                ?: r2State.config?.takeIf { it.isComplete }?.buildPublicUrl("releases/SilverScreen-latest.apk").orEmpty()
        )
    }
    var changelog by remember(initialInfo) {
        mutableStateOf(initialInfo?.changelog.orEmpty())
    }
    var isMandatory by remember(initialInfo) {
        mutableStateOf(initialInfo?.isMandatory ?: false)
    }
    var inspectedApk by remember { mutableStateOf<InspectedApkInfo?>(null) }
    var isInspectingApk by remember { mutableStateOf(false) }
    var selectedDebugApkWarning by remember { mutableStateOf(false) }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedDebugApkWarning = uri.toString().contains("debug", ignoreCase = true)
            isInspectingApk = true
            scope.launch {
                val info = ApkMetadataInspector.inspectPickedApk(context.applicationContext, uri)
                isInspectingApk = false
                inspectedApk = info
                if (info != null) {
                    versionCodeText = info.versionCode.toString()
                    versionName = info.versionName
                    apkSha256 = info.sha256
                    selectedDebugApkWarning = info.isDebuggable
                }
            }
            onUploadApkToR2(uri) { publicUrl ->
                updateUrl = publicUrl
            }
        }
    }

    val isApkUploadActive = when (val st = r2State.uploadState) {
        is R2UploadState.Preparing -> st.target == R2UploadTarget.APK
        is R2UploadState.Uploading -> st.target == R2UploadTarget.APK
        else -> false
    }

    val parsedVersionCode = versionCodeText.toLongOrNull() ?: installedCode
    val isPhoneAlreadySyncedWithTarget = (apkSha256.isNotBlank() && apkSha256.equals(installedApkSha256, ignoreCase = true)) ||
        parsedVersionCode <= installedCode

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(PrimaryBackground),
            color = PrimaryBackground
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .background(SecondaryBackground)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = FontAwesomeIcons.Solid.Times,
                                contentDescription = "Close",
                                tint = PrimaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Broadcast App Update",
                            style = MaterialTheme.typography.titleLarge,
                            color = PrimaryText
                        )
                    }

                    Button(
                        onClick = {
                            onPublish(parsedVersionCode, versionName, updateUrl, changelog, isMandatory, apkSha256)
                        },
                        enabled = !isPublishing && !isApkUploadActive && !isInspectingApk && updateUrl.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryGold,
                            contentColor = PrimaryBackground
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("publish_update_save_button")
                    ) {
                        if (isPublishing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                                color = PrimaryBackground
                            )
                        } else {
                            Text("Broadcast Update", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Version Sync Diagnostics Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isPhoneAlreadySyncedWithTarget) LiveGreen.copy(alpha = 0.55f)
                            else CharcoalBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Installed Build vs Live Release",
                                style = MaterialTheme.typography.titleSmall,
                                color = PrimaryText
                            )
                            Text(
                                text = "• This phone's app: v$installedName (Code $installedCode)",
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryText
                            )
                            Text(
                                text = if (initialInfo != null) {
                                    "• Currently live for users: v${initialInfo.latestVersionName} (Code ${initialInfo.latestVersionCode})"
                                } else {
                                    "• Currently live for users: No release published yet"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                            if (parsedVersionCode > installedCode && !apkSha256.equals(installedApkSha256, ignoreCase = true)) {
                                Text(
                                    text = "Note: Code $parsedVersionCode is higher than this phone (Code $installedCode). If you already installed the latest APK on this phone, tap \"Match This Phone's Build\" below so you aren't asked to update again.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrimaryGold
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    versionCodeText = installedCode.toString()
                                    versionName = installedName
                                    if (installedApkSha256.isNotBlank()) {
                                        apkSha256 = installedApkSha256
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = ElevatedSurface,
                                    contentColor = PrimaryText
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("studio_sync_installed_version_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.SyncAlt,
                                    contentDescription = null,
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Match This Phone's Build (v$installedName • Code $installedCode)")
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "1-Tap Release APK Upload (Auto-Reads Version)",
                                style = MaterialTheme.typography.titleSmall,
                                color = PrimaryText
                            )
                            Text(
                                text = "Pick a release-signed APK (app-release.apk). SilverScreen automatically reads its real versionCode, versionName, and SHA-256 fingerprint so updated phones are recognized instantly.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                            if (isInspectingApk) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, color = PrimaryGold, modifier = Modifier.size(14.dp))
                                    Text("Reading APK version and SHA-256 fingerprint...", style = MaterialTheme.typography.labelSmall, color = SecondaryText)
                                }
                            }
                            inspectedApk?.let { apk ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (apk.isDebuggable || !apk.matchesInstalledAppId) {
                                        ErrorContainer
                                    } else {
                                        LiveGreenContainer
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (apk.isDebuggable || !apk.matchesInstalledAppId) {
                                            ErrorRed.copy(alpha = 0.65f)
                                        } else {
                                            LiveGreen.copy(alpha = 0.55f)
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Detected APK: v${apk.versionName} (Code ${apk.versionCode}) • ${formatByteCount(apk.fileSizeBytes)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryText
                                        )
                                        Text(
                                            text = when {
                                                !apk.matchesInstalledAppId ->
                                                    "Warning: Package ID (${apk.packageName}) differs from this app (${context.packageName})."
                                                apk.isDebuggable ->
                                                    "Warning: This is a Debug APK. Upload app-release.apk instead so users don't hit Play Protect conflicts."
                                                else ->
                                                    "Verified Release APK • Fingerprint synced (${apk.sha256.take(12)}…)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (apk.isDebuggable || !apk.matchesInstalledAppId) {
                                                ErrorRed
                                            } else {
                                                LiveGreen
                                            }
                                        )
                                    }
                                }
                            } ?: run {
                                if (selectedDebugApkWarning) {
                                    Text(
                                        text = "Warning: Selected file name looks like a debug APK. Use a release-signed APK for public updates.",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ErrorRed
                                    )
                                }
                            }

                            if (r2State.isConnected) {
                                Button(
                                    onClick = {
                                        apkPickerLauncher.launch(
                                            arrayOf(
                                                "application/vnd.android.package-archive",
                                                "application/octet-stream",
                                                "*/*"
                                            )
                                        )
                                    },
                                    enabled = !isApkUploadActive && !isPublishing,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PrimaryGold,
                                        contentColor = PrimaryBackground
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("studio_upload_apk_r2_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.CloudUploadAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isApkUploadActive) "Uploading APK to R2..." else "Pick & Upload Release APK (.apk)",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onOpenR2Config,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SubtleGold),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("studio_update_connect_r2_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.CloudUploadAlt,
                                        contentDescription = null,
                                        tint = PrimaryGold,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Connect R2 Bucket for 1-Tap APK Upload", color = PrimaryGold)
                                }
                            }
                        }
                    }

                    val showApkProgress = when (val st = r2State.uploadState) {
                        is R2UploadState.Preparing -> st.target == R2UploadTarget.APK
                        is R2UploadState.Uploading -> st.target == R2UploadTarget.APK
                        is R2UploadState.Completed -> st.target == R2UploadTarget.APK
                        is R2UploadState.Failed -> st.target == R2UploadTarget.APK
                        R2UploadState.Idle -> false
                    }
                    if (showApkProgress) {
                        R2UploadProgressCard(
                            uploadState = r2State.uploadState,
                            onCancel = onCancelR2Upload
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = versionName,
                            onValueChange = { versionName = it },
                            label = { Text("Version Name *") },
                            placeholder = { Text(installedName) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = versionCodeText,
                            onValueChange = { versionCodeText = it },
                            label = { Text("Version Code *") },
                            placeholder = { Text(installedCode.toString()) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = updateUrl,
                        onValueChange = { updateUrl = it },
                        label = { Text("APK Download URL or Amazon Appstore Link *") },
                        placeholder = { Text("https://pub-xxxx.r2.dev/releases/SilverScreen-latest.apk") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = changelog,
                        onValueChange = { changelog = it },
                        label = { Text("What's New in this update") },
                        placeholder = { Text("Added TV Series episodes, improved video buffering, and new search filters!") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Force Mandatory Update", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Viewers must update to continue. Admins are automatically exempt and never locked out.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = isMandatory,
                            onCheckedChange = { isMandatory = it }
                        )
                    }

                    if (initialInfo?.isMandatory == true) {
                        OutlinedButton(
                            onClick = {
                                val url = updateUrl.ifBlank { initialInfo.updateUrl }
                                onPublish(
                                    parsedVersionCode,
                                    versionName.ifBlank { initialInfo.latestVersionName },
                                    url,
                                    changelog,
                                    false,
                                    apkSha256
                                )
                            },
                            enabled = !isPublishing && !isApkUploadActive,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CharcoalBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("studio_disable_mandatory_update_button")
                        ) {
                            Text("Turn Off Force Mandatory Lock Now", color = PrimaryText)
                        }
                    }
                }
            }
        }
    }
}

