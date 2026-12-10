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

/** Wake plans, hands-free escalation and radio cycling, moved out of NativeAaHandshakeManager. */
/** "name (mac)" for a log line; the name is blank when the adapter does not know the address. */
internal fun NativeAaHandshakeManager.deviceLabel(mac: String): String {
    val name = try { BluetoothHelper.getBluetoothAdapter(context)?.getRemoteDevice(mac)?.name } catch (_: Exception) { null }
    return "${name ?: "unnamed"} ($mac)"
}

/** The wake plan for this moment; an explicit pick heads it while it stands. */
internal fun NativeAaHandshakeManager.currentWakePlan(candidates: BluetoothHelper.DriverCandidates): WakePlanPolicy.WakePlan =
    WakePlanPolicy.plan(
        phonesList = settings.nativePhonesList,
        onlyListed = settings.nativeOnlyListedPhones,
        learned = settings.nativeLearnedPhones,
        explicitPick = if (chosenExplicit) pendingSelectionTargetMac else null,
        linked = candidates.connectedOffered.map { it.address }.toSet(),
        phones = candidates.offered.map { it.address },
        backedOffUntil = WakeBackoffs.snapshot(),
        now = SystemClock.elapsedRealtime()
    )

/** Whether the wake plan holds a phone other than [mac]. */
internal fun NativeAaHandshakeManager.wakePlanHasAnother(mac: String): Boolean = WakePlanPolicy.hasAnother(
    currentWakePlan(
        BluetoothHelper.driverCandidates(context, settings.nativePhonesList, settings.nativeProvenPhones)
    ), mac
)

/** State the plan once per composition, then at debug: the loop asks again every pass. */
internal fun NativeAaHandshakeManager.noteWakePlan(plan: WakePlanPolicy.WakePlan, candidates: BluetoothHelper.DriverCandidates) {
    val backedOff = WakeBackoffs.snapshot()
    val now = SystemClock.elapsedRealtime()
    val names = plan.order.joinToString { mac ->
        "${candidates.deviceFor(mac)?.name ?: "unnamed"} ($mac)"
    }
    val line = "NativeAA: wake plan: $names; listed ${settings.nativePhonesList.size}, " +
        "only listed ${settings.nativeOnlyListedPhones}, learned ${settings.nativeLearnedPhones.size}, " +
        "linked ${candidates.connectedOffered.size}, " +
        "backed off ${plan.order.count { WakePlanPolicy.isBackedOff(it, backedOff, now) }}"
    if (line != wakePlanLogged) {
        wakePlanLogged = line
        AppLog.i(line)
    } else {
        AppLog.d(line)
    }
}

/** A round the phone did not answer backs it off; an answer clears it. A stand-down says nothing. */
internal fun NativeAaHandshakeManager.noteWakeOutcome(mac: String, outcome: BluetoothWakePolicy.WakeOutcome) {
    when (outcome) {
        BluetoothWakePolicy.WakeOutcome.DIALLED -> WakeBackoffs.noteUnanswered(mac, SystemClock.elapsedRealtime())
        BluetoothWakePolicy.WakeOutcome.ANSWERED -> WakeBackoffs.clear(mac)
        else -> {}
    }
}

/**
 * Say once per device that the poke stood down. Info first so it survives a log exported at the
 * default level, then debug: the retry loop asks again every ~30 s, and a line per half-minute
 * for a whole session buries everything around it.
 */
internal fun NativeAaHandshakeManager.noteHandsFreePokeSkip(device: BluetoothDevice, reason: BluetoothWakePolicy.WakeReason) {
    val why = if (reason == BluetoothWakePolicy.WakeReason.TARGET_UNREADABLE) {
        "this head unit holds a Bluetooth hands-free link and could not read whether it is this " +
            "phone's, so a poke might take over somebody else's call."
    } else {
        "this head unit already holds a Bluetooth hands-free link to it, which a poke would take " +
            "over and leave disconnected. Waiting for the phone to start Android Auto itself."
    }
    val message = "NativeAA: Not poking ${device.name ?: "unnamed"} (${device.address}) — $why"
    if (!device.address.equals(handsFreeSkipLoggedFor, ignoreCase = true)) {
        handsFreeSkipLoggedFor = device.address
        AppLog.i(message)
    } else {
        AppLog.d(message)
    }
}

/**
 * Whether to wake a phone the hands-free guard stood down, and say so when it happens.
 *
 * Android Auto re-triggers on a Bluetooth connection event, not on a connected state, so a radio
 * that holds hands-free across a session and past its end never gives it one. The poke is what
 * raises that event, at the cost of the phone's hands-free slot.
 */
