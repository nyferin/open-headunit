package com.andrerinas.openheadunit.main

import com.andrerinas.openheadunit.connection.carkey.fyt.FytCallScreen
import com.andrerinas.openheadunit.connection.carkey.fyt.FytCallScreenPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.hct.HctServiceObserver
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.content.ClipData
import android.content.ClipboardManager
import com.andrerinas.openheadunit.aap.protocol.messages.BluetoothAnnouncePolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zbt.ZbtDiscovery
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zjsocket.ZjSocketProbe
import com.andrerinas.openheadunit.utils.OemAppManager
import com.andrerinas.openheadunit.utils.CarLauncherManager
import com.andrerinas.openheadunit.utils.OnboardingLauncherPolicy
import com.andrerinas.openheadunit.utils.UpdateChecker
import com.andrerinas.openheadunit.utils.UpdateLinkPolicy
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.aap.AapService
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.esp32.Esp32RelaySession
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.esp32.Esp32RelayStore
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.CredentialField
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.LocalHotspotPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.NativeAaWakeDamagePolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zbt.ZbtProbe
import com.andrerinas.openheadunit.input.IdleRelockPolicy
import com.andrerinas.openheadunit.input.MediaKeyRoutingPolicy
import com.andrerinas.openheadunit.location.SpeedVolumePolicy
import com.andrerinas.openheadunit.connection.wifi.direct.ObservedP2pCredentials
import com.andrerinas.openheadunit.connection.wifi.direct.P2pIdentityEdit
import com.andrerinas.openheadunit.connection.wifi.direct.P2pIdentityEditPolicy
import com.andrerinas.openheadunit.connection.wifi.direct.P2pIdentityRejection
import com.andrerinas.openheadunit.connection.wifi.direct.P2pIdentityRotationPolicy
import com.andrerinas.openheadunit.connection.wifi.direct.StoredP2pIdentity
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.NativeCredentialsPreflightPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.NativeDriverSelectionPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.WakePlanPolicy
import com.andrerinas.openheadunit.aap.NativeTransport
import com.andrerinas.openheadunit.connection.wifi.FiveGhzChannelPolicy
import com.andrerinas.openheadunit.connection.wifi.direct.P2pBandPreference
import com.andrerinas.openheadunit.connection.wifi.direct.StationStandDownPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.HotspotBandPreference
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.PreflightReport
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.SoftApBssidPolicy
import com.andrerinas.openheadunit.decoder.audio.PlaybackFocusPolicy
import com.andrerinas.openheadunit.decoder.video.VideoFaultInjector
import com.andrerinas.openheadunit.decoder.video.DeviceMemoryProfile
import com.andrerinas.openheadunit.main.settings.DisplaysChoices
import com.andrerinas.openheadunit.main.settings.SettingItem
import com.andrerinas.openheadunit.main.settings.showNumericInputDialog
import com.andrerinas.openheadunit.main.settings.SettingsAdapter
import com.andrerinas.openheadunit.main.settings.confirmRemoveScreenOffGrant
import com.andrerinas.openheadunit.main.settings.requestScreenOffGrant
import com.andrerinas.openheadunit.main.settings.SettingsCategory
import com.andrerinas.openheadunit.main.settings.SettingsFilterPolicy
import com.andrerinas.openheadunit.main.settings.SettingsHeaderController
import com.andrerinas.openheadunit.main.settings.SettingsLayoutPolicy
import com.andrerinas.openheadunit.utils.AppLog
import com.andrerinas.openheadunit.utils.ScreenPower
import com.andrerinas.openheadunit.utils.AppPermissions
import com.andrerinas.openheadunit.utils.AppThemeManager
import com.andrerinas.openheadunit.utils.Settings
import com.andrerinas.openheadunit.view.PerformanceOverlayField
import com.andrerinas.openheadunit.view.PerformanceOverlayPolicy
import com.andrerinas.openheadunit.utils.LocaleHelper
import com.andrerinas.openheadunit.BuildConfig
import com.andrerinas.openheadunit.utils.LogExporter
import com.andrerinas.openheadunit.utils.SettingsBackupManager
import com.andrerinas.openheadunit.utils.SettingsRestoreHandler
import com.andrerinas.openheadunit.utils.ToastUtils
import com.andrerinas.openheadunit.utils.NavigationShareControl
import com.andrerinas.openheadunit.utils.VpnControl
import com.andrerinas.openheadunit.utils.DialogUtils
import com.andrerinas.openheadunit.utils.ProjectionSetupQrDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.activity.result.contract.ActivityResultContracts
import com.andrerinas.openheadunit.connection.carplaynative.CarPlayIdentityFile
import com.andrerinas.openheadunit.connection.carplaynative.CarPlayIdentityImport
import com.andrerinas.openheadunit.connection.carplaynative.CarPlayNativeAvailability
import com.andrerinas.openheadunit.connection.carplaynative.CarPlayNativeWiring
import com.andrerinas.openheadunit.connection.carplaynative.CarPlaySignerPolicy
import com.andrerinas.openheadunit.connection.carplaynative.MfiChipLocationPolicy
import com.andrerinas.openheadunit.connection.carplaynative.MfiChipProbe
import android.content.pm.PackageManager
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.NativeAaHandshakeManager
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.ExternalBtTransportPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.NativeCredentialsPreflight
import com.andrerinas.openheadunit.utils.BluetoothHelper
import com.andrerinas.openheadunit.utils.ExternalBtPolicy
import androidx.lifecycle.lifecycleScope
import com.andrerinas.openheadunit.utils.WifiStackRecovery
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.andrerinas.openheadunit.connection.wifi.modes.helper.HelperStrategy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.NativeStrategy
import com.andrerinas.openheadunit.connection.wifi.WifiLauncherMode
import com.andrerinas.openheadunit.connection.wifi.HeadunitServerNetwork
import com.andrerinas.openheadunit.connection.wifi.WirelessRearmPolicy
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Export, import and reset of settings, moved out of SettingsFragment. */
internal fun SettingsFragment.startExportSettings() {
    val options = mutableListOf<Pair<String, () -> Unit>>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
        options.add(getString(R.string.export_settings_choose_location) to { launchExportSettingsPicker() })
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        options.add(getString(R.string.export_settings_downloads) to { exportSettingsDownloadsWithPermission() })
    }
    options.add(getString(R.string.export_settings_app_folder) to { exportSettingsLegacy() })
    options.add(getString(R.string.share_settings_backup) to { shareNewSettingsBackup() })

    MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(R.string.export_settings)
        .setItems(options.map { it.first }.toTypedArray()) { _, which ->
            options[which].second.invoke()
        }
        .show()
}

