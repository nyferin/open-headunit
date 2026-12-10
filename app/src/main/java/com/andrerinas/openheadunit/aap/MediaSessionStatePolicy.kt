package com.andrerinas.openheadunit.aap

import android.os.Build
import android.support.v4.media.session.PlaybackStateCompat
import com.andrerinas.openheadunit.aap.protocol.proto.MediaPlayback

/** The media session state for the phone's playback status. A pause stays a pause, not a stop. */
object MediaSessionStatePolicy {

    /** Whether the phone paused. A status with no state keeps the last answer. */
    fun phonePaused(state: MediaPlayback.MediaPlaybackStatus.State?, lastPaused: Boolean): Boolean =
        if (state == null) lastPaused else state == MediaPlayback.MediaPlaybackStatus.State.PAUSED

    fun sessionState(isPlaying: Boolean, paused: Boolean): Int = when {
        isPlaying -> PlaybackStateCompat.STATE_PLAYING
        paused -> PlaybackStateCompat.STATE_PAUSED
        else -> PlaybackStateCompat.STATE_STOPPED
    }

    /**
     * When Audio Sink is off, audio plays on the phone rather than AA audio channels, so once
     * Channel.ID_MPB playback status is synced, an AA audio-focus release must not overwrite
     * phone playback state with STOPPED.
     */
    fun shouldApplyAudioFocusChange(
        audioSinkEnabled: Boolean,
        syncAaMetadata: Boolean,
        lastAaPlaybackIsPlaying: Boolean?,
    ): Boolean = audioSinkEnabled || !syncAaMetadata || lastAaPlaybackIsPlaying == null

    /**
     * On Android 11+, SystemUI's MediaStyle player derives live progress from PlaybackStateCompat,
     * so re-posting the notification when only playback position changed is redundant churn.
     */
    fun shouldSkipNotificationPositionTick(sdkInt: Int, hasMediaSessionToken: Boolean): Boolean =
        sdkInt >= Build.VERSION_CODES.R && hasMediaSessionToken
}
