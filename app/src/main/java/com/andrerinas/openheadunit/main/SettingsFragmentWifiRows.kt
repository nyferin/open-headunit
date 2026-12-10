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

/** Wi-Fi Direct, hotspot and Wi-Fi restart setting rows, moved out of SettingsFragment. */
/**
 * Which 5 GHz channel to ask for, on whichever transport this block is showing.
 *
 * One setting shown in three places rather than one per transport: which channels a phone will
 * join is decided by its own regulatory domain, so the answer follows the user's phone and
 * country and not the transport, and somebody who switches transport to work around the problem
 * must not silently lose the choice.
 *
 * A dialog rather than the segmented buttons the two band settings use, because there are five
 * channels and that layout holds three.
 */
internal fun SettingsFragment.addFiveGhzChannelSetting(items: MutableList<SettingItem>) {
    val current = FiveGhzChannelPolicy.pinnedChannel(pendingFiveGhzChannel ?: 0)
    val values = listOf(FiveGhzChannelPolicy.AUTOMATIC) + FiveGhzChannelPolicy.CHANNELS
    val labels = values.map { channel ->
        if (channel == FiveGhzChannelPolicy.AUTOMATIC) getString(R.string.five_ghz_channel_auto)
        else getString(
            R.string.five_ghz_channel_option,
            channel,
            FiveGhzChannelPolicy.frequencyMhz(channel),
        )
    }.toTypedArray()
    items.add(SettingItem.SettingEntry(
        stableId = "fiveGhzChannel",
        nameResId = R.string.five_ghz_channel,
        helpResId = R.string.five_ghz_channel_hint,
        value = labels[values.indexOf(current)],
        searchKeywords = "channel 36 40 44 48 149 unii 5ghz region country band",
        onClick = { _ ->
            MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
                .setTitle(R.string.five_ghz_channel)
                .setSingleChoiceItems(labels, values.indexOf(current)) { dialog, which ->
                    pendingFiveGhzChannel = values[which]
                    checkChanges()
                    dialog.dismiss()
                    updateSettingsList()
                }
                .show()
        }
    ))
}

/**
 * Whether this unit leaves its own WiFi network for the bring-up. Only where the platform would
 * honour it: below Android 10 anything may ask, from 10 to 14 the overlay permission gets past
 * the framework's check and the hint says so, and from 15 there is no route, so no row.
 */
internal fun SettingsFragment.addStationStandDownSetting(items: MutableList<SettingItem>) {
    if (!StationStandDownPolicy.isAvailable(Build.VERSION.SDK_INT, true)) return
    items.add(SettingItem.SegmentedButtonSettingEntry(
        stableId = "stationStandDownMode",
        nameResId = R.string.stand_down_station,
        options = listOf(
            getString(R.string.stand_down_station_auto),
            getString(R.string.stand_down_station_always),
            getString(R.string.stand_down_station_never)
        ),
        selectedIndex = (pendingStationStandDownMode ?: 0).coerceIn(0, 2),
        helpResId = R.string.stand_down_station_hint,
        onOptionSelected = { index ->
            pendingStationStandDownMode = index
            checkChanges()
            updateSettingsList()
        }
    ))
    val overlayGranted = AppPermissions.isOverlayGranted(requireContext())
    if (!StationStandDownPolicy.isAvailable(Build.VERSION.SDK_INT, overlayGranted)) {
        items.add(SettingItem.InfoBanner(
            stableId = "stationStandDownOverlay",
            textResId = R.string.stand_down_station_needs_overlay
        ))
    }
}

/**
 * Whether the group keeps its name and passphrase between bring-ups, and what can change them.
 *
 * Only where the group is ours to name: the hotspot's identity is the access point's own. From
 * API 29 one row owns the pair, typed or drawn. Below it nothing can name a group, so the rotate
 * row is the only lever and it works by purging the platform's stored profile.
 */
