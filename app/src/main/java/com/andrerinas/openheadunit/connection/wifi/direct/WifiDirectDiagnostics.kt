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

/** Wi-Fi country and BSSID source dumps and MAC lookups, moved out of WifiDirectManager. */
/**
 * Every source that might name this unit's regulatory domain, one line each.
 *
 * Once per process, at the first group bring-up, because it is a fact about the hardware and a
 * reader needs it in every log: which 5 GHz channels a group owner may use is the domain's answer,
 * not ours, and a refusal reads identically to a bug without it.
 */
internal fun WifiDirectManager.logWifiCountrySourceDump() {
    if (countrySourceDumped) return
    countrySourceDumped = true
    val sources = wifiCountrySources()
    AppLog.i("WifiDirectManager: == WiFi regulatory domain source dump ==")
    for ((label, value) in sources) {
        AppLog.i("WifiDirectManager:   ${label.padEnd(34)} = ${value ?: "null"}")
    }
    AppLog.i("WifiDirectManager: == end, ${WifiCountryPolicy.describe(sources)} ==")
}

/**
 * Ordered as `WifiCountryCode.pickCountryCode()` orders them, telephony before the baked-in
 * default, so the dump can be read against what the framework itself would have chosen.
 */
internal fun WifiDirectManager.wifiCountrySources(): Map<String, String?> {
    fun attempt(read: () -> String?) = try { read()?.trim()?.ifEmpty { null } } catch (e: Exception) { "err: ${e.message}" }
    val telephony = try {
        context.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
    } catch (e: Exception) { null }
    // Read-only diagnostics: use the legacy table on API 16 and label the table actually read.
    val globalSettings = Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1
    val sources = linkedMapOf<String, String?>(
        "TelephonyManager.networkCountry" to attempt { telephony?.networkCountryIso },
        "TelephonyManager.simCountry" to attempt { telephony?.simCountryIso },
        "${if (globalSettings) "Settings.Global" else "Settings.System"} wifi_country_code" to attempt {
            if (globalSettings) {
                Settings.Global.getString(context.contentResolver, "wifi_country_code")
            } else {
                Settings.System.getString(context.contentResolver, "wifi_country_code")
            }
        },
    )
    for (key in WifiDirectManager.COUNTRY_PROPERTY_KEYS) {
        sources["property $key"] = SystemProperties.get(key, "").trim().ifEmpty { null }
    }
    // Authoritative where it answers, and refused on most units: it is @hide behind
    // CONNECTIVITY_INTERNAL from API 28. Attempted anyway for head units that run this app as
    // system, the same bet SoftApConfigCompat makes.
    sources["WifiManager.getCountryCode()"] = attempt {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wm?.javaClass?.getMethod("getCountryCode")?.invoke(wm) as? String
    }
    // Last, and labelled: this is what the user set the screen to, not what the radio obeys.
    sources["Locale.getDefault() (UI, not radio)"] = attempt {
        java.util.Locale.getDefault().country
    }
    return sources
}

/**
 * Every BSSID source and what each answered, printed once per group.
 *
 * With nine of them in the chain, "all fallbacks failed" tells a reporter's log nothing about
 * which hardware refused what. This is the block to ask for, and it turns a second test build
 * into a paste.
 */
internal fun WifiDirectManager.logBssidSourceDump(
    group: WifiP2pGroup,
    iface: String?,
    ssid: String?,
    staticOverride: String?,
    apOverride: String?
) {
    if (ssid != null && ssid == lastBssidDumpSsid) return
    lastBssidDumpSsid = ssid
    fun report(label: String, value: String?) =
        AppLog.i("WifiDirectManager:   ${label.padEnd(32)} = ${value ?: "null"}")
    AppLog.i("WifiDirectManager: == BSSID source dump (iface=${iface ?: "unknown"}) ==")
    report("WiFi Direct override (Settings)", staticOverride)
    report("access point override (Settings)", apOverride)
    report("getGroupOwnerBssid()", getGroupOwnerBssid(group))
    report("IPv6 link-local ($iface)", InterfaceMacReader.fromIpv6LinkLocal(iface, P2pInterfaceNamePolicy::canCarryGroupAddress))
    report("IPv6 link-local (any p2p/ap)", InterfaceMacReader.fromIpv6LinkLocal(null, P2pInterfaceNamePolicy::canCarryGroupAddress))
    report("NetworkInterface.hardwareAddress", getWifiDirectMac(iface))
    report("lastKnownBssid ($lastKnownBssidIface)", lastKnownBssid)
    report("requestDeviceInfo", localDeviceAddress)
    report("group.owner.deviceAddress", group.owner?.deviceAddress)
    report("sysfs / ip link", getMacFromShell(iface))
    report("Settings.Secure p2p address", try {
        Settings.Secure.getString(context.contentResolver, "wifi_p2p_device_address")
    } catch (e: Exception) {
        "err: ${e.message}"
    })
    report("reflection over WifiP2pGroup", getMacFromReflection(group))
    AppLog.i("WifiDirectManager: == end BSSID source dump ==")
}

