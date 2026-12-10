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

/** WPP status parsing and protobuf send/read helpers, moved out of NativeAaHandshakeManager. */
/**
 * The status field of a message that carries one, or null when it has none, when the message
 * cannot be parsed, or when the type does not have one.
 *
 * Null is deliberately not a failure: [WppHandshakeSession] only ever treats a non-null,
 * non-zero status as the phone reporting trouble, so a message we fail to decode can never
 * abort a handshake that was going fine.
 */
internal fun NativeAaHandshakeManager.parseStatus(msg: NativeAaHandshakeManager.ProtobufMessage): Int? = try {
    when (msg.type) {
        WppMessageType.VERSION_RESPONSE ->
            Wireless.WifiVersionResponse.parseFrom(msg.payload).let { if (it.hasStatus()) it.status else null }
        WppMessageType.CONNECT_STATUS ->
            Wireless.WifiConnectStatus.parseFrom(msg.payload).let { if (it.hasStatus()) it.status else null }
        WppMessageType.START_RESPONSE ->
            Wireless.WifiStartResponse.parseFrom(msg.payload).let { if (it.hasStatus()) it.status else null }
        else -> null
    }
} catch (e: Exception) {
    AppLog.d("NativeAA: Could not parse Type ${msg.type} payload (${msg.payload.size} bytes): ${e.message}")
    null
}

/** Says what a received message actually contained, where that is worth having in a log. */
internal fun NativeAaHandshakeManager.logReceivedDetail(msg: NativeAaHandshakeManager.ProtobufMessage) {
    try {
        when (msg.type) {
            WppMessageType.VERSION_RESPONSE -> {
                val v = Wireless.WifiVersionResponse.parseFrom(msg.payload)
                val device = if (v.hasDeviceInfo()) {
                    // The phone's name and Bluetooth address, printed only when present.
                    val extra = listOfNotNull(
                        v.deviceInfo.deviceName.takeIf { v.deviceInfo.hasDeviceName() && it.isNotEmpty() },
                        v.deviceInfo.bluetoothAddress.takeIf { v.deviceInfo.hasBluetoothAddress() && it.isNotEmpty() },
                    ).joinToString(" ") { "unknown=$it" }
                    " device=${v.deviceInfo.deviceId} lifetime=${v.deviceInfo.connectivityLifetimeId}" +
                        if (extra.isNotEmpty()) " $extra" else ""
                } else ""
                // The phone's own answer to which band it wants (2.4-only / 5-only / dual). The
                // one place it says so, and the only check on a channel we cannot read back.
                val channelType =
                    if (v.hasSelectedWifiChannelType()) " channelType=${v.selectedWifiChannelType}" else ""
                AppLog.i("NativeAA: [RX] WifiVersionResponse v${v.major}.${v.minor} status=${WppStatus.describe(if (v.hasStatus()) v.status else null)}$channelType$device")
            }
            WppMessageType.CONNECT_STATUS -> {
                val s = Wireless.WifiConnectStatus.parseFrom(msg.payload)
                // The hint is the phone's own words for a refusal, and the only one it sends.
                val hint = if (s.hasErrorMessageHint()) " hint=\"${s.errorMessageHint}\"" else ""
                AppLog.i("NativeAA: [RX] WifiConnectStatus status=${WppStatus.describe(if (s.hasStatus()) s.status else null)}$hint (SUCCESS = the phone got onto our network)")
                ConnectionStageTracker.report(ConnectionStage.PHONE_JOINING)
            }
            // Ours to send and never to receive: the phone's own dispatcher answers one of
            // these with an exception rather than a reply. Named so a capture says so.
            WppMessageType.CONNECTION_REJECTION ->
                AppLog.w("NativeAA: [RX] WifiConnectionRejection, which the phone should never send")
            WppMessageType.START_REQUEST ->
                AppLog.i("NativeAA: [RX] WifiStartRequest from the phone, ignored on purpose")
            WppMessageType.START_RESPONSE -> {
                val r = Wireless.WifiStartResponse.parseFrom(msg.payload)
                val port = if (r.hasPort()) ":${r.port}" else ""
                AppLog.i("NativeAA: [RX] WifiStartResponse ip=${r.ipAddress}$port status=${WppStatus.describe(if (r.hasStatus()) r.status else null)}")
                ConnectionStageTracker.report(ConnectionStage.PHONE_JOINING)
            }
        }
    } catch (e: Exception) {
        AppLog.d("NativeAA: Type ${msg.type} payload did not parse for logging: ${e.message}")
    }
}

internal fun NativeAaHandshakeManager.sendWifiStartRequest(output: OutputStream, ip: String, port: Int) {
    val request = WppMessages.startRequest(ip, port)
    sendProtobuf(output, request.toByteArray(), WppMessageType.START_REQUEST)
}

