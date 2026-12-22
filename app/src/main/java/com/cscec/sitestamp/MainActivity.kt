package com.cscec.sitestamp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cscec.sitestamp.feature.capture.CaptureScreen
import com.cscec.sitestamp.feature.capture.CaptureViewModel
import com.cscec.sitestamp.ui.theme.SiteStampTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SitestampApp).container
        setContent {
            SiteStampTheme {
                val vm: CaptureViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { CaptureViewModel(container) }
                    }
                )
                val state by vm.uiState.collectAsState()
                CaptureScreen(state = state, vm = vm)
            }
        }
    }
}
