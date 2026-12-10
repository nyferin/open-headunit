package com.andrerinas.openheadunit.aap

import com.andrerinas.openheadunit.connection.wifi.scan.WifiScanControl
import com.andrerinas.openheadunit.connection.SettingsRestartRecovery
import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.SharedPreferences
import android.net.wifi.WifiManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkInfo
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.PermissionChecker
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.BuildConfig
import com.andrerinas.openheadunit.device.DeviceHackManager
import com.andrerinas.openheadunit.device.DeviceProfiles
import com.andrerinas.openheadunit.device.DeviceSpecificHeadUnitSettings
import com.andrerinas.openheadunit.app.AccPowerState
import com.andrerinas.openheadunit.app.ActivityLaunchPolicy
import com.andrerinas.openheadunit.app.BootCompleteReceiver
import com.andrerinas.openheadunit.app.BootLoopPolicy
import com.andrerinas.openheadunit.app.BootScreenPolicy
import com.andrerinas.openheadunit.app.BtAutoDisconnectArm
import com.andrerinas.openheadunit.app.BtAutoDisconnectPolicy
import com.andrerinas.openheadunit.app.ExternalPowerArm
import com.andrerinas.openheadunit.app.ExternalPowerDisconnectPolicy
import com.andrerinas.openheadunit.app.ExternalPowerStep
import com.andrerinas.openheadunit.app.ScreenOnlyOutcome
import com.andrerinas.openheadunit.app.WiredRearm
import com.andrerinas.openheadunit.app.ScreenOnRaise
import com.andrerinas.openheadunit.app.ScreenOnRaisePolicy
import com.andrerinas.openheadunit.app.BtAutoStartRearmPolicy
import com.andrerinas.openheadunit.app.ForegroundServiceTypePolicy
import com.andrerinas.openheadunit.app.WifiAutoStartReceiver
import com.andrerinas.openheadunit.connection.wifi.HotspotExitAction
import com.andrerinas.openheadunit.connection.wifi.UsbSessionQuiescePolicy
import com.andrerinas.openheadunit.connection.wifi.SettingsScreenPausePolicy
import com.andrerinas.openheadunit.connection.wifi.WirelessBringUpDeferralPolicy
import com.andrerinas.openheadunit.connection.wifi.WirelessSleepHold
import com.andrerinas.openheadunit.connection.wifi.UserExitHotspotPolicy
import com.andrerinas.openheadunit.main.MainActivity
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zbt.ZbtDaemonReachability
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zjsocket.ZjSocketProbe
import com.andrerinas.openheadunit.utils.AppLog
import com.andrerinas.openheadunit.utils.AppPermissions
import com.andrerinas.openheadunit.utils.BluetoothAddressSeedPolicy
import com.andrerinas.openheadunit.utils.CarLauncherManager
import com.andrerinas.openheadunit.utils.CarLink
import com.andrerinas.openheadunit.utils.BluetoothHelper
import com.andrerinas.openheadunit.utils.DisplayTargets
import com.andrerinas.openheadunit.utils.DummyVpnPolicy
import com.andrerinas.openheadunit.utils.ToastUtils
import com.andrerinas.openheadunit.aap.protocol.messages.NightModeEvent
import com.andrerinas.openheadunit.aap.protocol.proto.MediaPlayback
import com.andrerinas.openheadunit.decoder.audio.MicRecorder
import com.andrerinas.openheadunit.contract.KeyIntent
import com.andrerinas.openheadunit.input.KeyLearnPolicy
import com.andrerinas.openheadunit.input.KeyLearnSilentTrack
import com.andrerinas.openheadunit.input.ProjectionKeyPolicy
import com.andrerinas.openheadunit.connection.AutoConnectHoldPolicy
import com.andrerinas.openheadunit.connection.CommManager
import com.andrerinas.openheadunit.connection.carplaybox.AudioDecoderBoxSink
import com.andrerinas.openheadunit.connection.carplaybox.CarPlayBoxActivity
import com.andrerinas.openheadunit.connection.carplaybox.CarPlayBoxManager
import com.andrerinas.openheadunit.connection.carplaybox.MicRecorderBoxMic
import com.andrerinas.openheadunit.connection.carplaybox.VideoDecoderBoxSink
import com.andrerinas.openheadunit.connection.carplaynative.CarPlayNativeActivity
import com.andrerinas.openheadunit.connection.carplaynative.CarPlayNativeManager
import com.andrerinas.openheadunit.connection.carplaynative.CarPlayNativeScreenPolicy
import com.andrerinas.openheadunit.connection.carplaynative.CarPlayNativeWiring
import com.andrerinas.openheadunit.connection.ConnectionArbiter
import com.andrerinas.openheadunit.connection.ConnectionPriorityPolicy
import com.andrerinas.openheadunit.connection.ConnectionStage
import com.andrerinas.openheadunit.connection.ConnectionStageTracker
import com.andrerinas.openheadunit.connection.carkey.CarKeysManager
import com.andrerinas.openheadunit.connection.wifi.NetworkDiscovery
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.media.session.MediaButtonReceiver
import com.andrerinas.openheadunit.connection.usb.UsbDeviceCompat
import com.andrerinas.openheadunit.connection.usb.UsbLinkLossRecheckPolicy
import com.andrerinas.openheadunit.connection.usb.UsbReceiver
import com.andrerinas.openheadunit.location.GpsLocationService
import com.andrerinas.openheadunit.utils.LocaleHelper
import com.andrerinas.openheadunit.utils.LogExporter
import com.andrerinas.openheadunit.utils.NightModeManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.usb.UsbManager
import android.os.SystemClock
import com.andrerinas.openheadunit.contract.SessionStateIntent
import android.app.NotificationManager
import android.graphics.PixelFormat
import android.view.View
import android.view.WindowManager
import com.andrerinas.openheadunit.connection.self.SelfLauncherManager
import com.andrerinas.openheadunit.connection.self.SelfModeDisconnectPolicy
import com.andrerinas.openheadunit.connection.usb.UsbLauncherManager
import com.andrerinas.openheadunit.connection.usb.UsbPlugInPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.esp32.Esp32RelaySession
import com.andrerinas.openheadunit.connection.wifi.LinkLossTeardownPolicy
import com.andrerinas.openheadunit.connection.wifi.LinkLossTrigger
import com.andrerinas.openheadunit.connection.wifi.modes.helper.HelperStrategy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.ConnectByNameGate
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.LocalHotspotPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.NamedPhonePolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.ExternalBtTransportPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.ModuleRearmPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.NativeAaHandshakeManager
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.NativeStrategy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.ProjectionQrSnapshot
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.SessionEndGroupPolicy
import com.andrerinas.openheadunit.connection.wifi.direct.NativeGroupKeepPolicy
import com.andrerinas.openheadunit.utils.HotspotManager
import com.andrerinas.openheadunit.connection.wifi.WifiLauncherManager
import com.andrerinas.openheadunit.connection.wifi.WifiLauncherMode
import com.andrerinas.openheadunit.connection.wifi.WifiLauncherStopSequence
import com.andrerinas.openheadunit.connection.wifi.WifiJoinKickPolicy
import com.andrerinas.openheadunit.connection.wifi.direct.P2pIdentityRotationPolicy
import com.andrerinas.openheadunit.connection.wifi.direct.StationScanMonitor
import com.andrerinas.openheadunit.connection.wifi.direct.StationStandDown
import com.andrerinas.openheadunit.connection.wifi.modes.WifiLauncherHelper
import com.andrerinas.openheadunit.connection.wifi.modes.WifiLauncherManual
import com.andrerinas.openheadunit.connection.wifi.modes.WifiLauncherNative
import com.andrerinas.openheadunit.connection.wifi.server.WirelessServer
import com.andrerinas.openheadunit.main.BackgroundNotification
import com.andrerinas.openheadunit.main.SettingsActivity
import com.andrerinas.openheadunit.main.FloatingButtonManager
import com.andrerinas.openheadunit.utils.ScreenPower
import com.andrerinas.openheadunit.utils.Settings
import com.andrerinas.openheadunit.utils.VpnControl
import com.andrerinas.openheadunit.utils.protoUint32ToLong

