package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CampaignStatus
import com.example.data.PollCampaign
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PollViewModel : ViewModel() {

  private val _campaigns = MutableStateFlow<List<PollCampaign>>(
    listOf(
      PollCampaign(
        pollTitle = "أفضل لغة برمجة لتطوير تطبيقات الأندرويد؟",
        pollUrl = "https://chat.whatsapp.com/sample_poll_link_1",
        options = listOf("Kotlin", "Flutter", "React Native", "Java"),
        targetOptionIndex = 0,
        totalTargetVotes = 250,
        currentVotes = 120,
        batchSize = 25,
        intervalMinutes = 30,
        status = CampaignStatus.ACTIVE,
        logs = listOf(
          "[${getCurrentTime()}] Campaign initialized for target option: Kotlin",
          "[${getCurrentTime()}] Batch #1 sent 25 votes successfully",
          "[${getCurrentTime()}] Batch #2 sent 25 votes successfully",
          "[${getCurrentTime()}] Batch #3 sent 25 votes successfully",
          "[${getCurrentTime()}] Batch #4 sent 25 votes successfully",
          "[${getCurrentTime()}] Batch #5 sent 20 votes successfully"
        )
      )
    )
  )
  val campaigns: StateFlow<List<PollCampaign>> = _campaigns.asStateFlow()

  private val campaignJobs = mutableMapOf<String, Job>()

  init {
    // Start background simulation loop for active campaigns
    startCampaignLoops()
  }

  fun createCampaign(
    pollTitle: String,
    pollUrl: String,
    options: List<String>,
    targetOptionIndex: Int,
    totalTargetVotes: Int,
    batchSize: Int,
    intervalMinutes: Int
  ) {
    val newCampaign = PollCampaign(
      pollTitle = pollTitle,
      pollUrl = pollUrl.ifEmpty { "https://chat.whatsapp.com/poll_custom" },
      options = options,
      targetOptionIndex = targetOptionIndex,
      totalTargetVotes = totalTargetVotes,
      currentVotes = 0,
      batchSize = batchSize,
      intervalMinutes = intervalMinutes,
      status = CampaignStatus.ACTIVE,
      logs = listOf("[${getCurrentTime()}] Campaign created and activated for option: ${options.getOrNull(targetOptionIndex) ?: "N/A"}")
    )
    _campaigns.update { listOf(newCampaign) + it }
    startCampaignLoop(newCampaign.id)
  }

  fun toggleCampaignStatus(id: String) {
    _campaigns.update { list ->
      list.map { campaign ->
        if (campaign.id == id) {
          val newStatus = if (campaign.status == CampaignStatus.ACTIVE) CampaignStatus.PAUSED else CampaignStatus.ACTIVE
          val updatedLogs = campaign.logs + "[${getCurrentTime()}] Campaign status changed to $newStatus"
          campaign.copy(status = newStatus, logs = updatedLogs)
        } else {
          campaign
        }
      }
    }
    val campaign = _campaigns.value.find { it.id == id }
    if (campaign?.status == CampaignStatus.ACTIVE) {
      startCampaignLoop(id)
    } else {
      campaignJobs[id]?.cancel()
    }
  }

  fun deleteCampaign(id: String) {
    campaignJobs[id]?.cancel()
    campaignJobs.remove(id)
    _campaigns.update { list -> list.filter { it.id != id } }
  }

  fun triggerManualBatch(id: String) {
    _campaigns.update { list ->
      list.map { campaign ->
        if (campaign.id == id && campaign.status != CampaignStatus.COMPLETED) {
          val added = campaign.batchSize
          val newVotes = (campaign.currentVotes + added).coerceAtMost(campaign.totalTargetVotes)
          val isCompleted = newVotes >= campaign.totalTargetVotes
          val newStatus = if (isCompleted) CampaignStatus.COMPLETED else campaign.status
          val logMsg = "[${getCurrentTime()}] Manual batch sent: +$added votes for option '${campaign.options.getOrNull(campaign.targetOptionIndex) ?: ""}'. Total: $newVotes/${campaign.totalTargetVotes}"
          campaign.copy(
            currentVotes = newVotes,
            status = newStatus,
            logs = campaign.logs + logMsg
          )
        } else {
          campaign
        }
      }
    }
  }

  private fun startCampaignLoops() {
    _campaigns.value.forEach { campaign ->
      if (campaign.status == CampaignStatus.ACTIVE) {
        startCampaignLoop(campaign.id)
      }
    }
  }

  private fun startCampaignLoop(id: String) {
    campaignJobs[id]?.cancel()
    campaignJobs[id] = viewModelScope.launch {
      while (true) {
        // For testing/demonstration convenience, run a batch every 15 seconds while active
        delay(15_000L)
        val campaign = _campaigns.value.find { it.id == id }
        if (campaign == null || campaign.status != CampaignStatus.ACTIVE) break

        if (campaign.currentVotes < campaign.totalTargetVotes) {
          triggerManualBatch(id)
        } else {
          // Completed
          _campaigns.update { list ->
            list.map { c ->
              if (c.id == id) c.copy(status = CampaignStatus.COMPLETED, logs = c.logs + "[${getCurrentTime()}] Campaign completed successfully!") else c
            }
          }
          break
        }
      }
    }
  }

  private fun getCurrentTime(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    return sdf.format(Date())
  }

  override fun onCleared() {
    super.onCleared()
    campaignJobs.values.forEach { it.cancel() }
    campaignJobs.clear()
  }
}
