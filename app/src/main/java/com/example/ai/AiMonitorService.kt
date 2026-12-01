package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.Contest
import com.example.data.ContestVote
import com.example.data.Contestant
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiMonitorService"

data class SuspectTarget(
  val contestantId: String,
  val contestantNumber: Int,
  val contestantName: String,
  val suspectVoteIds: List<String>,
  val reasonAr: String,
)

data class AiAuditReport(
  val burstDetected: Boolean,
  val attackType: String,
  val summaryAr: String,
  val suspectTargets: List<SuspectTarget>,
)

class AiMonitorService {

  private val auditSchema =
    Schema.obj(
      properties =
        mapOf(
          "burstDetected" to Schema.boolean(description = "True if any bot burst or spam pattern is found"),
          "attackType" to Schema.string(description = "Short Arabic label of the detected pattern"),
          "summaryAr" to Schema.string(description = "Concise Arabic report explaining the audit findings"),
          "suspectTargets" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "contestantId" to Schema.string(),
                      "contestantNumber" to Schema.integer(),
                      "contestantName" to Schema.string(),
                      "suspectVoteIds" to Schema.array(items = Schema.string()),
                      "reasonAr" to Schema.string(),
                    )
                )
            ),
        )
    )

  private val auditModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = auditSchema
        },
    )
  }

  private val visionModel by lazy {
    Firebase.ai.generativeModel(modelName = "gemini-3.8-flash")
  }

  suspend fun analyzeContestVotes(
    contest: Contest,
    contestants: List<Contestant>,
    votes: List<ContestVote>,
  ): Result<AiAuditReport> {
    if (votes.isEmpty() || contestants.isEmpty()) {
      return Result.success(
        AiAuditReport(
          burstDetected = false,
          attackType = "لا توجد أصوات كافية",
          summaryAr = "لا توجد أصوات مسجلة بعد لفحص أنماط الرشق.",
          suspectTargets = emptyList(),
        )
      )
    }

    val contestantMap = contestants.associateBy { it.id }
    val compactVotes =
      votes.take(150).joinToString("\n") { v ->
        val cName = contestantMap[v.contestantId]?.name ?: "غير معروف"
        val ts = v.createdAt?.seconds ?: 0L
        "voteId=${v.id} | contestantId=${v.contestantId} | num=${v.contestantNumber} | name=$cName | status=${v.status} | followed=${v.followedChannel} | emoji=${v.emoji} | tsSec=$ts | reason=${v.flagReason}"
      }

    val prompt =
      """
      أنت مراقب ذكي متخصص في حماية مسابقات قنوات واتساب من هجمات الرشق والتصويت الوهمي.
      افحص الأصوات التالية لمسابقة "${contest.title}" (حد السرعة المسموح: ${contest.maxVotesPerMinute} صوت/دقيقة، اشتراط المتابعة: ${contest.requireChannelFollow}).
      المعايير:
      1. أي صوت status=FLAGGED أو followed=false (عند اشتراط المتابعة) يُعتبر مشبوهاً ويجب إدراجه في suspectVoteIds.
      2. إذا تركزت عدة أصوات على نفس المتسابق في فترة زمنية قصيرة متقاربة جداً (أقل من 60 ثانية بتدفق غير طبيعي) أو أظهرت نمط رشق متكرر، أدرج معرفاتها في suspectVoteIds.
      3. لا تخترع voteId غير موجود في القائمة، وأرجع النتيجة بدقة باللغة العربية.

      الأصوات المسجلة:
      $compactVotes
      """.trimIndent()

    return try {
      val response =
        withTimeout(60_000L) {
          auditModel.generateContent(prompt)
        }
      val raw = response.text ?: throw IllegalStateException("استجابة فارغة من نموذج Gemini.")
      val json = JSONObject(raw)
      val validVoteIds = votes.map { it.id }.toSet()
      val targetsArray = json.optJSONArray("suspectTargets")
      val targets =
        buildList {
          if (targetsArray != null) {
            for (i in 0 until targetsArray.length()) {
              val item = targetsArray.optJSONObject(i) ?: continue
              val cId = item.optString("contestantId")
              val idsJson = item.optJSONArray("suspectVoteIds")
              val voteIds =
                buildList {
                  if (idsJson != null) {
                    for (j in 0 until idsJson.length()) {
                      val vid = idsJson.optString(j)
                      if (vid in validVoteIds) add(vid)
                    }
                  }
                }
              if (voteIds.isNotEmpty()) {
                val contestant = contestantMap[cId]
                add(
                  SuspectTarget(
                    contestantId = contestant?.id ?: cId,
                    contestantNumber = contestant?.number ?: item.optInt("contestantNumber", 1),
                    contestantName = contestant?.name ?: item.optString("contestantName", "متسابق"),
                    suspectVoteIds = voteIds.distinct(),
                    reasonAr = item.optString("reasonAr", "نشاط تصويت مشبوه"),
                  )
                )
              }
            }
          }
        }

      Result.success(
        AiAuditReport(
          burstDetected = json.optBoolean("burstDetected", false) || targets.isNotEmpty(),
          attackType = json.optString("attackType", "فحص أمني"),
          summaryAr = json.optString("summaryAr", "تم إكمال الفحص الذكي للأصوات."),
          suspectTargets = targets,
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Gemini audit timed out", e)
      Result.failure(IllegalStateException("انتهت مهلة تحليل المراقب الذكي (60 ثانية)."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Gemini audit failed", e)
      Result.failure(e)
    }
  }

  suspend fun analyzeChannelScreenshot(bitmap: Bitmap, contest: Contest): Result<String> {
    val maxDim = 1280
    val scaled =
      if (bitmap.width > maxDim || bitmap.height > maxDim) {
        val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
        Bitmap.createScaledBitmap(
          bitmap,
          (bitmap.width * ratio).toInt().coerceAtLeast(1),
          (bitmap.height * ratio).toInt().coerceAtLeast(1),
          true,
        )
      } else {
        bitmap
      }

    return try {
      val response =
        withTimeout(60_000L) {
          visionModel.generateContent(
            content {
              image(scaled)
              text(
                """
                هذه لقطة شاشة من قناة واتساب "${contest.channelName}" لمسابقة "${contest.title}".
                استخرج منها أسماء المتسابقين وأرقامهم وعدد التفاعلات أو الأصوات الظاهرة،
                ووضّح إن كان هناك تفاوت مريب أو قفزة غير منطقية تشير لاحتمال رشق وهمي (مثل إيموجي متناقض أو تفاوت كبير بين المتسابقين).
                قدّم الملخص بالعربية بشكل منظم ومختصر.
                """.trimIndent()
              )
            }
          )
        }
      val text = response.text
      if (text.isNullOrBlank()) {
        Result.failure(IllegalStateException("لم يُرجع نموذج Gemini أي تحليل للصورة."))
      } else {
        Result.success(text)
      }
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Gemini vision analysis timed out", e)
      Result.failure(IllegalStateException("انتهت مهلة تحليل اللقطة (60 ثانية)."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Gemini vision analysis failed", e)
      Result.failure(e)
    }
  }
}
