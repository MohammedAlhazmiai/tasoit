package com.example

import com.example.data.ChannelPostFormatter
import com.example.data.Contest
import com.example.data.ContestStatus
import com.example.data.Contestant
import com.example.data.PostFormat
import com.example.data.VoteStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun formatForChannel_normalEmoji_containsNumberNameAndFollowInstruction() {
    val contest =
      Contest(
        id = "c1",
        channelName = "محلات بن مالك",
        channelUrl = "https://whatsapp.com/channel/test",
        title = "المسابقة الكبرى",
      )
    val contestant =
      Contestant(
        id = "p1",
        number = 1,
        name = "محمد عبده",
        postFormat = PostFormat.NORMAL_EMOJI.name,
      )
    val formatted = ChannelPostFormatter.formatForChannel(contest, contestant)
    assertTrue(formatted.contains("المتسابق رقم [ 1 ] محمد عبده"))
    assertTrue(formatted.contains("تابع القناة أولاً"))
    assertTrue(formatted.contains("❤️"))
  }

  @Test
  fun formatForChannel_pollFormat_containsPollOptions() {
    val contest = Contest(id = "c1", channelName = "قناة", title = "مسابقة")
    val contestant =
      Contestant(
        id = "p2",
        number = 422,
        name = "غيم",
        postFormat = PostFormat.POLL.name,
      )
    val formatted = ChannelPostFormatter.formatForChannel(contest, contestant)
    assertTrue(formatted.contains("المتسابق رقم [ 422 ]"))
    assertTrue(formatted.contains("خيار الاستطلاع 1: غيم"))
  }

  @Test
  fun enumSafeFrom_fallsBackSafely() {
    assertEquals(PostFormat.NORMAL_EMOJI, PostFormat.safeFrom("UNKNOWN"))
    assertEquals(ContestStatus.ACTIVE, ContestStatus.safeFrom(null))
    assertEquals(VoteStatus.APPROVED, VoteStatus.safeFrom("INVALID"))
    assertEquals(com.example.data.AlertDecision.PENDING, com.example.data.AlertDecision.safeFrom("BAD"))
  }

  @Test
  fun formatAdminAlertWhatsAppMessage_includesContestantAndRemovedCount() {
    val contest = Contest(id = "c1", channelName = "قناة الاختبار", title = "المسابقة")
    val msg =
      ChannelPostFormatter.formatAdminAlertWhatsAppMessage(
        contest = contest,
        contestantName = "محمد عبده",
        contestantNumber = 7,
        removedCount = 15,
        attackType = "رشق آلي متسارع",
        summary = "تم حذف 15 صوتاً وهمياً",
      )
    assertTrue(msg.contains("محمد عبده"))
    assertTrue(msg.contains("[ 7 ]"))
    assertTrue(msg.contains("15 صوت"))
  }

  @Test
  fun normalizePhoneToE164_handlesInternationalAndArabicDigits() {
    assertEquals("+967784976292", com.example.auth.normalizePhoneToE164("+967 784-976-292"))
    assertEquals("+967784976292", com.example.auth.normalizePhoneToE164("00967784976292"))
    assertEquals("+967784976292", com.example.auth.normalizePhoneToE164("+٩٦٧٧٨٤٩٧٦٢٩٢"))
    assertEquals(null, com.example.auth.normalizePhoneToE164("784976292"))
    assertEquals(null, com.example.auth.normalizePhoneToE164("+123"))
  }
}
