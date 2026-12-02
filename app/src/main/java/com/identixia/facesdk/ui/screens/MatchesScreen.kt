package com.identixia.facesdk.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.identixia.facesdk.data.MatchHandoff
import com.identixia.facesdk.ui.Routes
import com.identixia.facesdk.ui.rememberGallery
import com.identixia.facesdk.engine.formatScore
import com.identixia.facesdk.ui.components.EmptyState
import com.identixia.facesdk.ui.components.SurfaceCard

/**
 * Every candidate the last 1:N search ranked, not just the top few.
 *
 * It exists because the interesting part of a 1:N result is usually not rank 1. The question
 * a customer is really asking of a gallery is "how far behind is rank 2" — a match at 0.81
 * with the next at 0.79 is a coin toss dressed as an answer, and a screen that only shows the
 * winner hides exactly that. So the gap to the next candidate is on every row.
 */
@Composable
fun MatchesScreen(nav: NavHostController) {
    val gallery = rememberGallery()
    val ranking = remember { MatchHandoff.ranking }
    var onlyAbove by remember { mutableStateOf(false) }

    if (ranking == null) {
        ScrollScreen(title = "All candidates", nav = nav, showBack = true) {
            item {
                EmptyState(
                    icon = Icons.Rounded.PersonSearch,
                    title = "Nothing to show",
                    body = "Run an identify first — this page shows the ranking it produced.",
                    action = { Button(onClick = { nav.popBackStack() }) { Text("Back") } },
                )
            }
        }
        return
    }

    val shown = remember(ranking, onlyAbove) {
        if (onlyAbove) ranking.candidates.filter { it.similarity >= ranking.threshold }
        else ranking.candidates
    }
    val above = remember(ranking) { ranking.candidates.count { it.similarity >= ranking.threshold } }

    ScrollScreen(
        title = "All candidates",
        eyebrow = ranking.faceLabel.ifBlank { "compareTemplates" },
        subtitle = "${ranking.candidates.size} ranked of ${ranking.gallerySize} enrolled · " +
            "$above at or above ${ranking.threshold.formatScore()}.",
        nav = nav,
        showBack = true,
    ) {
        item {
            Row(
                Modifier.gutter(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = !onlyAbove,
                    onClick = { onlyAbove = false },
                    label = { Text("Everyone ranked") },
                )
                FilterChip(
                    selected = onlyAbove,
                    onClick = { onlyAbove = true },
                    label = { Text("Matches only · $above") },
                )
            }
        }

        if (shown.isEmpty()) {
            item {
                SurfaceCard(Modifier.gutter()) {
                    Text(
                        "No candidate reaches ${ranking.threshold.formatScore()}. That is a " +
                            "result, not a failure — the gallery simply does not contain this " +
                            "person.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        items(shown.size) { position ->
            val candidate = shown[position]
            // The rank is the position in the whole ranking, not in the filtered view: a row
            // labelled "Rank 1" that is really rank 7 would be a lie the filter told.
            val rank = ranking.candidates.indexOf(candidate) + 1
            val next = ranking.candidates.getOrNull(rank)
            CandidateRow(
                rank = rank,
                candidate = candidate,
                threshold = ranking.threshold,
                cropPath = remember(candidate.id) { gallery.get(candidate.id)?.cropPath.orEmpty() },
                onClick = { nav.navigate(Routes.person(candidate.id)) },
                trailingNote = next?.let {
                    "+${(candidate.similarity - it.similarity).formatScore()} on rank ${rank + 1}"
                }.orEmpty(),
                modifier = Modifier.gutter(),
            )
        }

        item { Box(Modifier.height(8.dp)) }
    }
}
