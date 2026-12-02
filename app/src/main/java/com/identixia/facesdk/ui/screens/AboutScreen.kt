package com.identixia.facesdk.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.engine.DetectOptions
import com.identixia.facesdk.engine.SdkStatus
import com.identixia.facesdk.BuildConfig
import com.identixia.facesdk.ui.components.KeyValueRow
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Tag
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.engine.LivenessPolicy
import com.identixia.facesdk.engine.VerificationPolicy

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutScreen(nav: NavHostController) {
    val context = LocalContext.current

    ScrollScreen(
        title = "About this sample",
        eyebrow = "Identixia Face SDK for Android",
        nav = nav,
        showBack = true,
    ) {
        item {
            SurfaceCard(Modifier.gutter()) {
                Text(
                    "Face recognition and passive liveness that run entirely on the device.",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Faces are detected, turned into ${IdentixiaFaceSdk.versionInfo().templateSizeBytes}-byte templates and " +
                        "compared here, on this phone. No image, template or score is sent to " +
                        "Identixia or anywhere else, and backups are switched off for this app's data.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Tag("on-device")
                    Tag("1:N identification")
                    Tag("passive liveness")
                    Tag("face templates")
                    Tag("KYC ready")
                }
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "What is stored", eyebrow = "On this phone")
                Spacer(Modifier.height(10.dp))
                KeyValueRow("Templates", "SQLite, app-private storage")
                KeyValueRow("Enrollment images", "JPEG, app-private storage")
                KeyValueRow("Settings", "DataStore, app-private storage")
                KeyValueRow("Cloud backup", "disabled")
                Spacer(Modifier.height(10.dp))
                Text(
                    "Delete everyone from the People screen to remove every template and image.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "Build", eyebrow = "This copy")
                Spacer(Modifier.height(10.dp))
                KeyValueRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", monospace = true)
                KeyValueRow("Application id", BuildConfig.APPLICATION_ID, monospace = true)
                KeyValueRow("Build type", BuildConfig.BUILD_TYPE, monospace = true)
                KeyValueRow("Min Android", "7.0 (API 24)")
                KeyValueRow("ABIs", "arm64-v8a, armeabi-v7a", monospace = true)
                KeyValueRow("Match threshold", VerificationPolicy.DEFAULT.matchThreshold.twoDp(), monospace = true)
                KeyValueRow("Liveness threshold", LivenessPolicy.DEFAULT.liveThreshold.twoDp(), monospace = true)
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "Documentation", eyebrow = "Identixia")
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinkButton("Android SDK guide", "https://docs.identixia.com/face-sdk/android") {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)))
                    }
                    LinkButton("Identixia", "https://identixia.com") {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)))
                    }
                    LinkButton("Playground", "https://playground.identixia.com") {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)))
                    }
                }
            }
        }

        item { Box(Modifier.height(8.dp)) }
    }
}

@Composable
private fun LinkButton(label: String, url: String, onClick: (String) -> Unit) {
    OutlinedButton(
        onClick = { runCatching { onClick(url) } },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(label) }
}