/** Car mode and night mode sync, moved out of AapService. */
internal fun AapService.carModeOwnerPrefs() = getSharedPreferences(AapService.CAR_MODE_OWNER_PREFS, android.content.Context.MODE_PRIVATE)

/** Clears a Car Mode hold that a force-stop or crash left behind. It enables nothing: a session does that. */
internal fun AapService.setupCarMode() {
    val held = carModeOwnerPrefs().getBoolean(AapService.CAR_MODE_HELD_KEY, false)
    val action = CarModeSessionPolicy.atCreate(held)
    if (action == CarModeSessionPolicy.Action.NONE) {
        AppLog.i("AapService: Car mode untouched (service start)")
    } else {
        applyCarMode(action, "service start, stale hold")
    }
}

internal fun AapService.carPlayLiveNow(): Boolean = CarModeSessionPolicy.carPlaySecured(
    carPlayNativeManagerIfMade?.phase?.value,
    carPlayWirelessManagerIfMade?.phase?.value,
    if (carPlayBoxLazy.isInitialized()) carPlayBoxLazy.value.state.value else null,
)

/** Car Mode follows a live Android Auto session or a secured CarPlay session. */
internal fun AapService.syncCarMode(state: CommManager.ConnectionState) {
    val aaLive = state is CommManager.ConnectionState.HandshakeComplete ||
        state is CommManager.ConnectionState.TransportStarted
    stepCarMode(aaLive, carPlayLiveNow(), state is CommManager.ConnectionState.Disconnected)
}