internal fun SettingsFragment.launchExportSettingsPicker() {
    try {
        exportSettingsLauncher.launch(SettingsBackupManager.defaultFileName())
    } catch (e: ActivityNotFoundException) {
        showNoFilePickerDialog(R.string.export_settings_app_folder) { exportSettingsLegacy() }
    }
}

internal fun SettingsFragment.exportSettingsToUri(uri: Uri) {
    val appContext = requireContext().applicationContext
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            withContext(Dispatchers.IO) {
                SettingsBackupManager.exportToUri(appContext, uri)
            }
            ToastUtils.showToast(requireContext(), R.string.settings_exported, Toast.LENGTH_LONG, force = true)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            ToastUtils.showToast(requireContext(), getString(R.string.settings_export_failed, e.localizedMessage ?: ""), Toast.LENGTH_LONG, force = true)
        }
    }
}

internal fun SettingsFragment.exportSettingsLegacy() {
    val appContext = requireContext().applicationContext
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            val file = withContext(Dispatchers.IO) {
                SettingsBackupManager.exportToLegacyFile(appContext)
            }
            showSettingsExportedDialog(file)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            ToastUtils.showToast(requireContext(), getString(R.string.settings_export_failed, e.localizedMessage ?: ""), Toast.LENGTH_LONG, force = true)
        }
    }
}

internal fun SettingsFragment.exportSettingsDownloadsWithPermission() {
    runWithDownloadsStoragePermission {
        exportSettingsDownloads()
    }
}