internal fun NativeAaHandshakeManager.escalateHandsFreeWake(
    device: BluetoothDevice,
    reason: BluetoothWakePolicy.WakeReason,
    standDownSince: Long,
    now: Long,
): Boolean {
    val verdict = NativeAaWakeDamagePolicy.Verdict.of(settings.nativeAaWakeDamageVerdict)
    val escalate = HandsFreeWakeEscalationPolicy.shouldEscalate(
        unitAllowsWake = NativeAaWakeDamagePolicy.allowsEscalation(
            verdict, settings.nativeAaWakeArmingsWithoutSession
        ),
        reason = reason,
        // Not everAcceptedAaConnection alone: it dies with the process, and a radio that
        // auto-connects hands-free at boot stands every poke down before anything can set it.
        phoneEverOpenedAaChannel = HandsFreeWakeEscalationPolicy.pairingHasRunAaHere(
            acceptedThisProcess = everAcceptedAaConnection,
            targetMac = device.address,
            lastConnectedNativeMac = settings.lastConnectedNativeMac,
        ),
        sessionInProgress = commManager.isConnected || isHandshakeInFlight() || isHandoffSettling(),
        standDownSinceMs = standDownSince,
        lastEscalationMs = lastEscalatedWakeAt,
        escalationsUsed = escalatedWakes,
        now = now,
    )
    if (!escalate) return false
    escalatedWakes++
    lastEscalatedWakeAt = now
    AppLog.i(
        "NativeAA: waking ${device.name ?: "unnamed"} (${device.address}) despite the hands-free " +
            "link — it has not started Android Auto in ${(now - standDownSince) / 1000}s, and a " +
            "link that never changes raises no event for the phone to notice. Wake " +
            "$escalatedWakes of ${HandsFreeWakeEscalationPolicy.MAX_ESCALATED_WAKES}; " +
            "the link is left alone for " +
            "${NativeAaWakeDamagePolicy.PROBE_WINDOW_MS / 1000}s to come back."
    )
    armWakeProbe(device, verdict)
    return true
}

/**
 * Whether the radio cycle may take this stand-down instead of the wake. Reads the three live
 * facts the policy cannot: the release, a call on the link this would drop, and a session.
 */
internal fun NativeAaHandshakeManager.allowsRadioCycle(
    device: BluetoothDevice,
    reason: BluetoothWakePolicy.WakeReason,
    standDownSince: Long,
    now: Long,
    waitMs: Long = BluetoothRadioCyclePolicy.CYCLE_AFTER_MS,
): Boolean = radioCycleBlocker(device, reason, standDownSince, now, waitMs) == null

/**
 * Counts one failed wake pass for [address].
 *
 * Two RFCOMM records are tried per pass, so this runs twice for a pass that reached nothing and
 * never for one that opened a socket. The streak is deliberately per arming and per address:
 * one phone's dead link says nothing about another's, and a re-arm is a fresh start.
 */
internal fun NativeAaHandshakeManager.noteDeadLinkFailure(address: String) {
    val now = SystemClock.elapsedRealtime()
    deadLinkFailures[address] = (deadLinkFailures[address] ?: 0) + 1
    deadLinkSince.getOrPut(address) { now }
}

/** The phone answered, or this arming ended: the next failure starts a new streak. */
internal fun NativeAaHandshakeManager.clearDeadLinkRecord(address: String) {
    deadLinkFailures.remove(address)
    deadLinkSince.remove(address)
    if (deadLinkBlockedLoggedFor == address) deadLinkBlockedLoggedFor = null
}

/** The gate [allowsRadioCycle] is refusing on, for the one line that says so. */
internal fun NativeAaHandshakeManager.radioCycleBlocker(
    device: BluetoothDevice,
    reason: BluetoothWakePolicy.WakeReason,
    standDownSince: Long,
    now: Long,
    waitMs: Long = BluetoothRadioCyclePolicy.CYCLE_AFTER_MS,
): BluetoothRadioCyclePolicy.Blocker? = BluetoothRadioCyclePolicy.blocker(
    sdkInt = Build.VERSION.SDK_INT,
    verdict = BluetoothRadioCyclePolicy.Verdict.of(settings.nativeAaRadioCycleVerdict),
    reason = reason,
    pairingHasRunAaHere = HandsFreeWakeEscalationPolicy.pairingHasRunAaHere(
        acceptedThisProcess = everAcceptedAaConnection,
        targetMac = device.address,
        lastConnectedNativeMac = settings.lastConnectedNativeMac,
    ),
    callActive = isCallActiveNow(),
    sessionInProgress = commManager.isConnected || isHandshakeInFlight() || isHandoffSettling(),
    standDownSinceMs = standDownSince,
    lastCycleMs = lastRadioCycleAt,
    cyclesUsed = radioCycles,
    now = now,
    waitMs = waitMs,
)

