package com.kuneplay.app.ui.details

import android.graphics.Bitmap
import android.view.TextureView

class LetterboxSampler {

    private val bitmap = Bitmap.createBitmap(
        LetterboxDetector.SAMPLE_WIDTH,
        LetterboxDetector.SAMPLE_HEIGHT,
        Bitmap.Config.ARGB_8888
    )
    private val pixels = IntArray(LetterboxDetector.SAMPLE_WIDTH * LetterboxDetector.SAMPLE_HEIGHT)

    fun sample(textureView: TextureView): Float? {
        if (!textureView.isAvailable) return null
        return runCatching {
            val captured = textureView.getBitmap(bitmap) ?: return null
            captured.getPixels(pixels, 0, captured.width, 0, 0, captured.width, captured.height)
            LetterboxDetector.detectBar(pixels, captured.width, captured.height)
        }.getOrNull()
    }

    fun release() {
        bitmap.recycle()
    }
}