internal fun SettingsFragment.runWithDownloadsStoragePermission(action: () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
        ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
        pendingStorageAction = action
        storagePermissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
    } else {
        action()
    }
}

internal fun SettingsFragment.exportSettingsDownloads() {
    val appContext = requireContext().applicationContext
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            val file = withContext(Dispatchers.IO) {
                SettingsBackupManager.exportToDownloadsFile(appContext)
            }
            showSettingsExportedDialog(file)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            ToastUtils.showToast(requireContext(), getString(R.string.settings_export_failed, e.localizedMessage ?: ""), Toast.LENGTH_LONG, force = true)
        }
    }
}

internal fun SettingsFragment.showSettingsExportedDialog(file: File) {
    MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(R.string.settings_exported)
        .setMessage(getString(R.string.settings_backup_saved_to, file.absolutePath))
        .setPositiveButton(R.string.share) { _, _ -> shareSettingsBackup(file) }
        .setNegativeButton(R.string.close, null)
        .show()
}

internal fun SettingsFragment.shareNewSettingsBackup() {
    val appContext = requireContext().applicationContext
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            val file = withContext(Dispatchers.IO) {
                SettingsBackupManager.exportToLegacyFile(appContext)
            }
            shareSettingsBackup(file)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            ToastUtils.showToast(requireContext(), getString(R.string.settings_export_failed, e.localizedMessage ?: ""), Toast.LENGTH_LONG, force = true)
        }
    }
}

internal fun SettingsFragment.shareSettingsBackup(file: File) {
    val context = requireContext()
    // getUriForFile is inside the try: a file outside the provider's declared roots throws
    // IllegalArgumentException, and out of a click handler that kills the app. Naming the path
    // is the same answer as having no app to share with, so both land in the one dialog.
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = SettingsBackupManager.MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_settings_backup)))
    } catch (e: Exception) {
        if (e !is ActivityNotFoundException && e !is IllegalArgumentException) throw e
        AppLog.w("SettingsFragment: could not share ${file.absolutePath}: ${e.message}")
        MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
            .setTitle(R.string.settings_exported)
            .setMessage(getString(R.string.settings_backup_saved_to, file.absolutePath))
            .setNegativeButton(R.string.close, null)
            .show()
    }
}

internal fun SettingsFragment.startResetSettings() {
    if (hasChanges) {
        MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
            .setTitle(R.string.reset_settings)
            .setMessage(R.string.reset_settings_discard_pending)
            .setPositiveButton(R.string.discard) { _, _ ->
                hasChanges = false
                requiresRestart = false
                requiresServiceRestart = false
                reloadPendingStateFromSettings()
                updateSaveButtonState()
                updateSettingsList()
                showResetSettingsConfirmation()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    } else {
        showResetSettingsConfirmation()
    }
}

internal fun SettingsFragment.showResetSettingsConfirmation() {
    MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(R.string.reset_settings)
        .setMessage(R.string.reset_settings_confirm_message)
        .setPositiveButton(R.string.reset) { _, _ -> resetSettingsToDefaults() }
        .setNegativeButton(R.string.cancel, null)
        .show()
}

internal fun SettingsFragment.resetSettingsToDefaults() {
    val appContext = requireContext().applicationContext
    val snapshot = createImportSnapshot()
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            val result = withContext(Dispatchers.IO) {
                SettingsBackupManager.resetFromContext(appContext, applyTheme = false)
            }
            handleResetSettings(snapshot, result)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            ToastUtils.showToast(appContext, appContext.getString(R.string.settings_reset_failed, e.localizedMessage ?: ""), Toast.LENGTH_LONG, force = true)
        }
    }
}

internal fun SettingsFragment.handleResetSettings(snapshot: SettingsRestoreHandler.Snapshot, result: SettingsBackupManager.ResetResult) {
    val ctx = context ?: return
    settings = App.provide(ctx).settings
    val recreate = SettingsRestoreHandler.apply(ctx, settings, snapshot, result.changedKeys)

    hasChanges = false
    requiresRestart = false
    requiresServiceRestart = false
    reloadPendingStateFromSettings()
    updateSaveButtonState()
    updateSettingsList()

    ToastUtils.showToast(ctx, R.string.settings_reset, Toast.LENGTH_LONG, force = true)

    if (recreate) {
        activity?.recreate()
    }
}

