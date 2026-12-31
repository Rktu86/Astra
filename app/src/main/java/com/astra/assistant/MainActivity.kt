package com.astra.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.astra.assistant.ui.screens.home.HomeScreen
import com.astra.assistant.ui.screens.home.HomeViewModel
import com.astra.assistant.ui.screens.settings.SettingsScreen
import com.astra.assistant.ui.screens.setup.SetupScreen
import com.astra.assistant.ui.theme.AstraTheme
import com.astra.assistant.ui.theme.ObsidianBg

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as AstraApp).container

        setContent {
            AstraTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = ObsidianBg) {
                    val configState by container.settingsRepository.configFlow.collectAsState(
                        initial = null
                    )
                    val config = configState ?: return@Surface
                    val navController = rememberNavController()
                    val startDestination = if (config.setupCompleted && config.apiKey.isNotBlank()) {
                        "home"
                    } else {
                        "setup"
                    }

                    NavHost(navController = navController, startDestination = startDestination) {
                        composable("setup") {
                            SetupScreen(
                                settingsRepository = container.settingsRepository,
                                initialApiKey = config.apiKey,
                                onSetupComplete = {
                                    navController.navigate("home") {
                                        popUpTo("setup") { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable("home") {
                            val vm: HomeViewModel = viewModel(
                                factory = HomeViewModel.factory(
                                    settingsRepository = container.settingsRepository,
                                    liveClient = container.geminiLiveClient
                                )
                            )
                            HomeScreen(
                                viewModel = vm,
                                onOpenSettings = { navController.navigate("settings") }
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                settingsRepository = container.settingsRepository,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
