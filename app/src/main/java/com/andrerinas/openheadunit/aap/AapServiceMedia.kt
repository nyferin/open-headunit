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

/** Media session and notification handling, moved out of AapService. */
internal fun AapService.shouldSyncAaMediaMetadata(): Boolean {
    return MediaSessionActivationPolicy.shouldSyncAaMetadata(
        isLoopbackSession = commManager.isLoopbackSession,
        userPreference = App.provide(this).settings.syncMediaSessionWithAaMetadata
    )
}

/**
 * Whether a Native AA poke or handshake is in flight, for callers outside the service that
 * cannot reach the launcher. Null when Native is not the armed mode.
 */
internal fun AapService.nativeAttemptInFlight(): Boolean? =
    (wifiLauncherManager.active as? WifiLauncherNative)?.handshakeManager?.isAttemptInFlight()


internal fun AapService.applyPlaceholderMediaMetadata() {
    if (!shouldActivateMediaSession()) {
        safeMediaSessionCall { it.setMetadata(null) }
        return
    }
    safeMediaSessionCall {
        it.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, getString(R.string.video))
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, getString(R.string.media_session_aa_status_placeholder))
                .build()
        )
    }
}

internal fun AapService.refreshMediaSessionMetadataForPrefsChange() {
    if (isDestroying) return
    val sync = shouldSyncAaMediaMetadata()
    if (!sync) {
        applyPlaceholderMediaMetadata()
        cachedAaAlbumArtBitmap = null
        cancelMediaNotification()
    } else {
        val last = lastAaMediaMetadata
        if (last != null) {
            scheduleApplyAaMediaMetadata(last)
        } else {
            applyPlaceholderMediaMetadata()
            cachedAaAlbumArtBitmap = null
            cancelMediaNotification()
        }
        refreshMediaSessionState()
    }
}

internal fun AapService.clearAaPresentationMetadata() {
    mediaMetadataDecodeJob?.cancel()
    mediaMetadataDecodeJob = null
    lastAaMediaMetadata = null
    cachedAaAlbumArtBitmap = null
    cancelMediaNotification()
    applyPlaceholderMediaMetadata()
}

internal fun AapService.onAaPresentationClosed(session: AaPresentationSession) {
    if (!isDestroying && aaPresentationSession === session) clearAaPresentationMetadata()
    // Keep the last playback state until onDisconnected records resume intent. A new
    // session resets it on its first update even if that state-flow emission was skipped.
}

internal fun AapService.acceptPresentationSession(session: AaPresentationSession): Boolean {
    if (isDestroying || !session.isActive) return false
    if (aaPresentationSession !== session) {
        // StateFlow may skip a short Disconnected state. The first update of a new session
        // must still start without the previous title, position or in-flight artwork.
        if (aaPresentationSession != null) clearAaPresentationMetadata()
        lastAaPlaybackPositionMs = 0L
        lastAaPlaybackIsPlaying = null
        lastAaPlaybackPaused = false
        aaPresentationSession = session
    }
    return true
}

internal fun AapService.onAaMediaMetadataFromPhone(meta: MediaPlayback.MediaMetaData, session: AaPresentationSession) {
    if (!acceptPresentationSession(session)) return
    val previous = lastAaMediaMetadata
    val trackChanged = previous != null && (previous.song != meta.song || previous.artist != meta.artist)
    lastAaMediaMetadata = meta
    if (trackChanged) {
        lastAaPlaybackPositionMs = 0L
    }
    if (!shouldSyncAaMediaMetadata()) return
    // Avoid showing a previous track's art with new title/artist until decode finishes.
    cachedAaAlbumArtBitmap = null
    if (trackChanged) {
        refreshMediaSessionState()
    }
    scheduleApplyAaMediaMetadata(meta)
}

internal fun AapService.onAaPlaybackStatusFromPhone(status: MediaPlayback.MediaPlaybackStatus, session: AaPresentationSession) {
    if (!acceptPresentationSession(session)) return
    if (status.hasPlaybackSeconds()) {
        lastAaPlaybackPositionMs = status.playbackSeconds.protoUint32ToLong() * 1000L
    }
    val isPlayingFromStatus = resolveIsPlayingFromStatus(status)
    lastAaPlaybackIsPlaying = isPlayingFromStatus
    mediaSessionIsPlaying = isPlayingFromStatus
    lastAaPlaybackPaused = MediaSessionStatePolicy.phonePaused(
        if (status.hasState()) status.state else null, lastAaPlaybackPaused,
    )

    if (!shouldSyncAaMediaMetadata()) return
    updateMediaSessionState(isPlayingFromStatus, lastAaPlaybackPaused)
    lastAaMediaMetadata?.let { updateMediaNotification(it) }
}

