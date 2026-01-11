package com.example.aeye

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class AeyeAccessibilityService : AccessibilityService(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private val TAG = "AeyeService"
    private lateinit var executor: ExecutorService
    private val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
        executor = Executors.newSingleThreadExecutor()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED, AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val node = event.source ?: return
                analyzeNode(node)
            }
        }
    }

    private fun analyzeNode(node: AccessibilityNodeInfo) {
        val contentDescription = node.contentDescription
        val text = node.text

        if (contentDescription.isNullOrEmpty() && text.isNullOrEmpty()) {
            // If it's an unlabelled node, try AI description
            if (node.className == "android.widget.ImageView" || node.className == "android.widget.ImageButton") {
                speak("Analyzing image...")
                takeScreenshotAndDescribe(node)
            }
        } else {
            // Standard reading
            speak(contentDescription?.toString() ?: text.toString())
        }
    }

    private fun takeScreenshotAndDescribe(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            takeScreenshot(Display.DEFAULT_DISPLAY, executor, object : TakeScreenshotCallback {
                override fun onSuccess(screenshotResult: ScreenshotResult) {
                    val bitmap = Bitmap.wrapHardwareBuffer(screenshotResult.hardwareBuffer, screenshotResult.colorSpace)
                        ?: return
                    
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    
                    // Ensure bounds are within bitmap
                    val safeRect = Rect(
                        rect.left.coerceAtLeast(0),
                        rect.top.coerceAtLeast(0),
                        rect.right.coerceAtMost(bitmap.width),
                        rect.bottom.coerceAtMost(bitmap.height)
                    )

                    if (safeRect.width() > 0 && safeRect.height() > 0) {
                        val croppedBitmap = Bitmap.createBitmap(bitmap, safeRect.left, safeRect.top, safeRect.width(), safeRect.height())
                        processImage(croppedBitmap)
                    }
                }

                override fun onFailure(errorCode: Int) {
                    Log.e(TAG, "Screenshot failed: $errorCode")
                }
            })
        }
    }

    private fun processImage(bitmap: Bitmap) {
        val image = InputImage.fromBitmap(bitmap, 0)
        labeler.process(image)
            .addOnSuccessListener { labels ->
                if (labels.isNotEmpty()) {
                    val description = "This looks like " + labels.joinToString(", ") { it.text }
                    speak(description)
                } else {
                    speak("Could not identify this image.")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "ML Kit processing failed", e)
            }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "AeyeTTS")
    }

    override fun onInterrupt() {
        tts?.stop()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.setLanguage(Locale.US)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        tts?.shutdown()
        executor.shutdown()
    }
}