package com.example.ui.screens

import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.ui.ContestViewModel
import com.example.ui.UiState
import com.example.ui.WhatsAppIntentHelper
import com.example.ui.theme.WhatsAppDarkGreen
import com.example.ui.theme.WhatsAppGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContestManagementScreen(
  contest: Contest,
  viewModel: ContestViewModel,
  snackbarHostState: SnackbarHostState,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)

  LaunchedEffect(contest.id) {
    viewModel.selectContest(contest.id, asOwner = true)
  }

  val profileState by viewModel.ownerProfile.collectAsStateWithLifecycle()
  val contestantsState by viewModel.selectedContestants.collectAsStateWithLifecycle()
  val votesState by viewModel.selectedVotes.collectAsStateWithLifecycle()
  val alertsState by viewModel.violationAlerts.collectAsStateWithLifecycle()
  val aiAuditState by viewModel.aiAuditState.collectAsStateWithLifecycle()
  val screenshotState by viewModel.screenshotAnalysisState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val ownerPhone = (profileState as? UiState.Success)?.data?.ownerPhone.orEmpty()
  val contestants = (contestantsState as? UiState.Success)?.data.orEmpty()
  val votes = (votesState as? UiState.Success)?.data.orEmpty()
  val alerts = (alertsState as? UiState.Success)?.data.orEmpty()

  val approvedVotes = remember(votes) { votes.filter { it.status == VoteStatus.APPROVED.name } }
  val flaggedVotes = remember(votes) { votes.filter { it.status == VoteStatus.FLAGGED.name } }
  val pendingAlerts = remember(alerts) { alerts.filter { it.decision == AlertDecision.PENDING.name } }
  val approvedByContestant = remember(approvedVotes) { approvedVotes.groupingBy { it.contestantId }.eachCount() }

  var autoAiEnabled by remember { mutableStateOf(true) }
  var lastAutoScannedSignature by remember(contest.id) { mutableStateOf("") }

  // Automatically trigger Gemini AI scan when flagged votes appear while auto-monitor is ON
  LaunchedEffect(autoAiEnabled, flaggedVotes.size, contestants.size, contest.status) {
    if (autoAiEnabled && contest.status == ContestStatus.ACTIVE.name && flaggedVotes.isNotEmpty() && contestants.isNotEmpty()) {
      val sig = flaggedVotes.joinToString(",") { it.id }
      if (sig != lastAutoScannedSignature) {
        lastAutoScannedSignature = sig
        viewModel.runAiMonitorScan(context, contest, contestants, votes, silentIfClean = true)
      }
    }
  }

  val screenshotPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        val bitmap =
          try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
              ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
            } else {
              @Suppress("DEPRECATION")
              MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
          } catch (_: Exception) {
            null
          }
        if (bitmap != null) {
          viewModel.analyzeChannelScreenshot(bitmap, contest)
        }
      }
    }

  var selectedTab by remember { mutableIntStateOf(0) }
  var showAddDialog by remember { mutableStateOf(false) }
  var showBulkDialog by remember { mutableStateOf(false) }
  var showShieldDialog by remember { mutableStateOf(false) }

  val statusEnum = ContestStatus.safeFrom(contest.status)

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(contest.title, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
              text = "${contest.channelName} • ${statusEnum.labelAr}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
          }
        },
        actions = {
          IconButton(onClick = { showShieldDialog = true }) {
            Icon(Icons.Default.Shield, contentDescription = "إعدادات درع الحماية")
          }
          if (statusEnum != ContestStatus.ENDED) {
            IconButton(
              onClick = {
                val nextStatus =
                  if (statusEnum == ContestStatus.ACTIVE) ContestStatus.PAUSED else ContestStatus.ACTIVE
                viewModel.updateContestStatus(contest.id, nextStatus)
              }
            ) {
              Icon(
                imageVector =
                  if (statusEnum == ContestStatus.ACTIVE) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = "تبديل الحالة",
              )
            }
          }
        },
      )
    },
    floatingActionButton = {
      if (selectedTab == 0 && statusEnum != ContestStatus.ENDED) {
        ExtendedFloatingActionButton(
          onClick = { showAddDialog = true },
          containerColor = WhatsAppGreen,
          contentColor = Color.White,
          modifier = Modifier.testTag("add_contestant_fab"),
        ) {
          Icon(Icons.Default.PersonAdd, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("إضافة متسابق")
        }
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      // Quick stats strip
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StatChip(
          label = "المتسابقون",
          value = contestants.size.toString(),
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
        StatChip(
          label = "أصوات معتمدة",
          value = approvedVotes.size.toString(),
          color = WhatsAppGreen,
          modifier = Modifier.weight(1f),
        )
        StatChip(
          label = "تنبيهات الرشق",
          value = (flaggedVotes.size + pendingAlerts.size).toString(),
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.weight(1f),
        )
      }

      if (pendingAlerts.isNotEmpty() && selectedTab != 2) {
        Surface(
          onClick = { selectedTab = 2 },
          color = MaterialTheme.colorScheme.errorContainer,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "🚨 رصد المراقب الذكي ${pendingAlerts.size} مخالفة رشق بانتظار قرارك (إبقاء/إزالة)",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "عرض",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.error,
            )
          }
        }
      }

      ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          text = { Text("المتسابقون (${contestants.size})") },
          icon = { Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          text = { Text("الأصوات (${votes.size})") },
          icon = { Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        Tab(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          text = { Text("المراقب الذكي (${pendingAlerts.size})") },
          icon = { Icon(Icons.Default.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        Tab(
          selected = selectedTab == 3,
          onClick = { selectedTab = 3 },
          text = { Text("الترتيب والفائز") },
          icon = { Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
      }

      when (selectedTab) {
        0 -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            item {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { showBulkDialog = true },
                  enabled = statusEnum != ContestStatus.ENDED,
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("إضافة دفعة أسماء")
                }
                OutlinedButton(
                  onClick = {
                    WhatsAppIntentHelper.copyText(context, "رمز المسابقة", contest.id)
                  },
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("نسخ رمز المسابقة")
                }
              }
            }

            if (contestants.isEmpty()) {
              item {
                Card(
                  modifier = Modifier.fillMaxWidth(),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text("لا يوجد متسابقون مسجلون بعد", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                      "أضف المتسابق الأول وسيتم ترقيمه تلقائياً ابتداءً من [ ${contest.nextNumber} ] وتجهيز منشور القناة.",
                      style = MaterialTheme.typography.bodySmall,
                    )
                  }
                }
              }
            } else {
              items(contestants, key = { it.id }) { contestant ->
                val count = approvedByContestant[contestant.id] ?: 0
                ContestantOwnerCard(
                  contestant = contestant,
                  approvedVotes = count,
                  onPublishToChannel = {
                    val formatted = ChannelPostFormatter.formatForChannel(contest, contestant)
                    WhatsAppIntentHelper.shareTextToWhatsApp(context, formatted)
                    viewModel.markPublished(contest.id, contestant.id)
                  },
                  onShareCard = {
                    val cardText = ChannelPostFormatter.formatShareCardForContestant(contest, contestant)
                    WhatsAppIntentHelper.shareTextToWhatsApp(context, cardText)
                  },
                  onDelete = { viewModel.deleteContestant(contest.id, contestant.id) },
                )
              }
            }
          }
        }

        1 -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item {
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(16.dp),
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(
                    "درع حماية المسابقة من التصويت الوهمي",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    "• يُمنع التصويت المتكرر (حساب Google واحد = صوت واحد).\n• أي تصويت بدون متابعة القناة يُرفض تلقائياً.\n• موجات الرشق السريعة (أكثر من ${contest.maxVotesPerMinute} صوت/دقيقة) تُعزل هنا للمراجعة والحذف.",
                    style = MaterialTheme.typography.bodySmall,
                  )
                  if (flaggedVotes.isNotEmpty()) {
                    Button(
                      onClick = { viewModel.purgeAllFlaggedVotes(contest.id, flaggedVotes) },
                      colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                      modifier = Modifier.fillMaxWidth().testTag("purge_fake_votes_btn"),
                    ) {
                      Icon(Icons.Default.DeleteSweep, contentDescription = null)
                      Spacer(Modifier.width(8.dp))
                      Text("حذف كل الأصوات المشبوهة/الوهمية (${flaggedVotes.size})")
                    }
                  }
                }
              }
            }

            if (votes.isEmpty()) {
              item {
                Text(
                  text = "لا توجد أصوات مسجلة حتى الآن.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            } else {
              items(votes, key = { it.id }) { vote ->
                VoteModerationCard(
                  vote = vote,
                  onApprove = { viewModel.approveVote(contest.id, vote.id) },
                  onDelete = { viewModel.rejectOrDeleteFakeVote(contest.id, vote.id) },
                )
              }
            }
          }
        }

        2 -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item {
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(18.dp),
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(Icons.Default.SmartToy, contentDescription = null, tint = WhatsAppDarkGreen)
                      Spacer(Modifier.width(8.dp))
                      Text(
                        text = "المراقب الذكي (Gemini Flash)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                    Switch(checked = autoAiEnabled, onCheckedChange = { autoAiEnabled = it })
                  }
                  Text(
                    text = "يفحص أنماط التصويت، يصنف هجمات الرشق الوهمي ويزيلها تلقائياً، ويرسل لك تنبيهاً جاهزاً لواتساب لتختار إبقاء المتسابق أو إزالته.",
                    style = MaterialTheme.typography.bodySmall,
                  )

                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                      onClick = {
                        viewModel.runAiMonitorScan(context, contest, contestants, votes, silentIfClean = false)
                      },
                      enabled = aiAuditState !is UiState.Loading && votes.isNotEmpty(),
                      colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
                      modifier = Modifier.weight(1f).testTag("run_ai_scan_btn"),
                    ) {
                      if (aiAuditState is UiState.Loading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                      } else {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("فحص الرشق الآن")
                      }
                    }
                    OutlinedButton(
                      onClick = {
                        screenshotPicker.launch(
                          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                      },
                      enabled = screenshotState !is UiState.Loading,
                      modifier = Modifier.weight(1f).testTag("analyze_screenshot_btn"),
                    ) {
                      Icon(Icons.Default.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("فحص لقطة قناة")
                    }
                  }

                  when (val audit = aiAuditState) {
                    is UiState.Error -> {
                      Text(audit.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    is UiState.Success -> {
                      audit.data?.let { report ->
                        Surface(
                          color = MaterialTheme.colorScheme.surface,
                          shape = RoundedCornerShape(12.dp),
                          modifier = Modifier.fillMaxWidth(),
                        ) {
                          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("التصنيف: ${report.attackType}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                            Text(report.summaryAr, style = MaterialTheme.typography.bodySmall)
                          }
                        }
                      }
                    }
                    UiState.Loading -> Unit
                  }

                  when (val imgState = screenshotState) {
                    is UiState.Loading -> {
                      LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = WhatsAppGreen)
                    }
                    is UiState.Error -> {
                      Text(imgState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    is UiState.Success -> {
                      imgState.data?.let { text ->
                        Surface(
                          color = MaterialTheme.colorScheme.surface,
                          shape = RoundedCornerShape(12.dp),
                          modifier = Modifier.fillMaxWidth(),
                        ) {
                          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("تحليل لقطة قناة واتساب:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                            Text(text, style = MaterialTheme.typography.bodySmall)
                          }
                        }
                      }
                    }
                  }
                }
              }
            }

            item {
              Text(
                text = "سجل تنبيهات الرشق وقرار المشرف (${alerts.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
            }

            if (alerts.isEmpty()) {
              item {
                Text(
                  text = "لا توجد مخالفات رشق مرصودة حتى الآن.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            } else {
              items(alerts, key = { it.id }) { alert ->
                ViolationAlertCard(
                  alert = alert,
                  onSendWhatsApp = {
                    val msg =
                      ChannelPostFormatter.formatAdminAlertWhatsAppMessage(
                        contest = contest,
                        contestantName = alert.contestantName,
                        contestantNumber = alert.contestantNumber,
                        removedCount = alert.removedVotesCount,
                        attackType = alert.attackType,
                        summary = alert.aiSummary,
                      )
                    WhatsAppIntentHelper.sendMessageToAdminPhone(context, ownerPhone, msg)
                  },
                  onKeepContestant = { viewModel.keepContestantForAlert(contest.id, alert) },
                  onRemoveContestant = { viewModel.removeContestantForAlert(contest.id, alert, votes) },
                )
              }
            }
          }
        }

        3 -> {
          val ranked =
            remember(contestants, approvedByContestant) {
              contestants
                .map { it to (approvedByContestant[it.id] ?: 0) }
                .sortedByDescending { it.second }
            }
          val maxVotes = (ranked.firstOrNull()?.second ?: 1).coerceAtLeast(1)

          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item {
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(16.dp),
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text("أدوات النتيجة والقرعة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                  if (contest.winnerContestantName.isNotBlank()) {
                    Text(
                      "👑 الفائز المعتمد: ${contest.winnerContestantName}",
                      fontWeight = FontWeight.Bold,
                      color = WhatsAppDarkGreen,
                    )
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                      onClick = { viewModel.pickRandomWinner(contest, contestants, votes) },
                      enabled = statusEnum != ContestStatus.ENDED && contestants.isNotEmpty(),
                      colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
                      modifier = Modifier.weight(1f),
                    ) {
                      Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("قرعة فائز")
                    }
                    OutlinedButton(
                      onClick = {
                        val summary = ChannelPostFormatter.formatLeaderboardAnnouncement(contest, ranked)
                        WhatsAppIntentHelper.shareTextToWhatsApp(context, summary)
                      },
                      modifier = Modifier.weight(1f),
                    ) {
                      Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("نشر النتائج")
                    }
                  }
                  if (statusEnum != ContestStatus.ENDED) {
                    TextButton(
                      onClick = { viewModel.updateContestStatus(contest.id, ContestStatus.ENDED) },
                    ) {
                      Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("إنهاء المسابقة وإغلاق التصويت نهائياً")
                    }
                  }
                }
              }
            }

            itemsIndexed(ranked, key = { _, item -> item.first.id }) { index, (contestant, count) ->
              Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "#${index + 1} • المتسابق رقم [ ${contestant.number} ] ${contestant.name}",
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.weight(1f),
                    )
                    Text(
                      text = "$count صوت",
                      fontWeight = FontWeight.Bold,
                      color = WhatsAppGreen,
                    )
                  }
                  LinearProgressIndicator(
                    progress = { count.toFloat() / maxVotes.toFloat() },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = WhatsAppGreen,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showAddDialog) {
    AddContestantDialog(
      nextNumber = contest.nextNumber,
      defaultFormat = PostFormat.safeFrom(contest.defaultPostFormat),
      onDismiss = { showAddDialog = false },
      onAddAndPublish = { name, number, format, publishNow ->
        viewModel.addContestant(contest, name, number, format) { created ->
          if (publishNow) {
            val post = ChannelPostFormatter.formatForChannel(contest, created)
            WhatsAppIntentHelper.shareTextToWhatsApp(context, post)
            viewModel.markPublished(contest.id, created.id)
          }
        }
        showAddDialog = false
      },
    )
  }

  if (showBulkDialog) {
    BulkImportContestantsDialog(
      nextNumber = contest.nextNumber,
      defaultFormat = PostFormat.safeFrom(contest.defaultPostFormat),
      onDismiss = { showBulkDialog = false },
      onImport = { raw, format ->
        viewModel.bulkAddContestants(contest, raw, format)
        showBulkDialog = false
      },
    )
  }

  if (showShieldDialog) {
    ShieldSettingsDialog(
      requireFollow = contest.requireChannelFollow,
      maxVotesPerMinute = contest.maxVotesPerMinute,
      onDismiss = { showShieldDialog = false },
      onSave = { reqFollow, maxRate ->
        viewModel.updateContestShield(contest.id, reqFollow, maxRate)
        showShieldDialog = false
      },
    )
  }
}

