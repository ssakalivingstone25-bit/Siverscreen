package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AudioEqPreset
import com.example.model.AudioPlaylist
import com.example.model.AudioRepeatMode
import com.example.model.AudioSleepTimerOption
import com.example.model.AudioTelemetrySnapshot
import com.example.model.DjDeckId
import com.example.model.LocalAudioItem
import com.example.model.formatAudioTimeMs
import com.example.player.AudioPlaylistStore
import com.example.player.LocalAudioDeviceLoader
import com.example.player.RadioAudioManager
import com.example.player.SilverScreenDjMixerEngine
import com.example.ui.components.LocalAudioTrackRowCard
import com.example.ui.components.ProTelemetrySpectrumAnalyzer
import com.example.ui.components.SilverScreenDjDeckPanel
import com.example.ui.components.SilverScreenSoundLabConsole
import com.example.ui.components.rememberLiveAudioTelemetry
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.GoldContainer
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
import compose.icons.fontawesomeicons.solid.ArrowLeft
import compose.icons.fontawesomeicons.solid.Backward
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.ChevronDown
import compose.icons.fontawesomeicons.solid.ChevronUp
import compose.icons.fontawesomeicons.solid.Clock
import compose.icons.fontawesomeicons.solid.Forward
import compose.icons.fontawesomeicons.solid.Headphones
import compose.icons.fontawesomeicons.solid.ListUl
import compose.icons.fontawesomeicons.solid.Music
import compose.icons.fontawesomeicons.solid.Pause
import compose.icons.fontawesomeicons.solid.Play
import compose.icons.fontawesomeicons.solid.Plus
import compose.icons.fontawesomeicons.solid.Random
import compose.icons.fontawesomeicons.solid.Redo
import compose.icons.fontawesomeicons.solid.SlidersH
import compose.icons.fontawesomeicons.solid.StepBackward
import compose.icons.fontawesomeicons.solid.StepForward
import compose.icons.fontawesomeicons.solid.Stop
import compose.icons.fontawesomeicons.solid.TrashAlt
import compose.icons.fontawesomeicons.solid.VolumeMute
import compose.icons.fontawesomeicons.solid.VolumeUp
import kotlin.math.abs

/**
 * Extracts one or more audio URIs returned by either ACTION_GET_CONTENT music app choosers
 * or document pickers (supporting both single [Intent.getData] and multi-select [Intent.getClipData]).
 */
