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

/** Same lookup as the private one inside AapService, for the functions that live in this file. */
internal val AapService.commManager get() = App.provide(this).commManager

/** Bluetooth auto-disconnect and external-power teardown timers, moved out of AapService. */
internal fun AapService.armBtAutoDisconnect(mac: String) {
    if (!isSessionUp()) {
        // Deliberately not a stand-down of the wireless stack. Native AA's wake poke holds a
        // socket to the phone and closes it every cycle while it waits, which raises exactly
        // this event; standing down here would silence the poke while the phone is answering.
        AppLog.i("AapService: Bluetooth auto-disconnect: $mac went away, but nothing is projecting; leaving the connection stack alone.")
        return
    }
    val delayMs = BtAutoDisconnectPolicy.graceDelayMs(App.provide(this).settings.autoDisconnectBtDelaySeconds)
    btAutoDisconnectJobs.remove(mac)?.cancel()
    AppLog.i("AapService: Bluetooth auto-disconnect: $mac went away; ending the session in ${delayMs}ms unless it comes back.")
    btAutoDisconnectJobs[mac] = serviceScope.launch {
        delay(delayMs)
        btAutoDisconnectJobs.remove(mac)
        fireBtAutoDisconnect(mac)
    }
}

internal fun AapService.fireBtAutoDisconnect(mac: String) {
    val sessionUp = isSessionUp()
    val ownCloseMs = (wifiLauncherManager.active as? WifiLauncherNative)?.handshakeManager?.msSinceOwnSocketClose(mac)
    // The device coming back cancels the job on this same thread, so a job that runs never
    // saw it return; the parameter exists so the rule is complete where it is tested.
    if (!BtAutoDisconnectPolicy.shouldEndSession(sessionUp, deviceCameBack = false, msSinceOwnSocketClose = ownCloseMs)) {
        AppLog.i("AapService: Bluetooth auto-disconnect: not ending the session for $mac (up=$sessionUp, ownCloseMs=$ownCloseMs).")
        return
    }
    AppLog.i("AapService: Bluetooth auto-disconnect: $mac stayed away; ending the session the way the Exit button does.")
    pendingStandDown = wifiLauncherManager.cleanupTicket()
    pendingStandDownLabel = "Bluetooth auto-disconnect"
    commManager.disconnect(sendByeBye = true, isUserExit = true)
}

internal fun AapService.armExternalPowerDisconnect() {
    val settings = App.provide(this).settings
    val sessionUp = isSessionUp()
    when (ExternalPowerDisconnectPolicy.onPowerEvent(settings.externalPowerDisconnect, connected = false, sessionUp,
        settings.externalPowerScreenOff)) {
        ExternalPowerArm.IGNORE, ExternalPowerArm.CANCEL -> {}
        ExternalPowerArm.NOTHING_PROJECTING -> {
            // Not a stand-down, for the reason armBtAutoDisconnect gives.
            AppLog.i("AapService: external-power disconnect: power lost, but nothing is projecting; leaving the connection stack alone.")
        }
        ExternalPowerArm.ARM -> {
            val delayMs = ExternalPowerDisconnectPolicy.delayMs(settings.externalPowerDisconnectDelaySeconds)
            AppLog.i("AapService: external-power disconnect: power lost; ending the session in ${delayMs}ms unless it comes back.")
            startExternalPowerTimer(delayMs, screenOnly = false)
        }
        ExternalPowerArm.ARM_SCREEN_ONLY -> {
            val delayMs = ExternalPowerDisconnectPolicy.delayMs(settings.externalPowerDisconnectDelaySeconds)
            AppLog.i("AapService: external-power disconnect: power lost with nothing projecting; turning the screen off in ${delayMs}ms unless it comes back.")
            startExternalPowerTimer(delayMs, screenOnly = true)
        }
    }
}

internal fun AapService.startExternalPowerTimer(delayMs: Long, screenOnly: Boolean) {
    externalPowerJob?.cancel()
    externalPowerJob = serviceScope.launch {
        // A delay counts uptime, which stops while the SoC sleeps on battery: hold the CPU
        // for the wait, and step against elapsedRealtime so a missed sleep fires on waking.
        val hold = holdCpuFor(delayMs + AapService.EXTERNAL_POWER_HOLD_MARGIN_MS)
        try {
            val deadline = SystemClock.elapsedRealtime() + delayMs
            while (App.provide(this@startExternalPowerTimer).settings.externalPowerDisconnect) {
                val left = deadline - SystemClock.elapsedRealtime()
                if (left <= 0) break
                delay(minOf(left, AapService.EXTERNAL_POWER_STEP_MS))
            }
            externalPowerJob = null
            if (screenOnly) fireExternalPowerScreenOnly() else fireExternalPowerDisconnect()
        } finally {
            if (hold?.isHeld == true) hold.release()
        }
    }
}