@Composable
private fun ViolationAlertCard(
  alert: ViolationAlert,
  onSendWhatsApp: () -> Unit,
  onKeepContestant: () -> Unit,
  onRemoveContestant: () -> Unit,
) {
  val decision = AlertDecision.safeFrom(alert.decision)
  val statusColor =
    when (decision) {
      AlertDecision.PENDING -> MaterialTheme.colorScheme.error
      AlertDecision.KEPT -> WhatsAppGreen
      AlertDecision.REMOVED -> MaterialTheme.colorScheme.outline
    }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (decision == AlertDecision.PENDING) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
          else MaterialTheme.colorScheme.surface
      ),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "المتسابق رقم [ ${alert.contestantNumber} ] ${alert.contestantName}",
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = decision.labelAr,
          color = statusColor,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
        )
      }

      Text(
        text = "🛡️ التصنيف: ${alert.attackType} • تم حذف ${alert.removedVotesCount} صوت وهمي تلقائياً",
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
      )
      Text(
        text = alert.aiSummary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      OutlinedButton(
        onClick = onSendWhatsApp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("إرسال الاسم والرقم إلى واتساب المشرف")
      }

      if (decision == AlertDecision.PENDING) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onKeepContestant,
            modifier = Modifier.weight(1f).testTag("keep_contestant_btn"),
          ) {
            Text("إبقاء المتسابق")
          }
          Button(
            onClick = onRemoveContestant,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.weight(1f).testTag("remove_contestant_btn"),
          ) {
            Text("إزالة من المسابقة")
          }
        }
      }
    }
  }
}

