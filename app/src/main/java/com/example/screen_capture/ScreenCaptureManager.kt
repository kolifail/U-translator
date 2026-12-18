package com.example.screen_capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface CaptureOutcome {
    data class Success(
        val bitmap: Bitmap,
        val frameSignature: Long,
        val fullWidth: Int = bitmap.width,
        val fullHeight: Int = bitmap.height,
        val cropOffsetX: Int = 0,
        val cropOffsetY: Int = 0
    ) : CaptureOutcome
    data class ProtectedScreen(val message: String) : CaptureOutcome
    data class ConsentRequired(val reason: String) : CaptureOutcome
    data class Error(val message: String) : CaptureOutcome
}

class ScreenCaptureManager(private val context: Context) {

    private val projectionManager: MediaProjectionManager by lazy {
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }
    private val windowManager: WindowManager by lazy {
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val captureMutex = Mutex()

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var currentWidth: Int = 0
    private var currentHeight: Int = 0
    private var currentDensity: Int = DisplayMetrics.DENSITY_HIGH

    private val _hasActiveConsent = MutableStateFlow(false)
    val hasActiveConsent: StateFlow<Boolean> = _hasActiveConsent.asStateFlow()

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system or user")
            releaseProjectionResources()
        }
    }

    fun createScreenCaptureIntent(): Intent = projectionManager.createScreenCaptureIntent()

    /**
     * Must only be called AFTER FloatingTranslatorService has called startForeground(..., mediaProjection).
     */
    fun initializeProjection(resultCode: Int, data: Intent): Boolean {
        if (resultCode != Activity.RESULT_OK) {
            _hasActiveConsent.value = false
            return false
        }
        return try {
            releaseProjectionResources()
            val projection = projectionManager.getMediaProjection(resultCode, data)
            if (projection == null) {
                _hasActiveConsent.value = false
                return false
            }
            projection.registerCallback(projectionCallback, mainHandler)
            mediaProjection = projection
            _hasActiveConsent.value = true
            ensureVirtualDisplay()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize MediaProjection", e)
            _hasActiveConsent.value = false
            false
        }
    }

    private fun readDisplayMetrics(): Triple<Int, Int, Int> {
        val density = context.resources.displayMetrics.densityDpi
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            // Downscale very high-res screens modestly to keep OCR crisp and memory safe
            val rawW = bounds.width().coerceAtLeast(320)
            val rawH = bounds.height().coerceAtLeast(480)
            val scale = if (maxOf(rawW, rawH) > 1600) 0.75f else 1f
            Triple((rawW * scale).toInt(), (rawH * scale).toInt(), density)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            Triple(metrics.widthPixels.coerceAtLeast(320), metrics.heightPixels.coerceAtLeast(480), metrics.densityDpi)
        }
    }

    private fun ensureVirtualDisplay(): Pair<Boolean, Boolean> {
        val projection = mediaProjection ?: return false to false
        val (targetW, targetH, targetDensity) = readDisplayMetrics()

        if (virtualDisplay != null && targetW == currentWidth && targetH == currentHeight) {
            return true to false
        }

        virtualDisplay?.release()
        imageReader?.close()

        currentWidth = targetW
        currentHeight = targetH
        currentDensity = targetDensity

        val reader = ImageReader.newInstance(targetW, targetH, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        virtualDisplay = projection.createVirtualDisplay(
            "UTranslateCapture",
            targetW,
            targetH,
            targetDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler
        )
        return true to true
    }

    suspend fun captureScreen(cropNormalized: CropRect? = null): CaptureOutcome = captureMutex.withLock {
        val projection = mediaProjection
            ?: return@withLock CaptureOutcome.ConsentRequired("Screen capture permission is required.")

        return@withLock withContext(Dispatchers.Default) {
            try {
                val (ready, recreated) = ensureVirtualDisplay()
                if (!ready) {
                    return@withContext CaptureOutcome.ConsentRequired("Unable to prepare virtual display.")
                }
                if (recreated) {
                    delay(140L)
                }

                // Allow VirtualDisplay surface to deliver a fresh frame
                var image: Image? = null
                repeat(8) { attempt ->
                    image = imageReader?.acquireLatestImage()
                    if (image != null) return@repeat
                    delay(if (attempt == 0) 90L else 60L)
                }

                val capturedImage = image
                    ?: return@withContext CaptureOutcome.Error("No new screen frame available yet. Try scrolling slightly or retrying.")

                val bitmap = try {
                    imageToBitmap(capturedImage)
                } finally {
                    capturedImage.close()
                }

                if (isUniformlyBlackOrBlank(bitmap)) {
                    bitmap.recycle()
                    return@withContext CaptureOutcome.ProtectedScreen(
                        "This app (such as WEBTOON or DRM-protected content) blocks Android screen capture via FLAG_SECURE. Use Image Translate in the bubble menu to import a screenshot instead."
                    )
                }

                val fullW = bitmap.width
                val fullH = bitmap.height
                var cropLeft = 0
                var cropTop = 0
                val finalBitmap = if (cropNormalized != null) {
                    val left = (cropNormalized.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 2)
                    val top = (cropNormalized.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 2)
                    val width = ((cropNormalized.right - cropNormalized.left) * bitmap.width).toInt()
                        .coerceIn(2, bitmap.width - left)
                    val height = ((cropNormalized.bottom - cropNormalized.top) * bitmap.height).toInt()
                        .coerceIn(2, bitmap.height - top)
                    cropLeft = left
                    cropTop = top
                    val cropped = Bitmap.createBitmap(bitmap, left, top, width, height)
                    if (cropped !== bitmap) bitmap.recycle()
                    cropped
                } else {
                    bitmap
                }

                val signature = computeFrameSignature(finalBitmap)
                CaptureOutcome.Success(
                    bitmap = finalBitmap,
                    frameSignature = signature,
                    fullWidth = fullW,
                    fullHeight = fullH,
                    cropOffsetX = cropLeft,
                    cropOffsetY = cropTop
                )
            } catch (e: SecurityException) {
                Log.e(TAG, "MediaProjection security exception", e)
                releaseProjectionResources()
                CaptureOutcome.ConsentRequired("Screen capture token expired. Please re-grant capture consent.")
            } catch (e: Exception) {
                Log.e(TAG, "Screen capture failed", e)
                CaptureOutcome.Error(e.localizedMessage ?: "Screen capture failed.")
            }
        }
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer.apply { rewind() }
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width

        val tempBitmap = Bitmap.createBitmap(
            image.width + rowPadding / pixelStride,
            image.height,
            Bitmap.Config.ARGB_8888
        )
        tempBitmap.copyPixelsFromBuffer(buffer)
        return if (rowPadding == 0) {
            tempBitmap
        } else {
            val trimmed = Bitmap.createBitmap(tempBitmap, 0, 0, image.width, image.height)
            tempBitmap.recycle()
            trimmed
        }
    }

    private fun isUniformlyBlackOrBlank(bitmap: Bitmap): Boolean {
        val stepX = (bitmap.width / 12).coerceAtLeast(1)
        val stepY = (bitmap.height / 16).coerceAtLeast(1)
        var nonBlack = 0
        var total = 0
        for (y in stepY until bitmap.height - stepY step stepY) {
            for (x in stepX until bitmap.width - stepX step stepX) {
                total++
                val p = bitmap.getPixel(x, y)
                if (Color.red(p) > 4 || Color.green(p) > 4 || Color.blue(p) > 4) {
                    nonBlack++
                    if (nonBlack >= 4) return false
                }
            }
        }
        return total > 0 && nonBlack < 3
    }

    fun computeFrameSignature(bitmap: Bitmap): Long {
        var hash = 1469598103934665603L
        val stepX = (bitmap.width / 8).coerceAtLeast(1)
        val stepY = (bitmap.height / 10).coerceAtLeast(1)
        for (y in stepY / 2 until bitmap.height step stepY) {
            for (x in stepX / 2 until bitmap.width step stepX) {
                val p = bitmap.getPixel(x, y)
                val quantized = ((Color.red(p) shr 5) shl 6) or
                    ((Color.green(p) shr 5) shl 3) or
                    (Color.blue(p) shr 5)
                hash = hash xor quantized.toLong()
                hash *= 1099511628211L
            }
        }
        return hash
    }

    fun releaseProjectionResources() {
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { mediaProjection?.stop() }
        virtualDisplay = null
        imageReader = null
        mediaProjection = null
        currentWidth = 0
        currentHeight = 0
        _hasActiveConsent.value = false
    }

    data class CropRect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    )

    companion object {
        private const val TAG = "ScreenCaptureManager"
    }
}
