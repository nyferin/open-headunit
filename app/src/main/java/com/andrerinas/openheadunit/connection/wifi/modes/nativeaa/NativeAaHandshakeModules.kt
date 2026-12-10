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

/** Start paths over external Bluetooth modules, moved out of NativeAaHandshakeManager. */
/**
 * Drop an incoming Android Auto connection instead of serving it, once too many handshakes in
 * a row have timed out waiting for the phone's Type 2. Returns true if the socket was refused.
 *
 * Each timed-out handshake strands a thread that cannot be reclaimed (see
 * [NativeHandoffPolicy.shouldServeHandshake]), so past the limit the only useful thing to do
 * is stop starting new ones. The phone will keep reconnecting; closing immediately costs it
 * nothing beyond the retry it was going to make anyway.
 */
/**
 * Start the handshake over the head unit's external Bluetooth module.
 *
 * None of the Android Bluetooth setup applies here and all of it is skipped: no adapter, no
 * BLUETOOTH_CONNECT, no RFCOMM listeners, no secondary radios, no HFP responder. The phone is
 * bonded to a chip `android.bluetooth` does not expose, so a listener on the Android radio
 * would never be reached, which is the defect this route exists to route around.
 */
/**
 * Fills the Bluetooth address in from the module when the user has not set one.
 *
 * Same rule as the boot-time seed: what the user typed is never overwritten, because a
 * hand-entered address is usually there because the detected one was wrong.
 */
internal fun NativeAaHandshakeManager.seedBluetoothAddressFromModule(address: String) {
    val canonical = BluetoothHelper.normalizeMacAddress(address) ?: return
    val seeded = BluetoothAddressSeedPolicy.seed(settings.bluetoothAddress, canonical)
    if (seeded.isEmpty() || seeded == settings.bluetoothAddress) return
    settings.bluetoothAddress = seeded
    AppLog.i("NativeAA: the external module named this unit's Bluetooth address ($seeded), so the " +
        "Bluetooth service can be announced; phone calls need it")
}

