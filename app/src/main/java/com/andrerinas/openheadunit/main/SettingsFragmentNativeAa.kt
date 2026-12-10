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

/** Native wireless selection, compatibility dialogs and credentials preflight, moved out of SettingsFragment. */
internal fun SettingsFragment.handleNativeAaSelection() {
    // Retain the existing marker-specific explanation: the phone may be bonded to a chip
    // outside Android's paired-device list, so a generic compatibility dialog is insufficient.
    // Known external-module markers and firmware candidates both justify checking ZBT.
    // Candidates get the normal Android compatibility dialog if the bridge is unconfirmed;
    // only established external-module evidence can justify the module-specific refusal.
    val discovery = ZbtDiscovery.snapshot()
    val measurement = ZbtDiscovery.measurement(discovery.decision)
    val externalBtEvidence = measurement.decision.evidence
    if (externalBtEvidence != null) {
        // Unless there is a route to that chip, in which case the flat refusal below would be
        // wrong: either the user turned the transport on, or the daemon answered when asked.
        // The dial is a socket connect, so it never happens on this thread.
        // ZBT only counts off FYT module units, where the route can actually take it.
        val chosen = ((pendingExternalBtZbtTransport ?: settings.externalBtZbtTransport) &&
            BluetoothHelper.fytModuleEvidence == null) ||
            (pendingExternalBtBlinkTransport ?: settings.externalBtBlinkTransport) ||
            (pendingExternalBtZjSocketTransport ?: settings.externalBtZjSocketTransport)
        externalBtRouteJob?.cancel()
        externalBtRouteJob = viewLifecycleOwner.lifecycleScope.launch {
            val viaModule = if (chosen) true else if (BluetoothHelper.fytModuleEvidence != null) false else {
                discovery.reachable
                    ?: withContext(Dispatchers.IO) {
                        measurement.resolve(
                            cacheIdentityRefusal = false
                        )
                    }
            }
            if (!isAdded) return@launch
            if (measurement.fallsBackToAndroid && !viaModule) {
                showAndroidNativeAaCompatibility()
            } else showExternalBtNativeAaDialog(externalBtEvidence, viaModule)
        }
        return
    }
    showAndroidNativeAaCompatibility()
}