internal fun SettingsFragment.addWifiDirectIdentitySettings(items: MutableList<SettingItem>) {
    // Below API 29 the app cannot name the group at all: the platform picks the name and keeps
    // its own profile, so the toggle and the rows describe that arrangement instead of this one.
    val appNamesGroup = Build.VERSION.SDK_INT >= P2pIdentityRotationPolicy.NAMED_CREATE_SDK
    items.add(SettingItem.ToggleSettingEntry(
        stableId = "wifiDirectStableIdentity",
        nameResId = R.string.wifi_direct_stable_identity,
        descriptionResId = if (appNamesGroup) R.string.wifi_direct_stable_identity_summary
            else R.string.wifi_direct_stable_identity_legacy_summary,
        helpResId = if (appNamesGroup) R.string.wifi_direct_stable_identity_description
            else R.string.wifi_direct_stable_identity_description_legacy,
        isChecked = pendingWifiDirectStableIdentity ?: settings.wifiDirectStableIdentity,
        searchKeywords = "persistent group ssid passphrase password same network reconnect faster",
        onCheckedChanged = { isChecked ->
            pendingWifiDirectStableIdentity = isChecked
            checkChanges()
            updateSettingsList()
        }
    ))
    // Above the early return below: what the last group actually was is worth reading whether or
    // not its identity is kept, and below API 29 it is the only place the pair is ever legible.
    addWifiDirectLastNetworkRow(items)
    if (pendingWifiDirectStableIdentity == false) return
    if (appNamesGroup) {
        // One row owns the pair here, and its "pick new ones" button is what the separate
        // rotate row below does, so that row would be a second way to do the same thing.
        addWifiDirectIdentityEditRow(items)
        return
    }
    items.add(SettingItem.InfoBanner(
        stableId = "wifiDirectIdentityLegacy",
        textResId = R.string.wifi_direct_group_identity_legacy
    ))
    // Below API 29 this is the only rename lever there is: nothing can name a group, so the
    // platform's stored profile has to be purged for it to pick a different one.
    items.add(SettingItem.SettingEntry(
        stableId = "wifiDirectNewIdentity",
        nameResId = R.string.wifi_direct_new_identity,
        helpResId = R.string.wifi_direct_new_identity_help,
        // The read-back record, not the stability yardstick: that one is only written on an
        // assessed create, so it can name a group older than the one on the air.
        value = settings.wifiDirectLastReadBack?.networkName
            ?: getString(R.string.wifi_direct_new_identity_none),
        searchKeywords = "forget reset ssid passphrase password group name",
        onClick = { _ ->
            MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
                .setTitle(R.string.wifi_direct_new_identity)
                .setMessage(R.string.wifi_direct_new_identity_confirm)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    settings.wifiDirectRotationPending = true
                    rotateWifiDirectIdentityNow()
                    updateSettingsList()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    ))
}

/**
 * Fires the rotate, which the service applies now or defers, and says which it did.
 *
 * The saved mode, not the pending one: the running launcher is what the service asks. A
 * handshake is invisible from here, so the toast can only be hopeful.
 */
internal fun SettingsFragment.rotateWifiDirectIdentityNow() {
    requireContext().startService(
        Intent(requireContext(), AapService::class.java).apply {
            action = AapService.ACTION_ROTATE_WIFI_DIRECT_IDENTITY
        }
    )
    val appliesNow = P2pIdentityRotationPolicy.applyNow(
        sessionLive = App.provide(requireContext()).commManager.isConnected,
        handshakeInFlight = false,
        nativeWifiDirectActive = settings.wifiConnectionMode == WifiLauncherMode.NATIVE &&
            settings.nativeApStrategy == NativeStrategy.WIFI_DIRECT,
    )
    ToastUtils.showToast(
        requireContext(),
        if (appliesNow) R.string.wifi_direct_new_identity_applied
        else R.string.wifi_direct_new_identity_done,
        Toast.LENGTH_LONG,
        force = true
    )
}

/**
 * The name, password and address the last group actually came up with, whatever named it.
 *
 * Read from a persisted record rather than the live group, because this screen stops the
 * wireless stack before it draws. The row never shows the password; the dialog does.
 */
internal fun SettingsFragment.addWifiDirectLastNetworkRow(items: MutableList<SettingItem>) {
    val onAir = settings.wifiDirectLastReadBack
    items.add(SettingItem.SettingEntry(
        stableId = "wifiDirectLastNetwork",
        nameResId = R.string.wifi_direct_last_network,
        helpResId = R.string.wifi_direct_last_network_help,
        value = onAir?.networkName ?: getString(R.string.wifi_direct_last_network_none),
        searchKeywords = "wifi direct ssid passphrase password bssid mac address show see what is my network",
        onClick = { _ -> showWifiDirectLastNetworkDialog(onAir) }
    ))
}

internal fun SettingsFragment.showWifiDirectLastNetworkDialog(onAir: ObservedP2pCredentials?) {
    val body = StringBuilder()
    if (onAir == null) {
        body.append(getString(R.string.wifi_direct_last_network_none))
    } else {
        body.append(
            getString(
                R.string.wifi_direct_last_network_details,
                onAir.networkName,
                onAir.passphrase,
                onAir.bssid.ifEmpty { getString(R.string.wifi_direct_last_network_address_unknown) },
            )
        )
        // The one failure this dialog is most often opened for, named in the user's terms.
        if (!SoftApBssidPolicy.isUsable(onAir.bssid)) {
            body.append("\n\n").append(getString(R.string.wifi_direct_last_network_no_bssid))
        }
        val asked = settings.wifiDirectGroupIdentity
        if (Build.VERSION.SDK_INT >= P2pIdentityRotationPolicy.NAMED_CREATE_SDK && asked != null &&
            (asked.networkName != onAir.networkName || asked.passphrase != onAir.passphrase)
        ) {
            body.append("\n\n").append(getString(R.string.wifi_direct_last_network_differs))
        }
    }
    body.append("\n\n").append(getString(R.string.wifi_direct_last_network_hint))
    val builder = MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(R.string.wifi_direct_last_network_title)
        .setMessage(body.toString())
        .setPositiveButton(android.R.string.ok, null)
    if (onAir != null) {
        builder.setNeutralButton(R.string.copy) { _, _ ->
            val clipboard = requireContext()
                .getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(onAir.networkName, onAir.passphrase))
            ToastUtils.showToast(
                requireContext(), R.string.wifi_direct_credentials_copied,
                Toast.LENGTH_SHORT, force = true
            )
        }
    }
    builder.show()
}

