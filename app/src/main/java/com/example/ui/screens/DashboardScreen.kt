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
import com.example.data.PollCampaign
import com.example.ui.PollViewModel
import com.example.ui.theme.WhatsAppGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
  viewModel: PollViewModel,
  onNavigateCreate: () -> Unit,
  onNavigateDetail: (String) -> Unit
) {
  val campaigns by viewModel.campaigns.collectAsState()
  val context = LocalContext.current

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Poll,
              contentDescription = null,
              tint = WhatsAppGreen,
              modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text("WhatsApp Poll Booster", fontWeight = FontWeight.Bold)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
          titleContentColor = MaterialTheme.colorScheme.onSurface
        ),
        actions = {
          IconButton(onClick = onNavigateCreate) {
            Icon(imageVector = Icons.Default.Add, contentDescription = "Add Campaign")
          }
        }
      )
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = onNavigateCreate,
        containerColor = WhatsAppGreen,
        contentColor = Color.White
      ) {
        Icon(imageVector = Icons.Default.Add, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("حملة تصويت جديدة", fontWeight = FontWeight.Bold)
      }
    }
  ) { padding ->
    if (campaigns.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding),
        contentAlignment = Alignment.Center
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
          Icon(
            imageVector = Icons.Default.Poll,
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
          )
          Spacer(modifier = Modifier.height(16.dp))
          Text(
            "لا توجد حملات نشطة حالياً",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            "اضغط على زر إنشاء حملة جديدة لبدء رشق وتوجيه أصوات استطلاع واتساب بانتظام.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
          )
          Spacer(modifier = Modifier.height(24.dp))
          Button(
            onClick = onNavigateCreate,
            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
          ) {
            Text("إنشاء حملة الآن")
          }
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        item {
          // Banner / Summary Card
          Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(16.dp)
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Box(
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .background(WhatsAppGreen),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = Icons.Default.TrendingUp,
                  contentDescription = null,
                  tint = Color.White
                )
              }
              Spacer(modifier = Modifier.width(16.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "محاكاة وتخطيط حملات الاستطلاع (محلياً)",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                  text = "ملاحظة: لا تتيح واتساب واجهة برمجية للتصويت التلقائي داخل القنوات؛ يعرض التطبيق محاكاة محلية للجدولة فقط.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
              }
            }
          }
        }

        items(campaigns) { campaign ->
          CampaignCard(
            campaign = campaign,
            onToggleStatus = { viewModel.toggleCampaignStatus(campaign.id) },
            onTriggerBatch = { viewModel.triggerManualBatch(campaign.id) },
            onDelete = { viewModel.deleteCampaign(campaign.id) },
            onClick = { onNavigateDetail(campaign.id) },
            onShareWhatsApp = {
              val shareText = "🚀 تحديث تصويت الاستطلاع: ${campaign.pollTitle}\nالخيار المدعوم: ${campaign.options.getOrNull(campaign.targetOptionIndex) ?: ""}\nالاصوات الحالية: ${campaign.currentVotes}/${campaign.totalTargetVotes}"
              val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode(shareText)}")
              }
              try {
                context.startActivity(intent)
              } catch (e: Exception) {
                val genericIntent = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(genericIntent, "مشاركة عبر واتساب"))
              }
            }
          )
        }
      }
    }
  }
}

@Composable
fun CampaignCard(
  campaign: PollCampaign,
  onToggleStatus: () -> Unit,
  onTriggerBatch: () -> Unit,
  onDelete: () -> Unit,
  onClick: () -> Unit,
  onShareWhatsApp: () -> Unit
) {
  val progress = if (campaign.totalTargetVotes > 0) {
    (campaign.currentVotes.toFloat() / campaign.totalTargetVotes.toFloat()).coerceIn(0f, 1f)
  } else 0f

  val statusColor = when (campaign.status) {
    CampaignStatus.ACTIVE -> WhatsAppGreen
    CampaignStatus.PAUSED -> MaterialTheme.colorScheme.tertiary
    CampaignStatus.COMPLETED -> MaterialTheme.colorScheme.primary
  }

  val statusText = when (campaign.status) {
    CampaignStatus.ACTIVE -> "نشط ويعمل بانتظام"
    CampaignStatus.PAUSED -> "متوقف مؤقتاً"
    CampaignStatus.COMPLETED -> "مكتمل بنجاح"
  }

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp)),
    onClick = onClick,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(10.dp)
              .clip(CircleShape)
              .background(statusColor)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium,
            color = statusColor,
            fontWeight = FontWeight.Bold
          )
        }

        Row {
          IconButton(onClick = onShareWhatsApp, modifier = Modifier.size(36.dp)) {
            Icon(
              imageVector = Icons.Default.Share,
              contentDescription = "مشاركة على واتساب",
              tint = WhatsAppGreen,
              modifier = Modifier.size(20.dp)
            )
          }
          IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
            Icon(
              imageVector = Icons.Default.Delete,
              contentDescription = "حذف",
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(20.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = campaign.pollTitle,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
      )

      Spacer(modifier = Modifier.height(12.dp))

      // Target Option Highlight
      val targetOpt = campaign.options.getOrNull(campaign.targetOptionIndex) ?: "الخيار المستهدف"
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(8.dp)
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = WhatsAppGreen,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "الخيار المستهدف بالرشق: $targetOpt",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Progress and stats
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = "الأصوات: ${campaign.currentVotes} / ${campaign.totalTargetVotes}",
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Bold
        )
        Text(
          text = "الدفعة: +${campaign.batchSize} كل ${campaign.intervalMinutes} دقيقة",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      Spacer(modifier = Modifier.height(6.dp))

      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
          .fillMaxWidth()
          .height(8.dp)
          .clip(RoundedCornerShape(4.dp)),
        color = WhatsAppGreen,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
      )

      Spacer(modifier = Modifier.height(16.dp))

      // Action Buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedButton(
          onClick = onToggleStatus,
          modifier = Modifier.weight(1f),
          colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (campaign.status == CampaignStatus.ACTIVE) MaterialTheme.colorScheme.tertiary else WhatsAppGreen
          )
        ) {
          Icon(
            imageVector = if (campaign.status == CampaignStatus.ACTIVE) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (campaign.status == CampaignStatus.ACTIVE) "إيقاف مؤقت" else "استئناف")
        }

        Button(
          onClick = onTriggerBatch,
          enabled = campaign.status != CampaignStatus.COMPLETED,
          modifier = Modifier.weight(1f),
          colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
        ) {
          Icon(
            imageVector = Icons.Default.FlashOn,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("رشق دفعة الآن")
        }
      }
    }
  }
}