/** Probes the MFi paths and the imported file off the main thread, then redraws the status row. */
internal fun SettingsFragment.checkCarPlayNative() {
    val appContext = requireContext().applicationContext
    viewLifecycleOwner.lifecycleScope.launch {
        val (verdict, valid) = withContext(Dispatchers.IO) {
            MfiChipProbe.probe() to CarPlayIdentityFile.isValid(appContext, androidBase64)
        }
        mfiVerdict = verdict
        carPlayIdentityValid = valid
        carPlayNativeChecked = true
        // No code confirms a chip or reaches a Link yet, so only the file can make a signer.
        val signer = CarPlaySignerPolicy.choose(chipConfirmed = false, linkReachable = false, identityFileValid = valid)
        AppLog.i("CarPlayNative: signer ${signer.label}")
        updateSettingsList()
    }
}

/** The first reason this unit cannot run native CarPlay, or null. The attach path asks the same rule. */
internal fun SettingsFragment.carPlayNativeUnavailable(): CarPlayNativeAvailability.Unavailable? = CarPlayNativeAvailability.check(
    sdk = Build.VERSION.SDK_INT,
    tunAvailable = true,
    signerChoice = CarPlaySignerPolicy.choose(chipConfirmed = false, linkReachable = false, identityFileValid = carPlayIdentityValid),
)

internal fun SettingsFragment.carPlayNativeUnavailableRes(reason: CarPlayNativeAvailability.Unavailable): Int = when (reason) {
    CarPlayNativeAvailability.Unavailable.BelowApiFloor -> R.string.carplay_native_unavailable_api
    CarPlayNativeAvailability.Unavailable.NoTunnel -> R.string.carplay_native_unavailable_tunnel
    CarPlayNativeAvailability.Unavailable.NoSigner -> R.string.carplay_native_unavailable_signer
}

/** Turns native CarPlay on (uses the userspace IPv6 stack over USB CDC-NCM, no VPN consent required). */
internal fun SettingsFragment.enableCarPlayNative() {
    pendingCarPlayNativeEnabled = true
    checkChanges()
    updateSettingsList()
}

internal fun SettingsFragment.carPlayNativeStatusText(): String {
    if (!carPlayNativeChecked) {
        carPlayNativeChecked = true
        checkCarPlayNative()
    }
    val verdict = mfiVerdict ?: return getString(R.string.carplay_native_checking)
    val choice = CarPlaySignerPolicy.choose(chipConfirmed = false, linkReachable = false, identityFileValid = carPlayIdentityValid)
    val signer = when (choice) {
        CarPlaySignerPolicy.Choice.CHIP -> getString(R.string.carplay_native_signer_chip)
        CarPlaySignerPolicy.Choice.LINK -> getString(R.string.carplay_native_signer_link)
        CarPlaySignerPolicy.Choice.FILE -> getString(R.string.carplay_native_signer_file)
        CarPlaySignerPolicy.Choice.NONE -> getString(R.string.carplay_native_signer_none)
    }
    val chip = when (verdict) {
        is MfiChipLocationPolicy.Verdict.Candidate -> getString(R.string.carplay_native_chip_candidate, verdict.path)
        is MfiChipLocationPolicy.Verdict.None -> getString(R.string.carplay_native_chip_none, verdict.reason)
    }
    val wireless = com.andrerinas.openheadunit.aap.AapService.instance?.carPlayWirelessManagerIfMade
    val wirelessStatus = when {
        wireless == null -> null
        wireless.isLive -> getString(R.string.carplay_native_wireless_connected)
        wireless.isListening && !wireless.hasRealBluetoothMac -> getString(R.string.carplay_native_wireless_bt_mac_hint)
        wireless.isListening -> getString(R.string.carplay_native_wireless_listening)
        else -> null
    }
    return listOfNotNull(signer, chip, wirelessStatus).joinToString(". ")
}

