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

/** Bluetooth route and ESP32 relay rows, moved out of SettingsFragment. */
/** Who carries the Bluetooth half of Native AA: the relay, a module, or this unit's radio. */
/** Which phone, and how it is woken: the Native rows that read this unit's own Bluetooth. */
internal fun SettingsFragment.addNativeBluetoothRows(items: MutableList<SettingItem>) {
    items.add(SettingItem.SubHeader("bluetooth", R.string.settings_bluetooth))

    if (ExternalBtTransportPolicy.usesExternalModule(pendingExternalBtRoute())) {
        items.add(SettingItem.InfoBanner(
            stableId = "externalBtModuleControlsHint",
            textResId = R.string.external_bt_module_controls_hint
        ))
        settings.lastExternalModulePhoneMac.takeIf { it.isNotBlank() }?.let { phoneMac ->
            items.add(SettingItem.SettingEntry(
                stableId = "externalBtModuleLastPhone",
                nameResId = R.string.external_bt_module_last_phone,
                value = phoneMac,
                onClick = { }
            ))
        }
    } else {
        // Multi-Driver Selection settings for Native AA
        val currentDriverMode = pendingNativeDriverSelectionMode ?: NativeDriverSelectionPolicy.Mode.AUTO
        items.add(SettingItem.SegmentedButtonSettingEntry(
            stableId = "nativeDriverSelectionMode",
            nameResId = R.string.native_driver_selection_title,
            helpResId = R.string.native_driver_selection_help,
            options = listOf(
                getString(R.string.native_driver_selection_mode_off),
                getString(R.string.native_driver_selection_mode_auto),
                getString(R.string.native_driver_selection_mode_always)
            ),
            selectedIndex = currentDriverMode.id,
            onOptionSelected = { index ->
                pendingNativeDriverSelectionMode = NativeDriverSelectionPolicy.Mode.fromId(index)
                checkChanges()
                updateSettingsList()
            }
        ))

        if (currentDriverMode != NativeDriverSelectionPolicy.Mode.DISABLED) {
            val currentTimeout = pendingNativeDriverSelectionTimeout ?: NativeDriverSelectionPolicy.DEFAULT_TIMEOUT_SEC
            items.add(SettingItem.SliderSettingEntry(
                stableId = "nativeDriverSelectionTimeout",
                nameResId = R.string.native_driver_selection_timeout,
                helpResId = R.string.native_driver_selection_timeout_help,
                value = "${currentTimeout}s",
                sliderValue = currentTimeout.toFloat(),
                valueFrom = NativeDriverSelectionPolicy.MIN_TIMEOUT_SEC.toFloat(),
                valueTo = NativeDriverSelectionPolicy.MAX_TIMEOUT_SEC.toFloat(),
                stepSize = 1f,
                onValueChanged = { newVal ->
                    pendingNativeDriverSelectionTimeout = newVal.toInt()
                    checkChanges()
                }
            ))
        }

        // Which phones the wake reaches, in order. Beside driver selection, since both choose the phone.
        val phonesList = pendingNativePhonesList ?: settings.nativePhonesList
        items.add(SettingItem.SettingEntry(
            stableId = "nativePhones",
            nameResId = R.string.native_phones_label,
            helpResId = R.string.native_phones_help,
            value = if (phonesList.isEmpty()) getString(R.string.native_phones_all)
            else phonesList.joinToString { phoneLabel(it) },
            onClick = { _ -> showPhonesEditor() }
        ))

        // Only asked when phones are listed: with an empty list it has nothing to narrow.
        if (phonesList.isNotEmpty()) {
            items.add(SettingItem.ToggleSettingEntry(
                stableId = "nativeOnlyListedPhones",
                nameResId = R.string.native_phones_only_label,
                descriptionResId = R.string.native_phones_only_summary,
                helpResId = R.string.native_phones_only_help,
                isChecked = pendingNativeOnlyListedPhones ?: settings.nativeOnlyListedPhones,
                onCheckedChanged = { isChecked ->
                    pendingNativeOnlyListedPhones = isChecked
                    checkChanges()
                }
            ))
        }

        val currentServiceName = pendingBluetoothManagerServiceName ?: "bluetooth_manager"
        items.add(SettingItem.SettingEntry(
            stableId = "bluetoothAdapterServiceName",
            nameResId = R.string.bluetooth_adapter_label,
            helpResId = R.string.bluetooth_adapter_description,
            value = BluetoothHelper.getAdapterDescription(requireContext(), currentServiceName),
            onClick = { _ ->
                val serviceNames = BluetoothHelper.listBluetoothServices()
                val displayNames = serviceNames.map { name ->
                    BluetoothHelper.getAdapterDescription(requireContext(), name)
                }.toTypedArray()

                val selectedIndex = serviceNames.indexOf(currentServiceName).coerceAtLeast(0)

                MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
                    .setTitle(R.string.select_bt_adapter)
                    .setSingleChoiceItems(displayNames, selectedIndex) { dialog, which ->
                        dialog.dismiss()
                        pendingBluetoothManagerServiceName = serviceNames[which]
                        checkChanges()
                        updateSettingsList()
                    }
                    .show()
            }
        ))

        if (Build.VERSION.SDK_INT <= 32) {
            items.add(SettingItem.ToggleSettingEntry(
                stableId = "nativeAaEnableBluetooth",
                nameResId = R.string.native_aa_enable_bluetooth,
                descriptionResId = R.string.native_aa_enable_bluetooth_description,
                isChecked = pendingNativeAaEnableBluetooth ?: settings.nativeAaEnableBluetooth,
                searchKeywords = "topway ts9 dual bluetooth data service radio enable startup",
                onCheckedChanged = { isChecked ->
                    pendingNativeAaEnableBluetooth = isChecked
                    checkChanges()
                    updateSettingsList()
                }
            ))
        }

        // An action, not a switch: the wake's cost is a property of this unit's own Bluetooth
        // stack, which is measured rather than asked. What a user can do is ask for the
        // measurement again, which is the only way back for a unit condemned by one reading.
        items.add(SettingItem.SettingEntry(
            stableId = "nativeAaWakeRemeasure",
            nameResId = R.string.native_aa_wake_remeasure,
            helpResId = R.string.native_aa_wake_remeasure_help,
            value = getString(
                when (NativeAaWakeDamagePolicy.Verdict.of(settings.nativeAaWakeDamageVerdict)) {
                    NativeAaWakeDamagePolicy.Verdict.UNKNOWN -> R.string.native_aa_wake_verdict_unmeasured
                    NativeAaWakeDamagePolicy.Verdict.SAFE -> R.string.native_aa_wake_verdict_safe
                    NativeAaWakeDamagePolicy.Verdict.DESTRUCTIVE -> R.string.native_aa_wake_verdict_destructive
                }
            ),
            searchKeywords = "bluetooth wake poke hands-free handsfree link reset measure again",
            onClick = { _ ->
                MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
                    .setTitle(R.string.native_aa_wake_remeasure)
                    .setMessage(R.string.native_aa_wake_remeasure_confirm)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        settings.nativeAaWakeDamageVerdict = 0
                        settings.nativeAaRadioCycleVerdict = 0
                        settings.nativeAaWakeArmingsWithoutSession = 0
                        ToastUtils.showToast(
                            requireContext(),
                            R.string.native_aa_wake_remeasure_done,
                            Toast.LENGTH_LONG,
                            force = true
                        )
                        updateSettingsList()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        ))
    }
}

internal fun SettingsFragment.addBluetoothRouteRows(items: MutableList<SettingItem>) {
    val discovery = ZbtDiscovery.snapshot()
    val fyt = BluetoothHelper.fytModuleEvidence
    val hct = HctServiceObserver.available(requireContext())
    val current = ExternalBtTransportPolicy.choiceOf(pendingRouteSwitches())
    // Not on FYT module units, which have no ZLink daemon; the route refuses ZBT there.
    val zbtOffered = discovery.decision.available && fyt == null
    val choices = ExternalBtTransportPolicy.routeChoices(
        current,
        moduleDetected = ExternalBtTransportPolicy.externalModuleDetected(discovery, fyt, hct, ZjSocketProbe.answer()),
        zbtOffered = zbtOffered,
        zjOffered = ExternalBtTransportPolicy.showZjSocketToggle(
            discovery, fyt, ExternalBtPolicy.ZJ_SOCKET_PATHS.any { File(it).exists() }, false),
        blinkOffered = ExternalBtTransportPolicy.showBlinkToggle(fyt, false),
        esp32Supported = Esp32RelaySession.isSupported(),
    )
    // One option is no choice: below API 23 with no module there is only Automatic.
    if (choices.size > 1) items.add(SettingItem.SettingEntry(
        stableId = "bluetoothLink",
        nameResId = R.string.bt_link_title,
        value = routeChoiceLabel(current),
        descriptionResId = R.string.bt_link_summary,
        helpResId = routeChoiceHelp(current, discovery.decision.requiresIdentity || hct, fyt),
        searchKeywords = "route external bluetooth module zlink zbt zj socket fyt blink duduauto esp32 relay board android radio",
        onClick = { showRouteChoiceDialog(choices, current) }
    ))

    if (current == ExternalBtTransportPolicy.RouteChoice.ESP32) {
        val store = Esp32RelayStore(requireContext())
        items.add(SettingItem.SettingEntry(
            stableId = "Esp32Relay",
            nameResId = R.string.esp32_relay_settings_title,
            value = store.deviceName ?: store.deviceAddress ?: getString(R.string.esp32_relay_settings_summary),
            searchKeywords = "bluetooth relay board esp32 pair disconnect ble openhu",
            onClick = {
                // That page saves at once, so it must open on the relay this row chose.
                applyPendingEsp32Relay()
                try {
                    findNavController().navigate(R.id.action_settingsFragment_to_esp32RelaySettingsFragment)
                } catch (_: Exception) { }
            }
        ))
    }

    // Beside the choice, since its help says to run the test before choosing the module.
    if (zbtOffered || current == ExternalBtTransportPolicy.RouteChoice.ZBT) {
        items.add(SettingItem.SettingEntry(
            stableId = "zbtProbe",
            nameResId = R.string.zbt_probe_title,
            helpResId = R.string.zbt_probe_help,
            value = SettingsFragment.zbtProbeResult ?: getString(R.string.zbt_probe_idle),
            searchKeywords = "zbt zlink external bluetooth module probe test vendor daemon rfcomm",
            onClick = { _ -> confirmAndRunZbtProbe() }
        ))
    }
}

/** The route switches as this screen holds them, the relay's included. */
internal fun SettingsFragment.pendingRouteSwitches() = ExternalBtTransportPolicy.RouteSwitches(
    blink = pendingExternalBtBlinkTransport ?: settings.externalBtBlinkTransport,
    zjSocket = pendingExternalBtZjSocketTransport ?: settings.externalBtZjSocketTransport,
    zbt = pendingExternalBtZbtTransport ?: settings.externalBtZbtTransport,
    androidRadio = pendingNativeAaIgnoreExternalBt ?: settings.nativeAaIgnoreExternalBt,
    esp32 = Esp32RelaySession.isSupported() &&
        (pendingEsp32RelayEnabled ?: Esp32RelayStore(requireContext()).enabled),
)

internal fun SettingsFragment.routeChoiceLabel(choice: ExternalBtTransportPolicy.RouteChoice): String = getString(when (choice) {
    ExternalBtTransportPolicy.RouteChoice.AUTOMATIC -> R.string.bt_link_automatic
    ExternalBtTransportPolicy.RouteChoice.ANDROID_RADIO -> R.string.bt_link_this_unit
    ExternalBtTransportPolicy.RouteChoice.ZBT -> R.string.bt_link_zlink
    ExternalBtTransportPolicy.RouteChoice.ZJ_SOCKET -> R.string.bt_link_zj
    ExternalBtTransportPolicy.RouteChoice.BLINK -> R.string.bt_link_blink
    ExternalBtTransportPolicy.RouteChoice.ESP32 ->
        if (Esp32RelayStore(requireContext()).deviceAddress == null) R.string.bt_link_esp32_unpaired
        else R.string.bt_link_esp32
})

/** The (?) explains the choice in force, so each choice keeps its own warning. */
internal fun SettingsFragment.routeChoiceHelp(choice: ExternalBtTransportPolicy.RouteChoice, candidate: Boolean, fyt: String?): Int = when (choice) {
    ExternalBtTransportPolicy.RouteChoice.AUTOMATIC -> R.string.bt_link_help
    ExternalBtTransportPolicy.RouteChoice.ANDROID_RADIO ->
        if (candidate && fyt == null) R.string.native_aa_candidate_android_radio_description
        else R.string.native_aa_ignore_external_bt_description
    ExternalBtTransportPolicy.RouteChoice.ZBT ->
        if (ZbtDiscovery.snapshot().decision.requiresIdentity) R.string.external_bt_candidate_transport_description
        else R.string.external_bt_transport_description
    ExternalBtTransportPolicy.RouteChoice.ZJ_SOCKET -> R.string.external_bt_zj_socket_transport_description
    ExternalBtTransportPolicy.RouteChoice.BLINK -> R.string.external_bt_blink_transport_description
    ExternalBtTransportPolicy.RouteChoice.ESP32 -> R.string.esp32_relay_enabled_help
}

internal fun SettingsFragment.showRouteChoiceDialog(
    choices: List<ExternalBtTransportPolicy.RouteChoice>,
    current: ExternalBtTransportPolicy.RouteChoice,
) {
    val labels = choices.map { routeChoiceLabel(it) }.toTypedArray()
    MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(R.string.bt_link_title)
        .setSingleChoiceItems(labels, choices.indexOf(current).coerceAtLeast(0)) { dialog, which ->
            dialog.dismiss()
            setRouteChoice(choices[which])
        }
        .setNegativeButton(R.string.cancel, null)
        .show()
}

/** One choice, because only one route runs: every other switch goes off with it. */
internal fun SettingsFragment.setRouteChoice(choice: ExternalBtTransportPolicy.RouteChoice) {
    val next = ExternalBtTransportPolicy.switchesFor(choice)
    pendingExternalBtBlinkTransport = next.blink
    pendingExternalBtZjSocketTransport = next.zjSocket
    pendingExternalBtZbtTransport = next.zbt
    pendingNativeAaIgnoreExternalBt = next.androidRadio
    if (Esp32RelaySession.isSupported()) pendingEsp32RelayEnabled = next.esp32
    checkChanges()
    updateSettingsList()
}

/** Writes the relay's master switch the way its own page does. */
internal fun SettingsFragment.applyPendingEsp32Relay() {
    val on = pendingEsp32RelayEnabled ?: return
    pendingEsp32RelayEnabled = null
    val store = Esp32RelayStore(requireContext())
    if (on == store.enabled) return
    store.enabled = on
    if (!on) Esp32RelaySession.close()
    Esp32RelaySession.syncWatchdog(requireContext())
}

internal fun SettingsFragment.esp32RelayChangePending(): Boolean {
    val on = pendingEsp32RelayEnabled ?: return false
    return on != Esp32RelayStore(context ?: return false).enabled
}