@Composable
private fun StatChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = color.copy(alpha = 0.12f),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@Composable
private fun ContestantOwnerCard(
  contestant: Contestant,
  approvedVotes: Int,
  onPublishToChannel: () -> Unit,
  onShareCard: () -> Unit,
  onDelete: () -> Unit,
) {
  val format = PostFormat.safeFrom(contestant.postFormat)
  Card(shape = RoundedCornerShape(16.dp), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Box(
            modifier = Modifier.size(38.dp).clip(CircleShape).background(WhatsAppGreen.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = contestant.number.toString(),
              fontWeight = FontWeight.Bold,
              color = WhatsAppDarkGreen,
            )
          }
          Spacer(Modifier.width(10.dp))
          Column {
            Text(
              text = "المتسابق رقم [ ${contestant.number} ] ${contestant.name}",
              fontWeight = FontWeight.Bold,
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text = "${format.labelAr} • $approvedVotes صوت معتمد",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        IconButton(onClick = onDelete) {
          Icon(Icons.Default.Delete, contentDescription = "حذف المتسابق", tint = MaterialTheme.colorScheme.error)
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = onPublishToChannel,
          colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (contestant.publishedToChannel) "إعادة النشر للقناة" else "نشر بالقناة")
        }
        OutlinedButton(
          onClick = onShareCard,
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("بطاقة للمتسابق")
        }
      }
    }
  }
}

