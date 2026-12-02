package com.identixia.facesdk.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.camera.CameraLens
import com.identixia.facesdk.engine.ActiveChallenge
import com.identixia.facesdk.engine.ActiveStep
import com.identixia.facesdk.engine.ActiveLivenessFailure
import com.identixia.facesdk.engine.ActiveLivenessPolicy
import com.identixia.facesdk.engine.ActiveLivenessResult
import com.identixia.facesdk.engine.ActivePhase
import com.identixia.facesdk.engine.ChallengeState
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.engine.SdkStatus
import com.identixia.facesdk.engine.formatMillis
import com.identixia.facesdk.engine.formatScore
import com.identixia.facesdk.ui.components.ActiveLivenessOverlay
import com.identixia.facesdk.ui.components.ActiveLivenessCallout
import com.identixia.facesdk.ui.components.ActiveLivenessVerdict
import com.identixia.facesdk.ui.components.CallReportCard
import com.identixia.facesdk.ui.components.CameraSurface
import com.identixia.facesdk.ui.components.ChallengeTrack
import com.identixia.facesdk.ui.components.GlassIconButton
import com.identixia.facesdk.ui.components.KeyValueRow
import com.identixia.facesdk.ui.components.LiveBadge
import com.identixia.facesdk.ui.components.ReticleStyle
import com.identixia.facesdk.ui.components.ScoreMeter
import com.identixia.facesdk.ui.components.SectionHeader
import com.identixia.facesdk.ui.components.StageBadge
import com.identixia.facesdk.ui.components.SurfaceCard
import com.identixia.facesdk.ui.components.Tag
import com.identixia.facesdk.ui.components.Verdict
import com.identixia.facesdk.ui.components.accent
import com.identixia.facesdk.ui.components.rememberFaceCamera
import com.identixia.facesdk.ui.flows.rememberActiveLivenessSession
import com.identixia.facesdk.ui.rememberCameraPermission
import com.identixia.facesdk.ui.rememberSettings

private data class PolicyChoice(val label: String, val policy: ActiveLivenessPolicy, val blurb: String)

private val choices = listOf(
    PolicyChoice(
        "Quick",
        ActiveLivenessPolicy.QUICK,
        "Two prompts on a shorter budget. For a check a user repeats several times a day.",
    ),
    PolicyChoice(
        "Default",
        ActiveLivenessPolicy.DEFAULT,
        "The gate averages three frames at 0.50, then three prompts. Tolerant of the user, strict about the gate.",
    ),
    PolicyChoice(
        "Directed",
        ActiveLivenessPolicy.DIRECTED,
        "Turn towards an arrow, three times, each one at a new angle. The angle is drawn "
            + "from a circle rather than from four named directions, so it cannot be "
            + "recorded in advance.",
    ),
    PolicyChoice(
        "Strict",
        ActiveLivenessPolicy.STRICT,
        "Four prompts, a 0.60 gate, and the optional checks on: continuous passive scoring, reaction time and face continuity. Expect more retries.",
    ),
)

/**
 * Active liveness: challenge and response, with the anti-spoofing gate in front of it.
 *
 * The screen exists to make the gate visible. A challenge sequence is easy to show off and
 * easy to misread as the whole check — so the result reports the gate's score and sample
 * count next to the prompts, and the track above the camera gives the gate a step of its own.
 */