/**
 * Last-resort BSSID lookup: reflect over every declared field (including inherited ones) of
 * the WifiP2pGroup and its owner WifiP2pDevice, looking for any String that looks like a MAC
 * and isn't one of the known privacy-masked placeholders. Some OEM builds mask the public
 * NetworkInterface/deviceAddress getters but leave other internal fields populated with the
 * real value.
 */
internal fun WifiDirectManager.getMacFromReflection(group: WifiP2pGroup): String? {
    val candidates = listOfNotNull(group, group.owner)
    for (obj in candidates) {
        var klass: Class<*>? = obj.javaClass
        while (klass != null) {
            for (field in klass.declaredFields) {
                try {
                    field.isAccessible = true
                    val value = field.get(obj) as? String ?: continue
                    if (MacAddressPolicy.isUsable(value)) {
                        AppLog.d("WifiDirectManager: getMacFromReflection found candidate in ${klass.simpleName}.${field.name}: $value")
                        return value
                    }
                } catch (e: Exception) {
                    // Ignore inaccessible/incompatible fields and keep scanning.
                }
            }
            klass = klass.superclass
        }
    }
    return null
}

internal fun WifiDirectManager.getMacFromShell(iface: String?): String? {
    // Fallback: If iface is null, try to find a p2p interface name
    val targetIface = iface ?: getInterfaceByIp("192.168.49.1") ?: discoveredInterface

    if (targetIface != null) {
        // Try reading directly from sysfs
        try {
            val file = File("/sys/class/net/$targetIface/address")
            if (file.exists()) {
                val mac = file.readText().trim().lowercase()
                if (mac.isNotEmpty() && mac != "00:00:00:00:00:00" && mac != "02:00:00:00:00:00") {
                    AppLog.i("WifiDirectManager: MAC retrieved via sysfs ($targetIface): $mac")
                    return mac
                }
            }
        } catch (e: Exception) {}

        // Try ip link
        try {
            val process = Runtime.getRuntime().exec("ip link show $targetIface")
            val reader = process.inputStream.bufferedReader()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val match = Regex("link/ether (([0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2})").find(line ?: "")
                if (match != null) {
                    val mac = match.groupValues[1].lowercase()
                    if (mac != "00:00:00:00:00:00" && mac != "02:00:00:00:00:00") return mac
                }
            }
        } catch (e: Exception) {}
    }

    // LAST RESORT: scan sysfs for a P2P interface, and only a P2P interface. This used to take
    // any name carrying "wlan" or "ap" too, in whatever order the directory listed them, and
    // answered with the station's address on a unit whose group was up on p2p-wlan0-12.
    AppLog.i("WifiDirectManager: getMacFromShell: Target failed, scanning P2P interfaces in sysfs...")
    try {
        val netDir = File("/sys/class/net")
        val interfaces = netDir.listFiles()
        if (interfaces != null) {
            for (dir in interfaces) {
                if (P2pInterfaceNamePolicy.canCarryGroupAddress(dir.name)) {
                    val addrFile = File(dir, "address")
                    if (addrFile.exists()) {
                        val mac = addrFile.readText().trim().lowercase()
                        if (mac.isNotEmpty() && mac != "00:00:00:00:00:00" && mac != "02:00:00:00:00:00") {
                            AppLog.i("WifiDirectManager: Last resort MAC found on ${dir.name}: $mac")
                            return mac
                        }
                    }
                }
            }
        }
    } catch (e: Exception) {}

    return null
}
