package com.andrerinas.openheadunit.connection.wifi.modes.nativeaa

import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.app.BtAutoDisconnectPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.hct.HctWppOwner
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.hct.HctProjectionStage
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.hct.HctOpening
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.hct.HctServiceObserver
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.hct.HctWakePolicy
import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.andrerinas.openheadunit.connection.wifi.direct.GroupIdentityStability
import com.andrerinas.openheadunit.connection.wifi.direct.GroupIdentityStabilityPolicy
import com.andrerinas.openheadunit.connection.wifi.direct.P2pIdentityRotationPolicy
import com.andrerinas.openheadunit.connection.wifi.direct.StoredP2pIdentity
import com.andrerinas.openheadunit.aap.AapService
import com.andrerinas.openheadunit.connection.wifi.direct.WifiBandCapability
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zjsocket.ZjSocketCarrier
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zjsocket.ZjSocketPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zjsocket.ZjSocketProbe
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zbt.ZbtDiscovery
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zbt.ZbtDiscoveryPolicy
import com.andrerinas.openheadunit.utils.BluetoothAddressSeedPolicy
import com.andrerinas.openheadunit.utils.BluetoothHelper
import com.andrerinas.openheadunit.utils.bluetooth.BluetoothPeerDiscovery
import com.andrerinas.openheadunit.aap.protocol.proto.Wireless
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.esp32.Esp32RelaySession
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.esp32.Esp32RelayStore
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.esp32.Esp32RelayCarrier
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.blink.BlinkAaCarrier
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.blink.BlinkAutoSerialChannel
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.blink.BlinkRefusal
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.blink.StockCarLink
import com.andrerinas.openheadunit.utils.ToastUtils
import android.widget.Toast
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zbt.ZbtAaCarrier
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zbt.ZbtAttemptPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.zbt.ZbtRetransmitPolicy
import com.andrerinas.openheadunit.utils.AppLog
import com.andrerinas.openheadunit.utils.ConnectionIssue
import com.andrerinas.openheadunit.utils.ConnectionIssues
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import android.os.Build
import android.os.SystemClock
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.connection.ConnectionArbiter
import com.andrerinas.openheadunit.connection.ConnectionPriorityPolicy
import com.andrerinas.openheadunit.connection.CommManager
import com.andrerinas.openheadunit.decoder.audio.CallState
import com.andrerinas.openheadunit.decoder.audio.MicRecorder
import com.andrerinas.openheadunit.connection.ConnectionStage
import com.andrerinas.openheadunit.connection.ConnectionStageTracker
import com.andrerinas.openheadunit.connection.wifi.modes.WifiLauncherNative
import com.andrerinas.openheadunit.utils.Settings
import com.andrerinas.openheadunit.utils.ExternalBtPolicy
import com.andrerinas.openheadunit.utils.SystemProperties
import java.io.DataInputStream
import java.io.OutputStream
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicStampedReference

/** Driver selection and refusal-gate state, moved out of NativeAaHandshakeManager. */
/** Forgets the chosen driver and everything its wake learned. */
internal fun NativeAaHandshakeManager.clearChosenDriver() {
    pendingSelectionTargetMac = null
    selectionTargetSetAt = 0L
    chosenExplicit = false
    chosenFromPlan = false
    chosenWakeAnswered = false
    chosenWakeUnanswered = false
    clearRefusingPick()
}

/**
 * Drops the refusing pick and moves the stamp. With [onlyMac] it drops only that phone's, and
 * moves the stamp when none stands, so a round that read the empty field cannot write it back.
 */
internal fun NativeAaHandshakeManager.clearRefusingPick(onlyMac: String? = null) {
    val stamp = IntArray(1)
    while (true) {
        val pick = refusingPick.get(stamp)
        if (onlyMac != null && pick != null && !pick.mac.equals(onlyMac, ignoreCase = true)) return
        if (refusingPick.compareAndSet(pick, null, stamp[0], stamp[0] + 1)) return
    }
}

