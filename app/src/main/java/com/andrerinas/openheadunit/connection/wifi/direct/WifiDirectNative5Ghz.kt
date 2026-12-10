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

/** Native 5 GHz retry and group recovery, moved out of WifiDirectManager. */
internal fun WifiDirectManager.shouldRetryNativeGroupFor5Ghz(frequency: Int): Boolean =
    NativeGroupBandPolicy.shouldRetryFor5Ghz(
        requested = nativeRequestedBand,
        frequencyMhz = frequency,
        retriesSoFar = native5GhzBandMismatchRetries,
        maxRetries = WifiDirectManager.MAX_NATIVE_5GHZ_BAND_MISMATCH_RETRIES,
    )

@SuppressLint("MissingPermission")
internal fun WifiDirectManager.removeGroupAndRetryNative5Ghz() {
    val mgr = manager ?: return
    val ch = channel ?: return
    invalidateNativeGroupCredentials("retrying the 5 GHz band")
    val gen = generation
    mgr.removeGroup(ch, object : WifiP2pManager.ActionListener {
        override fun onSuccess() {
            if (supersededByStop(gen, "5GHz band-mismatch retry")) return
            delayedCreateQuietGroup(0)
        }
        override fun onFailure(reason: Int) {
            AppLog.w("WifiDirectManager: removeGroup before 5GHz band-mismatch retry failed: ${getP2pErrorString(reason)}")
            if (supersededByStop(gen, "5GHz band-mismatch retry")) return
            delayedCreateQuietGroup(0)
        }
    })
}

/**
 * Tear down any current P2P group and create a fresh native quiet-host group.
 * [forceStandard] skips the band request altogether, for phones that can't join a 5GHz group
 * owner. It asks for nothing rather than asking for 2.4 GHz, so the platform decides.
 *
 * Fresh group, same name: the teardown stays, but the create asks for the kept identity (see
 * [chooseNativeGroupIdentity]), so a recreate costs the phone nothing it saved. Below API 29 the
 * create can only reinvoke the platform's stored profile, so a rename has to delete it first;
 * deletePersistentGroup is refused from Android 11, which is well above that range.
 */
@SuppressLint("MissingPermission")
internal fun WifiDirectManager.recreateNativeGroup(forceStandard: Boolean) {
    nativeGroupWasRead = false
    val mgr = manager ?: return
    val ch = channel ?: return
    // Before the async removeGroup below, not after it: the manual poke re-inits the mode and
    // immediately asks for a credential refresh, which landed in this gap and started a second
    // create chain.
    claimNativeCreateWindow("recreating the group")
    invalidateNativeGroupCredentials("recreating the group")
    val gen = generation
    val appSettings = App.provide(context).settings
    val create = {
        if (forceStandard) standardCreateGroup(mgr, ch, 0, WifiDirectManager.NATIVE_GROUP_MODE_STANDARD_FALLBACK)
        else delayedCreateQuietGroup(0)
    }
    val createFresh = {
        // The removeGroup below is the teardown a user exit relies on. If stop() ran while it was
        // in flight, recreating here puts a group back up that nothing is managing and that the
        // phone will keep trying to join - the opposite of what the exit asked for.
        if (supersededByStop(gen, "Native AA group recreate")) {
            Unit
        } else if (Build.VERSION.SDK_INT < P2pIdentityRotationPolicy.NAMED_CREATE_SDK &&
            endpointRetirementOwed()
        ) {
            // Below Q the purge is the rename, so it waits: this create reinvokes the advertised
            // profile for the retirement, and the pending request survives for the create after.
            AppLog.i("WifiDirectManager: holding the persistent profile purge until the advertised WPP endpoint is retired.")
            lastPersistentPurgeVerdict = null
            create()
        } else if (P2pIdentityRotationPolicy.purgeBeforeCreate(
                Build.VERSION.SDK_INT,
                appSettings.wifiDirectStableIdentity,
                appSettings.wifiDirectRotationPending,
            )
        ) {
            // Consumed here, not after the create: a stop() landing mid-purge must not leave
            // the request behind to purge a group nobody asked to rename.
            appSettings.wifiDirectRotationPending = false
            // Removing our Handler callbacks does not revoke a listener held by the framework.
            // Fence the purge itself, not only its create continuation, against a stopped owner.
            P2pPersistentGroupPurge.purge(
                mgr, ch, localDeviceAddress, handler, isCurrent = { gen == generation },
            ) { verdict ->
                if (!supersededByStop(gen, "Native AA group recreate")) {
                    lastPersistentPurgeVerdict = verdict
                    AppLog.i("WifiDirectManager: persistent profile purge: $verdict")
                    create()
                }
            }
        } else {
            appSettings.wifiDirectRotationPending = false
            lastPersistentPurgeVerdict = null
            create()
        }
    }
    markP2pRequest()
    mgr.removeGroup(ch, object : WifiP2pManager.ActionListener {
        override fun onSuccess() { createFresh() }
        override fun onFailure(reason: Int) {
            AppLog.i("WifiDirectManager: Native AA removeGroup before recreate failed (reason=${getP2pErrorString(reason)}); expected if no group existed")
            createFresh()
        }
    })
}

