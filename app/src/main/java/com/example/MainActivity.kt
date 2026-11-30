package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.PollViewModel
import com.example.ui.screens.CampaignDetailScreen
import com.example.ui.screens.CreateCampaignScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background
        ) {
          WhatsAppPollApp()
        }
      }
    }
  }
}

sealed interface AppScreen {
  data object Dashboard : AppScreen
  data object Create : AppScreen
  data class Detail(val campaignId: String) : AppScreen
}

@Composable
fun WhatsAppPollApp() {
  val viewModel: PollViewModel = viewModel()
  var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Dashboard) }

  // Handle back press
  BackHandler(enabled = currentScreen != AppScreen.Dashboard) {
    currentScreen = AppScreen.Dashboard
  }

  when (val screen = currentScreen) {
    is AppScreen.Dashboard -> {
      DashboardScreen(
        viewModel = viewModel,
        onNavigateCreate = { currentScreen = AppScreen.Create },
        onNavigateDetail = { id -> currentScreen = AppScreen.Detail(id) }
      )
    }
    is AppScreen.Create -> {
      CreateCampaignScreen(
        viewModel = viewModel,
        onBack = { currentScreen = AppScreen.Dashboard }
      )
    }
    is AppScreen.Detail -> {
      CampaignDetailScreen(
        campaignId = screen.campaignId,
        viewModel = viewModel,
        onBack = { currentScreen = AppScreen.Dashboard }
      )
    }
  }
}