internal fun extractAudioUrisFromIntent(intent: Intent?): List<Uri> {
    if (intent == null) return emptyList()
    val result = mutableListOf<Uri>()
    intent.clipData?.let { clip ->
        for (i in 0 until clip.itemCount) {
            clip.getItemAt(i)?.uri?.let { result.add(it) }
        }
    }
    intent.data?.let { single ->
        if (single !in result) result.add(0, single)
    }
    return result.distinct()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val playbackState by RadioAudioManager.state.collectAsStateWithLifecycle()
    val deviceAudioList by LocalAudioDeviceLoader.localAudioList.collectAsStateWithLifecycle()
    val savedPlaylists by AudioPlaylistStore.playlists.collectAsStateWithLifecycle()
    val activeAudio = playbackState.activeLocalAudio
    val activeQueue = remember(playbackState.audioQueue, deviceAudioList) {
        if (playbackState.audioQueue.isNotEmpty()) playbackState.audioQueue else deviceAudioList
    }

    LaunchedEffect(Unit) {
        RadioAudioManager.ensurePrefsLoaded(context)
        AudioPlaylistStore.ensureLoaded(context)
    }

    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showPlaylistsDialog by remember { mutableStateOf(false) }
    var showSavePlaylistDialog by remember { mutableStateOf(false) }
    var selectedFolderFilter by remember { mutableStateOf("All") }
    var isDjMixerMode by remember { mutableStateOf(false) }
    var pendingDeckTarget by remember { mutableStateOf<DjDeckId?>(null) }
    var albumArtBitmap by remember(activeAudio?.contentUri) { mutableStateOf<Bitmap?>(null) }
    val liveTelemetry = rememberLiveAudioTelemetry(isPlaying = playbackState.isPlaying || isDjMixerMode)

    LaunchedEffect(activeAudio?.contentUri) {
        val uri = activeAudio?.contentUri.orEmpty()
        albumArtBitmap = if (uri.isNotBlank()) {
            LocalAudioDeviceLoader.loadAlbumArtBitmap(context, uri)
        } else {
            null
        }
    }

    val importAndPlayUris: (List<Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            val added = LocalAudioDeviceLoader.addPickedAudioUris(context, uris)
            val targetDeck = pendingDeckTarget
            pendingDeckTarget = null
            val first = added.firstOrNull()
            if (first != null) {
                if (targetDeck != null) {
                    SilverScreenDjMixerEngine.addToCrate(added)
                    SilverScreenDjMixerEngine.loadTrack(context, targetDeck, first, autoPlay = false)
                } else {
                    RadioAudioManager.playOrToggleLocalAudio(
                        context = context,
                        audio = first,
                        queue = LocalAudioDeviceLoader.localAudioList.value
                    )
                }
            }
        } else {
            pendingDeckTarget = null
        }
    }

    // Play-Store-compliant Music App Chooser (lets user pick from installed music apps or files)
    val musicAppChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            importAndPlayUris(extractAudioUrisFromIntent(result.data))
        } else {
            pendingDeckTarget = null
        }
    }

    // Secondary SAF document browser for fast multi-track folder selection
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        importAndPlayUris(uris)
    }

    val launchMusicAppChooser: () -> Unit = {
        val getContentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "audio/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        }
        val chooser = Intent.createChooser(getContentIntent, "Choose Music App or Audio")
        runCatching {
            musicAppChooserLauncher.launch(chooser)
        }.onFailure {
            runCatching { documentPickerLauncher.launch(arrayOf("audio/*")) }
        }
    }

    val launchMusicPickerForDeck: (DjDeckId) -> Unit = { deckId ->
        pendingDeckTarget = deckId
        launchMusicAppChooser()
    }

    if (showSleepTimerDialog) {
        AudioSleepTimerDialog(
            currentOption = playbackState.sleepTimerOption,
            remainingMs = playbackState.sleepTimerRemainingMs,
            onSelectOption = { opt ->
                RadioAudioManager.setSleepTimer(context, opt)
                showSleepTimerDialog = false
            },
            onDismiss = { showSleepTimerDialog = false }
        )
    }

    if (showSavePlaylistDialog) {
        SaveAudioPlaylistDialog(
            trackCount = activeQueue.size,
            onSave = { name ->
                AudioPlaylistStore.savePlaylist(context, name, activeQueue)
                showSavePlaylistDialog = false
            },
            onDismiss = { showSavePlaylistDialog = false }
        )
    }

    if (showPlaylistsDialog) {
        SavedAudioPlaylistsDialog(
            playlists = savedPlaylists,
            onPlayPlaylist = { pl ->
                RadioAudioManager.replaceQueueAndPlay(context, pl.tracks, 0)
                showPlaylistsDialog = false
                showQueueSheet = false
            },
            onDeletePlaylist = { plId ->
                AudioPlaylistStore.deletePlaylist(context, plId)
            },
            onDismiss = { showPlaylistsDialog = false }
        )
    }

    // SoundLab Mastering Sheet — never shoves transport controls off-screen
    if (showEqSheet) {
        val eqSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showEqSheet = false },
            sheetState = eqSheetState,
            containerColor = PrimaryBackground,
            contentColor = PrimaryText
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.SlidersH,
                            contentDescription = null,
                            tint = LiveGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "SoundLab Equalizer & DJ Rack",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryText
                        )
                    }
                    TextButton(onClick = { showEqSheet = false }) {
                        Text("Done", color = PrimaryGold, fontWeight = FontWeight.Bold)
                    }
                }
                SilverScreenSoundLabConsole(
                    settings = playbackState.dspSettings,
                    telemetry = liveTelemetry,
                    playbackSpeed = playbackState.playbackSpeed,
                    showTempoControls = true
                )
            }
        }
    }

    // Queue & Saved Playlists Sheet — keeps Now Playing locked and calm
    if (showQueueSheet && activeAudio != null) {
        val queueSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = queueSheetState,
            containerColor = PrimaryBackground,
            contentColor = PrimaryText
        ) {
            AudioQueueSection(
                queue = activeQueue,
                activeAudioId = activeAudio.id,
                isPlaying = playbackState.isPlaying,
                selectedFolderFilter = selectedFolderFilter,
                playlistsCount = savedPlaylists.size,
                onSelectFolder = { selectedFolderFilter = it },
                onPickMusicApps = launchMusicAppChooser,
                onBrowseFiles = { documentPickerLauncher.launch(arrayOf("audio/*")) },
                onSavePlaylist = { showSavePlaylistDialog = true },
                onOpenPlaylists = { showPlaylistsDialog = true },
                onMoveTrack = { fromIdx, toIdx ->
                    RadioAudioManager.moveQueueItem(fromIdx, toIdx)
                },
                onSelectTrack = { track ->
                    RadioAudioManager.playOrToggleLocalAudio(context, track, activeQueue)
                },
                onRemoveTrack = { track ->
                    if (track.id == activeAudio.id) RadioAudioManager.stop()
                    RadioAudioManager.removeFromQueue(track.id)
                    LocalAudioDeviceLoader.removeAudio(context, track.id)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        SecondaryBackground,
                        PrimaryBackground,
                        PrimaryBackground
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("full_audio_player_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Studio Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("audio_player_back_button")
                ) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.ArrowLeft,
                        contentDescription = "Back",
                        tint = PrimaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "SILVERSCREEN AUDIO",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LiveGreen,
                        letterSpacing = 1.6.sp
                    )
                    val subtitleLabel = when {
                        playbackState.dspSettings.hasActiveProcessing ->
                            "${playbackState.dspSettings.preset.label} • DSP Active"
                        activeAudio != null -> activeAudio.sourceLabel
                        else -> "Background & Lock-Screen Ready"
                    }
                    Text(
                        text = subtitleLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (playbackState.dspSettings.hasActiveProcessing) PrimaryGold else SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showEqSheet = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("audio_player_eq_toggle_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.SlidersH,
                            contentDescription = "Open SoundLab Equalizer",
                            tint = if (showEqSheet || playbackState.eqPreset != AudioEqPreset.FLAT) {
                                PrimaryGold
                            } else {
                                SecondaryText
                            },
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (activeAudio != null) showQueueSheet = true
                            else launchMusicAppChooser()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("audio_player_queue_toggle_button")
                    ) {
                        Icon(
                            imageVector = FontAwesomeIcons.Solid.ListUl,
                            contentDescription = "Open Audio Queue",
                            tint = if (showQueueSheet) LiveGreen else SecondaryText,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // Mode Switcher: PLAYER | DJ MIXER (dual-deck console)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SecondaryBackground)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    onClick = { isDjMixerMode = false },
                    shape = RoundedCornerShape(9.dp),
                    color = if (!isDjMixerMode) CardSurface else PrimaryBackground.copy(alpha = 0f),
                    border = if (!isDjMixerMode) BorderStroke(1.dp, LiveGreen.copy(alpha = 0.65f)) else null,
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("audio_mode_player_tab")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "PLAYER",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                            fontWeight = FontWeight.Bold,
                            color = if (!isDjMixerMode) LiveGreen else SecondaryText
                        )
                    }
                }
                Surface(
                    onClick = { isDjMixerMode = true },
                    shape = RoundedCornerShape(9.dp),
                    color = if (isDjMixerMode) CardSurface else PrimaryBackground.copy(alpha = 0f),
                    border = if (isDjMixerMode) BorderStroke(1.dp, PrimaryGold.copy(alpha = 0.75f)) else null,
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("audio_mode_dj_tab")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "DJ MIXER",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                            fontWeight = FontWeight.Bold,
                            color = if (isDjMixerMode) PrimaryGold else SecondaryText
                        )
                    }
                }
            }

            if (isDjMixerMode) {
                SilverScreenDjDeckPanel(
                    onLoadTrackForDeck = launchMusicPickerForDeck,
                    onOpenSoundLab = { showEqSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else if (activeAudio == null) {
                EmptyAudioStudioState(
                    onPickMusicApps = launchMusicAppChooser,
                    onBrowseFiles = { documentPickerLauncher.launch(arrayOf("audio/*")) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                // Locked, balanced Now Playing layout — adapts cleanly to any screen height
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val isCompactHeight = maxHeight < 610.dp
                    val artworkSize = if (isCompactHeight) 160.dp else 212.dp

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        // Hero Artwork / Turntable + Spectrum Analyzer
                        AudioArtworkTurntable(
                            albumArt = albumArtBitmap,
                            artworkSize = artworkSize,
                            isPlaying = playbackState.isPlaying,
                            eqPreset = playbackState.eqPreset,
                            positionMs = playbackState.positionMs,
                            telemetry = liveTelemetry
                        )

                        // Track Metadata + Quality / Speed Badges
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = activeAudio.title,
                                style = if (isCompactHeight) {
                                    MaterialTheme.typography.titleLarge
                                } else {
                                    MaterialTheme.typography.headlineSmall
                                },
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("audio_player_title")
                            )
                            val artistLine = buildList {
                                add(activeAudio.artist)
                                if (activeAudio.album.isNotBlank()) add(activeAudio.album)
                            }.joinToString(" • ")
                            Text(
                                text = artistLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                if (activeAudio.bitrateKbps > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = LiveGreenContainer,
                                        border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.55f))
                                    ) {
                                        Text(
                                            text = "${activeAudio.bitrateKbps} kbps",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LiveGreen,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (activeAudio.formattedSize.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = CardSurface,
                                        border = BorderStroke(1.dp, CharcoalBorder)
                                    ) {
                                        Text(
                                            text = activeAudio.formattedSize,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SecondaryText,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = { RadioAudioManager.cyclePlaybackSpeed() },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (abs(playbackState.playbackSpeed - 1.0f) > 0.05f) {
                                        GoldContainer
                                    } else {
                                        CardSurface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (abs(playbackState.playbackSpeed - 1.0f) > 0.05f) PrimaryGold
                                        else CharcoalBorder
                                    ),
                                    modifier = Modifier.testTag("audio_player_speed_chip")
                                ) {
                                    Text(
                                        text = "${playbackState.playbackSpeed}x Speed",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (abs(playbackState.playbackSpeed - 1.0f) > 0.05f) {
                                            PrimaryGold
                                        } else {
                                            PrimaryText
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        // Compact One-Tap Sound Profile Strip (distinct testTags from SoundLab sheet)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val quickProfiles = listOf(
                                AudioEqPreset.DJ_CLUB,
                                AudioEqPreset.CEREMONY_PA,
                                AudioEqPreset.OUTDOOR_WEDDING,
                                AudioEqPreset.AFROBEAT,
                                AudioEqPreset.BASS_BOOST,
                                AudioEqPreset.VOCAL,
                                AudioEqPreset.STUDIO_MASTER,
                                AudioEqPreset.FLAT
                            )
                            quickProfiles.forEach { preset ->
                                val selected = playbackState.eqPreset == preset && playbackState.dspSettings.dspEnabled
                                val accent = if (preset == AudioEqPreset.DJ_CLUB || preset == AudioEqPreset.CEREMONY_PA) {
                                    PrimaryGold
                                } else {
                                    LiveGreen
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = { RadioAudioManager.selectEqPreset(preset) },
                                    label = {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = CardSurface,
                                        labelColor = PrimaryText,
                                        selectedContainerColor = accent,
                                        selectedLabelColor = PrimaryBackground
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = CharcoalBorder,
                                        selectedBorderColor = accent
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("quick_eq_chip_${preset.id}")
                                )
                            }
                        }

                        if (!playbackState.errorMessage.isNullOrBlank()) {
                            Text(
                                text = playbackState.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                        }

                        // Scrubber & Timestamps
                        val durationMs = playbackState.durationMs.takeIf { it > 0L } ?: activeAudio.durationMs.coerceAtLeast(0L)
                        val currentPosMs = playbackState.positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
                        var isScrubbing by remember(activeAudio.id) { mutableStateOf(false) }
                        var scrubFraction by remember(activeAudio.id) { mutableFloatStateOf(0f) }

                        val sliderValue = if (isScrubbing) {
                            scrubFraction
                        } else if (durationMs > 0L) {
                            (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val displayedPosMs = if (isScrubbing && durationMs > 0L) {
                            (scrubFraction * durationMs).toLong()
                        } else {
                            currentPosMs
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Slider(
                                value = sliderValue,
                                onValueChange = { v ->
                                    if (durationMs > 0L) {
                                        isScrubbing = true
                                        scrubFraction = v.coerceIn(0f, 1f)
                                    }
                                },
                                onValueChangeFinished = {
                                    if (durationMs > 0L) {
                                        RadioAudioManager.seekTo((scrubFraction * durationMs).toLong())
                                    }
                                    isScrubbing = false
                                },
                                enabled = durationMs > 0L,
                                colors = SliderDefaults.colors(
                                    thumbColor = LiveGreen,
                                    activeTrackColor = LiveGreen,
                                    inactiveTrackColor = ElevatedSurface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("full_audio_seek_slider")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatAudioTimeMs(displayedPosMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SecondaryText
                                )
                                Text(
                                    text = if (durationMs > 0L) formatAudioTimeMs(durationMs) else "--:--",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SecondaryText
                                )
                            }
                        }

                        // Hero Transport Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { RadioAudioManager.playPreviousLocalAudio(context, activeQueue) },
                                enabled = activeQueue.size > 1 || displayedPosMs > 3_500L,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_audio_prev_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.StepBackward,
                                    contentDescription = "Previous track",
                                    tint = PrimaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = { RadioAudioManager.seekBy(-10_000L) },
                                enabled = durationMs > 0L,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_audio_rew_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Backward,
                                    contentDescription = "Rewind 10 seconds",
                                    tint = PrimaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Button(
                                onClick = { RadioAudioManager.togglePlayPause() },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LiveGreen,
                                    contentColor = PrimaryBackground
                                ),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .size(66.dp)
                                    .testTag("full_audio_play_pause_button")
                            ) {
                                if (playbackState.isBuffering) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 3.dp,
                                        color = PrimaryBackground
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (playbackState.isPlaying) FontAwesomeIcons.Solid.Pause else FontAwesomeIcons.Solid.Play,
                                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { RadioAudioManager.seekBy(10_000L) },
                                enabled = durationMs > 0L,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_audio_fwd_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Forward,
                                    contentDescription = "Forward 10 seconds",
                                    tint = PrimaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = { RadioAudioManager.playNextLocalAudio(context, activeQueue) },
                                enabled = activeQueue.size > 1,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_audio_next_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.StepForward,
                                    contentDescription = "Next track",
                                    tint = PrimaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Playback Utility Row: Shuffle, Repeat, Sleep Timer, Mute, Stop
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { RadioAudioManager.toggleShuffle() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_audio_shuffle_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Random,
                                    contentDescription = "Shuffle",
                                    tint = if (playbackState.isShuffleEnabled) LiveGreen else SecondaryText,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            Box(contentAlignment = Alignment.TopEnd) {
                                IconButton(
                                    onClick = { RadioAudioManager.cycleRepeatMode() },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("full_audio_repeat_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Redo,
                                        contentDescription = playbackState.repeatMode.label,
                                        tint = if (playbackState.repeatMode != AudioRepeatMode.OFF) {
                                            LiveGreen
                                        } else {
                                            SecondaryText
                                        },
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                if (playbackState.repeatMode == AudioRepeatMode.ONE) {
                                    Text(
                                        text = "1",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LiveGreen,
                                        modifier = Modifier.padding(top = 6.dp, end = 6.dp)
                                    )
                                }
                            }

                            Box(contentAlignment = Alignment.TopEnd) {
                                IconButton(
                                    onClick = { showSleepTimerDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("audio_player_sleep_button")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.Clock,
                                        contentDescription = "Sleep timer",
                                        tint = if (playbackState.sleepTimerOption != AudioSleepTimerOption.OFF) {
                                            PrimaryGold
                                        } else {
                                            SecondaryText
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (playbackState.sleepTimerOption != AudioSleepTimerOption.OFF) {
                                    val badgeText = if (playbackState.sleepTimerOption.isEndOfTrack) {
                                        "End"
                                    } else {
                                        formatAudioTimeMs(playbackState.sleepTimerRemainingMs)
                                    }
                                    Text(
                                        text = badgeText,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryGold,
                                        modifier = Modifier.padding(top = 4.dp, end = 2.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { RadioAudioManager.toggleMute() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_audio_mute_button")
                            ) {
                                Icon(
                                    imageVector = if (playbackState.isMuted) FontAwesomeIcons.Solid.VolumeMute else FontAwesomeIcons.Solid.VolumeUp,
                                    contentDescription = if (playbackState.isMuted) "Unmute audio" else "Mute audio",
                                    tint = if (playbackState.isMuted) PrimaryGold else SecondaryText,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    RadioAudioManager.stop()
                                    onBack()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_audio_stop_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Stop,
                                    contentDescription = "Stop playback",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Balanced Bottom Action Dock: SoundLab • Music Apps • Queue
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showEqSheet = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (playbackState.dspSettings.hasActiveProcessing) PrimaryGold else CharcoalBorder
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (playbackState.dspSettings.hasActiveProcessing) {
                                        GoldContainer
                                    } else {
                                        CardSurface
                                    },
                                    contentColor = PrimaryText
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("full_audio_soundlab_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.SlidersH,
                                    contentDescription = null,
                                    tint = PrimaryGold,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("SoundLab", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = launchMusicAppChooser,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CardSurface,
                                    contentColor = PrimaryText
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("full_audio_pick_more_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.Plus,
                                    contentDescription = null,
                                    tint = LiveGreen,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Music Apps", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = { showQueueSheet = true },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CharcoalBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CardSurface,
                                    contentColor = PrimaryText
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("full_audio_view_queue_button")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.ListUl,
                                    contentDescription = null,
                                    tint = LiveGreen,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Queue (${activeQueue.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioArtworkTurntable(
    albumArt: Bitmap?,
    artworkSize: androidx.compose.ui.unit.Dp,
    isPlaying: Boolean,
    eqPreset: AudioEqPreset,
    positionMs: Long,
    telemetry: AudioTelemetrySnapshot
) {
    val infiniteTransition = rememberInfiniteTransition(label = "turntable")
    val spinDegrees by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "disc_spin"
    )
    val subPulse = if (telemetry.isSignalActive) telemetry.subBassEnergy else if (isPlaying) 0.25f else 0.04f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(artworkSize)
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            if (subPulse > 0.55f) {
                                PrimaryGold.copy(alpha = (0.20f + subPulse * 0.22f).coerceAtMost(0.45f))
                            } else {
                                LiveGreen.copy(alpha = if (isPlaying) (0.18f + subPulse * 0.24f).coerceAtMost(0.44f) else 0.12f)
                            },
                            CardSurface,
                            SecondaryBackground
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (albumArt != null) {
                Image(
                    bitmap = albumArt.asImageBitmap(),
                    contentDescription = "Album artwork",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val discSize = (artworkSize * 0.84f)
                Box(
                    modifier = Modifier
                        .size(discSize)
                        .rotate(if (isPlaying) spinDegrees else 0f),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxR = size.minDimension / 2f
                        val pulseRadius = maxR * (0.93f + subPulse * 0.06f)
                        drawCircle(
                            color = (if (subPulse > 0.55f) PrimaryGold else LiveGreen)
                                .copy(alpha = (0.18f + subPulse * 0.35f).coerceAtMost(0.55f)),
                            radius = pulseRadius,
                            center = center,
                            style = Stroke(width = (2.5f + subPulse * 3.5f).dp.toPx())
                        )
                        drawCircle(color = CardSurface, radius = maxR * 0.90f, center = center)
                        for (i in 1..6) {
                            drawCircle(
                                color = CharcoalBorder.copy(alpha = 0.72f),
                                radius = maxR * (0.39f + i * 0.078f),
                                center = center,
                                style = Stroke(width = 1.4f)
                            )
                        }
                        drawCircle(
                            color = PrimaryGold.copy(alpha = 0.42f),
                            radius = maxR * 0.33f,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = LiveGreen.copy(alpha = 0.94f),
                            radius = maxR * 0.29f,
                            center = center
                        )
                        drawCircle(
                            color = PrimaryBackground,
                            radius = maxR * 0.085f,
                            center = center
                        )
                    }
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Music,
                        contentDescription = null,
                        tint = PrimaryBackground.copy(alpha = 0.78f),
                        modifier = Modifier
                            .size(20.dp)
                            .padding(bottom = 2.dp)
                    )
                }
            }
        }

        ProTelemetrySpectrumAnalyzer(
            telemetry = telemetry,
            isPlaying = isPlaying,
            eqPreset = eqPreset,
            positionMs = positionMs,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .height(42.dp)
        )
    }
}

@Composable
private fun AudioQueueSection(
    queue: List<LocalAudioItem>,
    activeAudioId: String,
    isPlaying: Boolean,
    selectedFolderFilter: String,
    playlistsCount: Int,
    onSelectFolder: (String) -> Unit,
    onPickMusicApps: () -> Unit,
    onBrowseFiles: () -> Unit,
    onSavePlaylist: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onMoveTrack: (fromIndex: Int, toIndex: Int) -> Unit,
    onSelectTrack: (LocalAudioItem) -> Unit,
    onRemoveTrack: (LocalAudioItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val folderNames = remember(queue) {
        listOf("All") + queue.mapNotNull { it.folderName.trim().takeIf(String::isNotBlank) }.distinct()
    }
    val activeFolder = if (selectedFolderFilter in folderNames) selectedFolderFilter else "All"
    val filteredQueue = remember(queue, activeFolder) {
        if (activeFolder == "All") queue
        else queue.filter { it.folderName.equals(activeFolder, ignoreCase = true) }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Audio Queue (${filteredQueue.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryText
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onBrowseFiles,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("audio_queue_files_button")
                ) {
                    Text("Files", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
                Button(
                    onClick = onPickMusicApps,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LiveGreen,
                        contentColor = PrimaryBackground
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("audio_queue_add_button")
                ) {
                    Icon(FontAwesomeIcons.Solid.Plus, contentDescription = null, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Music Apps", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Playlist actions row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onSavePlaylist,
                enabled = queue.isNotEmpty(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CharcoalBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = CardSurface,
                    contentColor = PrimaryText
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("audio_save_playlist_button")
            ) {
                Icon(FontAwesomeIcons.Solid.Bookmark, contentDescription = null, tint = PrimaryGold, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Playlist", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenPlaylists,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (playlistsCount > 0) SubtleGold else CharcoalBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (playlistsCount > 0) GoldContainer else CardSurface,
                    contentColor = PrimaryText
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("audio_playlists_button")
            ) {
                Icon(FontAwesomeIcons.Solid.ListUl, contentDescription = null, tint = PrimaryGold, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Playlists ($playlistsCount)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }

        if (folderNames.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                folderNames.forEach { folder ->
                    val selected = activeFolder == folder
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFolder(folder) },
                        label = { Text(folder, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CardSurface,
                            labelColor = SecondaryText,
                            selectedContainerColor = LiveGreen,
                            selectedLabelColor = PrimaryBackground
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = CharcoalBorder,
                            selectedBorderColor = LiveGreen
                        ),
                        modifier = Modifier.testTag("audio_folder_chip_${folder.lowercase()}")
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredQueue, key = { it.id }) { track ->
                val isActive = track.id == activeAudioId
                val realIdx = queue.indexOfFirst { it.id == track.id }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (activeFolder == "All" && queue.size > 1 && realIdx >= 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = { onMoveTrack(realIdx, realIdx - 1) },
                                enabled = realIdx > 0,
                                modifier = Modifier
                                    .size(30.dp)
                                    .testTag("audio_move_up_${track.id}")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.ChevronUp,
                                    contentDescription = "Move up",
                                    tint = if (realIdx > 0) PrimaryGold else SecondaryText.copy(alpha = 0.35f),
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            IconButton(
                                onClick = { onMoveTrack(realIdx, realIdx + 1) },
                                enabled = realIdx < queue.lastIndex,
                                modifier = Modifier
                                    .size(30.dp)
                                    .testTag("audio_move_down_${track.id}")
                            ) {
                                Icon(
                                    imageVector = FontAwesomeIcons.Solid.ChevronDown,
                                    contentDescription = "Move down",
                                    tint = if (realIdx < queue.lastIndex) PrimaryGold else SecondaryText.copy(alpha = 0.35f),
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        LocalAudioTrackRowCard(
                            audio = track,
                            isActive = isActive,
                            isPlaying = isActive && isPlaying,
                            onTogglePlay = { onSelectTrack(track) },
                            onRemove = { onRemoveTrack(track) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAudioStudioState(
    onPickMusicApps: () -> Unit,
    onBrowseFiles: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = LiveGreenContainer,
                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.55f)),
                modifier = Modifier.size(74.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FontAwesomeIcons.Solid.Headphones,
                        contentDescription = null,
                        tint = LiveGreen,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Text(
                text = "SilverScreen Audio Player",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = PrimaryText,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Pick songs from any music app on your phone, or use \"Open with SilverScreen\" from WhatsApp or Files. Plays in the background with lock-screen controls & SoundLab DSP.",
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onPickMusicApps,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LiveGreen,
                    contentColor = PrimaryBackground
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 280.dp)
                    .height(48.dp)
                    .testTag("empty_audio_studio_pick_button")
            ) {
                Icon(FontAwesomeIcons.Solid.Music, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Select from Music Apps", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onBrowseFiles,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CharcoalBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 280.dp)
                    .height(48.dp)
                    .testTag("empty_audio_browse_files_button")
            ) {
                Text("Browse Device Audio Files", color = PrimaryText, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun AudioSleepTimerDialog(
    currentOption: AudioSleepTimerOption,
    remainingMs: Long,
    onSelectOption: (AudioSleepTimerOption) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        titleContentColor = PrimaryText,
        textContentColor = SecondaryText,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = FontAwesomeIcons.Solid.Clock,
                    contentDescription = null,
                    tint = PrimaryGold,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Audio Sleep Timer",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val statusText = when {
                    currentOption == AudioSleepTimerOption.OFF -> "Automatically pause audio after a set duration."
                    currentOption.isEndOfTrack -> "Active: Will pause automatically when this track finishes."
                    else -> "Active: ${formatAudioTimeMs(remainingMs)} remaining"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (currentOption != AudioSleepTimerOption.OFF) PrimaryGold else SecondaryText
                )
                HorizontalDivider(color = CharcoalBorder)
                AudioSleepTimerOption.entries.forEach { opt ->
                    val selected = currentOption == opt
                    Surface(
                        onClick = { onSelectOption(opt) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) GoldContainer else CardSurface,
                        border = BorderStroke(1.dp, if (selected) PrimaryGold else CharcoalBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sleep_timer_option_${opt.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) PrimaryGold else PrimaryText
                            )
                            if (selected) {
                                Text(
                                    text = "ACTIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryGold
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

@Composable
private fun SaveAudioPlaylistDialog(
    trackCount: Int,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var playlistName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        titleContentColor = PrimaryText,
        textContentColor = SecondaryText,
        title = {
            Text(
                text = "Save Queue as Playlist",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Save all $trackCount track(s) in the current queue as a reusable named playlist.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    placeholder = { Text("e.g. Late Night Chill") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LiveGreen,
                        unfocusedBorderColor = CharcoalBorder,
                        focusedTextColor = PrimaryText,
                        unfocusedTextColor = PrimaryText
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_playlist_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(playlistName) },
                enabled = playlistName.trim().isNotBlank() && trackCount > 0,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LiveGreen,
                    contentColor = PrimaryBackground
                ),
                modifier = Modifier.testTag("audio_playlist_save_confirm")
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = SecondaryText)
            }
        }
    )
}

@Composable
private fun SavedAudioPlaylistsDialog(
    playlists: List<AudioPlaylist>,
    onPlayPlaylist: (AudioPlaylist) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        titleContentColor = PrimaryText,
        textContentColor = SecondaryText,
        title = {
            Text(
                text = "Saved Audio Playlists",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            if (playlists.isEmpty()) {
                Text(
                    text = "No saved playlists yet. Open Queue and tap Save Playlist to create one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    playlists.forEach { pl ->
                        Surface(
                            onClick = { onPlayPlaylist(pl) },
                            shape = RoundedCornerShape(12.dp),
                            color = CardSurface,
                            border = BorderStroke(1.dp, CharcoalBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("saved_playlist_${pl.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${pl.tracks.size} track(s) • Tap to play",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LiveGreen
                                    )
                                }
                                IconButton(
                                    onClick = { onDeletePlaylist(pl.id) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("delete_playlist_${pl.id}")
                                ) {
                                    Icon(
                                        imageVector = FontAwesomeIcons.Solid.TrashAlt,
                                        contentDescription = "Delete playlist",
                                        tint = SecondaryText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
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
