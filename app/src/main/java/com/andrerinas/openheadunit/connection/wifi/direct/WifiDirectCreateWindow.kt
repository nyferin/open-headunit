package com.andrerinas.openheadunit.connection.wifi.direct

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.NetworkInfo
import android.net.wifi.SupplicantState
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.App
import kotlinx.coroutines.launch
import com.andrerinas.openheadunit.utils.WifiStackRecovery
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.aap.AapService
import com.andrerinas.openheadunit.connection.CommManager
import com.andrerinas.openheadunit.connection.ConnectionNetworkDetail
import com.andrerinas.openheadunit.connection.ConnectionStage
import com.andrerinas.openheadunit.connection.ConnectionStageTracker
import com.andrerinas.openheadunit.connection.wifi.FiveGhzChannelPolicy
import com.andrerinas.openheadunit.connection.wifi.MacAddressPolicy
import com.andrerinas.openheadunit.connection.wifi.WifiLauncherMode
import com.andrerinas.openheadunit.connection.wifi.WirelessSleepHold
import com.andrerinas.openheadunit.connection.wifi.modes.helper.HelperStrategy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.EndpointRetirementPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.NativeHandoffPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.SoftApAddressRecord
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.SoftApBssidPolicy
import com.andrerinas.openheadunit.connection.wifi.modes.nativeaa.SoftApEndpointStabilityPolicy
import com.andrerinas.openheadunit.main.MainActivity
import com.andrerinas.openheadunit.utils.AppLog
import com.andrerinas.openheadunit.utils.ScreenPower
import com.andrerinas.openheadunit.utils.ConnectionIssue
import com.andrerinas.openheadunit.utils.ConnectionIssues
import com.andrerinas.openheadunit.utils.InterfaceMacReader
import com.andrerinas.openheadunit.utils.SystemProperties
import com.andrerinas.openheadunit.utils.ToastUtils
import java.io.File
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/** Native create-window bookkeeping and stuck-create handling, moved out of WifiDirectManager. */
/**
 * Claims the create window. The real createGroup() is several async hops from the call that
 * asks for one, and until the stamp is set a refresh landing in between sees no group and no
 * create, remakes one underneath this one, and the two fight over BUSY until the phone is
 * handed a network that has already been replaced. Every path that abandons a create releases
 * it again, and the create calls restamp it to an accurate value once they issue the request.
 */
internal fun WifiDirectManager.claimNativeCreateWindow(why: String) {
    nativeCreateRequestedAtMs = SystemClock.elapsedRealtime()
    // Standing the station down reloads the P2P interface just as our own group work does, and
    // it is claimed here before anything is asked of the framework. Without this stamp the
    // edges it provokes look like they came from another app.
    markP2pRequest()
    AppLog.i("WifiDirectManager: a Native AA group create is claimed ($why); a refresh in the next ${NativeRefreshPolicy.CREATE_GRACE_MS / 1000}s waits for it.")
}

/**
 * A create the platform accepted. It owns the P2P state machine from here until a group arrives.
 * Stamped on uptimeMillis because the framework's two-minute timeout is a Handler delay on that
 * clock, and elapsedRealtime runs ahead of it through a doze.
 */
internal fun WifiDirectManager.noteAcceptedCreate(variant: P2pCreateWedgePolicy.Variant) {
    acceptedCreateWithoutGroupSinceMs = SystemClock.uptimeMillis()
    wedgeCancelSpentForStampMs = 0L
    stuckCreateVariant = variant
    groupInfoEpoch++
    groupInfoRetries = 0
}

/** How long the platform has been holding a create of ours with no group to show for it, or null. */
internal fun WifiDirectManager.msSinceAcceptedCreate(): Long? = acceptedCreateWithoutGroupSinceMs
    .takeIf { it != 0L }
    ?.let { SystemClock.uptimeMillis() - it }

/**
 * Whether this BUSY should be answered by cancelling the creation the platform is still holding.
 *
 * See [P2pCreateWedgePolicy]: inside that window every create and remove is refused, so the
 * ladder below cannot win and only the cancel can.
 */
internal fun WifiDirectManager.shouldCancelStuckCreate(reason: Int): Boolean =
    P2pCreateWedgePolicy.stepAfterBusy(
        reason = reason,
        msSinceAcceptedCreate = msSinceAcceptedCreate(),
        cancelAlreadySpent = wedgeCancelSpentForStampMs == acceptedCreateWithoutGroupSinceMs,
    ) == P2pCreateWedgePolicy.Step.CANCEL_FIRST

/**
 * Drop the stuck creation. [onCancelled] asks for the next variant; [onRefused] repeats the rung
 * that was refused, and the cancel may be tried again on the next BUSY.
 */
