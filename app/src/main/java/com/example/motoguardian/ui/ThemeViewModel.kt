package com.example.motoguardian.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.core.datastore.ThemeDataStoreRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// Define ThemeSetting enum class here
enum class ThemeSetting { 
    SYSTEM, 
    LIGHT, 
    DARK 
}

class ThemeViewModel(application: Application) : AndroidViewModel(application) {

    private val themeDataStoreRepository = ThemeDataStoreRepository(application.applicationContext)

    val themeSetting: StateFlow<ThemeSetting> = themeDataStoreRepository.themeSetting
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ThemeSetting.SYSTEM // Default value while loading
        )

    fun setThemeSetting(setting: ThemeSetting) {
        viewModelScope.launch {
            themeDataStoreRepository.saveThemeSetting(setting)
        }
    }
}