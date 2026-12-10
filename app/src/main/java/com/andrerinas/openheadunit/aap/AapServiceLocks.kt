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

/** Wi-Fi lock, dummy VPN and boot wake-lock helpers, moved out of AapService. */
internal fun AapService.wifiLockHeldForMs(): Long? =
    wifiLockAcquiredAtMs.takeIf { it != 0L }?.let { SystemClock.elapsedRealtime() - it }

internal fun AapService.acquireWifiLock() {
    val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    if (wifiLock == null) {
        wifiLock = wifiManager.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "HeadunitRevived:Connection")
    }
    if (wifiLock?.isHeld == false) {
        wifiLock?.acquire()
        wifiLockAcquiredAtMs = SystemClock.elapsedRealtime()
        AppLog.i("WifiLock acquired (HIGH_PERF)")
    }
    // LOW_LATENCY disables radio power-save batching while projection is visible. Retain
    // HIGH_PERF as well: Android uses it when the screen is off or the app is backgrounded.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        try {
            if (lowLatencyWifiLock == null) {
                lowLatencyWifiLock = wifiManager.createWifiLock(
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "OpenHeadunit:LowLatency"
                ).apply { setReferenceCounted(false) }
            }
            if (lowLatencyWifiLock?.isHeld == false) {
                lowLatencyWifiLock?.acquire()
                AppLog.i("WifiLock acquired (LOW_LATENCY, active when foreground and screen on)")
            }
        } catch (e: RuntimeException) {
            AppLog.w("Low-latency WiFi lock unavailable; keeping HIGH_PERF: ${e.message}")
        }
    }
}

internal fun AapService.releaseWifiLock() {
    if (lowLatencyWifiLock?.isHeld == true) {
        lowLatencyWifiLock?.release()
        AppLog.i("Low-latency WifiLock released")
    }
    if (wifiLock?.isHeld == true) {
        wifiLock?.release()
        wifiLockAcquiredAtMs = 0L
        AppLog.i("WifiLock released")
    }
}

/**
 * Brings the dummy VPN up and records who it is for.
 *
 * [VpnControl.isPrepared] is a *query*, not a prompt: it is true once this app is the prepared
 * VPN app, which is the state the settings toggle left behind after its one consent dialog.
 * False means consent was never given, was revoked, or another VPN app has taken the slot, and
 * a Service can resolve none of those. On the Play Store flavor it is always false.
 */
internal fun AapService.startDummyVpn(owner: DummyVpnPolicy.Owner) {
    if (!VpnControl.isPrepared(this)) {
        AppLog.w(
            "AapService: the dummy VPN was wanted (owner=$owner) but this app is not the " +
                "prepared VPN app - consent was never given, was withdrawn, or another VPN " +
                "app holds the slot. Re-arm it in Settings > Advanced under Android Auto mode."
        )
        return
    }
    VpnControl.startVpn(this, excludeSelf = owner == DummyVpnPolicy.Owner.SESSION)
    dummyVpnOwner = owner
    AppLog.i(
        "AapService: dummy VPN requested (owner=$owner). While it is up, other apps on this " +
            "unit have no IPv4."
    )
}

/**
 * Takes the dummy VPN down, but only for a teardown that owns it - see [DummyVpnPolicy].
 */
internal fun AapService.stopDummyVpn(reason: DummyVpnPolicy.Reason) {
    val owner = dummyVpnOwner
    if (!DummyVpnPolicy.shouldStop(owner, reason)) return
    AppLog.i("AapService: releasing the dummy VPN (owner=$owner, reason=$reason)")
    VpnControl.stopVpn(this)
    dummyVpnOwner = null
    selfLauncherManager.stopDummyVpnWatchdog()
}

/**
 * Brings the dummy VPN up for an ordinary Native AA session when the user asked for it.
 *
 * The mode test is not redundant with the setting: the toggle only renders inside the Native
 * AA block, so a user who turns it on and then switches connection mode keeps a preference
 * they can no longer see. Without this, that preference would put a blackholing tun on a USB
 * session.
 */
internal fun AapService.maybeStartSessionDummyVpn() {
    selfLauncherManager.stopDummyVpnWatchdog()

    val available = VpnControl.isVpnAvailable() &&
        DummyVpnPolicy.supportsSessionVpn(Build.VERSION.SDK_INT)
    val wanted = DummyVpnPolicy.shouldStartForSession(
        keepDuringSession = App.provide(this).settings.keepDummyVpnDuringSession,
        // The same value the settings list gates the toggle on, so what a user can see and
        // what runs cannot drift. activeWifiMode is deliberately not used: stopWirelessServer()
        // resets it to -1, and a session that outlives one of those would go unprotected.
        nativeWirelessSession = commManager.isWirelessSession &&
            App.provide(this).settings.wifiConnectionMode == WifiLauncherMode.NATIVE,
        currentOwner = dummyVpnOwner,
        selfMode = selfLauncherManager.isActive,
        vpnAvailable = available,
        // Short-circuited on purpose: the Play Store flavor must not reach a prepare() call
        // at all, and the stub would answer false anyway.
        alreadyPrepared = available && VpnControl.isPrepared(this),
    )
    if (wanted) startDummyVpn(DummyVpnPolicy.Owner.SESSION)
}


internal fun AapService.releaseBootWakeLock() {
    if (bootWakeLock?.isHeld == true) {
        bootWakeLock?.release()
        AppLog.i("Boot WakeLock released")
    }
    bootWakeLock = null
}
