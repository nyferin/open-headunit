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

/** Launching the main activity and the boot-loop guard, moved out of AapService. */
/**
 * Launch MainActivity after boot using a cascading fallback chain designed
 * to work across stock AOSP head units, Xiaomi MIUI/HyperOS, Samsung One UI,
 * Huawei EMUI, OPPO ColorOS, and other OEM ROMs.
 *
 * Strategy order:
 * 1. Direct startActivity (Android < 10, or any device without background
 *    activity restrictions — works on most head units running AOSP)
 * 2. Overlay window trampoline (Android 10+): creates a zero-size invisible
 *    overlay giving the app a "visible" context. Bypasses MIUI, EMUI, ColorOS
 *    background start restrictions. Requires SYSTEM_ALERT_WINDOW.
 * 3. Full-screen intent notification (Android 10+): high-priority notification
 *    with fullScreenIntent. Works on stock Android 10-13 and Samsung. On
 *    Android 14+ needs USE_FULL_SCREEN_INTENT permission.
 * 4. Tap-to-open notification (last resort): user taps notification to open.
 */
/**
 * Launches MainActivity when reopenOnReconnection is enabled and no activity is currently
 * visible. Uses the same overlay trampoline technique as boot auto-start to bypass OEM
 * background activity start restrictions.
 */
internal fun AapService.launchMainActivityIfNeeded(source: String, defersToAndroid: Boolean = false) {
    val settings = App.provide(this).settings
    if (!settings.effectiveAutoStartOnUsb || !settings.reopenOnReconnection) return
    if (!AutoConnectHoldPolicy.raisesUi(SettingsActivity.isVisible, usbLauncherManager.cancelledByUser)) {
        AppLog.i("Reopen on reconnection: not raised over settings or after the status pill's X ($source)")
        return
    }
    // The attach activity raises the app once the user answers Android's chooser.
    if (defersToAndroid) {
        AppLog.i("Reopen on reconnection: not raised, Android owns the USB ask (its chooser or another app's default) ($source)")
        return
    }

    AppLog.i("Reopen on reconnection: launching MainActivity ($source)")
    launchMainActivityOnBoot()
}


internal fun AapService.launchDirectly() {
    try {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_LAUNCH_SOURCE, "Boot auto-start")
        }
        startActivity(launchIntent)
        AppLog.i("Boot auto-start: direct startActivity succeeded")
    } catch (e: Exception) {
        AppLog.e("Boot auto-start: direct startActivity failed: ${e.message}")
        launchViaFullScreenIntent()
    }
}

internal fun AapService.launchViaOverlayTrampoline(): Boolean {
    val launchIntent = Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        putExtra(MainActivity.EXTRA_LAUNCH_SOURCE, "Boot auto-start")
    }
    return launchViaOverlayTrampoline(launchIntent)
}

internal fun AapService.launchViaOverlayTrampoline(launchIntent: Intent, displayOptions: Bundle? = null): Boolean {
    val wm = getSystemService(android.content.Context.WINDOW_SERVICE) as WindowManager
    val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    else
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_SYSTEM_ALERT

    val params = WindowManager.LayoutParams(
        0, 0, overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    )
    val view = View(this)
    return try {
        wm.addView(view, params)
        startActivity(launchIntent, displayOptions)
        AppLog.i("Overlay trampoline: startActivity succeeded")
        true
    } catch (e: Exception) {
        AppLog.e("Overlay trampoline failed: ${e.message}")
        false
    } finally {
        try { wm.removeView(view) } catch (_: Exception) {}
    }
}

