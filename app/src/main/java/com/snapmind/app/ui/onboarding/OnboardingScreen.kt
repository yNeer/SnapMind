package com.snapmind.app.ui.onboarding

import android.Manifest
import android.content.Intent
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.snapmind.app.data.local.StorageFolderPreferences
import com.snapmind.app.service.CaptureCoordinator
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
    var selectedPaths by remember { mutableStateOf(folderPrefs.getSelectedFolderPaths()) }
    var customUris by remember { mutableStateOf(folderPrefs.getCustomFolderUris()) }
    val detectedVolumes = remember { folderPrefs.detectStorageVolumes() }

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

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Skip / Step Indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Step ${pagerState.currentPage + 1} of 3",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(
                onClick = {
                    folderPrefs.setOnboardingCompleted(true)
                    onComplete()
                }
            ) {
                Text("Skip")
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
                2 -> PermissionsPage(
                    onRequestMediaAndNotif = {
                        val perms = buildList {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.READ_MEDIA_IMAGES)
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                add(Manifest.permission.READ_EXTERNAL_STORAGE)
                            }
                        }.toTypedArray()
                        permLauncher.launch(perms)
                    }
                )
            }
        }

        // Bottom Page Dots + Back / Next / Finish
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

                Button(
                    onClick = {
                        if (pagerState.currentPage < 2) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        } else {
                            folderPrefs.setSelectedFolderPaths(selectedPaths)
                            folderPrefs.setEmulatedStorageEnabled(scanEmulated)
                            folderPrefs.setSdCardStorageEnabled(scanSdCard)
                            folderPrefs.setOnboardingCompleted(true)
                            onComplete()
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                ) {
                    Text(if (pagerState.currentPage < 2) "Continue" else "Finish & Scan Folders")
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
                            listOf(Color(0xFF0A84FF), Color(0xFF5E5CE6))
                        )
                    )
                    .padding(24.dp)
            ) {
                Column {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Welcome to SnapMind",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Instant screenshot capture, crop & doodle annotation, and 100% offline AI search.",
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        FeatureHighlightCard(
            icon = Icons.Rounded.Lock,
            title = "100% Offline & Private",
            body = "ML Kit OCR and Mirage 22 MB Visual AI run locally on your device. Zero cloud uploads—works even in Airplane Mode."
        )
        FeatureHighlightCard(
            icon = Icons.Rounded.Folder,
            title = "Multi-Folder & SD Card Support",
            body = "Index Pictures/Screenshots, DCIM/Screenshots, SD card folders, or any custom folder you choose."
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
    defaultOptions: List<com.snapmind.app.data.local.FolderOption>,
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
            text = "Screenshot Folders & Storage",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Select multiple folders and storage locations to index automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Storage Locations (Emulated Storage & SD Card)
        Text("Storage Locations", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

        StorageToggleCard(
            icon = Icons.Rounded.Smartphone,
            title = "Emulated / Internal Storage",
            subtitle = detectedVolumes.firstOrNull { !it.second }?.first ?: "/storage/emulated/0",
            checked = scanEmulated,
            onCheckedChange = onToggleEmulated
        )
        StorageToggleCard(
            icon = Icons.Rounded.SdStorage,
            title = "SD Card / Removable Storage",
            subtitle = detectedVolumes.firstOrNull { it.second }?.first ?: "Scan external SD card if mounted",
            checked = scanSdCard,
            onCheckedChange = onToggleSdCard
        )

        Spacer(modifier = Modifier.height(4.dp))
        Text("Default & Optional Folders (Multi-Select)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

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

        // Custom Folder Picker (SAF)
        OutlinedButton(
            onClick = onPickCustomFolder,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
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
                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = prettyName,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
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
private fun PermissionsPage(onRequestMediaAndNotif: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Capture Permissions",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Enable these so SnapMind can capture screenshots via Quick Settings Tile or Floating Bubble.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        PermissionStepCard(
            title = "1. Accessibility Service (Android 11+)",
            description = "Enables instant, zero-dialog screen capture via Quick Settings Tile or Floating Bubble.",
            statusText = if (CaptureCoordinator.isAccessibilityEnabled(context)) "Enabled" else "Required",
            buttonLabel = "Open Accessibility Settings",
            onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        )

        PermissionStepCard(
            title = "2. Display Over Other Apps",
            description = "Allows the optional floating screenshot bubble to appear above any app.",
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

        PermissionStepCard(
            title = "3. Media & Notifications",
            description = "Required to scan your selected screenshot folders and save annotated shots.",
            statusText = "System Prompt",
            buttonLabel = "Grant Media & Notification Access",
            onClick = onRequestMediaAndNotif
        )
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
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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