/** A call rides on the link a cycle would drop, and the audio mode is the read that needs no permission. */
internal fun NativeAaHandshakeManager.isCallActiveNow(): Boolean = try {
    val mode = (context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager).mode
    CallState.isCallActive(mode, MicRecorder.holdsCommunicationMode) || CallState.isCallStarting(mode)
} catch (e: Exception) {
    // Unreadable is not a licence to drop somebody's call.
    true
}

/**
 * Drops and re-raises this unit's own Bluetooth, so the phone sees a fresh `ACL_CONNECTED` and
 * hands-free connect for an address that is connected with its profile. Blocking on purpose:
 * nothing should poke while the radio is down.
 */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
internal suspend fun NativeAaHandshakeManager.cycleOwnRadio(
    device: BluetoothDevice,
    standDownSince: Long,
    now: Long,
    linkWasAbsent: Boolean = false,
) {
    val adapter = BluetoothHelper.getBluetoothAdapter(context)
    val enabled = try { adapter != null && adapter.isEnabled } catch (e: Exception) { false }
    if (adapter == null || !enabled) {
        AppLog.i("NativeAA: this unit's Bluetooth is already off, so there is nothing to cycle.")
        return
    }
    radioCycles++
    lastRadioCycleAt = now
    val verdict = BluetoothRadioCyclePolicy.Verdict.of(settings.nativeAaRadioCycleVerdict)
    AppLog.i(
        "NativeAA: cycling this unit's Bluetooth to wake ${device.name ?: "unnamed"} " +
            "(${device.address}) — it has not started Android Auto in " +
            "${(now - standDownSince) / 1000}s, and a hands-free link that never changes raises " +
            "no event for the phone to notice. A poke would take that link and keep it; this " +
            "hands it back."
    )
    // The reconnect this produces is a real ACL_CONNECTED, so AutoStartReceiver will fire once,
    // as it does for a poke. Once per arming against the poke loop's every 15 s.
    var disableCalled = false
    // Cancellation is rethrown rather than caught as a failure. stop() cancels this job on every
    // mode change and user exit, and reading that as "the radio never came back" condemned a
    // healthy unit for the life of the install, which is the latch this policy exists to avoid.
    val offReached = try {
        adapter.disable()
        disableCalled = true
        awaitAdapterState(adapter, BluetoothAdapter.STATE_OFF, BluetoothRadioCyclePolicy.ADAPTER_OFF_WAIT_MS)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w("NativeAA: this unit would not turn its Bluetooth off: ${e.message}")
        false
    }
    // Unconditional after a disable() that did not throw: the radio may still be on its way
    // down, and leaving it there would cost the user Bluetooth entirely.
    val onReached = if (!disableCalled) false else try {
        adapter.enable()
        awaitAdapterState(adapter, BluetoothAdapter.STATE_ON, BluetoothRadioCyclePolicy.ADAPTER_ON_WAIT_MS)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w("NativeAA: this unit would not turn its Bluetooth back on: ${e.message}")
        false
    }
    if (onReached) {
        reopenListenersAfterCycle()
        radioCycleQuietUntil[device.address] =
            SystemClock.elapsedRealtime() + BluetoothRadioCyclePolicy.POST_CYCLE_QUIET_MS
    }
    // Null where the radio never went down: nothing was cycled, so nothing was measured either.
    noteRadioCycleOutcome(verdict, if (offReached) onReached else null, linkWasAbsent)
}

/**
 * Polls rather than listening: [btStateReceiver] is for a bounce nobody asked for. The adapter
 * is held across the transition on purpose - it is a binder proxy and survives one, while
 * re-resolving it would run the secondary-service reflection eighty times a cycle.
 */
internal suspend fun NativeAaHandshakeManager.awaitAdapterState(adapter: BluetoothAdapter, target: Int, boundMs: Long): Boolean {
    val deadline = SystemClock.elapsedRealtime() + boundMs
    while (SystemClock.elapsedRealtime() < deadline) {
        val state = try { adapter.state } catch (e: Exception) { null }
        if (state == target) return true
        delay(250)
    }
    return false
}

/** The radio is back, so take the listeners up without waiting for the reopen loop's own delay. */
@SuppressLint("MissingPermission")
internal fun NativeAaHandshakeManager.reopenListenersAfterCycle() {
    if (!isRunning || !aaListenerLost) return
    aaReopenAttempts = 0
    val adapter = BluetoothHelper.getBluetoothAdapter(context) ?: return
    reopenAaListener(adapter, "after this unit's Bluetooth was cycled to wake the phone")
}

