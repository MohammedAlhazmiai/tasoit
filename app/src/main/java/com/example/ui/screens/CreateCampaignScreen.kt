package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.PollViewModel
import com.example.ui.theme.WhatsAppGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateCampaignScreen(
  viewModel: PollViewModel,
  onBack: () -> Unit
) {
  var pollTitle by remember { mutableStateOf("") }
  var pollUrl by remember { mutableStateOf("") }
  var options by remember { mutableStateOf(listOf("الخيار الأول", "الخيار الثاني")) }
  var newOptionText by remember { mutableStateOf("") }
  var targetOptionIndex by remember { mutableStateOf(0) }
  var totalVotesText by remember { mutableStateOf("200") }
  var batchSizeText by remember { mutableStateOf("25") }
  var intervalMinutes by remember { mutableStateOf(30) } // 30 mins, 60 mins

  var showError by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf("") }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("إنشاء حملة رشق استطلاع واتساب", fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "رجوع")
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
          titleContentColor = MaterialTheme.colorScheme.onSurface
        )
      )
    }
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      if (showError) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = RoundedCornerShape(8.dp)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(imageVector = Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.width(8.dp))
            Text(errorMessage, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }

      // Poll Title
      OutlinedTextField(
        value = pollTitle,
        onValueChange = { pollTitle = it },
        label = { Text("سؤال الاستطلاع (عنوان الاستطلاع على واتساب)") },
        placeholder = { Text("مثلاً: ما هي الدورة الأنسب لشهر يناير القادم؟") },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        singleLine = false
      )

      // WhatsApp Link / Group
      OutlinedTextField(
        value = pollUrl,
        onValueChange = { pollUrl = it },
        label = { Text("رابط رسالة أو مجموعة واتساب (اختياري)") },
        placeholder = { Text("https://chat.whatsapp.com/...") },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        singleLine = true,
        leadingIcon = { Icon(imageVector = Icons.Default.Link, contentDescription = null) }
      )

      // Options List
      Text("خيارات الاستطلاع المتاحة:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

      options.forEachIndexed { index, option ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          RadioButton(
            selected = targetOptionIndex == index,
            onClick = { targetOptionIndex = index }
          )
          OutlinedTextField(
            value = option,
            onValueChange = { newValue ->
              options = options.toMutableList().apply { set(index, newValue) }
            },
            modifier = Modifier.weight(1f),
            label = { Text("الخيار ${index + 1} ${if (index == targetOptionIndex) "(مستهدف بالرشق)" else ""}") },
            shape = RoundedCornerShape(8.dp)
          )
          if (options.size > 2) {
            IconButton(
              onClick = {
                options = options.toMutableList().apply { removeAt(index) }
                if (targetOptionIndex >= options.size) targetOptionIndex = options.size - 1
              }
            ) {
              Icon(imageVector = Icons.Default.Delete, contentDescription = "حذف الخيار", tint = MaterialTheme.colorScheme.error)
            }
          }
        }
      }

      // Add Option Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = newOptionText,
          onValueChange = { newOptionText = it },
          label = { Text("إضافة خيار جديد") },
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(8.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Button(
          onClick = {
            if (newOptionText.isNotBlank()) {
              options = options + newOptionText.trim()
              newOptionText = ""
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
        ) {
          Icon(imageVector = Icons.Default.Add, contentDescription = null)
          Spacer(modifier = Modifier.width(4.dp))
          Text("إضافة")
        }
      }

      HorizontalDivider()

      // Campaign Settings
      Text("إعدادات الرشق المجدول والفعلي:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        OutlinedTextField(
          value = totalVotesText,
          onValueChange = { totalVotesText = it },
          label = { Text("إجمالي الأصوات المستهدفة") },
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          singleLine = true
        )
        OutlinedTextField(
          value = batchSizeText,
          onValueChange = { batchSizeText = it },
          label = { Text("حجم الدفعة الواحدة") },
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          singleLine = true
        )
      }

      // Interval Selection
      Text("فترة الإرسال التلقائي بين الدفعات:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
      
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        listOf(15 to "كل 15 دقيقة", 30 to "كل نصف ساعة", 60 to "كل ساعة", 120 to "كل ساعتين").forEach { (mins, label) ->
          FilterChip(
            selected = intervalMinutes == mins,
            onClick = { intervalMinutes = mins },
            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.weight(1f)
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Button(
        onClick = {
          if (pollTitle.isBlank()) {
            showError = true
            errorMessage = "يرجى إدخال عنوان أو سؤال الاستطلاع."
            return@Button
          }
          if (options.any { it.isBlank() }) {
            showError = true
            errorMessage = "لا يمكن أن يكون هناك خيار فارغ."
            return@Button
          }
          val totalVotes = totalVotesText.toIntOrNull() ?: 100
          val batchSize = batchSizeText.toIntOrNull() ?: 20
          if (totalVotes <= 0 || batchSize <= 0) {
            showError = true
            errorMessage = "يرجى إدخال أرقام صحيحة للأصوات والدفعات."
            return@Button
          }

          viewModel.createCampaign(
            pollTitle = pollTitle,
            pollUrl = pollUrl,
            options = options,
            targetOptionIndex = targetOptionIndex,
            totalTargetVotes = totalVotes,
            batchSize = batchSize,
            intervalMinutes = intervalMinutes
          )
          onBack()
        },
        modifier = Modifier
          .fillMaxWidth()
          .height(56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
        shape = RoundedCornerShape(16.dp)
      ) {
        Icon(imageVector = Icons.Default.Check, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("بدء حملة الرشق المجدول", fontSize = 16.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}