internal fun WifiDirectManager.cancelStuckCreate(
    mgr: WifiP2pManager,
    ch: WifiP2pManager.Channel,
    onCancelled: () -> Unit,
    onRefused: () -> Unit,
) {
    val heldMs = msSinceAcceptedCreate() ?: 0L
    wedgeCancelSpentForStampMs = acceptedCreateWithoutGroupSinceMs
    groupInfoEpoch++
    AppLog.w(
        "WifiDirectManager: a group this unit accepted ${heldMs}ms ago never formed, and it " +
            "refuses every new one until it gives up on that by itself " +
            "(${P2pCreateWedgePolicy.FRAMEWORK_CREATE_TIMEOUT_MS / 1000}s). Cancelling it instead of waiting."
    )
    markP2pRequest()
    var answered = false
    val unanswered = Runnable {
        if (answered) return@Runnable
        answered = true
        AppLog.w("WifiDirectManager: cancelling the stuck group creation went unanswered; asking again anyway.")
        wedgeCancelSpentForStampMs = 0L
        onRefused()
    }
    handler.postDelayed(unanswered, P2pCreateWedgePolicy.CANCEL_ANSWER_TIMEOUT_MS)
    mgr.cancelConnect(ch, object : WifiP2pManager.ActionListener {
        override fun onSuccess() {
            if (answered) return
            answered = true
            handler.removeCallbacks(unanswered)
            AppLog.i("WifiDirectManager: the stuck group creation was cancelled; asking for a group differently.")
            acceptedCreateWithoutGroupSinceMs = 0L
            // Re-claimed so a refresh landing in the 500 ms below waits rather than remaking.
            claimNativeCreateWindow("the stuck create was cancelled")
            handler.postDelayed({ onCancelled() }, 500L)
        }
        override fun onFailure(reason: Int) {
            if (answered) return
            answered = true
            handler.removeCallbacks(unanswered)
            AppLog.w("WifiDirectManager: cancelling the stuck group creation was refused (${getP2pErrorString(reason)}); retrying anyway.")
            wedgeCancelSpentForStampMs = 0L
            handler.postDelayed({ onRefused() }, 2000L)
        }
    })
}

/**
 * The create after a cancelled one. The same request goes back accepted and hanging, so each
 * cancel drops something it asked for: the band first, then the name. Measured on a unit where
 * the banded create was accepted four times in thirty minutes and never once formed a group.
 */
internal fun WifiDirectManager.createAfterCancelledStuckCreate(mgr: WifiP2pManager, ch: WifiP2pManager.Channel) {
    stuckCreateCancels++
    when (P2pCreateWedgePolicy.nextAfterCancel(stuckCreateVariant, stuckCreateCancels)) {
        P2pCreateWedgePolicy.Variant.NAMED_NO_BAND -> {
            AppLog.w("WifiDirectManager: the create that never formed asked for a band, so the next one leaves the band to the platform.")
            standardCreateGroup(mgr, ch, 0, WifiDirectManager.NATIVE_GROUP_MODE_STANDARD_FALLBACK)
        }
        P2pCreateWedgePolicy.Variant.FRAMEWORK_PROFILE -> {
            namedFallbackRefused = true
            AppLog.w("WifiDirectManager: the create that never formed named the group, so the next one asks for the platform's own profile.")
            standardCreateGroup(mgr, ch, 0, WifiDirectManager.NATIVE_GROUP_MODE_STANDARD_FALLBACK)
        }
        P2pCreateWedgePolicy.Variant.BANDED -> createQuietGroup(0)
        null -> {
            AppLog.e(
                "WifiDirectManager: this unit accepts a group request and never forms the group, " +
                    "on every kind of request it was offered ($stuckCreateCancels cancelled). " +
                    "Nothing more is asked for until something asks for a group again."
            )
            reportGroupRefusal("accepted but never formed")
            isGroupCreatingOrCreated = false
            releaseNativeCreateWindow("every create variant was accepted and never formed")
        }
    }
}

/**
 * Whether a create the platform has just accepted belongs to a session that is already over.
 *
 * [stop] cannot cancel a createGroup already handed to the framework, so its success lands
 * anyway and would otherwise claim group ownership and deliver credentials for a group nothing
 * is managing - measured as a phone told to join a network that was replaced 891ms later.
 *
 * The group it made goes with it, unless a later bring-up has started: that one owns the P2P
 * state now and removes what it finds before it creates, so removing here would take its group
 * instead of ours.
 */
@SuppressLint("MissingPermission")
internal fun WifiDirectManager.createAbandonedAfterStop(gen: Int, mgr: WifiP2pManager, ch: WifiP2pManager.Channel): Boolean {
    if (!supersededByStop(gen, "the Native AA group create")) return false
    if (isGroupCreatingOrCreated) {
        AppLog.i("WifiDirectManager: a later bring-up owns the group now, so the abandoned create leaves it alone.")
        return true
    }
    markP2pRequest()
    mgr.removeGroup(ch, object : WifiP2pManager.ActionListener {
        override fun onSuccess() {
            AppLog.i("WifiDirectManager: the group that create made was removed with it.")
        }
        override fun onFailure(reason: Int) {
            AppLog.w("WifiDirectManager: the group that create made could not be removed (${getP2pErrorString(reason)}).")
        }
    })
    return true
}

/** Releases a claim whose create was abandoned. Public because a launcher can abandon one too. */
internal fun WifiDirectManager.releaseNativeCreateWindow(why: String) {
    if (nativeCreateRequestedAtMs == 0L) return
    nativeCreateRequestedAtMs = 0L
    AppLog.i("WifiDirectManager: the claimed create window is released ($why).")
}