internal fun AapService.resolveIsPlayingFromStatus(status: MediaPlayback.MediaPlaybackStatus): Boolean {
    if (!status.hasState()) return lastAaPlaybackIsPlaying ?: mediaSessionIsPlaying
    return when (status.state) {
        MediaPlayback.MediaPlaybackStatus.State.PLAYING -> true
        MediaPlayback.MediaPlaybackStatus.State.STOPPED,
        MediaPlayback.MediaPlaybackStatus.State.PAUSED -> false
    }
}

internal fun AapService.updateMediaNotification(meta: MediaPlayback.MediaMetaData) {
    if (!shouldSyncAaMediaMetadata()) return
    val isPlaying = lastAaPlaybackIsPlaying ?: mediaSessionIsPlaying
    val token = mediaSession?.sessionToken
    val snapshot = AapService.MediaNotificationSnapshot(
        song = meta.song,
        artist = meta.artist,
        album = meta.album,
        durationSeconds = if (meta.hasDurationSeconds()) meta.durationSeconds.protoUint32ToLong() else 0L,
        isPlaying = isPlaying,
        albumArt = cachedAaAlbumArtBitmap,
        token = token
    )
    if (MediaSessionStatePolicy.shouldSkipNotificationPositionTick(Build.VERSION.SDK_INT, token != null) &&
        snapshot == lastMediaNotificationSnapshot
    ) {
        return
    }
    lastMediaNotificationSnapshot = snapshot
    mediaNotification.notify(
        metadata = meta,
        playbackSeconds = lastAaPlaybackPositionMs / 1000L,
        isPlaying = isPlaying,
        albumArtBitmap = cachedAaAlbumArtBitmap,
        mediaSessionToken = token
    )
}

internal fun AapService.scheduleApplyAaMediaMetadata(meta: MediaPlayback.MediaMetaData) {
    val session = aaPresentationSession ?: return
    if (!session.isActive) return
    mediaMetadataDecodeJob?.cancel()
    mediaMetadataDecodeJob = serviceScope.launch(Dispatchers.Default) {
        val bytes = if (meta.hasAlbumArt() && !meta.albumArt.isEmpty) meta.albumArt.toByteArray() else null
        val bitmap = bytes?.let { decodeAlbumArt(it) }
        if (!isActive) return@launch
        withContext(Dispatchers.Main) {
            if (isDestroying || !session.isActive || aaPresentationSession !== session) return@withContext
            if (!shouldSyncAaMediaMetadata()) return@withContext
            // Drop stale decode results if newer metadata arrived while we were decoding.
            if (lastAaMediaMetadata !== meta) return@withContext
            cachedAaAlbumArtBitmap = bitmap
            applyAaMediaMetadataToSession(meta, bitmap)
            updateMediaNotification(meta)
        }
    }
}

internal fun AapService.decodeAlbumArt(bytes: ByteArray): Bitmap? {
    if (bytes.isEmpty()) return null
    return try {
        val opts = BitmapFactory.Options()
        opts.inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) {
            opts.inJustDecodeBounds = false
            opts.inSampleSize = 1
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }
        var sampleSize = 1
        val maxDim = 720
        while (opts.outWidth / sampleSize > maxDim || opts.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        opts.inJustDecodeBounds = false
        opts.inSampleSize = sampleSize
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    } catch (_: OutOfMemoryError) {
        null
    }
}

internal fun AapService.applyAaMediaMetadataToSession(meta: MediaPlayback.MediaMetaData, albumArt: Bitmap?) {
    if (!shouldSyncAaMediaMetadata()) return
    if (mediaSession == null) return
    val title = when {
        meta.hasSong() && meta.song.isNotBlank() -> meta.song
        else -> getString(R.string.video)
    }
    val artist = when {
        meta.hasArtist() && meta.artist.isNotBlank() -> meta.artist
        else -> getString(R.string.media_session_aa_status_placeholder)
    }
    val b = MediaMetadataCompat.Builder()
        .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
        .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
    if (meta.hasAlbum() && meta.album.isNotBlank()) {
        b.putString(MediaMetadataCompat.METADATA_KEY_ALBUM, meta.album)
    }
    if (meta.hasDurationSeconds()) {
        val durationSec = meta.durationSeconds.protoUint32ToLong()
        if (durationSec > 0L) {
            b.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationSec * 1000L)
        }
    }
    if (albumArt != null) {
        b.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, albumArt)
    }
    safeMediaSessionCall { it.setMetadata(b.build()) }
}
