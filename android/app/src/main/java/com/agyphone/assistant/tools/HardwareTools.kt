package com.agyphone.assistant.tools

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.media.ImageReader
import android.os.BatteryManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.util.Base64
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class HardwareTools(private val context: Context) {

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "get_battery_status",
            description = "Get battery level percentage, charging state, temperature, and voltage.",
            inputSchema = objectSchema(),
            handler = { getBatteryStatus() },
        ),
        ToolDefinition(
            name = "set_flashlight",
            description = "Turn the device camera flashlight (torch) on or off.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "enabled" to prop("boolean", "true to turn flashlight on, false to turn off"),
                ),
                required = listOf("enabled"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                setFlashlight(args.bool("enabled", false))
            },
        ),
        ToolDefinition(
            name = "get_location",
            description = "Get the device's current GPS/network latitude, longitude, accuracy, and timestamp.",
            inputSchema = objectSchema(),
            handler = { getLocation() },
        ),
        ToolDefinition(
            name = "media_control",
            description = "Control media playback or music volume.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "action" to prop(
                        "string",
                        "Media or volume control action",
                        listOf("play_pause", "next", "previous", "volume_up", "volume_down", "mute", "set_volume"),
                    ),
                    "level" to prop("integer", "Target volume percentage (0-100) when action is set_volume"),
                ),
                required = listOf("action"),
            ),
            handler = { args ->
                val action = args.str("action")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'action'")
                mediaControl(action, args.int("level"))
            },
        ),
        ToolDefinition(
            name = "capture_camera",
            description = "Capture a still photo with the back or front camera, save JPEG to /sdcard/AgyPhone/photos/, and return both the file path and inline JPEG image.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "lens" to prop("string", "Camera lens to use (default 'back')", listOf("back", "front")),
                ),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                captureCamera(args.str("lens") ?: "back")
            },
        ),
    )

    private fun getBatteryStatus(): ToolExecutionResult {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return ToolExecutionResult.error("Unable to read battery status")
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = (level * 100) / scale
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val pluggedStr = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "ac"
            BatteryManager.BATTERY_PLUGGED_USB -> "usb"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
            else -> "unplugged"
        }
        val tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)

        return ToolExecutionResult.text(
            buildJsonObject {
                put("percentage", pct)
                put("charging", charging)
                put("plugged", pluggedStr)
                put("temperatureC", tempC)
                put("voltageMv", voltageMv)
            }.toString(),
        )
    }

    private fun setFlashlight(enabled: Boolean): ToolExecutionResult {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ToolExecutionResult.error("No camera with flashlight found")

            cm.setTorchMode(cameraId, enabled)
            ToolExecutionResult.text("Flashlight turned ${if (enabled) "ON" else "OFF"}")
        } catch (e: Exception) {
            ToolExecutionResult.error("Failed to toggle flashlight: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun getLocation(): ToolExecutionResult {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            return ToolExecutionResult.error("Location permission not granted.")
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = lm.getProviders(true)
        var best: Location? = null
        for (provider in providers) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) {
                best = loc
            }
        }

        // If no fresh location (< 2 min old) and Android 11+, request a current fix with timeout
        val isStale = best == null || (System.currentTimeMillis() - best.time) > 120_000L
        if (isStale && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val provider = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> null
            }
            if (provider != null) {
                val deferred = CompletableDeferred<Location?>()
                val signal = CancellationSignal()
                try {
                    lm.getCurrentLocation(
                        provider,
                        signal,
                        ContextCompat.getMainExecutor(context),
                    ) { loc ->
                        deferred.complete(loc)
                    }
                    val fresh = withTimeoutOrNull(8_000L) { deferred.await() }
                    if (fresh != null) {
                        best = fresh
                    } else {
                        signal.cancel()
                    }
                } catch (_: Exception) {
                    signal.cancel()
                }
            }
        }

        val loc = best ?: return ToolExecutionResult.error("Location currently unavailable. Ensure GPS/Location is enabled.")
        return ToolExecutionResult.text(
            buildJsonObject {
                put("latitude", loc.latitude)
                put("longitude", loc.longitude)
                put("accuracyMeters", loc.accuracy.toDouble())
                put("altitudeMeters", loc.altitude)
                put("provider", loc.provider ?: "unknown")
                put("timestamp", loc.time)
            }.toString(),
        )
    }

    private fun mediaControl(action: String, level: Int?): ToolExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return when (action.lowercase()) {
            "play_pause" -> {
                dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                ToolExecutionResult.text("Sent media play/pause")
            }
            "next" -> {
                dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_NEXT)
                ToolExecutionResult.text("Sent media next track")
            }
            "previous" -> {
                dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                ToolExecutionResult.text("Sent media previous track")
            }
            "volume_up" -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                ToolExecutionResult.text("Volume increased (${volumePercent(am)}%)")
            }
            "volume_down" -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                ToolExecutionResult.text("Volume decreased (${volumePercent(am)}%)")
            }
            "mute" -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
                ToolExecutionResult.text("Toggled mute")
            }
            "set_volume" -> {
                val pct = (level ?: return ToolExecutionResult.error("Missing 'level' (0-100) for set_volume"))
                    .coerceIn(0, 100)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val target = (pct * max) / 100
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                ToolExecutionResult.text("Set media volume to $pct% ($target/$max)")
            }
            else -> ToolExecutionResult.error("Unsupported media_control action '$action'")
        }
    }

    private fun dispatchMediaKey(am: AudioManager, keyCode: Int) {
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun volumePercent(am: AudioManager): Int {
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (cur * 100) / max
    }

    @SuppressLint("MissingPermission")
    private suspend fun captureCamera(lens: String): ToolExecutionResult = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return@withContext ToolExecutionResult.error("CAMERA permission not granted.")
        }

        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val desiredFacing = if (lens.equals("front", ignoreCase = true)) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        val cameraId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == desiredFacing
        } ?: cm.cameraIdList.firstOrNull()
            ?: return@withContext ToolExecutionResult.error("No camera available on this device")

        val handlerThread = HandlerThread("AgyCameraCapture").apply { start() }
        val handler = Handler(handlerThread.looper)
        val executor = Executors.newSingleThreadExecutor()

        var cameraDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        val imageReader = ImageReader.newInstance(1280, 960, ImageFormat.JPEG, 2)

        try {
            val openDeferred = CompletableDeferred<Result<CameraDevice>>()
            cm.openCamera(
                cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        openDeferred.complete(Result.success(camera))
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        camera.close()
                        openDeferred.complete(Result.failure(IllegalStateException("Camera disconnected")))
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        camera.close()
                        openDeferred.complete(Result.failure(IllegalStateException("Camera open error=$error")))
                    }
                },
                handler,
            )

            val device = withTimeoutOrNull(6_000L) { openDeferred.await() }
                ?.getOrElse { return@withContext ToolExecutionResult.error("Failed to open camera: ${it.message}") }
                ?: return@withContext ToolExecutionResult.error("Timed out opening camera")

            val imageDeferred = CompletableDeferred<ByteArray>()
            imageReader.setOnImageAvailableListener({ reader ->
                val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val buffer = img.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    imageDeferred.complete(bytes)
                } catch (e: Exception) {
                    imageDeferred.completeExceptionally(e)
                } finally {
                    img.close()
                }
            }, handler)

            val sessionDeferred = CompletableDeferred<Result<CameraCaptureSession>>()
            val sessionCallback = object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    sessionDeferred.complete(Result.success(session))
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    sessionDeferred.complete(Result.failure(IllegalStateException("Camera session configuration failed")))
                }
            }

            val outputConfig = OutputConfiguration(imageReader.surface)
            val sessionConfig = SessionConfiguration(
                SessionConfiguration.SESSION_REGULAR,
                listOf(outputConfig),
                executor,
                sessionCallback,
            )
            device.createCaptureSession(sessionConfig)

            val session = withTimeoutOrNull(6_000L) { sessionDeferred.await() }
                ?.getOrElse { return@withContext ToolExecutionResult.error("Camera session failed: ${it.message}") }
                ?: return@withContext ToolExecutionResult.error("Timed out configuring camera session")

            val captureBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(imageReader.surface)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                set(CaptureRequest.JPEG_QUALITY, 88.toByte())
            }
            session.capture(captureBuilder.build(), null, handler)

            val jpegBytes = withTimeoutOrNull(8_000L) { imageDeferred.await() }
                ?: return@withContext ToolExecutionResult.error("Timed out waiting for camera frame")

            val outputFile = resolvePhotoFile("photo_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outputFile).use { it.write(jpegBytes) }

            // Create compact base64 preview for LLM vision input
            val previewBytes = resizeJpegForModel(jpegBytes, maxWidth = 800)
            val base64 = Base64.encodeToString(previewBytes, Base64.NO_WRAP)

            val summary = buildJsonObject {
                put("savedPath", outputFile.absolutePath)
                put("lens", lens)
                put("sizeBytes", jpegBytes.size)
            }.toString()

            ToolExecutionResult(
                content = listOf(
                    McpContentBlock.Text(summary),
                    McpContentBlock.Image(dataBase64 = base64, mimeType = "image/jpeg"),
                ),
            )
        } catch (e: Exception) {
            ToolExecutionResult.error("Camera capture error: ${e.message}")
        } finally {
            runCatching { captureSession?.close() }
            runCatching { cameraDevice?.close() }
            runCatching { imageReader.close() }
            runCatching { handlerThread.quitSafely() }
            runCatching { executor.shutdown() }
        }
    }

    private fun resolvePhotoFile(fileName: String): File {
        val sdcardDir = File(Environment.getExternalStorageDirectory(), "AgyPhone/photos")
        if ((sdcardDir.exists() || sdcardDir.mkdirs()) && sdcardDir.canWrite()) {
            return File(sdcardDir, fileName)
        }
        val fallbackDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "AgyPhone/photos")
        fallbackDir.mkdirs()
        return File(fallbackDir, fileName)
    }

    private fun resizeJpegForModel(jpegBytes: ByteArray, maxWidth: Int): ByteArray {
        val bmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return jpegBytes
        return try {
            if (bmp.width <= maxWidth) {
                jpegBytes
            } else {
                val ratio = maxWidth.toFloat() / bmp.width.toFloat()
                val newH = (bmp.height * ratio).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bmp, maxWidth, newH, true)
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                scaled.recycle()
                baos.toByteArray()
            }
        } finally {
            bmp.recycle()
        }
    }
}
