package com.example.data

data class PollCampaign(
  val id: String = java.util.UUID.randomUUID().toString(),
  val pollTitle: String,
  val pollUrl: String,
  val options: List<String>,
  val targetOptionIndex: Int,
  val totalTargetVotes: Int,
  val currentVotes: Int = 0,
  val batchSize: Int,
  val intervalMinutes: Int, // 30, 60, etc.
  val status: CampaignStatus = CampaignStatus.ACTIVE,
  val createdAt: Long = System.currentTimeMillis(),
  val logs: List<String> = emptyList()
)

enum class CampaignStatus {
  ACTIVE,
  PAUSED,
  COMPLETED
}
