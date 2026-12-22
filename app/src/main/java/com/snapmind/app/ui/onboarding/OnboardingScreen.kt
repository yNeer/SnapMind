package com.snapmind.app.ui.onboarding

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.snapmind.app.BuildConfig
import com.snapmind.app.ai.DownloadProgress
import com.snapmind.app.ai.ResourceDownloader
import com.snapmind.app.data.local.FolderOption
import com.snapmind.app.data.local.StorageFolderPreferences
import com.snapmind.app.service.CaptureCoordinator
import com.snapmind.app.service.ScreenshotObserverService
import com.snapmind.app.ui.components.OnboardingHeroVector
import com.snapmind.app.ui.components.SnapMindLogoMark
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    folderPrefs: StorageFolderPreferences,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 3 })

    var scanEmulated by remember { mutableStateOf(folderPrefs.isEmulatedStorageEnabled()) }
    var scanSdCard by remember { mutableStateOf(folderPrefs.isSdCardStorageEnabled()) }
    var webpEnabled by remember { mutableStateOf(folderPrefs.isWebpCompressionEnabled()) }
    var nativeOverrideEnabled by remember { mutableStateOf(folderPrefs.isNativeOverrideEnabled()) }
    var selectedPaths by remember { mutableStateOf(folderPrefs.getSelectedFolderPaths()) }
    var customUris by remember { mutableStateOf(folderPrefs.getCustomFolderUris()) }
    val detectedVolumes = remember { folderPrefs.detectStorageVolumes() }

    var downloadState by remember {
        mutableStateOf<DownloadProgress>(
            if (ResourceDownloader.areResourcesReady(context)) DownloadProgress.Completed
            else DownloadProgress.Idle
        )
    }
    val resourcesReady = !BuildConfig.REQUIRES_ONLINE_RESOURCE_DOWNLOAD ||
        downloadState is DownloadProgress.Completed

    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var mediaGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
            } else {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            folderPrefs.addCustomFolderUri(uri.toString())
            customUris = folderPrefs.getCustomFolderUris()
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notifGranted = granted }

    val mediaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> mediaGranted = granted }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Step & Skip (Skip disabled in Lite mode until resources are downloaded)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SnapMindLogoMark(size = 28.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Step ${pagerState.currentPage + 1} of 3",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (resourcesReady) {
                TextButton(
                    onClick = {
                        folderPrefs.setOnboardingCompleted(true)
                        onComplete()
                    }
                ) {
                    Text("Skip")
                }
            } else {
                Text(
                    text = "Lite · Setup Required",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 3-Page Onboarding Pager
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { page ->
            when (page) {
                0 -> WelcomePage()
                1 -> StorageAndFoldersPage(
                    detectedVolumes = detectedVolumes.map { it.label to it.isRemovable },
                    scanEmulated = scanEmulated,
                    onToggleEmulated = {
                        scanEmulated = it
                        folderPrefs.setEmulatedStorageEnabled(it)
                    },
                    scanSdCard = scanSdCard,
                    onToggleSdCard = {
                        scanSdCard = it
                        folderPrefs.setSdCardStorageEnabled(it)
                    },
                    webpEnabled = webpEnabled,
                    onToggleWebp = {
                        webpEnabled = it
                        folderPrefs.setWebpCompressionEnabled(it)
                    },
                    defaultOptions = folderPrefs.defaultFolderOptions,
                    selectedPaths = selectedPaths,
                    onTogglePath = { path ->
                        selectedPaths = if (path in selectedPaths) {
                            selectedPaths - path
                        } else {
                            selectedPaths + path
                        }
                        folderPrefs.setSelectedFolderPaths(selectedPaths)
                    },
                    customUris = customUris,
                    onPickCustomFolder = { folderPickerLauncher.launch(null) },
                    onRemoveCustomUri = { uri ->
                        folderPrefs.removeCustomFolderUri(uri)
                        customUris = folderPrefs.getCustomFolderUris()
                    }
                )
                2 -> PermissionsAndDownloadPage(
                    requiresDownload = BuildConfig.REQUIRES_ONLINE_RESOURCE_DOWNLOAD,
                    downloadState = downloadState,
                    onStartDownload = {
                        scope.launch {
                            ResourceDownloader.downloadMirageResources(context).collect { progress ->
                                downloadState = progress
                            }
                        }
                    },
                    notifGranted = notifGranted,
                    mediaGranted = mediaGranted,
                    nativeOverrideEnabled = nativeOverrideEnabled,
                    onToggleNativeOverride = { enabled ->
                        nativeOverrideEnabled = enabled
                        folderPrefs.setNativeOverrideEnabled(enabled)
                        val svc = Intent(context, ScreenshotObserverService::class.java)
                        if (enabled) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                context.startForegroundService(svc)
                            } else {
                                context.startService(svc)
                            }
                        } else {
                            context.stopService(svc)
                        }
                    },
                    onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onRequestMedia = {
                        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Manifest.permission.READ_MEDIA_IMAGES
                        } else {
                            Manifest.permission.READ_EXTERNAL_STORAGE
                        }
                        mediaLauncher.launch(perm)
                    }
                )
            }
        }

        // Bottom Dots + Navigation Buttons
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { idx ->
                    val active = pagerState.currentPage == idx
                    val dotColor by animateColorAsState(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                        label = "dot"
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(if (active) 24.dp else 8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pagerState.currentPage > 0) {
                    OutlinedButton(
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text("Back")
                    }
                }

                val isLastPage = pagerState.currentPage == 2
                Button(
                    enabled = !isLastPage || resourcesReady,
                    onClick = {
                        if (!isLastPage) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        } else {
                            folderPrefs.setSelectedFolderPaths(selectedPaths)
                            folderPrefs.setEmulatedStorageEnabled(scanEmulated)
                            folderPrefs.setSdCardStorageEnabled(scanSdCard)
                            folderPrefs.setWebpCompressionEnabled(webpEnabled)
                            folderPrefs.setNativeOverrideEnabled(nativeOverrideEnabled)
                            folderPrefs.setOnboardingCompleted(true)
                            if (nativeOverrideEnabled) {
                                val svc = Intent(context, ScreenshotObserverService::class.java)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    context.startForegroundService(svc)
                                } else {
                                    context.startService(svc)
                                }
                            }
                            onComplete()
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                ) {
                    Text(
                        when {
                            !isLastPage -> "Continue"
                            !resourcesReady -> "Download AI Pack First"
                            else -> "Finish & Launch SnapMind"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomePage() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF0B132B), Color(0xFF1C2541), Color(0xFF3A506B))
                        )
                    )
                    .height(210.dp)
                    .padding(22.dp)
            ) {
                OnboardingHeroVector(modifier = Modifier.fillMaxSize())
                Column(modifier = Modifier.fillMaxWidth(0.56f)) {
                    SnapMindLogoMark(size = 48.dp)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (BuildConfig.REQUIRES_ONLINE_RESOURCE_DOWNLOAD) "SnapMind Lite" else "SnapMind Offline",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Smart capture, WebP space saver & on-device AI search.",
                        color = Color.White.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        FeatureHighlightCard(
            icon = Icons.Rounded.Lock,
            title = if (BuildConfig.REQUIRES_ONLINE_RESOURCE_DOWNLOAD) "Tiny <10 MB App + On-The-Go AI" else "100% Offline · Zero Internet",
            body = if (BuildConfig.REQUIRES_ONLINE_RESOURCE_DOWNLOAD) {
                "Ultra-compact installer! Downloads Mirage 22 MB Visual AI weights once during setup, then runs locally."
            } else {
                "Zero internet permission. ML Kit OCR + Visual AI run 100% locally on your device."
            }
        )
        FeatureHighlightCard(
            icon = Icons.Rounded.Star,
            title = "WebP Compression (~70% Smaller)",
            body = "Automatically converts saved & annotated screenshots to crisp WebP to save gigabytes of phone storage."
        )
        FeatureHighlightCard(
            icon = Icons.Rounded.Build,
            title = "Overrides Native Screenshot Flow",
            body = "Intercepts system screenshots (Power + VolDown) and opens SnapMind's Crop & Doodle Editor automatically."
        )
    }
}

