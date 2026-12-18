package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ScreenShare
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.PermissionStatusSummary

@Composable
fun PermissionsGuideScreen(
    status: PermissionStatusSummary,
    onRequestOverlay: () -> Unit,
    onRequestNotification: () -> Unit,
    onRequestScreenCapture: () -> Unit,
    onInstallTtsVoice: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRefreshStatus: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("permissions_guide_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Permissions & Android 14 Setup", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Tailored for Android 14 devices (including Infinix Hot 50 Pro) with Play-compliant Photo Picker.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onRefreshStatus) {
                    Text("Refresh")
                }
            }
        }

        item {
            PermissionStepCard(
                icon = Icons.Filled.Layers,
                title = "1. Display Over Other Apps",
                description = "Required so the floating bubble, 20-action menu, and RTL Urdu overlays appear cleanly above other apps.",
                granted = status.canDrawOverlays,
                buttonLabel = if (status.canDrawOverlays) "Granted" else "Allow Overlay",
                onClick = onRequestOverlay
            )
        }

        item {
            PermissionStepCard(
                icon = Icons.Filled.Notifications,
                title = "2. Foreground Service Notification",
                description = "Keeps the U-Translate floating service reliable on Android 14 with quick Pause, Resume, and Close controls.",
                granted = status.hasNotificationPermission,
                buttonLabel = if (status.hasNotificationPermission) "Granted" else "Allow Notifications",
                onClick = onRequestNotification
            )
        }

        item {
            PermissionStepCard(
                icon = Icons.AutoMirrored.Filled.ScreenShare,
                title = "3. Screen Capture (MediaProjection)",
                description = "Granted on demand when you tap Full Screen, Quick, Select Area, or Auto Translate. Choose 'Entire screen' on Android 14 for seamless app switching.",
                granted = status.hasMediaProjectionConsent,
                buttonLabel = if (status.hasMediaProjectionConsent) "Capture Active" else "Pre-Grant Capture",
                onClick = onRequestScreenCapture
            )
        }

        item {
            PermissionStepCard(
                icon = Icons.Filled.RecordVoiceOver,
                title = "4. Urdu Text-to-Speech Voice",
                description = status.urduTtsStatusMessage,
                granted = status.isUrduTtsAvailable,
                buttonLabel = if (status.isUrduTtsAvailable) "Voice Ready" else "Install Urdu Voice",
                onClick = onInstallTtsVoice
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "WEBTOON Protected Screens & Battery Tips",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "• Some apps (such as WEBTOON episodes with FLAG_SECURE) block Android screen capture by returning black frames. U-Translate detects this accurately and provides Image Translate via Android Photo Picker as a compliant alternative.\n" +
                            "• On Infinix Hot 50 Pro (XOS / Android 14), if the floating bubble stops in the background, set Battery optimization to Unrestricted in App Info.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(onClick = onOpenAppSettings) {
                        Text("Open App Settings (Battery & Info)")
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStepCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            1.dp,
            if (granted) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (granted) Icons.Filled.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onClick,
                enabled = !granted
            ) {
                Text(buttonLabel)
            }
        }
    }
}
