package com.tokenwatch.feature.widget

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tokenwatch.core.ui.components.AlertLimits
import com.tokenwatch.core.ui.components.alertLimits
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.ProviderSnapshot
import com.tokenwatch.domain.repository.SettingsRepository
import com.tokenwatch.domain.repository.UsageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class CustomWidgetUiState(
    val style: CustomWidgetStyle = CustomWidgetStyle.BOTH,
    /** Everything the user ticked, kept across style changes so Copilot and Grok come back after Session. */
    val picked: Set<AiProvider> = AiProvider.entries.toSet(),
    val snapshots: List<ProviderSnapshot> = emptyList(),
    val limits: AlertLimits? = null,
) {
    /** Providers this style can show, in the app's order. */
    val choices: List<AiProvider> get() = style.kind.providers
    val config: CustomWidgetConfig get() = CustomWidgetConfig(style, picked.toList()).normalized()
    val canAdd: Boolean get() = config.providers.isNotEmpty()
}

@HiltViewModel
class CustomWidgetViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    usageRepository: UsageRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    private val choice = MutableStateFlow(CustomWidgetUiState())

    val state: StateFlow<CustomWidgetUiState> = combine(choice, usageRepository.snapshots, settingsRepository.settings) { picks, snapshots, settings ->
        picks.copy(snapshots = snapshots, limits = settings.alertLimits())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CustomWidgetUiState())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val canPin: Boolean = CustomWidgets.canPin(context)

    fun setStyle(style: CustomWidgetStyle) = choice.update { it.copy(style = style) }

    fun toggle(provider: AiProvider) = choice.update {
        it.copy(picked = if (provider in it.picked) it.picked - provider else it.picked + provider)
    }

    fun add() {
        val current = state.value
        if (!current.canAdd) return
        val asked = CustomWidgets.requestPin(context, current.config, current.snapshots, current.limits)
        _messages.tryEmit(if (asked) "Confirm on your home screen to place the widget" else "Your home screen can't add widgets from apps")
    }
}
