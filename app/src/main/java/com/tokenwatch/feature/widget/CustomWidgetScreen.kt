package com.tokenwatch.feature.widget

import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tokenwatch.core.ui.components.BenchHeader
import com.tokenwatch.core.ui.components.GlassToggle
import com.tokenwatch.core.ui.components.InfoNote
import com.tokenwatch.core.ui.components.PlateButton
import com.tokenwatch.core.ui.components.ProviderMark
import com.tokenwatch.core.ui.components.ScaleSelector
import com.tokenwatch.core.ui.components.Section
import com.tokenwatch.core.ui.components.rememberHaptics
import com.tokenwatch.domain.model.AiProvider

/** Builds a home screen widget from the providers and limits the user picks, previewed as it will look. */
@Composable
fun CustomWidgetScreen(onBack: () -> Unit, viewModel: CustomWidgetViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { BenchHeader("Custom widget", onBack = onBack) },
        // Same ink slip as Settings, not a platform snackbar.
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Text(
                    data.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(3.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        ) {
            item {
                Section(title = "Preview") { WidgetPreview(state) }
            }
            item {
                Section(title = "Show") {
                    ScaleSelector(CustomWidgetStyle.entries, state.style, { it.label }, viewModel::setStyle)
                    InfoNote(
                        when (state.style) {
                            CustomWidgetStyle.SESSION -> "How much of each current session is left. Copilot and Grok have no session limit, so they aren't offered here."
                            CustomWidgetStyle.WEEKLY -> "How much of each weekly limit is left, and Copilot's monthly credits."
                            CustomWidgetStyle.BOTH -> "The session as a glass and the weekly limit as a bar under it."
                        },
                    )
                }
            }
            item {
                Section(title = "Providers") {
                    state.choices.forEach { provider ->
                        ProviderToggle(provider, provider in state.picked) { viewModel.toggle(provider) }
                    }
                }
            }
            item {
                if (viewModel.canPin) {
                    PlateButton("Add to home screen", viewModel::add, Modifier.fillMaxWidth(), enabled = state.canAdd)
                    if (!state.canAdd) InfoNote("Pick at least one provider.", Modifier.padding(top = 12.dp))
                } else {
                    InfoNote(
                        "Your home screen doesn't let apps add widgets. Long-press an empty spot on it, open Widgets, " +
                            "and add TokenWatch's Custom widget; it shows every provider.",
                    )
                }
            }
        }
    }
}

/** The widget itself, drawn by the same code as the home screen copy. */
@Composable
private fun WidgetPreview(state: CustomWidgetUiState) {
    if (!state.canAdd) {
        InfoNote("Nothing to show yet.")
        return
    }
    AndroidView(
        factory = { FrameLayout(it) },
        update = { frame ->
            frame.removeAllViews()
            frame.addView(UsageWidgets.render(frame.context, state.config, state.snapshots, state.limits).apply(frame.context, frame))
        },
        modifier = Modifier.fillMaxWidth().height(72.dp),
    )
}

@Composable
private fun ProviderToggle(provider: AiProvider, checked: Boolean, onToggle: () -> Unit) {
    val haptics = rememberHaptics()
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox) { haptics.tick(); onToggle() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderMark(provider)
        Spacer(Modifier.width(12.dp))
        Text(provider.displayName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
        GlassToggle(checked)
    }
}