internal fun SettingsFragment.launchCarPlayIdentityPicker() {
    try {
        identityImportLauncher.launch("*/*")
    } catch (e: ActivityNotFoundException) {
        ToastUtils.showToast(requireContext(), getString(R.string.carplay_native_import_no_picker), Toast.LENGTH_LONG, force = true)
    }
}

internal fun SettingsFragment.importCarPlayIdentity(uris: List<Uri>) {
    val appContext = requireContext().applicationContext
    viewLifecycleOwner.lifecycleScope.launch {
        // The file content is never logged, only the verdict.
        val result = withContext(Dispatchers.IO) {
            val files = uris.map { uri -> appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
            if (files.any { it == null || it.size > 64 * 1024 }) CarPlayIdentityImport.Result.WrongFormat
            else CarPlayIdentityImport.parseFiles(files.filterNotNull(), androidBase64).also {
                if (it is CarPlayIdentityImport.Result.Ok) CarPlayIdentityFile.save(appContext, it)
            }
        }
        val message = when (result) {
            is CarPlayIdentityImport.Result.Ok -> R.string.carplay_native_import_ok
            CarPlayIdentityImport.Result.WrongKey -> R.string.carplay_native_import_wrong_key
            CarPlayIdentityImport.Result.Corrupt -> R.string.carplay_native_import_corrupt
            CarPlayIdentityImport.Result.WrongFormat -> R.string.carplay_native_import_wrong_format
        }
        AppLog.i("CarPlayNative: identity import ${result::class.java.simpleName}")
        ToastUtils.showToast(requireContext(), message, Toast.LENGTH_LONG, force = true)
        checkCarPlayNative()
    }
}

internal fun SettingsFragment.startImportSettings() {
    if (hasChanges) {
        MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
            .setTitle(R.string.import_settings)
            .setMessage(R.string.import_settings_discard_pending)
            .setPositiveButton(R.string.discard) { _, _ ->
                hasChanges = false
                requiresRestart = false
                requiresServiceRestart = false
                reloadPendingStateFromSettings()
                updateSaveButtonState()
                updateSettingsList()
                showImportSettingsOptions()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    } else {
        showImportSettingsOptions()
    }
}

internal fun SettingsFragment.showImportSettingsOptions() {
    val options = mutableListOf<Pair<String, () -> Unit>>()
    options.add(getString(R.string.import_settings_choose_file) to { launchImportSettingsPicker() })
    if (SettingsBackupManager.canAccessDownloadsDirectory()) {
        options.add(getString(R.string.import_settings_downloads) to { showDownloadsBackupFilePickerWithPermission() })
    }
    options.add(getString(R.string.import_settings_app_folder) to { showAppBackupFilePicker() })

    MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(R.string.import_settings)
        .setItems(options.map { it.first }.toTypedArray()) { _, which ->
            options[which].second.invoke()
        }
        .show()
}

internal fun SettingsFragment.launchImportSettingsPicker() {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            importSettingsLauncher.launch(SettingsBackupManager.IMPORT_MIME_TYPES.copyOf())
        } else {
            legacyImportSettingsLauncher.launch(SettingsBackupManager.MIME_TYPE)
        }
    } catch (e: ActivityNotFoundException) {
        if (SettingsBackupManager.canAccessDownloadsDirectory()) {
            showNoFilePickerDialog(R.string.import_settings_downloads) {
                showDownloadsBackupFilePickerWithPermission()
            }
        } else {
            showNoFilePickerDialog(R.string.import_settings_app_folder) { showAppBackupFilePicker() }
        }
    }
}

internal fun SettingsFragment.showNoFilePickerDialog(fallbackLabelRes: Int, onFallback: () -> Unit) {
    MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(R.string.no_file_picker_title)
        .setMessage(R.string.no_file_picker_message)
        .setPositiveButton(fallbackLabelRes) { _, _ -> onFallback() }
        .setNegativeButton(R.string.cancel, null)
        .show()
}

