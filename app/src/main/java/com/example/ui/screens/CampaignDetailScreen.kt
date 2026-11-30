package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CampaignStatus
import com.example.ui.PollViewModel
import com.example.ui.theme.WhatsAppGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampaignDetailScreen(
  campaignId: String,
  viewModel: PollViewModel,
  onBack: () -> Unit
) {
  val campaigns by viewModel.campaigns.collectAsState()
  val campaign = campaigns.find { it.id == campaignId }
  val context = LocalContext.current

  if (campaign == null) {
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text("تفاصيل الحملة") },
          navigationIcon = {
            IconButton(onClick = onBack) { Icon(imageVector = Icons.Default.ArrowBack, contentDescription = null) }
          }
        )
      }
    ) { padding ->
      Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Text("الحملة غير موجودة أو تم حذفها.")
      }
    }
    return
  }

  val progress = if (campaign.totalTargetVotes > 0) {
    (campaign.currentVotes.toFloat() / campaign.totalTargetVotes.toFloat()).coerceIn(0f, 1f)
  } else 0f

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("تفاصيل ومتابعة رشق الاستطلاع", fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = onBack) { Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "رجوع") }
        },
        actions = {
          IconButton(onClick = {
            val shareText = "📊 تفاصيل حملة رشق واتساب:\n${campaign.pollTitle}\nالاصوات: ${campaign.currentVotes}/${campaign.totalTargetVotes}"
            val intent = Intent(Intent.ACTION_VIEW).apply {
              data = Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode(shareText)}")
            }
            try { context.startActivity(intent) } catch (e: Exception) {}
          }) {
            Icon(imageVector = Icons.Default.Share, contentDescription = "مشاركة", tint = WhatsAppGreen)
          }
        }
      )
    },
    bottomBar = {
      Surface(
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          OutlinedButton(
            onClick = { viewModel.toggleCampaignStatus(campaign.id) },
            modifier = Modifier.weight(1f)
          ) {
            Icon(
              imageVector = if (campaign.status == CampaignStatus.ACTIVE) Icons.Default.Pause else Icons.Default.PlayArrow,
              contentDescription = null
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (campaign.status == CampaignStatus.ACTIVE) "إيقاف مؤقت" else "استئناف")
          }

          Button(
            onClick = { viewModel.triggerManualBatch(campaign.id) },
            enabled = campaign.status != CampaignStatus.COMPLETED,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
          ) {
            Icon(imageVector = Icons.Default.FlashOn, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("رشق دفعة فورية")
          }
        }
      }
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Text(
              text = campaign.pollTitle,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(imageVector = Icons.Default.Schedule, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("الجدولة: دفعة (+${campaign.batchSize}) كل ${campaign.intervalMinutes} دقيقة", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(imageVector = Icons.Default.Link, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = if (campaign.pollUrl.isNotBlank()) campaign.pollUrl else "رابط واتساب افتراضي",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
              )
            }
          }
        }
      }

      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Text("حالة التقدم والأصوات داخل الاستطلاع", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("الأصوات المنجزة: ${campaign.currentVotes}", fontWeight = FontWeight.Bold)
              Text("الهدف الإجمالي: ${campaign.totalTargetVotes}", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp)),
              color = WhatsAppGreen,
              trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "الخيار المستهدف بالرشق الفعلي: ${campaign.options.getOrNull(campaign.targetOptionIndex) ?: ""}",
              style = MaterialTheme.typography.bodyMedium,
              color = WhatsAppGreen,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }

      item {
        Text("سجل الدفعات والنشاط الحي:", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      }

      items(campaign.logs.reversed()) { log ->
        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          shape = RoundedCornerShape(8.dp)
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(
              modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(WhatsAppGreen)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              text = log,
              style = MaterialTheme.typography.bodySmall,
              fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
            )
          }
        }
      }
    }
  }
}