@Composable
private fun StorageAndFoldersPage(
    detectedVolumes: List<Pair<String, Boolean>>,
    scanEmulated: Boolean,
    onToggleEmulated: (Boolean) -> Unit,
    scanSdCard: Boolean,
    onToggleSdCard: (Boolean) -> Unit,
    webpEnabled: Boolean,
    onToggleWebp: (Boolean) -> Unit,
    defaultOptions: List<FolderOption>,
    selectedPaths: Set<String>,
    onTogglePath: (String) -> Unit,
    customUris: List<String>,
    onPickCustomFolder: () -> Unit,
    onRemoveCustomUri: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Folders, Storage & WebP",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Select multiple folders across Emulated Storage and SD Card.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        StorageToggleCard(
            icon = Icons.Rounded.Star,
            title = "Convert Saved Shots to WebP",
            subtitle = "Saves ~65–75% storage space with crisp UI text",
            checked = webpEnabled,
            onCheckedChange = onToggleWebp
        )

        Text("Storage Locations", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

        StorageToggleCard(
            icon = Icons.Rounded.Info,
            title = "Emulated / Internal Storage",
            subtitle = detectedVolumes.firstOrNull { !it.second }?.first ?: "/storage/emulated/0",
            checked = scanEmulated,
            onCheckedChange = onToggleEmulated
        )
        StorageToggleCard(
            icon = Icons.Rounded.Info,
            title = "SD Card / Removable Storage",
            subtitle = detectedVolumes.firstOrNull { it.second }?.first ?: "Scan external SD card if mounted",
            checked = scanSdCard,
            onCheckedChange = onToggleSdCard
        )

        Text("Screenshot Folders (Multi-Select)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

        defaultOptions.forEach { option ->
            val checked = option.relativePath in selectedPaths
            Surface(
                shape = RoundedCornerShape(18.dp),
                tonalElevation = if (checked) 3.dp else 1.dp,
                border = BorderStroke(
                    width = if (checked) 1.5.dp else 0.5.dp,
                    color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onTogglePath(option.relativePath) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { onTogglePath(option.relativePath) }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(option.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (option.isDefault) "Default · ${option.relativePath}" else "Optional · ${option.relativePath}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onPickCustomFolder,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Add Other Folder (Emulated / SD Card)")
        }

        customUris.forEach { uri ->
            val prettyName = Uri.parse(uri).lastPathSegment ?: uri
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(prettyName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onRemoveCustomUri(uri) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun PermissionsAndDownloadPage(
    requiresDownload: Boolean,
    downloadState: DownloadProgress,
    onStartDownload: () -> Unit,
    notifGranted: Boolean,
    mediaGranted: Boolean,
    nativeOverrideEnabled: Boolean,
    onToggleNativeOverride: (Boolean) -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestMedia: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (requiresDownload) "AI Resources & Permissions" else "Permissions & Native Override",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        if (requiresDownload) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 3.dp,
                border = BorderStroke(
                    1.dp,
                    if (downloadState is DownloadProgress.Completed) Color(0xFF34C759)
                    else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "On-The-Go AI Pack (~21.6 MB)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (downloadState is DownloadProgress.Completed) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF34C759), modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    when (downloadState) {
                        is DownloadProgress.Idle -> {
                            Text(
                                "Required before completing onboarding. Downloads Mirage 22 MB Visual AI once.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = onStartDownload, shape = RoundedCornerShape(14.dp)) {
                                Text("Download AI Resources")
                            }
                        }
                        is DownloadProgress.Downloading -> {
                            Text(
                                "Downloading... ${downloadState.percent}% (${String.format("%.1f", downloadState.downloadedMb)} / ${String.format("%.1f", downloadState.totalMb)} MB)",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { downloadState.percent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is DownloadProgress.Completed -> {
                            Text(
                                "Downloaded and ready for 100% offline use!",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF34C759)
                            )
                        }
                        is DownloadProgress.Error -> {
                            Text(
                                "Error: ${downloadState.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFF3B30)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = onStartDownload, shape = RoundedCornerShape(14.dp)) {
                                Text("Retry Download")
                            }
                        }
                    }
                }
            }
        }

        StorageToggleCard(
            icon = Icons.Rounded.Build,
            title = "Override Native Screenshot App",
            subtitle = "Auto-open SnapMind Editor whenever you press Power + VolDown",
            checked = nativeOverrideEnabled,
            onCheckedChange = onToggleNativeOverride
        )

        PermissionStepCard(
            icon = Icons.Rounded.Notifications,
            title = "1. Notification Permission",
            description = "Required for instant capture actions, native override service, and background AI indexing.",
            statusText = if (notifGranted) "Granted" else "Required",
            buttonLabel = "Allow Notifications",
            onClick = onRequestNotifications
        )

        PermissionStepCard(
            icon = Icons.Rounded.Info,
            title = "2. Image & Storage Permission",
            description = "Allows SnapMind to read Pictures/Screenshots, DCIM/Screenshots, SD Card, and save WebP files.",
            statusText = if (mediaGranted) "Granted" else "Required",
            buttonLabel = "Allow Image & Storage Access",
            onClick = onRequestMedia
        )

        PermissionStepCard(
            icon = Icons.Rounded.Settings,
            title = "3. Accessibility Capture (Android 11+)",
            description = "Enables zero-dialog capture from Quick Settings Tile or Floating Bubble.",
            statusText = if (CaptureCoordinator.isAccessibilityEnabled(context)) "Enabled" else "Recommended",
            buttonLabel = "Open Accessibility Settings",
            onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        )

        PermissionStepCard(
            icon = Icons.Rounded.Star,
            title = "4. Display Over Other Apps",
            description = "Allows the floating screenshot bubble to appear over any app.",
            statusText = if (Settings.canDrawOverlays(context)) "Granted" else "Optional",
            buttonLabel = "Grant Overlay Permission",
            onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun FeatureHighlightCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 2.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StorageToggleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 2.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun PermissionStepCard(
    icon: ImageVector,
    title: String,
    description: String,
    statusText: String,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 2.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (statusText == "Enabled" || statusText == "Granted") {
                        Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF34C759), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(statusText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onClick, shape = RoundedCornerShape(16.dp)) {
                Text(buttonLabel)
            }
        }
    }
}