internal fun SettingsFragment.showAppBackupFilePicker() {
    val backupFiles = SettingsBackupManager.findBackupFiles(appBackupDirectories())
    if (backupFiles.isEmpty()) {
        MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
            .setTitle(R.string.no_settings_backups_title)
            .setMessage(R.string.no_settings_backups_message)
            .setPositiveButton(R.string.export_settings_app_folder) { _, _ -> exportSettingsLegacy() }
            .setNegativeButton(R.string.close, null)
            .show()
        return
    }

    val labels = backupFiles.map { file ->
        "${file.name}\n${file.parent ?: ""}"
    }.toTypedArray()

    MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(R.string.import_settings_app_folder)
        .setItems(labels) { _, which ->
            importSettingsFromFile(backupFiles[which])
        }
        .show()
}

internal fun SettingsFragment.showDownloadsBackupFilePickerWithPermission() {
    runWithDownloadsStoragePermission {
        showDownloadsBackupFilePicker()
    }
}

internal fun SettingsFragment.showDownloadsBackupFilePicker() {
    val backupFiles = SettingsBackupManager.findBackupFiles(listOf(SettingsBackupManager.downloadsDirectory()))
    if (backupFiles.isEmpty()) {
        MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
            .setTitle(R.string.no_settings_backups_title)
            .setMessage(R.string.no_settings_backups_downloads_message)
            .setPositiveButton(R.string.export_settings_downloads) { _, _ -> exportSettingsDownloadsWithPermission() }
            .setNegativeButton(R.string.close, null)
            .show()
        return
    }

    val labels = backupFiles.map { file ->
        "${file.name}\n${file.parent ?: ""}"
    }.toTypedArray()

    MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(R.string.import_settings_downloads)
        .setItems(labels) { _, which ->
            importSettingsFromFile(backupFiles[which])
        }
        .show()
}

internal fun SettingsFragment.appBackupDirectories(): List<File?> {
    return SettingsBackupManager.backupSearchDirectories(
        requireContext().getExternalFilesDir(null),
        requireContext().cacheDir,
        null
    )
}

internal fun SettingsFragment.importSettingsFromUri(uri: Uri) {
    val appContext = requireContext().applicationContext
    val snapshot = createImportSnapshot()
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            val result = withContext(Dispatchers.IO) {
                SettingsBackupManager.importFromUri(appContext, uri, applyTheme = false)
            }
            handleImportedSettings(snapshot, result)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            ToastUtils.showToast(requireContext(), getString(R.string.settings_import_failed, e.localizedMessage ?: ""), Toast.LENGTH_LONG, force = true)
        }
    }
}

internal fun SettingsFragment.importSettingsFromFile(file: File) {
    val appContext = requireContext().applicationContext
    val snapshot = createImportSnapshot()
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            val result = withContext(Dispatchers.IO) {
                SettingsBackupManager.importFromFile(appContext, file, applyTheme = false)
            }
            handleImportedSettings(snapshot, result)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            ToastUtils.showToast(requireContext(), getString(R.string.settings_import_failed, e.localizedMessage ?: ""), Toast.LENGTH_LONG, force = true)
        }
    }
}

internal fun SettingsFragment.createImportSnapshot() = SettingsRestoreHandler.capture(requireContext(), settings)

internal fun SettingsFragment.handleImportedSettings(snapshot: SettingsRestoreHandler.Snapshot, result: SettingsBackupManager.ImportResult) {
    val ctx = context ?: return
    settings = App.provide(ctx).settings
    val recreate = SettingsRestoreHandler.apply(ctx, settings, snapshot, result.changedKeys)

    hasChanges = false
    requiresRestart = false
    requiresServiceRestart = false
    reloadPendingStateFromSettings()
    updateSaveButtonState()
    updateSettingsList()

    ToastUtils.showToast(
        ctx,
        getString(R.string.settings_imported, result.importedKeys, result.skippedKeys),
        Toast.LENGTH_LONG,
        force = true
    )

    if (recreate) {
        activity?.recreate()
    }
}
