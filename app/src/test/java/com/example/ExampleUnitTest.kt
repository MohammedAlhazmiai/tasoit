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
  }
}