internal fun AapService.syncCarModeFromCarPlay() {
    val state = commManager.connectionState.value
    val aaLive = state is CommManager.ConnectionState.HandshakeComplete ||
        state is CommManager.ConnectionState.TransportStarted
    val carPlayLive = carPlayLiveNow()
    stepCarMode(aaLive, carPlayLive, !carPlayLive)
}

internal fun AapService.stepCarMode(aaLive: Boolean, carPlayLive: Boolean, ended: Boolean) {
    val step = CarModeSessionPolicy.step(
        carModeState, aaLive, carPlayLive, ended, App.provide(this).settings.isCarLauncherActive
    )
    carModeState = step.state
    applyCarMode(step.action, if (step.action == CarModeSessionPolicy.Action.ENABLE) "session" else "session end")
}

internal fun AapService.watchCarModeSource(phase: kotlinx.coroutines.flow.Flow<*>) {
    serviceScope.launch { phase.collect { syncCarModeFromCarPlay() } }
}

internal fun AapService.applyCarMode(action: CarModeSessionPolicy.Action, why: String) {
    try {
        when (action) {
            CarModeSessionPolicy.Action.ENABLE -> {
                val mgr = uiModeManager ?: (getSystemService(android.content.Context.UI_MODE_SERVICE) as? UiModeManager) ?: return
                uiModeManager = mgr
                carModeOwnerPrefs().edit().putBoolean(AapService.CAR_MODE_HELD_KEY, true).commit()
                mgr.enableCarMode(0)
                AppLog.i("AapService: Car mode on ($why)")
            }
            CarModeSessionPolicy.Action.DISABLE -> {
                val mgr = uiModeManager ?: (getSystemService(android.content.Context.UI_MODE_SERVICE) as? UiModeManager)
                mgr?.disableCarMode(0)
                carModeOwnerPrefs().edit().putBoolean(AapService.CAR_MODE_HELD_KEY, false).commit()
                AppLog.i("AapService: Car mode off ($why)")
            }
            CarModeSessionPolicy.Action.SKIP_FOR_LAUNCHER ->
                AppLog.i("AapService: Car launcher is active, skipping enableCarMode to prevent 'Driving app running' notification")
            CarModeSessionPolicy.Action.NONE -> {}
        }
    } catch (e: Exception) {
        AppLog.w("AapService: Car mode $action failed: ${e.message}")
    }
}

/** Initialises [NightModeManager] and forwards night-mode changes to Android Auto via AAP. */
internal fun AapService.setupNightMode() {
    nightModeManager = NightModeManager(this, App.provide(this).settings) { isNight ->
        AppLog.i("NightMode update: $isNight")
        commManager.send(NightModeEvent(isNight))
        // Also notify local components (for AA monochrome filter)
        val intent = Intent(AapService.ACTION_NIGHT_MODE_CHANGED).apply {
            setPackage(packageName)
            putExtra("isNight", isNight)
        }
        sendBroadcast(intent)
    }
}