@Composable
fun ActiveLivenessScreen(nav: NavHostController) {
    val settings by rememberSettings()
    val permission = rememberCameraPermission()
    var choice by remember { mutableStateOf(choices[1]) }
    val session = rememberActiveLivenessSession(choice.policy)
    val state by session.state.collectAsState()
    var lens by remember {
        mutableStateOf(if (settings.frontCamera) CameraLens.FRONT else CameraLens.BACK)
    }
    val controller = rememberFaceCamera(lens)
    var result by remember { mutableStateOf<ActiveLivenessResult?>(null) }
    var cancelled by remember { mutableStateOf(false) }

    val sdkStatus by IdentixiaFaceSdk.status.collectAsState()
    val ready = sdkStatus == SdkStatus.READY
    val canRun = permission.granted && ready

    LaunchedEffect(canRun, choice.label) {
        if (canRun && state.phase == ActivePhase.IDLE) session.start()
    }

    LaunchedEffect(state.phase) {
        if (!state.isFinished) return@LaunchedEffect
        val finished = session.result()
        if (finished.failure == ActiveLivenessFailure.CANCELLED) {
            result = null
            cancelled = true
        } else {
            result = finished
            cancelled = false
        }
    }

    fun restart() {
        result = null
        cancelled = false
        session.start()
    }

    CameraScreen(
        title = "Active liveness",
        nav = nav,
        topBarTrailing = { if (!ready) StageBadge(IdentixiaFaceSdk.describe(sdkStatus)) },
        resultLabel = result?.let { if (it.passed) "Live person" else "Not confirmed" }
            ?: if (cancelled) "Cancelled" else null,
        optionsLabel = "Policy",
        options = {
            choices.forEach { option ->
                PolicyRow(
                    option = option,
                    selected = choice.label == option.label,
                    onSelect = {
                        if (choice.label != option.label) {
                            choice = option
                            result = null
                            cancelled = false
                        }
                    },
                )
                Spacer(Modifier.height(10.dp))
            }
        },
        info = {
            Text(
                "Hold up a printed photo or a phone showing a face. It should fail at the gate, " +
                    "before a single prompt is asked. Then play a video of someone blinking and " +
                    "turning their head: if it clears the gate it may well complete every prompt, " +
                    "which is exactly why the gate stands in front of them rather than after.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        camera = {
            CameraSurface(
                controller = controller,
                lens = lens,
                modifier = Modifier.fillMaxSize(),
                cameraGranted = permission.granted,
                onRequestCamera = permission.request,
                reticle = ReticleStyle.None,
                analyzer = { frame -> session.submit(frame.image) },
            ) {
                ActiveLivenessOverlay(
                    state,
                    Modifier
                        .fillMaxSize()
                        .onSizeChanged { session.setPreviewSize(it.width, it.height) },
                    mirrored = lens == CameraLens.FRONT,
                )
            }
        },
        prompt = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ChallengeTrack(state)
                Spacer(Modifier.height(14.dp))
                ActiveLivenessCallout(state, mirrored = lens == CameraLens.FRONT)
            }
        },
        dock = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) {
                    LiveBadge(active = state.isRunning, label = if (state.isRunning) "LIVE" else "IDLE")
                }
                Spacer(Modifier.weight(1f))
                if (state.isFinished) {
                    Button(onClick = ::restart) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Try again")
                    }
                } else {
                    GlassIconButton(
                        onClick = { session.cancel() },
                        contentDescription = "Cancel",
                        enabled = state.isRunning,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) {
                    GlassIconButton(
                        onClick = {
                            lens = if (lens == CameraLens.FRONT) CameraLens.BACK else CameraLens.FRONT
                            restart()
                        },
                        contentDescription = "Switch camera",
                    ) {
                        Icon(Icons.Rounded.Cameraswitch, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
    ) {
        if (cancelled) {
            item {
                SurfaceCard(Modifier.gutter()) {
                    Text(
                        "Cancelled. Nothing was recorded — a user changing their mind is not a failed check.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        result?.let { res ->
            item {
                ActiveLivenessVerdict(
                    passed = res.passed,
                    headline = if (res.passed) "Live person" else "Not confirmed",
                    detail = res.summary,
                    modifier = Modifier.gutter(),
                )
            }

            item {
                SurfaceCard(Modifier.gutter()) {
                    SectionHeader(
                        title = "The anti-spoofing gate",
                        eyebrow = "Run before any prompt",
                        trailing = { Tag(if (res.passivePassed) "cleared" else "failed") },
                    )
                    Spacer(Modifier.height(16.dp))
                    ScoreMeter(
                        value = res.passiveScore,
                        threshold = choice.policy.liveThreshold,
                        label = "Passive score",
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "This is the part that keeps a printed photo out. It runs first, and " +
                            "no prompt is ever asked until it clears — a video replay that can " +
                            "blink on cue would still never get here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    KeyValueRow("Frames averaged", res.passiveSamples.toString(), monospace = true)
                    if (!res.passiveLowest.isNaN()) {
                        KeyValueRow("Lowest sample", res.passiveLowest.formatScore(), monospace = true)
                    }
                    KeyValueRow("Policy", res.policyId, monospace = true)
                }
            }

            item {
                SurfaceCard(Modifier.gutter()) {
                    SectionHeader(title = "The prompts", eyebrow = "Challenge and response")
                    Spacer(Modifier.height(12.dp))
                    res.plan.forEachIndexed { index, challenge ->
                        ChallengeRow(
                            step = challenge,
                            state = res.outcomes.getOrElse(index) { ChallengeState.PENDING },
                            reactionMillis = res.reactionMillis.getOrElse(index) { -1L },
                        )
                        if (index != res.plan.lastIndex) Spacer(Modifier.height(10.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    KeyValueRow("Duration", res.durationMillis.toDouble().formatMillis(), monospace = true)
                    if (res.restarts > 0) {
                        KeyValueRow("Restarts", res.restarts.toString(), monospace = true)
                    }
                    if (res.failure != ActiveLivenessFailure.NONE) {
                        KeyValueRow("Stopped by", res.failure.name, monospace = true)
                    }
                }
            }

            item { CallReportCard(res.report, Modifier.gutter(), initiallyExpanded = true) }
        }

    }
}

@Composable
private fun ChallengeRow(step: ActiveStep, state: ChallengeState, reactionMillis: Long) {
    val verdict = when (state) {
        ChallengeState.PASSED -> Verdict.Pass
        ChallengeState.FAILED -> Verdict.Fail
        ChallengeState.ACTIVE -> Verdict.Caution
        ChallengeState.PENDING -> Verdict.Unknown
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            when (state) {
                ChallengeState.PASSED -> Icons.Rounded.Check
                ChallengeState.FAILED -> Icons.Rounded.Close
                else -> Icons.Rounded.RadioButtonUnchecked
            },
            contentDescription = null,
            tint = verdict.accent(),
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (step.hasBearing) {
                    "Turn towards ${step.bearingDegrees.toInt()}°"
                } else {
                    step.instruction
                },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                step.key,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            if (reactionMillis >= 0) "${reactionMillis} ms" else "—",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One policy in the options sheet.
 *
 * A row with the trade-off written next to it, rather than a chip with a one-word label.
 * Choosing between "Quick" and "Strict" is choosing a false-rejection rate, and three
 * words on a chip cannot say that.
 */
@Composable
private fun PolicyRow(
    option: PolicyChoice,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Surface(
        onClick = onSelect,
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            RadioButton(selected = selected, onClick = onSelect)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    option.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    option.blurb,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
