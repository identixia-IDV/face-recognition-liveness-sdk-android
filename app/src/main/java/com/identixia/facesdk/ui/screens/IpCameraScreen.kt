package com.identixia.facesdk.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.data.IpCameraProbe
import com.identixia.facesdk.data.IpCameraResult
import com.identixia.facesdk.ui.components.AnnotatedImage
import com.identixia.facesdk.ui.components.CallReportCard
import com.identixia.facesdk.ui.components.FaceAnnotation
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.StatusPill
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Verdict
import kotlinx.coroutines.launch

/**
 * `openIpCamera` against a camera on the local network.
 *
 * Credentials are typed per attempt and never stored: a demo that remembers an RTSP password
 * is a demo that leaks one. The frames fetched here go to the SDK on this device and nowhere
 * else.
 */
@Composable
fun IpCameraScreen(nav: NavHostController) {
    val scope = rememberCoroutineScope()

    var url by remember { mutableStateOf("http://192.168.1.10/video.mjpg") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<IpCameraResult?>(null) }

    ScrollScreen(
        title = "IP camera",
        eyebrow = "openIpCamera · grab",
        subtitle = "Connect to an MJPEG stream, grab a few frames and detect on the last one.",
        nav = nav,
        showBack = true,
    ) {
        item {
            SurfaceCard(Modifier.gutter()) {
                SectionHeader(title = "Stream", eyebrow = "On your network")
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("MJPEG URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next,
                    ),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("Username (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (optional)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Not stored. Typed again next time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        busy = true
                        scope.launch {
                            result = IpCameraProbe.run(url, user, password)
                            busy = false
                        }
                    },
                    enabled = url.isNotBlank() && !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Connecting")
                    } else {
                        Text("Connect and grab")
                    }
                }
            }
        }

        result?.let { res ->
            res.preview?.let { preview ->
                item {
                    Column(Modifier.gutter()) {
                        AnnotatedImage(
                            bitmap = preview,
                            annotations = res.faces.mapIndexed { index, rect ->
                                FaceAnnotation(rect, "Face ${index + 1}", Verdict.Pass)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(MaterialTheme.shapes.large),
                        )
                    }
                }
            }
            item {
                SurfaceCard(Modifier.gutter()) {
                    StatusPill(
                        text = if (res.framesGrabbed > 0) "${res.framesGrabbed} frames" else "No frames",
                        verdict = if (res.framesGrabbed > 0) Verdict.Pass else Verdict.Fail,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(res.report.headline, style = MaterialTheme.typography.bodyMedium)
                }
            }
            item { CallReportCard(res.report, Modifier.gutter(), initiallyExpanded = true) }
        }

        item { Box(Modifier.height(8.dp)) }
    }
}
