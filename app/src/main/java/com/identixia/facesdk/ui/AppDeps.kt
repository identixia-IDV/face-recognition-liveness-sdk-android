package com.identixia.facesdk.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.identixia.facesdk.data.FaceStore
import com.identixia.facesdk.FaceSdkApp
import com.identixia.facesdk.data.Settings
import kotlinx.coroutines.flow.StateFlow

@Composable
fun rememberApp(): FaceSdkApp {
    val context = LocalContext.current
    return remember(context) { context.applicationContext as FaceSdkApp }
}

@Composable
fun rememberGallery(): FaceStore = rememberApp().gallery

/**
 * The current settings. Everything on screen reads this one value, so a threshold changed in
 * Settings is in force on every other screen the moment the user goes back.
 */
@Composable
fun rememberSettings(): State<Settings> {
    val app = rememberApp()
    return app.settings.flow.collectAsStateWithLifecycle(initialValue = Settings())
}

@Composable
fun <T> StateFlow<T>.collectState(): State<T> = collectAsStateWithLifecycle()

/**
 * Camera permission as a single value plus a request function.
 *
 * `granted` is read fresh on every composition rather than cached, so returning from the
 * system settings page with the permission newly allowed does not leave the screen stuck on
 * its "camera access needed" state.
 */
class CameraPermission(
    val granted: Boolean,
    val request: () -> Unit,
)

@Composable
fun rememberCameraPermission(): CameraPermission {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    return CameraPermission(granted) {
        launcher.launch(android.Manifest.permission.CAMERA)
    }
}

/**
 * The system photo picker. It needs no storage permission on any supported Android version,
 * which is why this app never asks for one.
 */
@Composable
fun rememberPhotoPicker(onPicked: (android.net.Uri) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onPicked) }
    return {
        launcher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }
}

/** System multi-image picker for bulk enroll from photos. */
@Composable
fun rememberMultiPhotoPicker(onPicked: (List<android.net.Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris -> if (uris.isNotEmpty()) onPicked(uris) }
    return {
        launcher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }
}

/** Folder tree picker for bulk enroll from a directory. */
@Composable
fun rememberFolderPicker(onPicked: (android.net.Uri) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let(onPicked) }
    return { launcher.launch(null) }
}

fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
