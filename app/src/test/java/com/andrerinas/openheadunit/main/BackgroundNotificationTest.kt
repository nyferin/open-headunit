package com.andrerinas.openheadunit.main

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.support.v4.media.session.MediaSessionCompat
import android.view.KeyEvent
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.AppComponent
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.aap.protocol.proto.MediaPlayback
import com.andrerinas.openheadunit.contract.KeyIntent
import com.andrerinas.openheadunit.contract.MediaKeyIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class BackgroundNotificationTest {

    private fun testContext(): Pair<Context, NotificationManager> {
        val base = RuntimeEnvironment.getApplication()
        val notificationManager = base.getSystemService(NotificationManager::class.java)
        val component = mock<AppComponent>()
        whenever(component.notificationManager).thenReturn(notificationManager)
        val app = mock<App>()
        App::class.java.getDeclaredField("component\$delegate")
            .apply { isAccessible = true }
            .set(app, lazyOf(component))
        val wrapper = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = app
        }
        return wrapper to notificationManager
    }

    @Test
    fun `notification actions target package explicitly for Android 14+ delivery`() {
        val (context, notificationManager) = testContext()
        val metadata = MediaPlayback.MediaMetaData.newBuilder()
            .setSong("Parabola")
            .setArtist("YT Music")
            .setDurationSeconds(180)
            .build()

        BackgroundNotification(context).notify(
            metadata = metadata,
            playbackSeconds = 30L,
            isPlaying = true
        )

        val posted = shadowOf(notificationManager).getNotification(2)
        assertNotNull(posted)
        assertEquals(3, posted.actions.size)
        val expectedKeys = listOf(
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_NEXT
        )
        posted.actions.forEachIndexed { index, action ->
            val savedIntent = shadowOf(action.actionIntent).savedIntent
            assertEquals(MediaKeyIntent.action, savedIntent.action)
            assertEquals(context.packageName, savedIntent.`package`)
            val keyEvent = savedIntent.getParcelableExtra(KeyIntent.extraEvent, KeyEvent::class.java)
            assertNotNull(keyEvent)
            assertEquals(KeyEvent.ACTION_DOWN, keyEvent!!.action)
            assertEquals(expectedKeys[index], keyEvent.keyCode)
        }
        assertEquals(context.getString(R.string.media_action_pause), posted.actions[1].title.toString())
    }

    @Test
    fun `notification uses MediaStyle when mediaSessionToken is supplied and BigPictureStyle fallback otherwise`() {
        val (context, notificationManager) = testContext()
        val base = RuntimeEnvironment.getApplication()
        val metadata = MediaPlayback.MediaMetaData.newBuilder()
            .setSong("Track")
            .setArtist("Artist")
            .setDurationSeconds(120)
            .build()
        val art = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val session = MediaSessionCompat(base, "TestSession")
        try {
            BackgroundNotification(context).notify(
                metadata = metadata,
                playbackSeconds = 12L,
                isPlaying = false,
                albumArtBitmap = art,
                mediaSessionToken = session.sessionToken
            )
            val mediaStyled = shadowOf(notificationManager).getNotification(2)
            assertEquals("android.app.Notification\$MediaStyle", mediaStyled.extras.getString(Notification.EXTRA_TEMPLATE))
            assertTrue(mediaStyled.extras.containsKey(Notification.EXTRA_MEDIA_SESSION))
            assertEquals(context.getString(R.string.media_action_play), mediaStyled.actions[1].title.toString())

            BackgroundNotification(context).notify(
                metadata = metadata,
                playbackSeconds = 12L,
                isPlaying = false,
                albumArtBitmap = art,
                mediaSessionToken = null
            )
            val fallback = shadowOf(notificationManager).getNotification(2)
            assertEquals("android.app.Notification\$BigPictureStyle", fallback.extras.getString(Notification.EXTRA_TEMPLATE))
        } finally {
            session.release()
        }
    }

    @Test
    fun `notification action intent dispatches press and release via AapBroadcastReceiver`() {
        val base = RuntimeEnvironment.getApplication()
        val notificationManager = base.getSystemService(NotificationManager::class.java)
        val commManager = mock<com.andrerinas.openheadunit.connection.CommManager>()
        val component = mock<AppComponent>()
        whenever(component.notificationManager).thenReturn(notificationManager)
        whenever(component.commManager).thenReturn(commManager)
        val app = mock<App>()
        App::class.java.getDeclaredField("component\$delegate")
            .apply { isAccessible = true }
            .set(app, lazyOf(component))
        val context = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = app
        }
        val metadata = MediaPlayback.MediaMetaData.newBuilder()
            .setSong("Parabola")
            .setArtist("YT Music")
            .build()

        BackgroundNotification(context).notify(metadata = metadata, isPlaying = true)
        val posted = shadowOf(notificationManager).getNotification(2)
        val actionIntent = shadowOf(posted.actions[1].actionIntent).savedIntent

        com.andrerinas.openheadunit.AapBroadcastReceiver().onReceive(context, actionIntent)

        val order = inOrder(commManager)
        order.verify(commManager).sendKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, true, 0L, "media-key-intent")
        order.verify(commManager).sendKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, false, 0L, "media-key-intent")
    }
}
