package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.auth.AuthScreen
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.Contest
import com.example.data.ContestRepository
import com.example.ui.ContestViewModel
import com.example.ui.UiState
import com.example.ui.screens.ContestManagementScreen
import com.example.ui.screens.OwnerDashboardScreen
import com.example.ui.screens.VoterPortalScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.WhatsAppGreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
          ) {
            AppNavigation()
          }
        }
      }
    }
  }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
  val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
  val user = currentUser

  if (user == null) {
    AuthScreen(onAuthSuccess = {})
  } else {
    key(user.uid) {
      AuthenticatedApp(currentUserId = user.uid)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedApp(currentUserId: String) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember { CredentialManager.create(context) }

  val viewModel: ContestViewModel =
    viewModel(
      key = currentUserId,
      factory =
        viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val databaseId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            ContestViewModel(ContestRepository(db), currentUserId)
          }
        },
    )

  val notifLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }
  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(viewModel) {
    viewModel.feedback.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  val ownedContestsState by viewModel.ownedContests.collectAsStateWithLifecycle()
  val ownedContests = (ownedContestsState as? UiState.Success)?.data.orEmpty()

  var activeTab by remember { mutableIntStateOf(0) } // 0 = Owner Console, 1 = Voter Portal
  var selectedOwnerContestId by remember { mutableStateOf<String?>(null) }
  var selectedVoterContest by remember { mutableStateOf<Contest?>(null) }

  val selectedOwnerContest =
    remember(ownedContests, selectedOwnerContestId) {
      ownedContests.find { it.id == selectedOwnerContestId }
    }

  if (activeTab == 0 && selectedOwnerContest != null) {
    ContestManagementScreen(
      contest = selectedOwnerContest,
      viewModel = viewModel,
      snackbarHostState = snackbarHostState,
      onBack = { selectedOwnerContestId = null },
    )
    return
  }

  if (activeTab == 1 && selectedVoterContest != null) {
    VoterPortalScreen(
      viewModel = viewModel,
      selectedContest = selectedVoterContest,
      snackbarHostState = snackbarHostState,
      onSelectContest = { selectedVoterContest = it },
      onClearContest = { selectedVoterContest = null },
    )
    return
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = if (activeTab == 0) "لوحة مشرف القناة" else "بوابة التصويت الموثق",
            fontWeight = FontWeight.Bold,
          )
        },
        actions = {
          IconButton(
            onClick = { signOutUser(credentialManager, scope) },
          ) {
            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "تسجيل الخروج")
          }
        },
      )
    },
    bottomBar = {
      NavigationBar {
        NavigationBarItem(
          selected = activeTab == 0,
          onClick = { activeTab = 0 },
          icon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null) },
          label = { Text("إدارة القناة") },
          colors = NavigationBarItemDefaults.colors(selectedIconColor = WhatsAppGreen),
        )
        NavigationBarItem(
          selected = activeTab == 1,
          onClick = { activeTab = 1 },
          icon = { Icon(Icons.Default.HowToVote, contentDescription = null) },
          label = { Text("التصويت بالمسابقات") },
          colors = NavigationBarItemDefaults.colors(selectedIconColor = WhatsAppGreen),
        )
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      when (activeTab) {
        0 ->
          OwnerDashboardScreen(
            viewModel = viewModel,
            onOpenContest = { contestId -> selectedOwnerContestId = contestId },
          )
        else ->
          VoterPortalScreen(
            viewModel = viewModel,
            selectedContest = null,
            snackbarHostState = snackbarHostState,
            onSelectContest = { selectedVoterContest = it },
            onClearContest = { selectedVoterContest = null },
          )
      }
    }
  }
}
