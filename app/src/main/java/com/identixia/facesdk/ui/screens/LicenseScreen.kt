package com.identixia.facesdk.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.identixia.facesdk.engine.DetectOptions
import com.identixia.facesdk.engine.SdkStatus
import com.identixia.facesdk.engine.FaceSdkConfig
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.DemoLicense
import com.identixia.facesdk.ui.components.Eyebrow
import com.identixia.facesdk.ui.components.KeyValueRow
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Verdict
import com.identixia.facesdk.ui.theme.NumericStyle

/**
 * What the engine and the licence currently allow.
 *
 * Read-only on purpose. Activation, the machine code and the init/release pair are one call
 * each and they belong at start-up, in `FaceSdkApp`; a sample that puts them behind buttons
 * teaches an integration that stops and restarts the engine from a settings page, which is
 * how a live camera ends up pointed at a released engine.
 *
 * A licence is bound to the Android application id, so changing `applicationId` in
 * `app/build.gradle.kts` invalidates the key this sample ships with.
 */
@Composable
fun LicenseScreen(nav: NavHostController) {
    val context = LocalContext.current

    val state by IdentixiaFaceSdk.status.collectAsStateWithLifecycle()
    val license by IdentixiaFaceSdk.license.collectAsStateWithLifecycle()
    val lastError by IdentixiaFaceSdk.lastError.collectAsStateWithLifecycle()

    // Read once the engine is up. It is a number the engine reports, not a control.
    var threads by remember { mutableIntStateOf(-1) }
    LaunchedEffect(state) {
        threads = if (state == SdkStatus.READY) IdentixiaFaceSdk.threadCount() else -1
    }

    ScrollScreen(
        title = "License and engine",
        eyebrow = "Engine state",
        nav = nav,
        showBack = true,
    ) {
        item {
            SurfaceCard(Modifier.gutter()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        text = IdentixiaFaceSdk.describe(state),
                        verdict = when (state) {
                            SdkStatus.READY -> Verdict.Pass
                            SdkStatus.INITIALIZING -> Verdict.Unknown
                            else -> Verdict.Fail
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    if (state == SdkStatus.INITIALIZING) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                KeyValueRow("Licensed", if (license.licensed) "yes" else "no")
                KeyValueRow("Level", "${license.level} · ${license.levelName}", monospace = true)
                KeyValueRow("Recognition", if (license.recognition) "allowed" else "not allowed")
                KeyValueRow("Liveness", if (license.liveness) "allowed" else "not allowed")
                KeyValueRow("Label", license.summary)
                KeyValueRow("Application id", context.packageName, monospace = true)
                KeyValueRow("Engine threads", if (threads >= 0) "$threads" else "—", monospace = true)
                KeyValueRow("Template size", "${IdentixiaFaceSdk.versionInfo().templateSizeBytes} bytes", monospace = true)
                if (lastError.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Eyebrow("lastError()")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        lastError,
                        style = NumericStyle,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "Shipping your own app", eyebrow = "What to change")
                Spacer(Modifier.height(10.dp))
                Text(
                    "A key is tied to one Android application id. Set your own id in " +
                        "app/build.gradle.kts, then ask Identixia for a key cut against it and " +
                        "supply it through FaceSdkConfig at start-up.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "This screen deliberately does not read the machine code, take a pasted key " +
                        "or expose init and release. They are one call each and they belong at " +
                        "start-up, not behind a button a user can press mid-session — a sample " +
                        "that offers them teaches an integration that stops and restarts the " +
                        "engine from a settings page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                KeyValueRow("This sample's id", DemoLicense.APPLICATION_ID, monospace = true)
            }
        }

        item { Box(Modifier.height(8.dp)) }
    }
}