/** Past its hour a refusing pick is an ordinary phone again. */
internal fun NativeAaHandshakeManager.dropExpiredRefusingPick() {
    val stamp = IntArray(1)
    val pick = refusingPick.get(stamp) ?: return
    if (HandsFreeRefusalPolicy.keepsAsking(pick.firstRefusalAtMs, SystemClock.elapsedRealtime())) return
    if (refusingPick.compareAndSet(pick, null, stamp[0], stamp[0] + 1)) {
        AppLog.i("NativeAA: ${deviceLabel(pick.mac)} refused the hands-free link for an hour, so the wake plan asks it like any phone again.")
    }
}

/** Writes [change] of the refusing pick unless it was cleared since [stamp] was read. Returns false when it was. */
internal inline fun NativeAaHandshakeManager.changeRefusingPick(
    stamp: Int,
    change: (HandsFreeRefusalPolicy.RefusingPick?) -> HandsFreeRefusalPolicy.RefusingPick?
): Boolean {
    val now = IntArray(1)
    while (true) {
        val pick = refusingPick.get(now)
        if (now[0] != stamp) return false
        if (refusingPick.compareAndSet(pick, change(pick), stamp, stamp)) return true
    }
}

/**
 * Targets a specific driver device, ending the prompt window and waking only that device.
 */
internal fun NativeAaHandshakeManager.selectDriver(mac: String, explicit: Boolean, fromPlan: Boolean = false) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        (moduleCarrier as? HctWppOwner.Client)?.let { carrier ->
            val accepted = carrier.requestWakeFor(mac, allowReplacePending = explicit) {
                commitDriverSelection(mac, explicit, fromPlan)
                wakeStoodDown = false
                sessionEndedAt = 0L
                resetHandshakeBackoff()
                resetJoinRefusals()
            }
            if (!accepted) {
                // Resolved UI selections close the picker even when the target is held.
                // On success its hold is released inside the admission transaction; doing
                // that earlier would let incoming AA reserve opening against the old target.
                clearSelectionPrompt()
                ToastUtils.showToast(context, context.getString(R.string.hct_aa_selection_pending),
                    Toast.LENGTH_LONG, force = true)
            }
            return
        }
    }
    commitDriverSelection(mac, explicit, fromPlan)
    manualPoke(mac)
}

internal fun NativeAaHandshakeManager.commitDriverSelection(mac: String, explicit: Boolean, fromPlan: Boolean) {
    AppLog.i("NativeAA: Driver selected: $mac (${if (explicit) "explicit" else "automatic"} pick)")
    clearSelectionPrompt()
    isSelectionCanceled = false
    selectionCanceledAt = 0L
    pendingSelectionTargetMac = mac
    selectionTargetSetAt = SystemClock.elapsedRealtime()
    chosenExplicit = explicit
    chosenFromPlan = fromPlan
    chosenWakeAnswered = false
    chosenWakeUnanswered = false
    clearRefusingPick()
    // Heads the learned phones on this unit's own radio, so the next loop pass starts with it.
    if (explicit && moduleCarrier == null) {
        if (WakePlanPolicy.learnsExplicitPick(unpinnedVerdict(mac), fromPlan)) {
            settings.nativeLearnedPhones = WakePlanPolicy.movedToFront(settings.nativeLearnedPhones, mac)
        } else if (fromPlan) {
            AppLog.i("NativeAA: ${deviceLabel(mac)} is not learned before a session: the driver did not pick it in the selector.")
        } else {
            AppLog.i("NativeAA: ${deviceLabel(mac)} is not learned: its records do not say phone.")
        }
    }
    // The switch-away stamps survive the pick: choosing a driver does not authorize
    // the phone just left to reconnect immediately.
    clearGateRefusals()
}

/**
 * The user asked to hand the session to a different phone.
 *
 * [previousMac] is the one projecting now. Ending the session reopens the Android Auto
 * listeners, so without this it simply reconnects before the driver has picked anybody.
 */
internal fun NativeAaHandshakeManager.beginDriverSwitch(previousMac: String) {
    if (previousMac.isEmpty()) return
    AppLog.i("NativeAA: a driver switch is starting, so $previousMac is not let straight back in.")
    switchedAwayFromMac = previousMac
    driverSwitchStartedAt = SystemClock.elapsedRealtime()
    clearChosenDriver()
    clearGateRefusals()
    clearListHold()
}

