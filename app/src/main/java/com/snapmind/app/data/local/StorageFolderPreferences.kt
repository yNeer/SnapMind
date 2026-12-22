package com.snapmind.app.data.local

import android.content.Context
import android.content.SharedPreferences
import android.os.storage.StorageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton

data class FolderOption(
    val id: String,
    val label: String,
    val relativePath: String,
    val isDefault: Boolean = false
)

data class StorageVolumeOption(
    val id: String,
    val label: String,
    val isRemovable: Boolean
)

@Singleton
class StorageFolderPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("snapmind_setup_prefs", Context.MODE_PRIVATE)

    val defaultFolderOptions = listOf(
        FolderOption("pic_screenshots", "Pictures / Screenshots", "Pictures/Screenshots", isDefault = true),
        FolderOption("dcim_screenshots", "DCIM / Screenshots", "DCIM/Screenshots", isDefault = true),
        FolderOption("pic_snapmind", "Pictures / SnapMind", "Pictures/SnapMind", isDefault = true),
        FolderOption("downloads", "Downloads", "Download", isDefault = false),
        FolderOption("pic_other", "Pictures (All)", "Pictures", isDefault = false)
    )

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_DONE, false)

    fun setOnboardingCompleted(done: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, done).apply()
    }

    fun getSelectedFolderPaths(): Set<String> {
        val saved = prefs.getStringSet(KEY_SELECTED_PATHS, null)
        return saved ?: setOf("Pictures/Screenshots", "DCIM/Screenshots", "Pictures/SnapMind")
    }

    fun setSelectedFolderPaths(paths: Set<String>) {
        prefs.edit().putStringSet(KEY_SELECTED_PATHS, paths).apply()
    }

    fun getCustomFolderUris(): List<String> {
        val raw = prefs.getString(KEY_CUSTOM_URIS, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i)
                if (item.isNotBlank()) add(item)
            }
        }
    }

    fun addCustomFolderUri(uriString: String) {
        val current = getCustomFolderUris().toMutableList()
        if (!current.contains(uriString)) {
            current.add(uriString)
            prefs.edit().putString(KEY_CUSTOM_URIS, JSONArray(current).toString()).apply()
        }
    }

    fun removeCustomFolderUri(uriString: String) {
        val current = getCustomFolderUris().filterNot { it == uriString }
        prefs.edit().putString(KEY_CUSTOM_URIS, JSONArray(current).toString()).apply()
    }

    fun isEmulatedStorageEnabled(): Boolean = prefs.getBoolean(KEY_SCAN_EMULATED, true)
    fun setEmulatedStorageEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCAN_EMULATED, enabled).apply()
    }

    fun isSdCardStorageEnabled(): Boolean = prefs.getBoolean(KEY_SCAN_SDCARD, true)
    fun setSdCardStorageEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCAN_SDCARD, enabled).apply()
    }

    fun isWebpCompressionEnabled(): Boolean = prefs.getBoolean(KEY_WEBP_COMPRESSION, true)
    fun setWebpCompressionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WEBP_COMPRESSION, enabled).apply()
    }

    fun isNativeOverrideEnabled(): Boolean = prefs.getBoolean(KEY_NATIVE_OVERRIDE, true)
    fun setNativeOverrideEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NATIVE_OVERRIDE, enabled).apply()
    }

    fun detectStorageVolumes(): List<StorageVolumeOption> {
        val storageManager = context.getSystemService(StorageManager::class.java)
        val volumes = storageManager?.storageVolumes.orEmpty()
        if (volumes.isEmpty()) {
            return listOf(
                StorageVolumeOption("primary", "Internal / Emulated Storage", isRemovable = false),
                StorageVolumeOption("sdcard", "SD Card (if inserted)", isRemovable = true)
            )
        }
        return volumes.mapIndexed { idx, vol ->
            val desc = vol.getDescription(context) ?: if (vol.isRemovable) "SD Card" else "Emulated Storage"
            StorageVolumeOption(
                id = vol.uuid ?: if (vol.isPrimary) "primary" else "vol_$idx",
                label = desc,
                isRemovable = vol.isRemovable
            )
        }
    }

    companion object {
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_SELECTED_PATHS = "selected_folder_paths"
        private const val KEY_CUSTOM_URIS = "custom_folder_uris"
        private const val KEY_SCAN_EMULATED = "scan_emulated"
        private const val KEY_SCAN_SDCARD = "scan_sdcard"
        private const val KEY_WEBP_COMPRESSION = "webp_compression"
        private const val KEY_NATIVE_OVERRIDE = "native_screenshot_override"
    }
}
