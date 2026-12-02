package com.mjolnir.tijori.ui.entries.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.domain.model.EntryDetail
import com.mjolnir.tijori.ui.entries.detail.ZoomableImage
import com.mjolnir.tijori.ui.theme.TijoriTheme

private val CompareBackground = Color(0xFF07080A)
private val CompareContent = Color(0xFFE8E6E1)
private val CompareMuted = Color(0xFFA8A6A0)

/** Two documents side by side (or stacked) on the dark viewer background; each pane zooms and pages on its own. */
@Composable
fun CompareScreen(
    entryIdA: String,
    entryIdB: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CompareViewModel = hiltViewModel<CompareViewModel, CompareViewModel.Factory>(
        key = "$entryIdA:$entryIdB",
        creationCallback = { it.create(entryIdA, entryIdB) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var stacked by rememberSaveable { mutableStateOf(false) }
    val spacing = TijoriTheme.spacing
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = CompareBackground,
        contentColor = CompareContent,
        topBar = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = spacing.xs, vertical = spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CompareContent)
                }
                Text("Compare", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { stacked = !stacked }) {
                    Text(if (stacked) "Side by side" else "Stacked", color = CompareContent)
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                !state.loaded -> CenterSpinner()
                state.left == null || state.right == null -> Text(
                    "One of the documents no longer exists.",
                    modifier = Modifier.align(Alignment.Center).padding(spacing.lg),
                    color = CompareMuted,
                )
                else -> {
                    val left = state.left!!
                    val right = state.right!!
                    val paneModifier = Modifier.navigationBarsPadding()
                    if (stacked) {
                        Column(paneModifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Pane(left, viewModel, Modifier.weight(1f).fillMaxWidth())
                            Pane(right, viewModel, Modifier.weight(1f).fillMaxWidth())
                        }
                    } else {
                        Row(paneModifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Pane(left, viewModel, Modifier.weight(1f).fillMaxSize())
                            Pane(right, viewModel, Modifier.weight(1f).fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterSpinner() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CompareContent) }
}

/** One document: title, its current file (zoomable), and a pager when it has several files. */
@Composable
private fun Pane(detail: EntryDetail, viewModel: CompareViewModel, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    var index by rememberSaveable(detail.summary.entry.id) { mutableIntStateOf(0) }
    val files = detail.files
    val current = index.coerceIn(0, (files.size - 1).coerceAtLeast(0))
    val file = files.getOrNull(current)
    val bitmap by produceState<ImageBitmap?>(null, file?.id) { value = file?.let { viewModel.loadPage(it) }?.asImageBitmap() }
    Column(modifier.background(Color(0xFF101114))) {
        Text(
            detail.summary.entry.title,
            style = MaterialTheme.typography.titleSmall,
            color = CompareContent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val image = bitmap
            if (image != null) ZoomableImage(image, detail.summary.entry.title) else CenterSpinner()
        }
        if (files.size > 1) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { index = current - 1 }, enabled = current > 0) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous file", tint = CompareContent)
                }
                Text(
                    "${current + 1} of ${files.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = CompareMuted,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(onClick = { index = current + 1 }, enabled = current < files.size - 1) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next file", tint = CompareContent)
                }
            }
        }
    }
}
