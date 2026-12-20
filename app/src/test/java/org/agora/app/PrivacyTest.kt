package org.agora.app

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ClipDescription
import android.content.ClipboardManager
import androidx.test.core.app.ApplicationProvider
import org.agora.app.push.NotificationTarget
import org.agora.app.push.Notifier
import org.agora.app.ui.settings.copyToClipboard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What others can see of the app outside of it: a locked phone's notifications and the clipboard. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class PrivacyTest {

    private val context: Application get() = ApplicationProvider.getApplicationContext()

    private fun lockScreenVisibility(target: NotificationTarget): Int {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notifier.createChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
        Notifier.show(context, target, "Nachricht von Lena", "Kann ich dich heute Abend anrufen?", tag = "thread-1")
        return shadowOf(manager).allNotifications.single().visibility
    }

    @Test
    fun aMentoringMessageIsNeverOnTheLockScreen() {
        assertEquals(Notification.VISIBILITY_SECRET, lockScreenVisibility(NotificationTarget.MESSAGES))
    }

    @Test
    fun theOtherNotificationsFollowThePhonesSetting() {
        for (target in NotificationTarget.entries - NotificationTarget.MESSAGES) {
            assertEquals(target.name, Notification.VISIBILITY_PRIVATE, lockScreenVisibility(target))
        }
    }

    private fun copied(): android.content.ClipData =
        context.getSystemService(ClipboardManager::class.java).primaryClip!!

    @Test
    fun theCalendarLinkIsCopiedAsSensitive() {
        val link = "https://agora.example/api/calendar/feed/3f9c2a7b"
        copyToClipboard(context, link, sensitive = true)
        assertEquals(link, copied().getItemAt(0).text.toString())
        assertTrue(copied().description.extras!!.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
    }

    @Test
    fun theInviteCodeIsCopiedAsUsual() {
        copyToClipboard(context, "K7Q2XP")
        assertEquals("K7Q2XP", copied().getItemAt(0).text.toString())
        assertFalse(copied().description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) ?: false)
    }
}