/**
 * Declares our protocol version and who we are, and where the phone can reach us over TCP when
 * that is safe to say. Real head units open with this, and it is what carries the endpoint.
 *
 * [WppEndpointPolicy] holds the endpoint back on a network the phone would later fail to find,
 * which is worse than staying quiet: it stores what we advertise and dials it in preference to
 * running this handshake again. On WiFi Direct that is decided by whether this unit's group has
 * been seen to keep its name and address, which travels with the credentials.
 *
 * Returns the network whose endpoint went out, or null when none did. That is the WPP-over-TCP
 * endpoint (5299) the phone stores; the projection address (5288) is Type 1's, not this one's.
 */
internal fun NativeAaHandshakeManager.sendWifiVersionRequest(
    output: OutputStream,
    transport: NativeStrategy,
    alreadyAdvertised: NativeNetworkCredentials?,
): NativeNetworkCredentials? {
    val snapshot = credentials
    // Resolved once: the endpoint below and the channel list further down describe the same
    // group, and an endpoint is only advertised for a channel the phone can match.
    val sessionChannel = WppSessionChannelPolicy.resolve(
        groupFrequencyMhz = WifiBandCapability.sessionFrequencyMhz(),
        stationFrequencyMhz = WifiBandCapability.stationFrequencyMhz(context),
        associated = WifiBandCapability.stationAssociated(context),
    )
    val decision = WppEndpointPolicy.decide(
        transport,
        wppTcpServer?.listeningPort,
        snapshot?.identity ?: GroupIdentityStability.UNPROVEN,
        sessionChannel,
        settings.wppRefusedChannelMhz,
    )
    // A repeat after the network changed: the phone may already hold the first endpoint, so
    // this one must not quietly become the exchange's new baseline. The check before Type 1
    // ends the exchange instead.
    val rebases = decision is WppEndpointDecision.Advertise && alreadyAdvertised != null &&
        snapshot != null && !alreadyAdvertised.sameNetworkAs(snapshot)
    val endpoint = when {
        decision is WppEndpointDecision.Withhold -> {
            AppLog.i("NativeAA: not advertising WPP over TCP: ${decision.reason}")
            null
        }
        rebases -> {
            AppLog.w("NativeAA: repeating Type 4 without an endpoint; the one already sent was for ${alreadyAdvertised?.ssid}, not ${snapshot?.ssid}.")
            null
        }
        snapshot != null && decision is WppEndpointDecision.Advertise ->
            WppMessages.endpoint(snapshot.ip, decision.port).also {
                AppLog.i("NativeAA: advertising WPP over TCP at ${it.ip}:${it.port}")
                recordAdvertisedEndpoint(transport, snapshot)
            }
        else -> null
    }
    val channelType = WppChannelTypePolicy.forHeadUnit(WifiBandCapability.supports5Ghz(context))
    // The endpoint gate above still sees Unavailable and withholds WPP. For the Bluetooth
    // handoff, this 2.4-GHz-only unit can truthfully advertise its supported capability list
    // even though the legacy API cannot report the current group's one channel. Keep this list
    // separate from endpoint policy: it is not a claim about the group frequency.
    val channels = WppBluetoothCapabilityPolicy.channelsFor(
        sessionChannel,
        WifiBandCapability.supports5Ghz(context),
    )
    AppLog.i(
        "NativeAA: [TX] version request channel type=$channelType channels=$channels" +
            if (channelType == null || channels.isEmpty()) " ($sessionChannel)" else ""
    )
    val request = WppMessages.versionRequest(carInfo(), endpoint, channelType, channels)
    sendProtobuf(output, request.toByteArray(), WppMessageType.VERSION_REQUEST)
    return snapshot.takeIf { endpoint != null }
}

/** Remembers the network an endpoint went out under, which is the one the phone will insist on. */
internal fun NativeAaHandshakeManager.recordAdvertisedEndpoint(transport: NativeStrategy, snapshot: NativeNetworkCredentials?) {
    val creds = snapshot ?: return
    if (transport == NativeStrategy.HOTSPOT) {
        val ap = SoftApEndpointStabilityPolicy.advertisement(creds.ssid, creds.psk, creds.bssid, creds.ip) ?: return
        if (settings.softApAdvertisedEndpoint != ap) settings.softApAdvertisedEndpoint = ap
        return
    }
    SoftApEndpointStabilityPolicy.advertisement(creds.ssid, creds.psk, creds.bssid, creds.ip)?.let {
        if (settings.wifiDirectAdvertisedEndpoint != it) settings.wifiDirectAdvertisedEndpoint = it
    }
    val pair = EndpointRetirementPolicy.recordsAdvertisement(transport, creds.ssid, creds.psk) ?: return
    if (settings.wifiDirectAdvertisedIdentity != pair) settings.wifiDirectAdvertisedIdentity = pair
}

/** The advertised pair when the group on the air is the one being retired, else null. */
internal fun NativeAaHandshakeManager.retiringIdentity(): StoredP2pIdentity? {
    val creds = credentials ?: return null
    val advertised = settings.wifiDirectAdvertisedIdentity ?: return null
    return advertised.takeIf {
        EndpointRetirementPolicy.isRetiring(
            advertised, settings.wifiDirectStableIdentity, settings.wifiDirectGroupIdentity,
            Build.VERSION.SDK_INT >= P2pIdentityRotationPolicy.NAMED_CREATE_SDK,
            settings.wifiDirectRotationPending, creds.ssid, creds.psk,
        )
    }
}