/**
 * The driver prompt is on screen. Holds the automated poke off, but only for a bounded window:
 * see [NativeDriverSelectionPolicy.promptDeferralMs].
 */
internal fun NativeAaHandshakeManager.onSelectionPromptShown() {
    isSelectionPromptActive = true
    selectionPromptShownAt = SystemClock.elapsedRealtime()
    isSelectionCanceled = false
    selectionCanceledAt = 0L
    promptHoldLogged = false
}

/**
 * The prompt left the screen without a choice. Backgrounding the app dismisses the dialog
 * without cancelling it, and that used to leave the accept gate shut on every phone.
 */
internal fun NativeAaHandshakeManager.onSelectionPromptDismissed() {
    if (!isSelectionPromptActive) return
    AppLog.i("NativeAA: the driver prompt is gone without a choice — the accept gate is open again.")
    clearSelectionPrompt()
}

/**
 * A phone arriving over Bluetooth is a driver asking for a session, so a cancel from an earlier
 * prompt does not outlive it.
 */
internal fun NativeAaHandshakeManager.clearSelectionCancel() {
    if (!isSelectionCanceled) return
    AppLog.i("NativeAA: a phone arrived over Bluetooth — the cancelled prompt no longer stands.")
    isSelectionCanceled = false
    selectionCanceledAt = 0L
}

internal fun NativeAaHandshakeManager.clearSelectionPrompt() {
    isSelectionPromptActive = false
    selectionPromptShownAt = 0L
}

/** Every driver-selection flag, back to how start() found them. */
internal fun NativeAaHandshakeManager.resetSelectionState() {
    clearSelectionPrompt()
    isSelectionCanceled = false
    selectionCanceledAt = 0L
    clearChosenDriver()
    clearDriverSwitch()
    clearGateRefusals()
    clearListHold()
    planRefusals.clear()
}

/** Forgets the dials and the hold of the Phones list, so the next arming starts clean. */
internal fun NativeAaHandshakeManager.clearListHold() {
    listDialSeenAt.clear()
    listHold.set(NativeDriverSelectionPolicy.ListHoldState())
}

/** The switch is over, however it ended. */
internal fun NativeAaHandshakeManager.clearDriverSwitch() {
    switchedAwayFromMac = null
    driverSwitchStartedAt = 0L
}

/**
 * Refuse a phone at the accept gate: the first attempt of each is logged, the rest counted and
 * restated once a minute.
 *
 * A refused phone retries RFCOMM every 150 ms or so, which wrote 602 identical lines into one
 * 2.5 minute window on the rig.
 */
internal fun NativeAaHandshakeManager.refuseAtGate(remoteAddress: String, message: String): Boolean {
    gateRefusalCount++
    val now = SystemClock.elapsedRealtime()
    if (!remoteAddress.equals(lastRefusedMac, ignoreCase = true)) {
        lastRefusedMac = remoteAddress
        refusalSpokenAt = now
        AppLog.i(message)
    } else if (NativeDriverSelectionPolicy.shouldRestateRefusal(now - refusalSpokenAt)) {
        refusalSpokenAt = now
        AppLog.i("NativeAA: $remoteAddress has been turned away $gateRefusalCount times since the gate closed.")
    }
    return false
}

/** The gate is open again. Say how many attempts it turned away first. */
internal fun NativeAaHandshakeManager.clearGateRefusals(logSummary: Boolean = false) {
    if (logSummary && gateRefusalCount > 1) {
        AppLog.i("NativeAA: turned away $gateRefusalCount connection attempts before this one.")
    }
    gateRefusalCount = 0
    lastRefusedMac = null
    refusalSpokenAt = 0L
}

/** Whether an unanswered prompt has held the poke off for as long as it is allowed to. */
internal fun NativeAaHandshakeManager.selectionPromptExpired(now: Long): Boolean =
    selectionPromptShownAt != 0L &&
        now - selectionPromptShownAt >=
        NativeDriverSelectionPolicy.promptDeferralMs(settings.nativeDriverSelectionTimeoutSec)