/** A session up, or a Native AA handshake in flight or settling, which a dark screen would strand. */
internal fun AapService.isSessionUpOrForming(): Boolean {
    val handshake = (wifiLauncherManager.active as? WifiLauncherNative)?.handshakeManager
    return isSessionUp() || handshake?.isHandshakeInFlight() == true || handshake?.isHandoffSettling() == true
}

internal fun AapService.fireExternalPowerScreenOnly() {
    val settings = App.provide(this).settings
    val grantHeld = ScreenPower.hasLockGrant(this)
    val outcome = ExternalPowerDisconnectPolicy.screenOnlyOutcome(
        settings.externalPowerDisconnect, settings.externalPowerScreenOff, grantHeld,
        isSessionUpOrForming(), chargerBack = isExternalPowerPresent()
    )
    when (outcome) {
        ScreenOnlyOutcome.SKIP_POWER_BACK, ScreenOnlyOutcome.SKIP_DISABLED -> {}
        ScreenOnlyOutcome.SKIP_SESSION ->
            AppLog.i("AapService: external-power disconnect: a session is up or forming; leaving the screen on.")
        ScreenOnlyOutcome.NO_GRANT ->
            AppLog.w("AapService: external-power disconnect: screen not turned off, no device admin grant")
        ScreenOnlyOutcome.SCREEN_OFF -> {
            AppLog.i("AapService: external-power disconnect: power stayed away with nothing projecting; turning the screen off.")
            externalPowerTurnedScreenOff = ScreenPower.turnOff(this)
            AppLog.i("AapService: external-power disconnect: screen off " +
                if (externalPowerTurnedScreenOff) "done." else "refused by the system.")
        }
    }
}

internal fun AapService.fireExternalPowerDisconnect() {
    val settings = App.provide(this).settings
    val sessionUp = isSessionUp()
    val enabled = settings.externalPowerDisconnect
    // A missed POWER_CONNECTED would leave the timer running; the plug state is the backstop.
    val chargerBack = isExternalPowerPresent()
    if (!ExternalPowerDisconnectPolicy.shouldEndSession(enabled, sessionUp, chargerBack)) {
        AppLog.i("AapService: external-power disconnect: not ending the session (enabled=$enabled, up=$sessionUp, powerBack=$chargerBack).")
        // The session is gone inside the wait: the screen still follows the charger.
        if (enabled && !sessionUp && !chargerBack) fireExternalPowerScreenOnly()
        return
    }
    val grantHeld = ScreenPower.hasLockGrant(this)
    val plan = ExternalPowerDisconnectPolicy.planAfterEnd(settings.externalPowerScreenOff, grantHeld)
    if (settings.externalPowerScreenOff && ExternalPowerStep.SCREEN_OFF !in plan) {
        AppLog.w("AapService: external-power disconnect: screen not turned off, no device admin grant")
    }
    externalPowerEndedWireless = commManager.isWirelessSession
    screenOffAfterStandDown = ExternalPowerStep.SCREEN_OFF in plan
    pendingStandDown = wifiLauncherManager.cleanupTicket()
    pendingStandDownLabel = AapService.EXTERNAL_POWER_STAND_DOWN
    externalPowerReturnOwed = true
    val generation = synchronized(externalPowerLock) {
        externalPowerEnding = true
        externalPowerBackWhileEnding = false
        externalPowerEndReached = false
        ++externalPowerEndGeneration
    }
    AppLog.i("AapService: external-power disconnect: power stayed away; ending the session the way the Exit button does.")
    commManager.disconnect(sendByeBye = true, isUserExit = true)
    // A conflated state flow can skip this end's onDisconnected; without a bound the flags outlive it.
    serviceScope.launch {
        delay(ExternalPowerDisconnectPolicy.END_REACH_BOUND_MS)
        dropExternalPowerEndIfUnreached(generation)
    }
}

internal fun AapService.dropExternalPowerEndIfUnreached(generation: Int) {
    val dropped = synchronized(externalPowerLock) {
        ExternalPowerDisconnectPolicy.dropsUnreachedEnd(
            externalPowerEnding, externalPowerEndReached, generation == externalPowerEndGeneration
        ).also { if (it && pendingStandDownLabel == AapService.EXTERNAL_POWER_STAND_DOWN) {
            pendingStandDownLabel = null
            pendingStandDown = null
        } }
    }
    if (!dropped) return
    AppLog.w("AapService: external-power disconnect: the session end never reached the stand-down in " +
        "${ExternalPowerDisconnectPolicy.END_REACH_BOUND_MS}ms; dropping it.")
    screenOffAfterStandDown = false
    externalPowerReturnOwed = false
    finishExternalPowerEnd()
}

/** A partial wake lock with a timeout, or null when the system refuses one. */
internal fun AapService.holdCpuFor(ms: Long): PowerManager.WakeLock? = try {
    (getSystemService(Context.POWER_SERVICE) as PowerManager)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OpenHeadunit::ExternalPowerDisconnect")
        .apply { setReferenceCounted(false); acquire(ms) }
} catch (e: Exception) {
    AppLog.w("AapService: external-power disconnect: could not hold the CPU awake for the timer: ${e.message}")
    null
}