@Composable
private fun VoteModerationCard(
  vote: ContestVote,
  onApprove: () -> Unit,
  onDelete: () -> Unit,
) {
  val status = VoteStatus.safeFrom(vote.status)
  val badgeColor =
    when (status) {
      VoteStatus.APPROVED -> WhatsAppGreen
      VoteStatus.FLAGGED -> MaterialTheme.colorScheme.tertiary
      VoteStatus.REJECTED -> MaterialTheme.colorScheme.error
    }

  Card(shape = RoundedCornerShape(14.dp)) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${vote.emoji} ${vote.voterName} ← المتسابق [ ${vote.contestantNumber} ]",
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          text = status.labelAr,
          color = badgeColor,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        text =
          if (vote.followedChannel) "✅ أكد متابعة القناة"
          else "⚠️ لم يؤكد متابعة القناة",
        style = MaterialTheme.typography.bodySmall,
      )
      if (vote.flagReason.isNotBlank()) {
        Text(
          text = "السبب: ${vote.flagReason}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (status != VoteStatus.APPROVED && vote.followedChannel) {
          OutlinedButton(onClick = onApprove, modifier = Modifier.weight(1f)) {
            Text("اعتماد")
          }
        }
        Button(
          onClick = onDelete,
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.weight(1f),
        ) {
          Text("حذف الصوت")
        }
      }
    }
  }
}