internal fun NativeAaHandshakeManager.startOverExternalModule() {
    isRunning = true
    notStartedReason = null
    aaListenersClosedForSession = false
    localRadioName = "external Bluetooth module"
    AppLog.i(
        "NativeAA: external Bluetooth module transport is on (${ZbtDiscovery.snapshot().decision.evidence}) " +
            "— the handshake will go over the module through the vendor daemon, not this unit's " +
            "own Bluetooth radio."
    )
    val carrier = ZbtAaCarrier(
        // The module's arrival is this route's "phone answered", or the pill never moves past waking.
        serve = { link ->
            ConnectionStageTracker.report(ConnectionStage.PHONE_ANSWERED)
            handleHandshake(link)
        },
        isRunning = { isRunning },
        isFinishedForSession = { aaListenersClosedForSession },
        isSessionConnected = { commManager.isConnected },
        isSettling = { isHandoffSettling() },
        isHandshakeInFlight = { isHandshakeInFlight() },
        mayServeHandshake = { NativeHandoffPolicy.shouldServeHandshake(consecutiveHandshakeFailures) },
        onPhoneEvidence = { resetHandshakeBackoff() },
        // The module names its own address, and on these units nothing else could: the
        // adapter is masked and the vendor property is not always there. Without it no
        // Bluetooth service is announced and Android Auto keeps calls on the phone.
        onModuleAddress = { address -> seedBluetoothAddressFromModule(address) },
        retryDelayMs = {
            JoinRefusalPolicy.retryDelayMs(
                consecutiveJoinRefusals,
                ZbtAttemptPolicy.MIN_ATTEMPT_INTERVAL_MS
            )
        }
    )
    moduleCarrier = carrier
    if (wakeAwaitingModule) {
        wakeAwaitingModule = false
        ConnectionStageTracker.report(ConnectionStage.WAKING_PHONE)
        carrier.requestWake()
    }
    scope.launch(Dispatchers.IO + CoroutineName("NativeAa-ZbtCarrier")) {
        try {
            carrier.run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("NativeAA: [ZBT] carrier stopped unexpectedly: ${e.message}", e)
        }
    }
}
@SuppressLint("NewApi") // The route is gated by HctServiceObserver.available (API 21+).
internal fun NativeAaHandshakeManager.startOverHctModule() {
    notStartedReason = null
    aaListenersClosedForSession = false
    localRadioName = "HCT external Bluetooth module"
    // A manufacturer status binding can end independently of Wi-Fi projection. Report
    // failure only while no GAL session or association attempt owns its own outcome.
    fun mayReportFailure(): Boolean = !context.isStopping && !context.wirelessPausedForSettings &&
        !commManager.isConnected && commManager.connectionState.value !is CommManager.ConnectionState.Connecting &&
        !isHandshakeInFlight() && !isHandoffSettling()
    val stageOwner = Any().also { hctStageOwner = it }
    fun finishStageIfIdle() {
        if (hctStageOwner === stageOwner && mayReportFailure())
            ConnectionStageTracker.reportWirelessHandoffEnded()
    }
    // Retained-channel reuse can start a lease before the cancelled lease's Main
    // cleanup runs. Arming identity alone cannot distinguish those two projections.
    val stageLease = HctProjectionStage(
        started = { ConnectionStageTracker.report(ConnectionStage.PHONE_ANSWERED) },
        ended = ::finishStageIfIdle
    )
    lateinit var carrier: HctWppOwner.Client
    carrier = context.hctWppOwner.attach(
        openingRequest = {
            HctOpening.versionRequest(
                WppChannelTypePolicy.forHeadUnit(WifiBandCapability.supports5Ghz(context)),
                WifiBandCapability.sessionFrequencyMhz()
            )
        },
        serve = { link -> stageLease.serve { handleHandshake(link) } },
        mayServe = {
            val now = SystemClock.elapsedRealtime()
            // Match the normal radio's bounded cancel/prompt hold. The peer gate below
            // clears expired flags and applies the existing chosen-driver policy.
            isRunning && !aaListenersClosedForSession &&
                (!isSelectionCanceled || now - selectionCanceledAt >= NativeDriverSelectionPolicy.CANCEL_REFUSAL_MS) &&
                (!isSelectionPromptActive || selectionPromptExpired(now)) && !commManager.isConnected &&
                commManager.connectionState.value !is CommManager.ConnectionState.Connecting &&
                !isHandshakeInFlight() && !isHandoffSettling() &&
                NativeHandoffPolicy.shouldServeHandshake(consecutiveHandshakeFailures)
        },
        // A deliberate same-phone reuse is allowed to clear only selection holds.
        // Busy/session conditions stay independent of those holds and are checked before
        // committing the chosen driver, under the retained owner's admission lock.
        maySelect = {
            isRunning && !aaListenersClosedForSession && !commManager.isConnected &&
                commManager.connectionState.value !is CommManager.ConnectionState.Connecting &&
                !isHandshakeInFlight() && !isHandoffSettling()
        },
        acceptPeer = ::shouldAcceptHandshake,
        onPhoneEvidence = { resetHandshakeBackoff() },
        onUnavailable = { result ->
            val message = when (result) {
                HctWakePolicy.Result.HFP_ALREADY_CONNECTED -> R.string.hct_aa_waiting_existing_bluetooth
                HctWakePolicy.Result.HFP_BUSY -> R.string.hct_aa_bluetooth_busy
                HctWakePolicy.Result.WAKE_UNCONFIRMED -> R.string.hct_aa_wake_unconfirmed
                HctWakePolicy.Result.LOCAL_NOT_READY -> R.string.hct_aa_wake_not_sent
                else -> R.string.hct_aa_handoff_unavailable
            }
            // Owner delivery is already on Main, fenced by carrier, client and source
            // event. Do not redispatch and open another stale-notification window.
            if (moduleCarrier === carrier && isRunning && mayReportFailure()) {
                finishStageIfIdle()
                ToastUtils.showToast(context, context.getString(message), Toast.LENGTH_LONG, force = true)
            }
        }
    )
    moduleCarrier = carrier
    isRunning = true
    wakeAwaitingModule = false
    reportHctNetworkReady()
    scope.launch(Dispatchers.IO + CoroutineName("NativeAa-HctCarrier")) {
        try {
            carrier.run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("NativeAA: [HCT] manufacturer carrier unavailable: ${e.message}")
        } finally {
            carrier.close()
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                if (moduleCarrier === carrier) {
                    moduleCarrier = null
                    isRunning = false
                    notStartedReason = "the manufacturer AA service is unavailable"
                    // Home treats network setup stages as an active attempt. Once this
                    // binding ends, leave the manual Wi-Fi retry reachable even if the
                    // network was still forming; keep real GAL/association stages intact.
                    ConnectionStageTracker.reportWirelessWaiting()
                    if (mayReportFailure()) {
                        finishStageIfIdle()
                        ToastUtils.showToast(context, context.getString(R.string.hct_aa_handoff_unavailable), Toast.LENGTH_LONG, force = true)
                    }
                }
            }
        }
    }
}