/** Forgets the advertised pair once a phone has been rejected on it or came back over Bluetooth. */
internal fun NativeAaHandshakeManager.retireAdvertisedEndpoint(how: String) {
    val retiring = retiringIdentity() ?: return
    settings.wifiDirectAdvertisedIdentity = null
    AppLog.i("NativeAA: the WPP endpoint advertised under ${retiring.networkName} is retired ($how); the next bring-up uses the current identity.")
}

/**
 * Opens the WPP-over-TCP listener.
 *
 * Everything it needs is read through callbacks rather than handed over once: the credentials
 * resolve after this runs and are redelivered several times per group, so a snapshot taken here
 * would be stale by the time a phone dialled in.
 */
internal fun NativeAaHandshakeManager.startWppTcpServer() {
    if (wppTcpServer != null) return
    val server = WppTcpServer(context, scope, object : WppTcpServer.Callbacks {
        override fun credentials(): NativeNetworkCredentials? = this@startWppTcpServer.credentials

        // The hosted transport, not the saved one: see handleHandshake().
        override fun strategy(): NativeStrategy = launcher.strategy

        override fun carInfo(): Wireless.WppCarInfo = this@startWppTcpServer.carInfo()

        // isActive(), not isStarted(): the question is whether a phone sent back to Bluetooth
        // right now would find the listeners open, not whether they were ever brought up.
        override fun canRunRfcomm(): Boolean = isActive()

        override fun projectionSessionUp(): Boolean = commManager.isConnected

        override fun projectionEndpoint(network: NativeNetworkCredentials): Pair<String, Int>? =
            network.ip.takeIf { it.isNotBlank() }?.let { it to 5288 }

        override fun noteDialRefused() { dialRefusedSinceLastLanding = true }

        override fun retiringNetworkName(): String? = retiringIdentity()?.networkName

        override fun noteEndpointRetired() = retireAdvertisedEndpoint("the phone's dial was rejected")

        override fun noteEndpointAdvertised(credentials: NativeNetworkCredentials) =
            recordAdvertisedEndpoint(launcher.strategy, credentials)
    })
    wppTcpServer = server
    server.start()
}

/** Our identity, from the same settings ServiceDiscoveryResponse announces. */
internal fun NativeAaHandshakeManager.carInfo(): Wireless.WppCarInfo = WppMessages.carInfo(
    vehicleMake = settings.vehicleMake,
    vehicleModel = settings.vehicleModel,
    vehicleYear = settings.vehicleYear,
    vehicleId = settings.vehicleId,
    headUnitMake = settings.headUnitMake,
    headUnitModel = settings.headUnitModel
)

/**
 * Sends the credentials.
 *
 * All five fields go out every time, including an empty [bssid] where we have no real address:
 * the schema the other implementations use marks bssid, security_mode and access_point_type
 * `required`, and aa-proxy-rs sets an empty string on the one path where it has no MAC rather
 * than dropping the field. Omitting it risks a strict parser rejecting the whole message, which
 * would surface as silence rather than as the specific refusal an empty one produces.
 *
 * [identity] decides the access-point type: a network the phone should not keep is announced
 * DYNAMIC so it never stores one whose address has moved.
 */
internal fun NativeAaHandshakeManager.sendWifiSecurityResponse(
    output: OutputStream,
    ssid: String,
    key: String,
    bssid: String?,
    identity: GroupIdentityStability
) {
    val response = WppMessages.infoResponse(ssid, key, bssid, identity)
    sendProtobuf(output, response.toByteArray(), WppMessageType.INFO_RESPONSE)
}

internal fun NativeAaHandshakeManager.sendProtobuf(output: OutputStream, data: ByteArray, type: Int) {
    output.write(WppFraming.encodeFrame(data, type))
    output.flush()
    // Not "successfully delivered": write() and flush() returned, nothing more. A stack that
    // accepts the write and puts nothing on the air logs every send exactly like this, so the
    // old wording made a dead radio read as a textbook handshake. Proof is the phone's reply.
    AppLog.i("NativeAA: [TX] Wrote TYPE $type (size ${data.size}) to Bluetooth (write() returned; delivery unconfirmed)")
}

internal fun NativeAaHandshakeManager.readProtobuf(input: DataInputStream): NativeAaHandshakeManager.ProtobufMessage {
    val header = ByteArray(WppFraming.HEADER_SIZE)
    input.readFully(header)
    val size = WppFraming.decodePayloadSize(header)
    val type = WppFraming.decodeType(header)
    val payload = if (size > 0) {
        val p = ByteArray(size)
        input.readFully(p)
        p
    } else ByteArray(0)
    return NativeAaHandshakeManager.ProtobufMessage(type, payload)
}
