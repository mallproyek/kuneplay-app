package com.kuneplay.app.ui.settings.pages

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kuneplay.app.core.model.ContentRegionPreset
import com.kuneplay.app.data.preferences.*
import com.kuneplay.app.ui.longpress.LongPressSheetStyle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AppearanceSettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PreferencesRepository.getInstance(application)

    private val _contentRegionPreset = kotlinx.coroutines.flow.MutableStateFlow(ContentRegionPreset.GLOBAL)
    val contentRegionPreset: StateFlow<ContentRegionPreset> = _contentRegionPreset

    private val _contentRegionPresets = kotlinx.coroutines.flow.MutableStateFlow(listOf(ContentRegionPreset.GLOBAL))
    val contentRegionPresets: StateFlow<List<ContentRegionPreset>> = _contentRegionPresets

    private val _cardScaleMode = kotlinx.coroutines.flow.MutableStateFlow(CardScaleMode.FLAGSHIP)
    val cardScaleMode: StateFlow<CardScaleMode> = _cardScaleMode

    private val _navbarStyle = kotlinx.coroutines.flow.MutableStateFlow(NavbarStyle.FLOATING)
    val navbarStyle: StateFlow<NavbarStyle> = _navbarStyle

    private val _top10Style = kotlinx.coroutines.flow.MutableStateFlow(Top10Style.PosterTinted)
    val top10Style: StateFlow<Top10Style> = _top10Style

    private val _sectionLabelStyle = kotlinx.coroutines.flow.MutableStateFlow(SectionLabelStyle.AccentBar)
    val sectionLabelStyle: StateFlow<SectionLabelStyle> = _sectionLabelStyle

    private val _longPressStyle = kotlinx.coroutines.flow.MutableStateFlow(LongPressSheetStyle.GLASS_MENU)
    val longPressStyle: StateFlow<LongPressSheetStyle> = _longPressStyle

    private val _reduceMotion = kotlinx.coroutines.flow.MutableStateFlow(false)
    val reduceMotion: StateFlow<Boolean> = _reduceMotion

    private val _hapticFeedbackEnabled = kotlinx.coroutines.flow.MutableStateFlow(true)
    val hapticFeedbackEnabled: StateFlow<Boolean> = _hapticFeedbackEnabled

    private val _amoledMode = kotlinx.coroutines.flow.MutableStateFlow(true)
    val amoledMode: StateFlow<Boolean> = _amoledMode

    private val _appLanguageTag = kotlinx.coroutines.flow.MutableStateFlow(AppLocaleManager.readSavedTagSync(application))
    val appLanguageTag: StateFlow<String> = _appLanguageTag

    private val _uiBlurEnabled = kotlinx.coroutines.flow.MutableStateFlow(true)
    val uiBlurEnabled: StateFlow<Boolean> = _uiBlurEnabled

    private val _glassStyle = kotlinx.coroutines.flow.MutableStateFlow(GlassStyle.LIQUID)
    val glassStyle: StateFlow<GlassStyle> = _glassStyle

    private val _mediaDetailsLayoutStyle = kotlinx.coroutines.flow.MutableStateFlow(prefs.cachedMediaDetailsLayoutStyle)
    val mediaDetailsLayoutStyle: StateFlow<MediaDetailsLayoutStyle> = _mediaDetailsLayoutStyle

    private val _episodeLayoutStyle = kotlinx.coroutines.flow.MutableStateFlow(EpisodeLayoutStyle.HORIZONTAL)
    val episodeLayoutStyle: StateFlow<EpisodeLayoutStyle> = _episodeLayoutStyle

    init {
        viewModelScope.launch {
            prefs.contentRegionPresets.collect { presets ->
                _contentRegionPresets.value = presets
                _contentRegionPreset.value = presets.firstOrNull() ?: ContentRegionPreset.GLOBAL
            }
        }
        viewModelScope.launch {
            prefs.cardScaleMode.collect { _cardScaleMode.value = it }
        }
        viewModelScope.launch {
            prefs.navbarStyle.collect { _navbarStyle.value = it }
        }
        viewModelScope.launch {
            prefs.top10Style.collect { _top10Style.value = it }
        }
        viewModelScope.launch {
            prefs.sectionLabelStyle.collect { _sectionLabelStyle.value = it }
        }
        viewModelScope.launch {
            prefs.longPressStyle.collect { _longPressStyle.value = it }
        }
        viewModelScope.launch {
            prefs.reduceMotion.collect { _reduceMotion.value = it }
        }
        viewModelScope.launch {
            prefs.hapticFeedbackEnabled.collect { _hapticFeedbackEnabled.value = it }
        }
        viewModelScope.launch {
            prefs.amoledMode.collect { _amoledMode.value = it }
        }
        viewModelScope.launch {
            prefs.appLanguageTag.collect { _appLanguageTag.value = it }
        }
        viewModelScope.launch {
            prefs.uiBlurEnabled.collect { _uiBlurEnabled.value = it }
        }
        viewModelScope.launch {
            prefs.glassStyle.collect { _glassStyle.value = it }
        }
        viewModelScope.launch {
            prefs.mediaDetailsLayoutStyle.collect { _mediaDetailsLayoutStyle.value = it }
        }
        viewModelScope.launch {
            prefs.episodeLayoutStyle.collect { _episodeLayoutStyle.value = it }
        }
    }

    fun setContentRegionPreset(preset: ContentRegionPreset) {
        setContentRegionPresets(listOf(preset))
    }

    fun setContentRegionPresets(presets: List<ContentRegionPreset>) {
        val normalized = presets.distinct().take(ContentRegionPreset.MAX_SELECTED_REGIONS)
            .ifEmpty { listOf(ContentRegionPreset.GLOBAL) }
        _contentRegionPresets.value = normalized
        _contentRegionPreset.value = normalized.first()
        viewModelScope.launch { prefs.setContentRegionPresets(normalized) }
    }

    fun toggleContentRegionPreset(preset: ContentRegionPreset) {
        val updated = ContentRegionPreset.toggleSelection(_contentRegionPresets.value, preset)
        if (updated != _contentRegionPresets.value) {
            setContentRegionPresets(updated)
        }
    }

    fun setCardScaleMode(mode: CardScaleMode) {
        _cardScaleMode.value = mode
        viewModelScope.launch { prefs.setCardScaleMode(mode) }
    }

    fun setNavbarStyle(style: NavbarStyle) {
        _navbarStyle.value = style
        viewModelScope.launch { prefs.setNavbarStyle(style) }
    }

    fun setTop10Style(style: Top10Style) {
        _top10Style.value = style
        viewModelScope.launch { prefs.setTop10Style(style) }
    }

    fun setSectionLabelStyle(style: SectionLabelStyle) {
        _sectionLabelStyle.value = style
        viewModelScope.launch { prefs.setSectionLabelStyle(style) }
    }

    fun setLongPressStyle(style: LongPressSheetStyle) {
        _longPressStyle.value = style
        viewModelScope.launch { prefs.setLongPressStyle(style) }
    }

    fun setReduceMotion(enabled: Boolean) {
        _reduceMotion.value = enabled
        viewModelScope.launch { prefs.setReduceMotion(enabled) }
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        _hapticFeedbackEnabled.value = enabled
        viewModelScope.launch { prefs.setHapticFeedbackEnabled(enabled) }
    }

    fun setAmoledMode(enabled: Boolean) {
        _amoledMode.value = enabled
        viewModelScope.launch { prefs.setAmoledMode(enabled) }
    }

    fun setAppLanguageTag(tag: String) {
        val clean = AppLocaleManager.DEFAULT_LANGUAGE_TAG
        _appLanguageTag.value = clean
        viewModelScope.launch { prefs.setAppLanguageTag(clean) }
    }

    fun setUiBlurEnabled(enabled: Boolean) {
        _uiBlurEnabled.value = enabled
        viewModelScope.launch { prefs.setUiBlurEnabled(enabled) }
    }

    fun setGlassStyle(style: GlassStyle) {
        _glassStyle.value = style
        viewModelScope.launch {
            prefs.setGlassStyle(style)
            if (style == GlassStyle.LIQUID && !_uiBlurEnabled.value) {
                _uiBlurEnabled.value = true
                prefs.setUiBlurEnabled(true)
            }
        }
    }

    fun setMediaDetailsLayoutStyle(style: MediaDetailsLayoutStyle) {
        _mediaDetailsLayoutStyle.value = style
        viewModelScope.launch { prefs.setMediaDetailsLayoutStyle(style) }
    }

    fun setEpisodeLayoutStyle(style: EpisodeLayoutStyle) {
        _episodeLayoutStyle.value = style
        viewModelScope.launch { prefs.setEpisodeLayoutStyle(style) }
    }

    fun resetDefaults() {
        setContentRegionPresets(listOf(ContentRegionPreset.GLOBAL))
        setNavbarStyle(NavbarStyle.FLOATING)
        setCardScaleMode(CardScaleMode.FLAGSHIP)
        setSectionLabelStyle(SectionLabelStyle.AccentBar)
        setTop10Style(Top10Style.PosterTinted)
        setLongPressStyle(LongPressSheetStyle.GLASS_MENU)
        setUiBlurEnabled(true)
        setGlassStyle(GlassStyle.LIQUID)
        setMediaDetailsLayoutStyle(MediaDetailsLayoutStyle.MONOGRAPH)
        setEpisodeLayoutStyle(EpisodeLayoutStyle.HORIZONTAL)
        setReduceMotion(false)
        setHapticFeedbackEnabled(true)
        setAmoledMode(true)
    }
}