@Composable
private fun AddContestantDialog(
  nextNumber: Int,
  defaultFormat: PostFormat,
  onDismiss: () -> Unit,
  onAddAndPublish: (name: String, number: Int?, format: PostFormat, publishNow: Boolean) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var numberText by remember { mutableStateOf(nextNumber.toString()) }
  var format by remember { mutableStateOf(defaultFormat) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تسجيل متسابق جديد", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("اسم المتسابق / المتسابقة") },
          placeholder = { Text("مثال: محمد عبده") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("contestant_name_input"),
        )
        OutlinedTextField(
          value = numberText,
          onValueChange = { numberText = it.filter(Char::isDigit) },
          label = { Text("رقم المتسابق (ترقيم تلقائي: $nextNumber)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("نوع النشر:", style = MaterialTheme.typography.labelLarge)
        PostFormat.entries.forEach { item ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = format == item, onClick = { format = item })
            Text(item.labelAr, style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(
          onClick = {
            if (name.isNotBlank()) onAddAndPublish(name, numberText.toIntOrNull(), format, false)
          },
        ) {
          Text("حفظ فقط")
        }
        Button(
          onClick = {
            if (name.isNotBlank()) onAddAndPublish(name, numberText.toIntOrNull(), format, true)
          },
          colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
          modifier = Modifier.testTag("publish_contestant_btn"),
        ) {
          Text("نشر بالقناة")
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun BulkImportContestantsDialog(
  nextNumber: Int,
  defaultFormat: PostFormat,
  onDismiss: () -> Unit,
  onImport: (rawLines: String, format: PostFormat) -> Unit,
) {
  var rawText by remember { mutableStateOf("") }
  var format by remember { mutableStateOf(defaultFormat) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إضافة دفعة متسابقين بالترقيم التلقائي", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          "اكتب كل اسم في سطر منفصل، وسيبدأ الترقيم تلقائياً من [ $nextNumber ]:",
          style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
          value = rawText,
          onValueChange = { rawText = it },
          label = { Text("أسماء المتسابقين") },
          placeholder = { Text("محمد عبده\nثرياء سليمان\nجمال المرادي") },
          minLines = 4,
          maxLines = 7,
          modifier = Modifier.fillMaxWidth(),
        )
        PostFormat.entries.forEach { item ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = format == item, onClick = { format = item })
            Text(item.labelAr, style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { if (rawText.isNotBlank()) onImport(rawText, format) },
        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
      ) {
        Text("ترقيم وإضافة الكل")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
private fun ShieldSettingsDialog(
  requireFollow: Boolean,
  maxVotesPerMinute: Int,
  onDismiss: () -> Unit,
  onSave: (Boolean, Int) -> Unit,
) {
  var reqFollow by remember { mutableStateOf(requireFollow) }
  var maxRate by remember { mutableStateOf(maxVotesPerMinute.toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إعدادات درع مكافحة الرشق", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Switch(checked = reqFollow, onCheckedChange = { reqFollow = it })
          Spacer(Modifier.width(8.dp))
          Text("عدم احتساب التصويت دون متابعة القناة", style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(
          value = maxRate,
          onValueChange = { maxRate = it.filter(Char::isDigit) },
          label = { Text("حد السرعة الأقصى (صوت / دقيقة)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(reqFollow, (maxRate.toIntOrNull() ?: 15).coerceIn(1, 500)) },
        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
      ) {
        Text("حفظ")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
