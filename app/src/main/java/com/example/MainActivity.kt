package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import com.example.core.configureAppCheck
import com.example.ui.UTranslateViewModel
import com.example.ui.navigation.UTranslateRoot
import com.example.ui.theme.UTranslateTheme

class MainActivity : ComponentActivity() {

    private var requestedAction by mutableStateOf<String?>(null)
    private lateinit var viewModel: UTranslateViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        val container = (application as UTranslateApplication).container
        viewModel = ViewModelProvider(
            this,
            UTranslateViewModel.Factory(application, container)
        )[UTranslateViewModel::class.java]

        requestedAction = intent?.action

        setContent {
            UTranslateTheme {
                UTranslateRoot(
                    container = container,
                    viewModel = viewModel,
                    requestedRouteAction = requestedAction
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedAction = intent.action
    }

    override fun onResume() {
        super.onResume()
        if (::viewModel.isInitialized) {
            viewModel.refreshSystemStatus()
        }
    }

    companion object {
        const val ROUTE_ACTION_IMAGE = "com.example.route.IMAGE"
        const val ROUTE_ACTION_HISTORY = "com.example.route.HISTORY"
        const val ROUTE_ACTION_SETTINGS = "com.example.route.SETTINGS"
    }
}