/**
 * Records what the cycle cost, on the first one this unit ever made. A radio that never came
 * back is settled immediately; anything else waits for the unit's own stack to reconnect.
 */
internal fun NativeAaHandshakeManager.noteRadioCycleOutcome(
    verdict: BluetoothRadioCyclePolicy.Verdict,
    backOn: Boolean?,
    linkWasAbsent: Boolean = false,
) {
    when (backOn) {
        null -> AppLog.w(
            "NativeAA: this unit's Bluetooth never went down, so nothing was cycled and nothing " +
                "was measured. The hands-free link is untouched."
        )
        false -> AppLog.w(
            "NativeAA: this unit's Bluetooth did not come back after the cycle, so it will not " +
                "be cycled again — the phone has to raise the Bluetooth event itself."
        )
        true -> Unit
    }
    if (!BluetoothRadioCyclePolicy.isProbe(verdict)) return
    val window = BluetoothRadioCyclePolicy.RECOVERY_WINDOW_MS
    radioCycleJob?.cancel()
    radioCycleJob = scope.launch(CoroutineName("NativeAa-RadioCycleProbe")) {
        val link = if (backOn != true) false else {
            delay(window)
            BluetoothHelper.handsFreeLinkState(context, includeGatewayRole = false)
        }
        val measured = BluetoothRadioCyclePolicy.verdictFrom(backOn, link, linkWasAbsent)
        if (!BluetoothRadioCyclePolicy.recordable(measured)) {
            AppLog.i(
                if (linkWasAbsent) {
                    "NativeAA: this cycle was taken for a phone that held no link at all, so a " +
                        "link that is still missing says nothing about this unit's radio — it " +
                        "stays unmeasured rather than being condemned to never cycle again."
                } else {
                    "NativeAA: this unit would not say whether its hands-free link came back " +
                        "after the Bluetooth cycle, so whether cycling works here stays unmeasured."
                }
            )
            return@launch
        }
        settings.nativeAaRadioCycleVerdict = measured.ordinal
        if (measured == BluetoothRadioCyclePolicy.Verdict.RECOVERS) {
            AppLog.i(
                "NativeAA: this unit's Bluetooth came back and reconnected its hands-free link " +
                    "within ${window / 1000}s of the cycle, so cycling is how this unit wakes a " +
                    "phone from now on."
            )
        } else {
            AppLog.w(
                "NativeAA: this unit's hands-free link is still down ${window / 1000}s after " +
                    "the Bluetooth cycle, so cycling costs more than it buys here and will not " +
                    "be used again."
            )
        }
    }
}

/**
 * Keep the durable record of another device holding this unit's hands-free link in step.
 *
 * The banner is the surface because the lever is the other device rather than a setting here,
 * and the poke loop retires it itself the first pass that reads the link free.
 */
internal fun NativeAaHandshakeManager.noteForeignHandsFreeLink(verdict: BluetoothWakePolicy.ForeignLink) {
    when (verdict) {
        // Once, not on every pass: this runs each poke round, and a moving stamp would put the
        // banner back in front of a user who had just dismissed it.
        BluetoothWakePolicy.ForeignLink.RAISE ->
            ConnectionIssues.raiseOnce(context, ConnectionIssue.HANDS_FREE_HELD_ELSEWHERE)
        BluetoothWakePolicy.ForeignLink.CLEAR ->
            ConnectionIssues.clear(context, ConnectionIssue.HANDS_FREE_HELD_ELSEWHERE)
        BluetoothWakePolicy.ForeignLink.UNCHANGED -> Unit
    }
}

/** Say once per arming what this unit is known to do with its hands-free link when woken. */
internal fun NativeAaHandshakeManager.noteWakeDamageVerdict() {
    val message = when (NativeAaWakeDamagePolicy.Verdict.of(settings.nativeAaWakeDamageVerdict)) {
        NativeAaWakeDamagePolicy.Verdict.UNKNOWN ->
            "not yet measured on this unit, so the first one is the measurement"
        NativeAaWakeDamagePolicy.Verdict.SAFE ->
            "measured safe on this unit: the hands-free link came back on its own"
        NativeAaWakeDamagePolicy.Verdict.DESTRUCTIVE ->
            "measured to cost this unit its hands-free link for good, so none will go out " +
                "until ${NativeAaWakeDamagePolicy.REPROBE_AFTER_ARMINGS} armings have waited " +
                "it out (${settings.nativeAaWakeArmingsWithoutSession} so far) or " +
                "\"Re-measure the Bluetooth wake\" is used"
    }
    AppLog.i("NativeAA: waking a phone over a hands-free link it holds is $message.")
}
