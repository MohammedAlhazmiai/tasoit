package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.ui.ContestViewModel
import com.example.ui.UiState
import com.example.ui.WhatsAppIntentHelper
import com.example.ui.theme.WhatsAppDarkGreen
import com.example.ui.theme.WhatsAppGreen

@Composable
fun VoterPortalScreen(
  viewModel: ContestViewModel,
  selectedContest: Contest?,
  snackbarHostState: SnackbarHostState,
  onSelectContest: (Contest) -> Unit,
  onClearContest: () -> Unit,
) {
  if (selectedContest == null) {
    ActiveContestsBrowseScreen(viewModel = viewModel, onSelectContest = onSelectContest)
  } else {
    ContestVotingScreen(
      contest = selectedContest,
      viewModel = viewModel,
      snackbarHostState = snackbarHostState,
      onBack = onClearContest,
    )
  }
}

@Composable
private fun ActiveContestsBrowseScreen(
  viewModel: ContestViewModel,
  onSelectContest: (Contest) -> Unit,
) {
  val activeState by viewModel.activeContests.collectAsStateWithLifecycle()
  var codeFilter by remember { mutableStateOf("") }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      OutlinedTextField(
        value = codeFilter,
        onValueChange = { codeFilter = it },
        label = { Text("ابحث باسم المسابقة أو رمزها") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )
    }

    when (val state = activeState) {
      is UiState.Loading -> {
        item {
          Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = WhatsAppGreen)
          }
        }
      }
      is UiState.Error -> {
        item {
          Text(state.message, color = MaterialTheme.colorScheme.error)
        }
      }
      is UiState.Success -> {
        val filtered =
          state.data.filter {
            codeFilter.isBlank() ||
              it.title.contains(codeFilter, ignoreCase = true) ||
              it.channelName.contains(codeFilter, ignoreCase = true) ||
              it.id.contains(codeFilter, ignoreCase = true)
          }
        if (filtered.isEmpty()) {
          item {
            Card(
              modifier = Modifier.fillMaxWidth(),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Icon(Icons.Default.HowToVote, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(52.dp))
                Spacer(Modifier.height(10.dp))
                Text("لا توجد مسابقات نشطة مطابقة حالياً", fontWeight = FontWeight.Bold)
              }
            }
          }
        } else {
          items(filtered, key = { it.id }) { contest ->
            Card(
              onClick = { onSelectContest(contest) },
              shape = RoundedCornerShape(16.dp),
              elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(contest.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("📢 ${contest.channelName}", style = MaterialTheme.typography.bodySmall)
                Button(
                  onClick = { onSelectContest(contest) },
                  colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("الدخول للتصويت الموثق")
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContestVotingScreen(
  contest: Contest,
  viewModel: ContestViewModel,
  snackbarHostState: SnackbarHostState,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)

  LaunchedEffect(contest.id) {
    viewModel.selectContest(contest.id, asOwner = false)
  }

  val contestantsState by viewModel.selectedContestants.collectAsStateWithLifecycle()
  val votesState by viewModel.selectedVotes.collectAsStateWithLifecycle()
  val myVoteState by viewModel.myVote.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val contestants = (contestantsState as? UiState.Success)?.data.orEmpty()
  val approvedVotes = (votesState as? UiState.Success)?.data.orEmpty()
  val myVote = (myVoteState as? UiState.Success)?.data

  val voteCounts = remember(approvedVotes) { approvedVotes.groupingBy { it.contestantId }.eachCount() }
  val recentVotesLastMinute =
    remember(approvedVotes) {
      val cutoffSec = (System.currentTimeMillis() / 1000L) - 60L
      approvedVotes.count { (it.createdAt?.seconds ?: 0L) >= cutoffSec }
    }

  var openedChannel by remember(contest.id) { mutableStateOf(contest.channelUrl.isBlank()) }
  var confirmedFollow by remember(contest.id) { mutableStateOf(!contest.requireChannelFollow) }
  var searchQuery by remember { mutableStateOf("") }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = { Text(contest.title, fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
          }
        },
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (contest.announcement.isNotBlank()) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(14.dp),
          ) {
            Text(
              text = "📌 ${contest.announcement}",
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }

      // Mandatory follow step
      if (contest.requireChannelFollow && myVote == null) {
        item {
          Card(
            colors =
              CardDefaults.cardColors(
                containerColor =
                  if (confirmedFollow) WhatsAppGreen.copy(alpha = 0.14f)
                  else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
              ),
            shape = RoundedCornerShape(16.dp),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                text = "الخطوة 1 (إلزامية): متابعة قناة ${contest.channelName}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "لا يُحتسب أي تصويت بدون متابعة القناة أولاً.",
                style = MaterialTheme.typography.bodySmall,
              )
              if (contest.channelUrl.isNotBlank()) {
                Button(
                  onClick = {
                    if (WhatsAppIntentHelper.openChannelUrl(context, contest.channelUrl)) {
                      openedChannel = true
                    }
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
                  modifier = Modifier.fillMaxWidth().testTag("follow_channel_btn"),
                ) {
                  Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("فتح القناة والمتابعة على واتساب")
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                  checked = confirmedFollow,
                  onCheckedChange = { if (openedChannel) confirmedFollow = it },
                  enabled = openedChannel,
                )
                Text(
                  text =
                    if (openedChannel) "نعم، لقد تابعت القناة الآن"
                    else "اضغط الزر أعلاه لفتح ومتابعة القناة أولاً",
                  style = MaterialTheme.typography.bodySmall,
                )
              }
            }
          }
        }
      }

      if (myVote != null) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = WhatsAppGreen.copy(alpha = 0.14f)),
            shape = RoundedCornerShape(14.dp),
          ) {
            Text(
              text =
                "✅ تم تسجيل صوتك (${myVote.emoji}) للمتسابق رقم [ ${myVote.contestantNumber} ] — الحالة: ${VoteStatus.safeFrom(myVote.status).labelAr}",
              fontWeight = FontWeight.Bold,
              color = WhatsAppDarkGreen,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
      }

      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("ابحث بالاسم أو رقم المتسابق (مثلاً: 1 أو محمد)") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )
      }

      val filteredContestants =
        contestants.filter {
          searchQuery.isBlank() ||
            it.name.contains(searchQuery, ignoreCase = true) ||
            it.number.toString() == searchQuery.trim()
        }

      items(filteredContestants, key = { it.id }) { contestant ->
        val count = voteCounts[contestant.id] ?: 0
        val canVote = myVote == null && (!contest.requireChannelFollow || confirmedFollow)

        Card(shape = RoundedCornerShape(16.dp)) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "المتسابق رقم [ ${contestant.number} ] ${contestant.name}",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
              )
              Text(
                text = "$count صوت",
                color = WhatsAppGreen,
                fontWeight = FontWeight.Bold,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf("❤️", "👍", "🌷", "🔥").forEach { emoji ->
                FilledTonalButton(
                  onClick = {
                    viewModel.castVote(
                      contest = contest,
                      contestant = contestant,
                      emoji = emoji,
                      followedChannel = confirmedFollow,
                      recentVotesLastMinute = recentVotesLastMinute,
                    )
                  },
                  enabled = canVote,
                  modifier = Modifier.weight(1f).height(48.dp),
                  contentPadding = PaddingValues(0.dp),
                ) {
                  Text(emoji)
                }
              }
            }
          }
        }
      }
    }
  }
}
