package com.example.motoguardian

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.motoguardian.features.sos.SosViewModel
import com.example.motoguardian.navigation.AppNavHost
import com.example.motoguardian.ui.theme.MotoGuardianTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val sosViewModel: SosViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MotoGuardianTheme {
                AppNavHost(sosViewModel = sosViewModel)
            }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        if (intent.action == "com.example.motoguardian.ACTION_TRIGGER_SOS") {
            sosViewModel.manuallyTriggerSos()
        }
    }
}