internal fun AapService.onExternalPowerBack() {
    val enabled = App.provide(this).settings.externalPowerDisconnect
    if (ExternalPowerDisconnectPolicy.onPowerEvent(enabled, connected = true, sessionUp = isSessionUp(),
            screenRow = false) ==
        ExternalPowerArm.CANCEL && externalPowerJob?.also { it.cancel() } != null) {
        externalPowerJob = null
        AppLog.i("AapService: external-power disconnect: power is back; the pending disconnect is cancelled.")
    }
    val waits = synchronized(externalPowerLock) {
        ExternalPowerDisconnectPolicy.returnWaitsForEnd(externalPowerReturnOwed, externalPowerEnding)
            .also { if (it) externalPowerBackWhileEnding = true }
    }
    if (waits) {
        AppLog.i("AapService: external-power disconnect: power is back while the session is still ending; the return runs once it has ended.")
        return
    }
    val plan = ExternalPowerDisconnectPolicy.planOnReturn(externalPowerReturnOwed, externalPowerTurnedScreenOff)
    externalPowerReturnOwed = false
    externalPowerTurnedScreenOff = false
    for (step in plan) when (step) {
        ExternalPowerStep.SCREEN_ON -> turnScreenOn("external power back")
        ExternalPowerStep.REARM -> {
            userExitedAA = false
            userExitCooldownUntil = 0L
            if (externalPowerEndedWireless) {
                AppLog.i("AapService: external-power disconnect: power is back; re-arming the wireless bring-up.")
                startWirelessForSettings()
            } else {
                AppLog.i("AapService: external-power disconnect: power is back; checking USB again.")
                usbLauncherManager.checkOnRequest(userRequested = true)
                if (wiredRearmOwedToPowerBack) launchWiredSessionRearm()
            }
            wiredRearmOwedToPowerBack = false
        }
        else -> {}
    }
}

/** True when the sticky battery broadcast says a charger is plugged in; false when unreadable. */
internal fun AapService.isExternalPowerPresent(): Boolean = try {
    val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
} catch (e: Exception) {
    AppLog.w("AapService: external-power disconnect: could not read the plug state: ${e.message}")
    false
}

/** Ends the external-power stand-down, and runs a power return that arrived while it ran. */
internal fun AapService.finishExternalPowerEnd() {
    val back = synchronized(externalPowerLock) {
        externalPowerEnding = false
        externalPowerBackWhileEnding.also { externalPowerBackWhileEnding = false }
    }
    if (back) serviceScope.launch(Dispatchers.Main) { onExternalPowerBack() }
}

/** Lights the panel by a wake lock and raises a screen where the panel or a keyguard needs one. */
internal fun AapService.turnScreenOn(source: String) {
    // Read the panel before the wake lock lights it, or every request reads lit and raises nothing.
    val keyguard = ScreenPower.isKeyguardLocked(this)
    val raise = ScreenOnRaisePolicy.decide(
        Build.VERSION.SDK_INT, ScreenPower.isInteractive(this), keyguard, commManager.isConnected
    )
    ScreenPower.wakeBriefly(this)
    val intent = when (raise) {
        ScreenOnRaise.NONE -> {
            AppLog.i("AapService: turning the screen on ($source) by wake lock")
            return
        }
        ScreenOnRaise.HOME -> Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_TURN_SCREEN_ON, true)
        }
        ScreenOnRaise.PROJECTION -> AapProjectionActivity.intent(this).apply {
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            putExtra(AapProjectionActivity.EXTRA_TURN_SCREEN_ON, true)
        }
    }
    val strategy = ActivityLaunchPolicy.chooseLaunchStrategy(
        Build.VERSION.SDK_INT, AppPermissions.isOverlayGranted(this), App.hasStartedActivity
    )
    val screen = if (raise == ScreenOnRaise.PROJECTION) "the projection" else "the home screen"
    AppLog.i("AapService: turning the screen on ($source) by wake lock and $screen by $strategy (keyguard=$keyguard)")
    when (strategy) {
        ActivityLaunchPolicy.LaunchStrategy.DIRECT ->
            try { startActivity(intent) } catch (e: Exception) { AppLog.e("AapService: screen-on launch failed: ${e.message}") }
        ActivityLaunchPolicy.LaunchStrategy.OVERLAY ->
            if (!launchViaOverlayTrampoline(intent)) {
                try { startActivity(intent) } catch (e: Exception) { AppLog.e("AapService: screen-on launch failed: ${e.message}") }
            }
        ActivityLaunchPolicy.LaunchStrategy.NOTIFICATION -> launchProjectionViaNotification(intent)
    }
}

internal fun AapService.cancelAllBtAutoDisconnects() {
    btAutoDisconnectJobs.values.forEach { it.cancel() }
    btAutoDisconnectJobs.clear()
}
