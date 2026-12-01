package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PostFormat(val labelAr: String) {
  NORMAL_EMOJI("منشور عادي بالأيموجي ❤️👍"),
  POLL("منشور استطلاع تصويت 📊");

  companion object {
    fun safeFrom(raw: String?): PostFormat =
      entries.firstOrNull { it.name == raw } ?: NORMAL_EMOJI
  }
}

enum class ContestStatus(val labelAr: String) {
  ACTIVE("نشطة"),
  PAUSED("متوقفة مؤقتاً"),
  ENDED("منتهية");

  companion object {
    fun safeFrom(raw: String?): ContestStatus =
      entries.firstOrNull { it.name == raw } ?: ACTIVE
  }
}

enum class VoteStatus(val labelAr: String) {
  APPROVED("معتمد"),
  FLAGGED("مشتبه به (رشق/تجاوز)"),
  REJECTED("مرفوض");

  companion object {
    fun safeFrom(raw: String?): VoteStatus =
      entries.firstOrNull { it.name == raw } ?: APPROVED
  }
}

enum class AlertDecision(val labelAr: String) {
  PENDING("بانتظار قرار المشرف"),
  KEPT("تم إبقاء المتسابق"),
  REMOVED("تمت إزالة المتسابق");

  companion object {
    fun safeFrom(raw: String?): AlertDecision =
      entries.firstOrNull { it.name == raw } ?: PENDING
  }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val ownerPhone: String = "",
  val channelName: String = "",
  val channelUrl: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Contest(
  @DocumentId val id: String = "",
  val ownerId: String = "",
  val channelName: String = "",
  val channelUrl: String = "",
  val title: String = "",
  val announcement: String = "",
  val defaultPostFormat: String = PostFormat.NORMAL_EMOJI.name,
  val requireChannelFollow: Boolean = true,
  val maxVotesPerMinute: Int = 15,
  val status: String = ContestStatus.ACTIVE.name,
  val nextNumber: Int = 1,
  val winnerContestantName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Contestant(
  @DocumentId val id: String = "",
  val ownerId: String = "",
  val contestId: String = "",
  val number: Int = 1,
  val name: String = "",
  val postFormat: String = PostFormat.NORMAL_EMOJI.name,
  val visible: Boolean = true,
  val publishedToChannel: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ContestVote(
  @DocumentId val id: String = "",
  val voterUid: String = "",
  val voterName: String = "",
  val ownerId: String = "",
  val contestId: String = "",
  val contestantId: String = "",
  val contestantNumber: Int = 1,
  val emoji: String = "❤️",
  val followedChannel: Boolean = false,
  val status: String = VoteStatus.APPROVED.name,
  val flagReason: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ViolationAlert(
  @DocumentId val id: String = "",
  val ownerId: String = "",
  val contestId: String = "",
  val contestantId: String = "",
  val contestantNumber: Int = 1,
  val contestantName: String = "",
  val removedVotesCount: Int = 0,
  val attackType: String = "",
  val aiSummary: String = "",
  val decision: String = AlertDecision.PENDING.name,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

object ChannelPostFormatter {
  fun formatForChannel(contest: Contest, contestant: Contestant): String {
    val format = PostFormat.safeFrom(contestant.postFormat)
    return when (format) {
      PostFormat.NORMAL_EMOJI -> buildString {
        appendLine("المتسابق رقم [ ${contestant.number} ] ${contestant.name}")
        appendLine()
        appendLine("📌 للتصويت: تابع القناة أولاً ثم تفاعل بـ ❤️ أو 👍")
        if (contest.channelUrl.isNotBlank()) {
          append("🔗 رابط القناة: ${contest.channelUrl}")
        }
      }.trim()

      PostFormat.POLL -> buildString {
        appendLine("المتسابق رقم [ ${contestant.number} ]")
        appendLine("خيار الاستطلاع 1: ${contestant.name}")
        appendLine("خيار الاستطلاع 2: اطلب من الأصدقاء التصويت أمام اسمك")
        if (contest.channelUrl.isNotBlank()) {
          appendLine()
          append("📌 تابع القناة ليُحتسب صوتك: ${contest.channelUrl}")
        }
      }.trim()
    }
  }

  fun formatShareCardForContestant(contest: Contest, contestant: Contestant): String {
    return buildString {
      appendLine("🎉 شارك في التصويت لي في مسابقة: ${contest.title}")
      appendLine("📢 قناة: ${contest.channelName}")
      appendLine("🏅 اسمي: ${contestant.name} | رقم المتسابق: [ ${contestant.number} ]")
      appendLine()
      appendLine("✅ خطوات التصويت المعتمدة:")
      appendLine("1️⃣ ادخل القناة واضغط متابعة:")
      if (contest.channelUrl.isNotBlank()) appendLine(contest.channelUrl)
      appendLine("2️⃣ صوّت بالقلب ❤️ أو اللايك 👍 أمام اسمي أو عبر بوابة المسابقة الموثقة (رمز المسابقة: ${contest.id})")
    }.trim()
  }

  fun formatLeaderboardAnnouncement(
    contest: Contest,
    ranked: List<Pair<Contestant, Int>>,
  ): String {
    return buildString {
      appendLine("🏆 نتائج مسابقة: ${contest.title}")
      appendLine("📢 قناة: ${contest.channelName}")
      if (contest.winnerContestantName.isNotBlank()) {
        appendLine("👑 الفائز المختار: ${contest.winnerContestantName}")
      }
      appendLine()
      ranked.take(5).forEachIndexed { idx, (contestant, votes) ->
        val medal = when (idx) {
          0 -> "🥇"
          1 -> "🥈"
          2 -> "🥉"
          else -> "🔹"
        }
        appendLine("$medal المركز ${idx + 1}: المتسابق رقم [ ${contestant.number} ] ${contestant.name} — ($votes صوت معتمد)")
      }
    }.trim()
  }

  fun formatAdminAlertWhatsAppMessage(
    contest: Contest,
    contestantName: String,
    contestantNumber: Int,
    removedCount: Int,
    attackType: String,
    summary: String,
  ): String {
    return buildString {
      appendLine("🚨 *تنبيه المراقب الذكي — كشف رشق وهمي*")
      appendLine("📌 المسابقة: ${contest.title}")
      appendLine("📢 القناة: ${contest.channelName}")
      appendLine()
      appendLine("👤 *المتسابق:* $contestantName")
      appendLine("🔢 *رقم المتسابق:* [ $contestantNumber ]")
      appendLine("🛡️ *التصنيف:* $attackType")
      appendLine("🗑️ *الأصوات الوهمية المحذوفة تلقائياً:* $removedCount صوت")
      appendLine("📝 *التفاصيل:* $summary")
      appendLine()
      append("يرجى الدخول إلى التطبيق لاختيار *إزالة المتسابق* أو *إبقائه* في المسابقة.")
    }.trim()
  }
}
