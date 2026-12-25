package com.kuneplay.app

import android.graphics.Bitmap
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h891dp")
class Android10CompatibilityTest {

    @Test
    fun newImageLoaderOnApi29UsesSoftwareArgb8888AndDisablesHardwareBitmaps() {
        assertEquals(Build.VERSION_CODES.Q, Build.VERSION.SDK_INT)
        val app = ApplicationProvider.getApplicationContext<KuneplayApp>()
        val loader = app.newImageLoader(app)
        val request = ImageRequest.Builder(app)
            .data("https://image.tmdb.org/t/p/w500/sample.jpg")
            .defaults(loader.defaults)
            .build()

        assertFalse("API 29 must disable HARDWARE bitmaps", request.allowHardware)
        assertEquals(Bitmap.Config.ARGB_8888, request.bitmapConfig)
    }
}