// Extracted from the no-external-marker branch of handleNativeAaSelection. An unconfirmed
// firmware candidate needs that same Android check and dialog, not the module refusal.
// Keep both callers on this implementation so their compatibility advice stays identical.
internal fun SettingsFragment.showAndroidNativeAaCompatibility() {
    if (NativeAaHandshakeManager.checkCompatibility(requireContext())) {
        MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
            .setTitle(R.string.supported_nativeaa)
            .setMessage(R.string.supported_nativeaa_desc)
            .setPositiveButton(android.R.string.ok) { dialog, _ ->
                acceptNativeAaMode()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    } else {
        MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
            .setTitle(R.string.not_supported_nativeaa)
            .setMessage(R.string.not_supported_nativeaa_desc)
            .setPositiveButton(android.R.string.ok) { dialog, _ ->
                acceptNativeAaMode()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}

/** The external-module dialog, once the route it should describe is known. */
internal fun SettingsFragment.showExternalBtNativeAaDialog(externalBtEvidence: String, viaModule: Boolean) {
    MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(if (viaModule) R.string.external_bt_module_nativeaa else R.string.external_bt_nativeaa)
        .setMessage(
            if (viaModule) getString(R.string.external_bt_module_nativeaa_desc, externalBtEvidence)
            else getString(R.string.external_bt_nativeaa_desc, externalBtEvidence)
        )
        // Selecting the mode is still allowed either way. With a route to the module it is a
        // real choice; without one the mode is stored but the route stays switched off at
        // connection time, so turning the transport on later needs no second visit here.
        .setPositiveButton(android.R.string.ok) { dialog, _ ->
            acceptNativeAaMode()
            dialog.dismiss()
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}

/**
 * Take the mode, then check whether this unit can actually run it.
 *
 * All three branches of [handleNativeAaSelection] end here. Selecting the mode is never blocked,
 * which is the behaviour those branches already had: they warn and let the user through, because
 * the app's own compatibility read is a prediction and the user's hardware is not.
 */
internal fun SettingsFragment.acceptNativeAaMode() {
    pendingWifiConnectionMode = WifiLauncherMode.NATIVE
    checkChanges()
    updateSettingsList()
    runCredentialsPreflight()
}

/**
 * Ask what this unit can tell a phone about its own network, and prompt for whatever it cannot.
 *
 * The reason this exists at the moment of *selection* rather than at connect time: every one of
 * these verdicts was already produced, correctly, during the handshake, and reported as a log
 * line and a toast over the projection screen. Users read neither, so the route gets reported as
 * broken while the two fields that would fix it sit unset a few rows below. Here the user is
 * already in Settings with a keyboard.
 *
 * Silent unless something is certain. See [NativeCredentialsPreflightPolicy].
 */
internal fun SettingsFragment.runCredentialsPreflight() {
    // The dialogs that reach here are not lifecycle-aware and are not dismissed with the view,
    // so this can be called after the view is gone — where viewLifecycleOwner throws rather
    // than returning null, before any isAdded check inside could help.
    val owner = view?.let { viewLifecycleOwner } ?: return
    val transport = pendingNativeTransport()
    val localHotspot = pendingHotspotSource() == LocalHotspotPolicy.Source.LOCAL_ONLY
    // One probe at a time. The transport control fires this on every change, and each run costs
    // up to ~1.5 s waiting on requestDeviceInfo plus an `ip link` subprocess — so toggling back
    // and forth would otherwise stack coroutines and show a dialog on top of a dialog.
    preflightJob?.cancel()
    preflightJob = owner.lifecycleScope.launch {
        val report = try {
            val probe = NativeCredentialsPreflight.probe(
                context = requireContext().applicationContext,
                transport = transport,
                // The pending values, not the saved ones: the user may have typed an override
                // in this session and not saved yet, and asking for it again would be absurd.
                manualSsid = pendingHotspotSsid.orEmpty(),
                manualPassword = pendingHotspotPassword.orEmpty(),
                // The value for the transport being probed: the two addresses are different
                // interfaces and one is never an answer for the other.
                staticBssid = if (transport == NativeTransport.WIFI_DIRECT) pendingStaticP2pBSSID
                else pendingStaticBSSID,
                hotspotInterface = pendingHotspotInterface.orEmpty(),
                localHotspot = localHotspot
            )
            NativeCredentialsPreflightPolicy.evaluate(transport, probe, localHotspot)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A pre-flight that fails is not a finding. Saying nothing is the same outcome the
            // user had before this existed.
            AppLog.w("SettingsFragment: the credentials pre-flight could not run: ${e.message}")
            return@launch
        }
        if (!isAdded || !report.hasFindings) return@launch

        AppLog.i("SettingsFragment: credentials pre-flight for $transport: ${report.verdicts}")
        showPreflightReport(report)
    }
}

/**
 * Names everything the probe is sure of, in one dialog, and offers the remedy for each.
 *
 * One dialog rather than a chain of them. Both findings can apply at once, and the entry dialogs
 * only call back when the user confirms - a cancelled one would leave a chained follow-up
 * unreachable, which is how the location advice would get lost on exactly the unit that needs
 * both.
 */
internal fun SettingsFragment.showPreflightReport(report: PreflightReport) {
    if (!isAdded) return
    val body = StringBuilder(getString(R.string.preflight_intro))
    report.mustEnter.forEach { body.append("\n\n\u2022 ").append(getString(labelFor(it))) }
    if (report.locationServicesOff) {
        body.append("\n\n\u2022 ").append(getString(R.string.preflight_item_location))
    }

    val builder = MaterialAlertDialogBuilder(requireContext(), R.style.DarkAlertDialog)
        .setTitle(R.string.preflight_title)
        .setMessage(body.toString())
        // Never blocking. The mode is already selected and stays selected: the user may know
        // something the probe does not, or may simply want to try it and see.
        .setNegativeButton(R.string.preflight_later, null)

    if (report.mustEnter.isNotEmpty()) {
        builder.setPositiveButton(R.string.preflight_enter_now) { dialog, _ ->
            dialog.dismiss()
            promptForField(report.mustEnter, 0)
        }
        if (report.locationServicesOff) {
            builder.setNeutralButton(R.string.preflight_open_location) { dialog, _ ->
                dialog.dismiss()
                openLocationSettings()
            }
        }
    } else {
        // Location is the only finding, so the toggle is the whole remedy and gets the main
        // button. Nothing here is worth typing by hand while it is off.
        builder.setPositiveButton(R.string.open_settings) { dialog, _ ->
            dialog.dismiss()
            openLocationSettings()
        }
    }
    builder.show()
}

internal fun SettingsFragment.labelFor(field: CredentialField): Int = when (field) {
    CredentialField.HOTSPOT_NAME -> R.string.preflight_item_hotspot_name
    CredentialField.HOTSPOT_PASSWORD -> R.string.preflight_item_hotspot_password
    CredentialField.BSSID -> R.string.preflight_item_bssid
}
