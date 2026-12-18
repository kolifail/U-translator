package com.example.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.domain.model.PermissionStatusSummary
import com.example.screen_capture.ScreenCaptureManager
import com.example.tts.UrduTtsManager

class PermissionManager(
    private val context: Context,
    private val screenCaptureManager: ScreenCaptureManager,
    private val ttsManager: UrduTtsManager
) {
    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun hasNotificationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun currentStatus(): PermissionStatusSummary = PermissionStatusSummary(
        canDrawOverlays = canDrawOverlays(),
        hasNotificationPermission = hasNotificationPermission(),
        hasMediaProjectionConsent = screenCaptureManager.hasActiveConsent.value,
        isUrduTtsAvailable = ttsManager.urduVoiceAvailable.value,
        urduTtsStatusMessage = ttsManager.voiceStatusMessage.value
    )

    fun createOverlayPermissionIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createAppDetailsIntent(): Intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