/** Recover a native quiet-host group when the phone never joins: recreate a fresh one, and
 *  after a couple of tries drop the band request entirely and let the platform choose. Bounded
 *  by [WifiDirectManager.MAX_NATIVE_JOIN_RECREATES], and stood down entirely by [NativeJoinRecoveryPolicy] while
 *  the phone has never opened the Bluetooth channel that hands it the credentials. */
internal fun WifiDirectManager.recoverNativeGroup(reason: String, ignoreClientList: Boolean = false) {
    cancelNativeJoinWatchdog()
    // A phone that left at the supplicant layer can stay on the client list, which is exactly
    // the state the stale-group path exists to repair, so that caller opts out of this guard.
    if (!ignoreClientList && isClientConnected) return
    if (isNativeSessionConnected?.invoke() == true) {
        AppLog.i("WifiDirectManager: recoverNativeGroup() called but a session is already connected — not tearing down a working connection.")
        nativeRecreateCount = 0
        return
    }
    val dialledThisArming = isPhoneEverOpenedAaChannel?.invoke() ?: true
    when (NativeJoinRecoveryPolicy.step(dialledThisArming, nativeRecreateCount, WifiDirectManager.MAX_NATIVE_JOIN_RECREATES)) {
        NativeJoinRecoveryPolicy.Step.HOLD_PHONE_NEVER_DIALLED -> {
            AppLog.i("WifiDirectManager: Native AA — the phone has not opened the Android Auto Bluetooth channel since this attempt started, so it was never handed these credentials; recreating the WiFi group would not be the repair. Leaving it up.")
            return
        }
        NativeJoinRecoveryPolicy.Step.GIVE_UP -> {
            AppLog.w("WifiDirectManager: Native AA — phone still not connected after $nativeRecreateCount recreations ($reason); giving up until the next start.")
            return
        }
        NativeJoinRecoveryPolicy.Step.RECREATE -> Unit
    }
    val screen = ScreenPower.isInteractive(context)
    // The watchdog asks again, so a recreate that the wake does not rebuild is not lost.
    if (WirelessSleepHold.refusesGroupRecreate(WirelessSleepHold.isAsleep(screen), WirelessSleepHold.startedByUser)) {
        if (WirelessSleepHold.hold(force = true)) {
            AppLog.i("WifiDirectManager: Native AA recovery ($reason) held while the screen is off. " +
                "The screen coming on re-arms the group.")
        }
        armNativeJoinWatchdog()
        return
    }
    nativeRecreateCount++
    val forceStandard = nativeRecreateCount >= WifiDirectManager.NATIVE_FORCE_STANDARD_AFTER
    // Not "forcing 2.4GHz", which this line claimed for as long as it has existed: forceStandard
    // calls the no-band createGroup, so what actually happens is that the platform chooses.
    AppLog.w("WifiDirectManager: Native AA recovery ($reason): recreate attempt $nativeRecreateCount/$WifiDirectManager.MAX_NATIVE_JOIN_RECREATES${if (forceStandard) ", dropping the band request and letting this unit choose" else ""}.")
    recreateNativeGroup(forceStandard)
}

/** (Re)arm the native join watchdog; no-op unless we are a native-mode group owner with no
 *  client yet. */
/**
 * Arms the join watchdog, at most once per group.
 *
 * [groupSsid] identifies the group this is being armed for. `onGroupInfoAvailable` fires three or
 * four times per group and once more for every CONNECTION_CHANGED, and re-arming pushed the
 * deadline out by the full timeout each time - so a phone retrying its join at any cadence faster
 * than the timeout starved the watchdog indefinitely and the bounded recovery it exists to run
 * never ran. Pass null where the re-arm is a real state change (a client leaving, WiFi coming
 * back), which resets the identity and lets the next group arm afresh.
 */
internal fun WifiDirectManager.armNativeJoinWatchdog(groupSsid: String? = null) {
    if (groupSsid != null && groupSsid == nativeJoinWatchdogSsid) return
    nativeJoinWatchdogSsid = groupSsid
    handler.removeCallbacks(nativeJoinWatchdog)
    // A proven group arms too: its client list can still name a phone that has gone, and the
    // watchdog is what notices the phone stopped coming back to it.
    if (isNativeAaMode() && isGroupOwner && isNativeSessionConnected?.invoke() != true &&
        (!isClientConnected || nativeGroupHostedSession)) {
        handler.postDelayed(nativeJoinWatchdog, WifiDirectManager.NATIVE_JOIN_TIMEOUT_MS)
    }
}

internal fun WifiDirectManager.cancelNativeJoinWatchdog() {
    handler.removeCallbacks(nativeJoinWatchdog)
}
