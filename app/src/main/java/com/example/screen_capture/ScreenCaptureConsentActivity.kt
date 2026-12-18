package com.example.screen_capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.example.UTranslateApplication
import com.example.floating.FloatingTranslatorService

class ScreenCaptureConsentActivity : ComponentActivity() {

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        val serviceIntent = Intent(this, FloatingTranslatorService::class.java).apply {
            action = FloatingTranslatorService.ACTION_MEDIA_PROJECTION_RESULT
            putExtra(FloatingTranslatorService.EXTRA_RESULT_CODE, result.resultCode)
            if (data != null) {
                putExtra(FloatingTranslatorService.EXTRA_RESULT_DATA, data)
            }
            putExtra(
                FloatingTranslatorService.EXTRA_PENDING_ACTION,
                intent.getStringExtra(EXTRA_PENDING_ACTION)
            )
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as UTranslateApplication).container
        val captureIntent = container.screenCaptureManager.createScreenCaptureIntent()
        captureLauncher.launch(captureIntent)
    }

    companion object {
        const val EXTRA_PENDING_ACTION = "extra_pending_action"

        fun createIntent(context: Context, pendingAction: String? = null): Intent =
            Intent(context, ScreenCaptureConsentActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                if (pendingAction != null) {
                    putExtra(EXTRA_PENDING_ACTION, pendingAction)
                }
            }
    }
}