internal fun AapService.launchViaFullScreenIntent() {
    val launchIntent = Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        putExtra(MainActivity.EXTRA_LAUNCH_SOURCE, "Boot auto-start")
    }
    val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
    val fullScreenPi = PendingIntent.getActivity(this, 200, launchIntent, piFlags)

    val notification = NotificationCompat.Builder(this, App.bootStartChannel)
        .setSmallIcon(R.drawable.ic_stat_aa)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setContentTitle(getString(R.string.app_name))
        .setContentText(getString(R.string.notification_service_running))
        .setFullScreenIntent(fullScreenPi, true)
        .setContentIntent(fullScreenPi)
        .setAutoCancel(true)
        .build()

    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(AapService.BOOT_START_NOTIFICATION_ID, notification)

    // Dismiss the boot notification after a short delay
    serviceScope.launch {
        delay(5000)
        nm.cancel(AapService.BOOT_START_NOTIFICATION_ID)
    }
}

// -------------------------------------------------------------------------
// Boot-loop guard
// -------------------------------------------------------------------------

/**
 * Whether to skip wireless bring-up because starting it appears to be crashing the device, and
 * posts the notice explaining that if so.
 *
 * See [BootLoopPolicy]. The decision is taken from the strike count the receiver has already
 * written, so it needs nothing from the start intent and can run here in onCreate.
 */
internal fun AapService.applyBootLoopGuard(): Boolean {
    if (Settings.isWirelessPausedByBootLoop(this)) {
        AppLog.w("AapService: Wireless is still paused from an earlier boot loop. Open the app to re-enable it.")
        notifyBootLoopPause()
        return true
    }
    val strikes = Settings.getBootLoopStrikes(this)
    if (!BootLoopPolicy.shouldPauseWireless(strikes)) return false

    AppLog.w(
        "AapService: $strikes boot-started runs in a row ended before " +
            "${BootLoopPolicy.HEALTHY_RUN_MS / 1000}s. Pausing wireless bring-up — on some head units " +
            "the WiFi stack takes the whole system down when a phone joins, and auto-start then " +
            "repeats it forever."
    )
    Settings.setWirelessPausedByBootLoop(this, true)
    notifyBootLoopPause()
    return true
}

/**
 * Clears the strikes once this run has lasted long enough to count as healthy.
 *
 * Deliberately time-based rather than hung off a successful connection: on the head unit this
 * guard was written for, one cycle reached a complete projection session with audio playing and
 * the system died anyway, so a connection-based signal would reset the count every pass.
 */
internal fun AapService.scheduleBootLoopStrikeClear() {
    if (Settings.getBootLoopStrikes(this) == 0) return
    serviceScope.launch {
        delay(BootLoopPolicy.HEALTHY_RUN_MS)
        AppLog.i("AapService: This run has lasted ${BootLoopPolicy.HEALTHY_RUN_MS / 1000}s. Clearing the boot-loop strikes.")
        Settings.setBootLoopStrikes(this@scheduleBootLoopStrikeClear, 0)
    }
}

/**
 * Tells the user wireless was left off and what to do about it. Names the WiFi Direct join when
 * that is the configuration, because on the units this happens to, switching the Native AA
 * transport to the head unit's own hotspot avoids the P2P path altogether.
 */
internal fun AapService.notifyBootLoopPause() {
    val settings = App.provide(this).settings
    val onNativeWifiDirect = settings.wifiConnectionMode == WifiLauncherMode.NATIVE &&
        settings.nativeApStrategy == NativeStrategy.WIFI_DIRECT
    val text = getString(
        if (onNativeWifiDirect) R.string.boot_loop_paused_native_wifi_direct
        else R.string.boot_loop_paused_generic
    )

    val launchIntent = Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        putExtra(MainActivity.EXTRA_LAUNCH_SOURCE, "Boot-loop guard")
    }
    val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
    val pi = PendingIntent.getActivity(this, 201, launchIntent, piFlags)

    val notification = NotificationCompat.Builder(this, App.bootStartChannel)
        .setSmallIcon(R.drawable.ic_stat_aa)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentTitle(getString(R.string.boot_loop_paused_title))
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(pi)
        .setAutoCancel(true)
        .build()

    try {
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .notify(AapService.BOOT_LOOP_NOTIFICATION_ID, notification)
    } catch (e: Exception) {
        AppLog.w("AapService: Could not post the boot-loop notice: ${e.message}")
    }
}