internal fun NativeAaHandshakeManager.startOverEsp32RelayModule() {
    isRunning = true
    notStartedReason = null
    aaListenersClosedForSession = false
    localRadioName = "Bluetooth relay"
    AppLog.i(
        "NativeAA: Bluetooth relay transport is on — the handshake goes over Classic RFCOMM on the " +
            "original ESP32, relayed to this unit by BLE GATT write/indicate (BLINK-style)."
    )
    val carrier = Esp32RelayCarrier(
        serve = { link ->
            ConnectionStageTracker.report(ConnectionStage.PHONE_ANSWERED)
            handleHandshake(link)
        },
        isRunning = { isRunning },
        isFinishedForSession = { aaListenersClosedForSession },
        mayServeHandshake = { NativeHandoffPolicy.shouldServeHandshake(consecutiveHandshakeFailures) },
        onPhoneEvidence = { resetHandshakeBackoff() },
        ensureLink = {
            // Keep-alive only — must not re-arm HFP every poll tick.
            // offerLiveGroup is throttled; armRelay alone keeps BLE without P2P thrash.
            Esp32RelaySession.armRelay(context)
            Esp32RelaySession.offerLiveGroup(context, force = false)
        },
        sendToPhone = { bytes -> Esp32RelaySession.sendRfcomm(bytes) },
        grantCredit = { extra -> Esp32RelaySession.grantCredit(extra) },
    )
    Esp32RelaySession.setFrameSink { frame -> carrier.onFrame(frame) }
    Esp32RelaySession.setTransportErrorHandler { reason -> carrier.onTransportError(reason) }
    Esp32RelaySession.onGiveUp = { endAndroidAutoIfEsp32RelaySetting("link stayed down") }
    moduleCarrier = carrier
    // Always HFP_ON + AA_ENABLE for a Wi-Fi AA bring-up, even if BLE is already READY
    // after a cancel (armRelay is a no-op then and would leave HFP off).
    Esp32RelaySession.requestAaWake(context)
    Esp32RelaySession.offerLiveGroup(context, force = true)
    scope.launch(Dispatchers.IO + CoroutineName("NativeAa-Esp32RelayCarrier")) {
        try {
            carrier.run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("NativeAA: [ESP32] carrier stopped unexpectedly: ${e.message}", e)
        } finally {
            Esp32RelaySession.setFrameSink(null)
            Esp32RelaySession.setTransportErrorHandler(null)
            Esp32RelaySession.onGiveUp = null
        }
    }
}

/** Ends the Android Auto session when the ESP32 relay setting asks for it. */
internal fun NativeAaHandshakeManager.endAndroidAutoIfEsp32RelaySetting(reason: String) {
    if (!Esp32RelayStore(context).endAaOnDisconnect) return
    if (!commManager.isConnected &&
        commManager.connectionState.value !is CommManager.ConnectionState.Connecting
    ) {
        return
    }
    AppLog.w("NativeAA: [ESP32] $reason — ending Android Auto (endAaOnDisconnect)")
    scope.launch(Dispatchers.Main.immediate) {
        commManager.disconnect(
            sendByeBye = true,
            isUserExit = false,
            honorKillOnDisconnect = false,
        )
    }
}

