package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAlertNotifier
import com.example.ai.AiAuditReport
import com.example.ai.AiMonitorService
import com.example.data.Contest
import com.example.data.ContestRepository
import com.example.data.ContestStatus
import com.example.data.ContestVote
import com.example.data.Contestant
import com.example.data.PostFormat
import com.example.data.UserProfile
import com.example.data.ViolationAlert
import com.example.data.VoteStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class ContestViewModel(
  private val repository: ContestRepository,
  val currentUserId: String,
  private val aiMonitorService: AiMonitorService = AiMonitorService(),
) : ViewModel() {

  private val _feedback = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val feedback: SharedFlow<String> = _feedback.asSharedFlow()

  private val _selectedContestId = MutableStateFlow<String?>(null)
  val selectedContestId: StateFlow<String?> = _selectedContestId.asStateFlow()

  private val _selectedContestAsOwner = MutableStateFlow(true)

  private val _aiAuditState = MutableStateFlow<UiState<AiAuditReport?>>(UiState.Success(null))
  val aiAuditState: StateFlow<UiState<AiAuditReport?>> = _aiAuditState.asStateFlow()

  private val _screenshotAnalysisState = MutableStateFlow<UiState<String?>>(UiState.Success(null))
  val screenshotAnalysisState: StateFlow<UiState<String?>> = _screenshotAnalysisState.asStateFlow()

  private fun <T> Flow<T>.toUiState(tag: String, fallbackMsg: String): StateFlow<UiState<T>> =
    this.map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(tag, fallbackMsg, rootError)
        emit(UiState.Error(rootError.localizedMessage ?: fallbackMsg))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val ownerProfile: StateFlow<UiState<UserProfile?>> =
    repository
      .observeOwnerProfile(currentUserId)
      .toUiState("ContestVM", "تعذر تحميل ملف المشرف")

  val ownedContests: StateFlow<UiState<List<Contest>>> =
    repository
      .observeOwnedContests(currentUserId)
      .toUiState("ContestVM", "تعذر تحميل مسابقاتك")

  val activeContests: StateFlow<UiState<List<Contest>>> =
    repository
      .observeActiveContests()
      .toUiState("ContestVM", "تعذر تحميل المسابقات النشطة")

  val selectedContestants: StateFlow<UiState<List<Contestant>>> =
    _selectedContestId
      .flatMapLatest { id ->
        if (id.isNullOrBlank()) flowOf(emptyList())
        else repository.observeContestants(id, _selectedContestAsOwner.value, currentUserId)
      }
      .toUiState("ContestVM", "تعذر تحميل المتسابقين")

  val selectedVotes: StateFlow<UiState<List<ContestVote>>> =
    _selectedContestId
      .flatMapLatest { id ->
        if (id.isNullOrBlank()) flowOf(emptyList())
        else repository.observeVotes(id, _selectedContestAsOwner.value, currentUserId)
      }
      .toUiState("ContestVM", "تعذر تحميل الأصوات")

  val violationAlerts: StateFlow<UiState<List<ViolationAlert>>> =
    _selectedContestId
      .flatMapLatest { id ->
        if (id.isNullOrBlank() || !_selectedContestAsOwner.value) flowOf(emptyList())
        else repository.observeViolationAlerts(id, currentUserId)
      }
      .toUiState("ContestVM", "تعذر تحميل تنبيهات المراقب الذكي")

  val myVote: StateFlow<UiState<ContestVote?>> =
    _selectedContestId
      .flatMapLatest { id ->
        if (id.isNullOrBlank()) flowOf(null)
        else repository.observeMyVote(id, currentUserId)
      }
      .toUiState("ContestVM", "تعذر التحقق من تصويتك")

  fun selectContest(contestId: String?, asOwner: Boolean) {
    _selectedContestAsOwner.value = asOwner
    _selectedContestId.value = contestId
    _aiAuditState.value = UiState.Success(null)
    _screenshotAnalysisState.value = UiState.Success(null)
  }

  fun saveOwnerProfile(ownerPhone: String, channelName: String, channelUrl: String) {
    viewModelScope.launch {
      repository
        .saveOwnerProfile(ownerPhone, channelName, channelUrl)
        .onSuccess { _feedback.tryEmit("تم حفظ بيانات المشرف وربط القناة بنجاح") }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر حفظ البيانات") }
    }
  }

  fun createContest(
    channelName: String,
    channelUrl: String,
    title: String,
    announcement: String,
    defaultPostFormat: PostFormat,
    requireChannelFollow: Boolean,
    maxVotesPerMinute: Int,
    startingNumber: Int,
    onCreated: (String) -> Unit,
  ) {
    viewModelScope.launch {
      repository
        .createContest(
          channelName = channelName,
          channelUrl = channelUrl,
          title = title,
          announcement = announcement,
          defaultPostFormat = defaultPostFormat,
          requireChannelFollow = requireChannelFollow,
          maxVotesPerMinute = maxVotesPerMinute,
          startingNumber = startingNumber,
        )
        .onSuccess { id ->
          _feedback.tryEmit("تم إنشاء المسابقة بنجاح")
          onCreated(id)
        }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر إنشاء المسابقة") }
    }
  }

  fun updateContestStatus(contestId: String, status: ContestStatus) {
    viewModelScope.launch {
      repository
        .updateContestSettings(contestId = contestId, status = status)
        .onSuccess { _feedback.tryEmit("تم تحديث حالة المسابقة إلى: ${status.labelAr}") }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر تحديث الحالة") }
    }
  }

  fun updateContestShield(contestId: String, requireFollow: Boolean, maxVotesPerMinute: Int) {
    viewModelScope.launch {
      repository
        .updateContestSettings(
          contestId = contestId,
          requireChannelFollow = requireFollow,
          maxVotesPerMinute = maxVotesPerMinute,
        )
        .onSuccess { _feedback.tryEmit("تم تحديث إعدادات درع الحماية") }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر تحديث الإعدادات") }
    }
  }

  fun pickRandomWinner(contest: Contest, contestants: List<Contestant>, votes: List<ContestVote>) {
    if (contestants.isEmpty()) {
      _feedback.tryEmit("لا يوجد متسابقون للاختيار بينهم")
      return
    }
    val approvedCounts =
      votes.filter { it.status == VoteStatus.APPROVED.name }.groupingBy { it.contestantId }.eachCount()
    val eligible = contestants.filter { (approvedCounts[it.id] ?: 0) > 0 }.ifEmpty { contestants }
    val winner = eligible.random()
    val label = "المتسابق رقم [ ${winner.number} ] ${winner.name}"
    viewModelScope.launch {
      repository
        .updateContestSettings(
          contestId = contest.id,
          winnerContestantName = label,
        )
        .onSuccess { _feedback.tryEmit("🎉 تم اختيار الفائز: $label") }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر حفظ الفائز") }
    }
  }

  fun addContestant(
    contest: Contest,
    name: String,
    customNumber: Int?,
    postFormat: PostFormat,
    onAdded: (Contestant) -> Unit = {},
  ) {
    viewModelScope.launch {
      repository
        .addContestant(contest, name, customNumber, postFormat)
        .onSuccess {
          _feedback.tryEmit("تم تسجيل المتسابق رقم [ ${it.number} ]")
          onAdded(it)
        }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر تسجيل المتسابق") }
    }
  }

  fun bulkAddContestants(contest: Contest, rawLines: String, postFormat: PostFormat) {
    val names = rawLines.lines().map { it.trim() }.filter { it.isNotEmpty() }
    viewModelScope.launch {
      repository
        .bulkAddContestants(contest, names, postFormat)
        .onSuccess { count -> _feedback.tryEmit("تمت إضافة وترقيم $count متسابق تلقائياً") }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر الاستيراد الجماعي") }
    }
  }

  fun markPublished(contestId: String, contestantId: String) {
    viewModelScope.launch {
      repository.markContestantPublished(contestId, contestantId, true)
    }
  }

  fun deleteContestant(contestId: String, contestantId: String) {
    viewModelScope.launch {
      repository
        .deleteContestant(contestId, contestantId)
        .onSuccess { _feedback.tryEmit("تم حذف المتسابق") }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر الحذف") }
    }
  }

  fun castVote(
    contest: Contest,
    contestant: Contestant,
    emoji: String,
    followedChannel: Boolean,
    recentVotesLastMinute: Int,
  ) {
    viewModelScope.launch {
      repository
        .castVote(contest, contestant, emoji, followedChannel, recentVotesLastMinute)
        .onSuccess { status ->
          if (status == VoteStatus.APPROVED) {
            _feedback.tryEmit("تم تسجيل صوتك بنجاح لـ ${contestant.name} ($emoji)")
          } else {
            _feedback.tryEmit("تم تعليق الصوت للمراجعة بسبب رصد معدل تصويت مرتفع مفاجئ")
          }
        }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر تسجيل التصويت") }
    }
  }

  fun approveVote(contestId: String, voteId: String) {
    viewModelScope.launch {
      repository
        .moderateVote(contestId, voteId, VoteStatus.APPROVED, "اعتماد المشرف")
        .onSuccess { _feedback.tryEmit("تم اعتماد الصوت") }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر اعتماد الصوت") }
    }
  }

  fun rejectOrDeleteFakeVote(contestId: String, voteId: String) {
    viewModelScope.launch {
      repository
        .deleteVote(contestId, voteId)
        .onSuccess { _feedback.tryEmit("تم حذف الصوت الوهمي نهائياً") }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر حذف الصوت") }
    }
  }

  fun purgeAllFlaggedVotes(contestId: String, flaggedVotes: List<ContestVote>) {
    if (flaggedVotes.isEmpty()) return
    viewModelScope.launch {
      repository
        .deleteAllFlaggedVotes(contestId, flaggedVotes.map { it.id })
        .onSuccess { count -> _feedback.tryEmit("تم تنظيف وحذف $count صوت مشبوه/وهمي") }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر تنظيف الأصوات") }
    }
  }

  fun runAiMonitorScan(
    context: Context,
    contest: Contest,
    contestants: List<Contestant>,
    votes: List<ContestVote>,
    silentIfClean: Boolean = false,
  ) {
    if (_aiAuditState.value is UiState.Loading) return
    viewModelScope.launch {
      _aiAuditState.value = UiState.Loading
      aiMonitorService
        .analyzeContestVotes(contest, contestants, votes)
        .onSuccess { report ->
          var totalRemoved = 0
          report.suspectTargets.forEach { target ->
            repository
              .recordViolationAlertAndPurgeVotes(
                contestId = contest.id,
                contestantId = target.contestantId,
                contestantNumber = target.contestantNumber,
                contestantName = target.contestantName,
                voteIdsToDelete = target.suspectVoteIds,
                attackType = report.attackType,
                aiSummary = target.reasonAr.ifBlank { report.summaryAr },
              )
              .onSuccess { removedCount ->
                totalRemoved += removedCount
                AiAlertNotifier.showSpamAlertNotification(
                  context = context,
                  contestantName = target.contestantName,
                  contestantNumber = target.contestantNumber,
                  removedCount = removedCount,
                  attackType = report.attackType,
                )
              }
          }
          _aiAuditState.value = UiState.Success(report)
          if (totalRemoved > 0) {
            _feedback.tryEmit("🤖 رصد المراقب الذكي رشقاً وهمياً وحذف $totalRemoved صوتاً وأصدر تنبيهاً للمشرف")
          } else if (!silentIfClean) {
            _feedback.tryEmit("🤖 المراقب الذكي: الأصوات طبيعية ولم يُرصد أي رشق وهمي")
          }
        }
        .onFailure { error ->
          val msg = error.localizedMessage ?: "تعذر تشغيل المراقب الذكي"
          _aiAuditState.value = UiState.Error(msg)
          _feedback.tryEmit(msg)
        }
    }
  }

  fun analyzeChannelScreenshot(bitmap: Bitmap, contest: Contest) {
    viewModelScope.launch {
      _screenshotAnalysisState.value = UiState.Loading
      aiMonitorService
        .analyzeChannelScreenshot(bitmap, contest)
        .onSuccess { analysis ->
          _screenshotAnalysisState.value = UiState.Success(analysis)
        }
        .onFailure { error ->
          val msg = error.localizedMessage ?: "تعذر تحليل لقطة الشاشة"
          _screenshotAnalysisState.value = UiState.Error(msg)
          _feedback.tryEmit(msg)
        }
    }
  }

  fun keepContestantForAlert(contestId: String, alert: ViolationAlert) {
    viewModelScope.launch {
      repository
        .decideOnViolationAlert(
          contestId = contestId,
          alertId = alert.id,
          contestantId = alert.contestantId,
          removeContestant = false,
          remainingVoteIdsForContestant = emptyList(),
        )
        .onSuccess {
          _feedback.tryEmit("تم إبقاء المتسابق رقم [ ${alert.contestantNumber} ] ${alert.contestantName} في المسابقة")
        }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر تحديث القرار") }
    }
  }

  fun removeContestantForAlert(
    contestId: String,
    alert: ViolationAlert,
    allVotes: List<ContestVote>,
  ) {
    val remainingVoteIds = allVotes.filter { it.contestantId == alert.contestantId }.map { it.id }
    viewModelScope.launch {
      repository
        .decideOnViolationAlert(
          contestId = contestId,
          alertId = alert.id,
          contestantId = alert.contestantId,
          removeContestant = true,
          remainingVoteIdsForContestant = remainingVoteIds,
        )
        .onSuccess {
          _feedback.tryEmit("تمت إزالة المتسابق رقم [ ${alert.contestantNumber} ] ${alert.contestantName} من المسابقة")
        }
        .onFailure { _feedback.tryEmit(it.localizedMessage ?: "تعذر إزالة المتسابق") }
    }
  }
}
