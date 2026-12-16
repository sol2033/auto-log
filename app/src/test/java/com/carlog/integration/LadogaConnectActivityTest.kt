package com.carlog.integration

import android.app.Activity
import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog

/**
 * Окно выбора прозрачное: отказ чужому вызывающему раньше был молчаливым `finish()`, и в Ладоге
 * «ничего не происходило». Теперь — диалог и код причины в результате.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class LadogaConnectActivityTest {
    @Test
    fun `untrusted caller sees refusal and gets reason code`() {
        // Без startActivityForResult callingPackage == null — тот же путь, что чужая подпись.
        val activity = Robolectric.buildActivity(LadogaConnectActivity::class.java).setup().get()

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("отказ должен быть виден", dialog)
        assertTrue(dialog.isShowing)
        val shadow = shadowOf(activity)
        assertEquals(Activity.RESULT_CANCELED, shadow.resultCode)
        assertEquals(
            LadogaCaller.REFUSAL_UNTRUSTED,
            shadow.resultIntent.getStringExtra(LadogaCaller.EXTRA_REFUSAL),
        )

        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(activity.isFinishing)
    }
}
