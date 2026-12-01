package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Contest
import com.example.data.ContestStatus
import com.example.data.PostFormat
import com.example.data.UserProfile
import com.example.ui.ContestViewModel
import com.example.ui.UiState
import com.example.ui.WhatsAppIntentHelper
import com.example.ui.theme.WhatsAppDarkGreen
import com.example.ui.theme.WhatsAppGreen
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun OwnerDashboardScreen(
  viewModel: ContestViewModel,
  onOpenContest: (String) -> Unit,
) {
  val profileState by viewModel.ownerProfile.collectAsStateWithLifecycle()
  val contestsState by viewModel.ownedContests.collectAsStateWithLifecycle()
  val context = LocalContext.current

  var showChannelSetupDialog by remember { mutableStateOf(false) }
  var showCreateContestDialog by remember { mutableStateOf(false) }

  val profile = (profileState as? UiState.Success)?.data

  Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        ChannelHeaderCard(
          profile = profile,
          isLoading = profileState is UiState.Loading,
          onEditChannel = { showChannelSetupDialog = true },
          onOpenChannel = {
            WhatsAppIntentHelper.openChannelUrl(context, profile?.channelUrl.orEmpty())
          },
        )
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "مسابقات قناتك",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          FilledTonalButton(
            onClick = { showCreateContestDialog = true },
            modifier = Modifier.testTag("create_contest_btn"),
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("مسابقة جديدة")
          }
        }
      }

      when (val state = contestsState) {
        is UiState.Loading -> {
          item {
            Box(
              modifier = Modifier.fillMaxWidth().padding(32.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(color = WhatsAppGreen)
            }
          }
        }
        is UiState.Error -> {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
              shape = RoundedCornerShape(16.dp),
            ) {
              Text(
                text = state.message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(16.dp),
              )
            }
          }
        }
        is UiState.Success -> {
          if (state.data.isEmpty()) {
            item {
              Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(28.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = WhatsAppGreen,
                    modifier = Modifier.size(56.dp),
                  )
                  Spacer(Modifier.height(12.dp))
                  Text(
                    text = "ابدأ أول مسابقة لقناتك",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                  )
                  Spacer(Modifier.height(6.dp))
                  Text(
                    text = "اربط رقم المشرف وقناتك، ثم أضف المتسابقين بترقيم تلقائي وانشرها مع درع منع الأصوات الوهمية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(Modifier.height(16.dp))
                  Button(
                    onClick = { showCreateContestDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
                  ) {
                    Text("إنشاء مسابقة الآن")
                  }
                }
              }
            }
          } else {
            items(state.data, key = { it.id }) { contest ->
              ContestSummaryCard(contest = contest, onClick = { onOpenContest(contest.id) })
            }
          }
        }
      }
    }

    FloatingActionButton(
      onClick = { showCreateContestDialog = true },
      containerColor = WhatsAppGreen,
      contentColor = Color.White,
      modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("fab_create_contest"),
    ) {
      Icon(Icons.Default.Add, contentDescription = "إنشاء مسابقة")
    }
  }

  if (showChannelSetupDialog) {
    ChannelSetupDialog(
      initialProfile = profile,
      onDismiss = { showChannelSetupDialog = false },
      onSave = { phone, name, url ->
        viewModel.saveOwnerProfile(phone, name, url)
        showChannelSetupDialog = false
      },
    )
  }

  if (showCreateContestDialog) {
    CreateContestDialog(
      defaultChannelName = profile?.channelName.orEmpty(),
      defaultChannelUrl = profile?.channelUrl.orEmpty(),
      onDismiss = { showCreateContestDialog = false },
      onCreate = { channelName, channelUrl, title, announcement, format, requireFollow, maxPerMin, startNum ->
        viewModel.createContest(
          channelName = channelName,
          channelUrl = channelUrl,
          title = title,
          announcement = announcement,
          defaultPostFormat = format,
          requireChannelFollow = requireFollow,
          maxVotesPerMinute = maxPerMin,
          startingNumber = startNum,
          onCreated = { id ->
            showCreateContestDialog = false
            onOpenContest(id)
          },
        )
      },
    )
  }
}