internal fun NativeAaHandshakeManager.startOverBlinkModule() {
    isRunning = true
    notStartedReason = null
    aaListenersClosedForSession = false
    localRadioName = "FYT external Bluetooth module"
    // The module's own address, which the BLINK daemon keeps in a property. The phone is
    // bonded to that address, and without it no Bluetooth service is announced and calls stay
    // on the phone. Other FYT modules may not publish it, so say so when it is missing.
    val moduleAddress = SystemProperties.get(NativeAaHandshakeManager.BLINK_MODULE_ADDRESS_PROPERTY, "").trim()
    if (moduleAddress.isNotEmpty()) {
        seedBluetoothAddressFromModule(moduleAddress)
    } else {
        AppLog.i(
            "NativeAA: [BLINK] $NativeAaHandshakeManager.BLINK_MODULE_ADDRESS_PROPERTY is not set, so the module's Bluetooth " +
                "address is unknown here. Unless the Bluetooth address setting holds it, no Bluetooth " +
                "service is announced and calls may stay on the phone."
        )
    }
    AppLog.i(
        "NativeAA: FYT external Bluetooth module transport is on — the handshake goes over the " +
            "module through ${BlinkAutoSerialChannel.PORT}, where the stock Car Link normally sits."
    )
    val carrier = BlinkAaCarrier(
        serve = { link ->
            ConnectionStageTracker.report(ConnectionStage.PHONE_ANSWERED)
            handleHandshake(link)
        },
        isRunning = { isRunning },
        isFinishedForSession = { aaListenersClosedForSession },
        mayServeHandshake = { NativeHandoffPolicy.shouldServeHandshake(consecutiveHandshakeFailures) },
        onPhoneEvidence = { resetHandshakeBackoff() },
        onRefusalChanged = { refusal -> onBlinkRefusalChanged(refusal) },
        stockClient = { StockCarLink.state(context.packageManager) }
    )
    moduleCarrier = carrier
    scope.launch(Dispatchers.IO + CoroutineName("NativeAa-BlinkCarrier")) {
        try {
            carrier.run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("NativeAA: [BLINK] carrier stopped unexpectedly: ${e.message}", e)
        }
    }
}


/**
 * Puts a module refusal on screen, not only in the log: without this the pill keeps saying
 * the phone is being woken while nothing can answer it.
 */
internal fun NativeAaHandshakeManager.onBlinkRefusalChanged(refusal: BlinkRefusal?) {
    if (refusal == null) return
    ConnectionStageTracker.retreat(ConnectionStage.WAKING_PHONE, ConnectionStage.WAITING_FOR_PHONE)
    scope.launch(Dispatchers.Main) {
        ToastUtils.showToast(context, refusal.message, Toast.LENGTH_LONG, force = true)
    }
}

internal fun NativeAaHandshakeManager.startOverZjSocket() {
    isRunning = true
    notStartedReason = null
    aaListenersClosedForSession = false
    localRadioName = "ZJ socket (${ZjSocketProbe.path()})"
    // The module's own address, which the phone is bonded to. Without it no Bluetooth service
    // is announced and calls stay on the phone.
    val moduleAddress = SystemProperties.get(ExternalBtPolicy.ZJ_MODULE_ADDRESS_PROPERTY, "").trim()
    if (moduleAddress.isNotEmpty()) {
        seedBluetoothAddressFromModule(moduleAddress)
    } else {
        AppLog.i(
            "NativeAA: [ZJ] ${ExternalBtPolicy.ZJ_MODULE_ADDRESS_PROPERTY} is not set, so the module's " +
                "Bluetooth address is unknown here. Unless the Bluetooth address setting holds it, " +
                "calls may stay on the phone."
        )
    }
    AppLog.i(
        "NativeAA: [ZJ] socket transport is on (${BluetoothHelper.externalBtEvidence}); " +
            "the handshake will connect to ${ZjSocketProbe.path()} directly."
    )
    val carrier = ZjSocketCarrier(
        socketPath = ZjSocketProbe.path(),
        serve = { link ->
            ConnectionStageTracker.report(ConnectionStage.PHONE_ANSWERED)
            handleHandshake(link)
        },
        isRunning = { isRunning },
        isSessionConnected = { commManager.isConnected },
        isHandshakeInFlight = { isHandshakeInFlight() },
        isSettling = { isHandoffSettling() },
        mayServeHandshake = { NativeHandoffPolicy.shouldServeHandshake(consecutiveHandshakeFailures) },
        onPhoneEvidence = { resetHandshakeBackoff() },
        servedRefusals = { consecutiveJoinRefusals }
    )
    moduleCarrier = carrier
    // A wake queued during the measurement needs no send and no pill claim on this route.
    wakeAwaitingModule = false
    scope.launch(Dispatchers.IO + CoroutineName("NativeAa-ZjSocketCarrier")) {
        try {
            carrier.run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("NativeAA: [ZJ] carrier stopped unexpectedly: ${e.message}", e)
        }
    }
}