/** The typed pair. Both fields in one dialog, because a password moves the name with it. */
internal fun SettingsFragment.addWifiDirectIdentityEditRow(items: MutableList<SettingItem>) {
    val userSet = pendingWifiDirectIdentityUserSet ?: settings.wifiDirectIdentityUserSet
    val pair = pendingWifiDirectGroupIdentity
    items.add(SettingItem.SettingEntry(
        stableId = "wifiDirectGroupIdentity",
        nameResId = R.string.wifi_direct_group_identity,
        helpResId = R.string.wifi_direct_group_identity_help,
        value = if (userSet && pair != null)
            pair.networkName + "  ·  " + "•".repeat(pair.passphrase.length)
        else getString(R.string.wifi_direct_group_identity_auto),
        searchKeywords = "wifi direct ssid network name passphrase password set change custom own known",
        onClick = { _ ->
            DialogUtils.showTwoFieldDialog(
                requireContext(),
                R.string.wifi_direct_group_identity,
                R.string.wifi_direct_group_identity_message,
                R.string.wifi_direct_group_identity_name_hint,
                if (userSet) pair?.networkName else null,
                R.string.wifi_direct_group_identity_passphrase_hint,
                if (userSet) pair?.passphrase else null,
                neutralResId = R.string.wifi_direct_group_identity_pick_new,
                onNeutral = { clearWifiDirectIdentity() },
            ) { typedName, typedPassphrase ->
                applyWifiDirectIdentityEdit(typedName, typedPassphrase)
            }
        }
    ))
}

/**
 * Hands the pair back to the app, which draws a fresh one at the next create. Unlike an empty
 * OK this always applies: asking for new values is a request even when none were typed.
 */
internal fun SettingsFragment.clearWifiDirectIdentity() {
    pendingWifiDirectGroupIdentity = null
    pendingWifiDirectIdentityUserSet = false
    checkChanges()
    updateSettingsList()
}

internal fun SettingsFragment.applyWifiDirectIdentityEdit(typedName: String, typedPassphrase: String) {
    when (val outcome = P2pIdentityEditPolicy.edit(
        current = pendingWifiDirectGroupIdentity,
        typedName = typedName,
        typedPassphrase = typedPassphrase,
        deviceName = AapService.wifiDirectName.value,
    )) {
        is P2pIdentityEdit.Rejected -> {
            // Rejected at the dialog, like the static BSSID row: a pair the platform refuses
            // fails much later, at createGroup, where nothing points back at what was typed.
            ToastUtils.showToast(
                requireContext(),
                when (outcome.why) {
                    P2pIdentityRejection.NAME_SHAPE ->
                        R.string.wifi_direct_group_identity_invalid_name
                    P2pIdentityRejection.PASSPHRASE_LENGTH ->
                        R.string.wifi_direct_group_identity_invalid_passphrase_length
                    P2pIdentityRejection.PASSPHRASE_CHARSET ->
                        R.string.wifi_direct_group_identity_invalid_passphrase_charset
                },
                Toast.LENGTH_LONG, force = true
            )
            return
        }
        P2pIdentityEdit.Unchanged -> return
        P2pIdentityEdit.Cleared -> {
            // OK on an untouched dialog must not read as "discard the pair": clearing is only a
            // change where there was typing to clear, and otherwise renames the group for nothing.
            // The neutral button is the deliberate ask and goes through clearWifiDirectIdentity.
            if (pendingWifiDirectIdentityUserSet != true) return
            pendingWifiDirectGroupIdentity = null
            pendingWifiDirectIdentityUserSet = false
        }
        is P2pIdentityEdit.Accepted -> {
            pendingWifiDirectGroupIdentity = outcome.identity
            pendingWifiDirectIdentityUserSet = true
            if (outcome.recoded) {
                ToastUtils.showToast(
                    requireContext(),
                    getString(
                        R.string.wifi_direct_group_identity_recoded,
                        outcome.identity.networkName
                    ),
                    Toast.LENGTH_LONG, force = true
                )
            }
        }
    }
    checkChanges()
    updateSettingsList()
}
