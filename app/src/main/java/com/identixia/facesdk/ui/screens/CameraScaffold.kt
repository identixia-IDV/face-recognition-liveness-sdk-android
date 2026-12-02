package com.identixia.facesdk.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.ui.components.CameraTopBar
import com.identixia.facesdk.ui.components.GlassIconButton
import kotlinx.coroutines.launch

/**
 * The layout every camera screen in this app uses.
 *
 * **The camera is the whole screen.** Nothing covers it that the user did not ask for.
 *
 * That is the correction over the previous version, which parked a results sheet across the
 * bottom 40% of every camera page permanently — so a page's explainer text and its mode
 * chips sat on top of the thing the page exists to do, and the controls got whatever space
 * was left. A panel the user cannot put away is not a panel, it is a smaller screen.
 *
 * So everything other than the preview is summoned:
 *
 *  - **[options]** — the knobs for this screen, behind a sliders button in the top bar.
 *  - **[info]** — the explainer, behind an info button. Read once, never again.
 *  - **[content]** — the result, which appears only when there *is* one, in a sheet the
 *    user can swipe away. Once dismissed a small pill sits above the dock to bring it back,
 *    so dismissing it never loses anything.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    title: String,
    modifier: Modifier = Modifier,
    nav: NavHostController? = null,
    showBack: Boolean = true,
    topBarTrailing: (@Composable () -> Unit)? = null,
    prompt: (@Composable () -> Unit)? = null,
    dock: (@Composable () -> Unit)? = null,
    /** Non-null when there is a result to show. Its text labels the reopen pill. */
    resultLabel: String? = null,
    optionsLabel: String = "Options",
    options: (@Composable ColumnScope.() -> Unit)? = null,
    info: (@Composable ColumnScope.() -> Unit)? = null,
    camera: @Composable BoxScope.() -> Unit,
    content: (LazyListScope.() -> Unit)? = null,
) {
    var showResult by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf<String?>(null) }

    // A new result opens the sheet once. A result the user has already dismissed stays
    // dismissed — re-opening it on every recomposition is how a panel becomes a nuisance.
    LaunchedEffect(resultLabel) {
        if (resultLabel != null && resultLabel != lastResult) showResult = true
        lastResult = resultLabel
    }

    Box(modifier.fillMaxSize().background(CameraBackdrop)) {
        camera()

        // Scrims top and bottom. Chrome over a live image needs its own contrast —
        // white-on-anything fails the moment someone walks in front of a window.
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))
                )
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(230.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f)))
                )
        )

        Column(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars)) {
            CameraTopBar(
                title = title,
                onBack = if (showBack && nav != null) ({ nav.popBackStack(); Unit }) else null,
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        topBarTrailing?.invoke()
                        if (info != null) {
                            GlassIconButton(
                                onClick = { showInfo = true },
                                contentDescription = "About this check",
                            ) {
                                Icon(
                                    Icons.Outlined.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                        if (options != null) {
                            GlassIconButton(
                                onClick = { showOptions = true },
                                contentDescription = optionsLabel,
                            ) {
                                Icon(
                                    Icons.Rounded.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                },
            )
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            prompt?.invoke()
            if (prompt != null) Spacer(Modifier.height(14.dp))

            AnimatedVisibility(
                visible = resultLabel != null && !showResult,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                ResultPill(resultLabel.orEmpty()) { showResult = true }
            }
            if (resultLabel != null && !showResult) Spacer(Modifier.height(12.dp))

            dock?.invoke()
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showResult && content != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        ModalBottomSheet(
            onDismissRequest = { showResult = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                content()
            }
        }
    }

    if (showOptions && options != null) {
        SheetPanel(title = optionsLabel, onDismiss = { showOptions = false }, content = options)
    }

    if (showInfo && info != null) {
        SheetPanel(title = "About this check", onDismiss = { showInfo = false }, content = info)
    }
}

/**
 * A titled bottom sheet for the knobs and the explainer.
 *
 * Both are things a user reads or changes occasionally and then wants gone, which is
 * exactly what a modal sheet is for and exactly what a permanent panel is not.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetPanel(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(16.dp))
            content()
            Spacer(Modifier.height(20.dp))
            androidx.compose.material3.TextButton(
                onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
                modifier = Modifier.align(Alignment.End),
            ) { Text("Done") }
        }
    }
}

/** The way back to a result the user swiped away. */
@Composable
private fun ResultPill(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** The dark behind a preview, so a loading or blocked camera still reads as a camera. */
internal val CameraBackdrop = Color(0xFF0B0F0D)
