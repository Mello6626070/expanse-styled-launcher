package com.handterminal.launcher

import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

@RunWith(RobolectricTestRunner::class)
class LockScreenActivityTest {

    @Test
    fun backPressDoesNotFinishAndUserPresentFinishes() {
        val controller = Robolectric.buildActivity(LockScreenActivity::class.java)
            .create()
            .start()
            .resume()
        val activity = controller.get()

        activity.onBackPressedDispatcher.onBackPressed()
        assertFalse(activity.isFinishing)

        val app = ApplicationProvider.getApplicationContext<Application>()
        app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue(activity.isFinishing)
        controller.pause().stop().destroy()
    }
}