@Composable
private fun ChannelHeaderCard(
  profile: UserProfile?,
  isLoading: Boolean,
  onEditChannel: () -> Unit,
  onOpenChannel: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.horizontalGradient(listOf(WhatsAppDarkGreen, Color(0xFF0E6B5E)))
          )
          .padding(18.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
              modifier = Modifier.size(46.dp).clip(CircleShape).background(WhatsAppGreen),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.Default.Campaign, contentDescription = null, tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column {
              Text(
                text = profile?.channelName?.ifBlank { "لم يتم ربط القناة بعد" } ?: if (isLoading) "جاري التحميل..." else "اربط قناتك الآن",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  if (!profile?.ownerPhone.isNullOrBlank()) "رقم المشرف: ${profile.ownerPhone}"
                  else "اضغط تعديل لتسجيل رقم هاتف مشرف القناة ورابطها",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
              )
            }
          }

          IconButton(
            onClick = onEditChannel,
            modifier = Modifier.testTag("edit_channel_btn"),
          ) {
            Icon(Icons.Default.Edit, contentDescription = "تعديل ربط القناة", tint = Color.White)
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onEditChannel,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (profile == null) "ربط القناة والرقم" else "تحديث القناة")
          }
          if (!profile?.channelUrl.isNullOrBlank()) {
            Button(
              onClick = onOpenChannel,
              colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("فتح القناة")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ContestSummaryCard(contest: Contest, onClick: () -> Unit) {
  val status = ContestStatus.safeFrom(contest.status)
  val statusColor =
    when (status) {
      ContestStatus.ACTIVE -> WhatsAppGreen
      ContestStatus.PAUSED -> MaterialTheme.colorScheme.tertiary
      ContestStatus.ENDED -> MaterialTheme.colorScheme.outline
    }

  Card(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AssistChip(
          onClick = onClick,
          label = { Text(status.labelAr, fontWeight = FontWeight.Bold) },
          leadingIcon = {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
          },
        )
        Text(
          text = "الترقيم التالي: [ ${contest.nextNumber} ]",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      Text(
        text = contest.title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )

      Text(
        text = "القناة: ${contest.channelName} • ${PostFormat.safeFrom(contest.defaultPostFormat).labelAr}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (contest.requireChannelFollow) {
          SuggestionChip(
            onClick = onClick,
            label = { Text("شرط المتابعة مفعّل", style = MaterialTheme.typography.labelSmall) },
            icon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp)) },
          )
        }
        SuggestionChip(
          onClick = onClick,
          label = { Text("درع الرشق: ${contest.maxVotesPerMinute}/دقيقة", style = MaterialTheme.typography.labelSmall) },
          icon = { Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp)) },
        )
      }

      if (contest.winnerContestantName.isNotBlank()) {
        Surface(
          color = WhatsAppGreen.copy(alpha = 0.14f),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "👑 الفائز: ${contest.winnerContestantName}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = WhatsAppDarkGreen,
            modifier = Modifier.padding(10.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun ChannelSetupDialog(
  initialProfile: UserProfile?,
  onDismiss: () -> Unit,
  onSave: (phone: String, channelName: String, channelUrl: String) -> Unit,
) {
  val authPhone = remember { com.google.firebase.Firebase.auth.currentUser?.phoneNumber.orEmpty() }
  var phone by remember {
    mutableStateOf(initialProfile?.ownerPhone?.ifBlank { null } ?: authPhone)
  }
  var name by remember { mutableStateOf(initialProfile?.channelName.orEmpty()) }
  var url by remember { mutableStateOf(initialProfile?.channelUrl.orEmpty()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تسجيل مشرف القناة وربطها", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = phone,
          onValueChange = { phone = it },
          label = { Text("رقم هاتف المشرف بالقناة") },
          placeholder = { Text("مثال: 784976292") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("اسم قناة واتساب") },
          placeholder = { Text("مثال: محلات بن مالك للأدوات المنزلية") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = url,
          onValueChange = { url = it },
          label = { Text("رابط قناة واتساب") },
          placeholder = { Text("https://whatsapp.com/channel/...") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(phone, name, url) },
        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
      ) {
        Text("حفظ وربط")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@Composable
private fun CreateContestDialog(
  defaultChannelName: String,
  defaultChannelUrl: String,
  onDismiss: () -> Unit,
  onCreate: (
    channelName: String,
    channelUrl: String,
    title: String,
    announcement: String,
    format: PostFormat,
    requireFollow: Boolean,
    maxPerMin: Int,
    startNum: Int,
  ) -> Unit,
) {
  var channelName by remember { mutableStateOf(defaultChannelName) }
  var channelUrl by remember { mutableStateOf(defaultChannelUrl) }
  var title by remember { mutableStateOf("") }
  var announcement by remember { mutableStateOf("للتصويت: تابع القناة أولاً ثم اختر المتسابق.") }
  var format by remember { mutableStateOf(PostFormat.NORMAL_EMOJI) }
  var requireFollow by remember { mutableStateOf(true) }
  var maxPerMinText by remember { mutableStateOf("15") }
  var startNumText by remember { mutableStateOf("1") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إنشاء مسابقة جديدة", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (error != null) {
          Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("عنوان المسابقة") },
          placeholder = { Text("المسابقة الكبرى...") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("contest_title_input"),
        )
        OutlinedTextField(
          value = channelName,
          onValueChange = { channelName = it },
          label = { Text("اسم القناة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = channelUrl,
          onValueChange = { channelUrl = it },
          label = { Text("رابط القناة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = announcement,
          onValueChange = { announcement = it },
          label = { Text("شروط وإعلان المسابقة") },
          modifier = Modifier.fillMaxWidth(),
        )

        Text("طريقة النشر الافتراضية في القناة:", style = MaterialTheme.typography.labelLarge)
        PostFormat.entries.forEach { item ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = format == item, onClick = { format = item })
            Text(item.labelAr, style = MaterialTheme.typography.bodySmall)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = startNumText,
            onValueChange = { startNumText = it.filter(Char::isDigit) },
            label = { Text("يبدأ الترقيم من") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = maxPerMinText,
            onValueChange = { maxPerMinText = it.filter(Char::isDigit) },
            label = { Text("حد السرعة/دقيقة") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Switch(checked = requireFollow, onCheckedChange = { requireFollow = it })
          Spacer(Modifier.width(8.dp))
          Text("عدم احتساب التصويت بدون متابعة القناة", style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (title.isBlank() || channelName.isBlank()) {
            error = "يرجى إدخال عنوان المسابقة واسم القناة"
            return@Button
          }
          onCreate(
            channelName,
            channelUrl,
            title,
            announcement,
            format,
            requireFollow,
            (maxPerMinText.toIntOrNull() ?: 15).coerceIn(1, 500),
            (startNumText.toIntOrNull() ?: 1).coerceIn(1, 100000),
          )
        },
        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
        modifier = Modifier.testTag("confirm_create_contest_btn"),
      ) {
        Text("إنشاء")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}
