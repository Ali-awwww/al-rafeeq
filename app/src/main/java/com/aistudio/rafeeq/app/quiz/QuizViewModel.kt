package com.aistudio.rafeeq.app.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aistudio.rafeeq.app.data.local.CampaignDao
import com.aistudio.rafeeq.app.data.local.CampaignProgressEntity
import com.aistudio.rafeeq.app.data.local.DailyChallengeDao
import com.aistudio.rafeeq.app.data.local.DailyChallengeLocalEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.random.Random

/**
 * Quiz ViewModel. Signed-out users see the campaign + the LOCAL daily
 * challenge + a sign-in prompt (Q2-a); friend rooms, random, async and
 * the server leaderboard need sign-in. Campaign matches NEVER enter
 * the `matches` table (local only).
 *
 * TWO question pools, kept separate on purpose:
 * - SERVER pool (state.questions): the live Supabase `questions` table,
 *   used ONLY for friend / random / async / server-daily matches, where
 *   both sides must draw from the SAME pool (rule S6).
 * - BUNDLED pool ([BundledQuestions.ALL]): 60 verified, sourced
 *   questions written for Rafeeq, used for the campaign + the LOCAL
 *   daily challenge — these two modes work with NO server and NO
 *   sign-in (SPEC §7, §11.6 «دون خادم»).
 *
 * Scoring (knowledge values, Sibaq): correct = 10 if you answer before
 * the opponent/bot (live) or within half the question time (async),
 * else 5; wrong/timeout = 0.
 */
data class QuizUiState(
    val configured: Boolean = false,
    val signedIn: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val questions: List<QuizQuestion> = emptyList(),
    val room: RoomRow? = null,
    val match: MatchRow? = null,
    val leaderboard: List<LeaderboardRow> = emptyList(),
    val myRating: Int = Elo.BASE_RATING,
    val campaignUnlocked: Int = 1,
    val campaignStars: Map<Int, Int> = emptyMap(),
    // Live match play
    val playing: Boolean = false,
    val questionIndex: Int = 0,
    val myScore: Int = 0,
    val opponentScore: Int = 0,
    val secondsLeft: Int = 0,
    val opponentAnswered: Boolean = false,
    val matchFinished: Boolean = false,
    val winnerId: String? = null,
    val waitingForRandom: Boolean = false,
    val dailyPlayedToday: Boolean = false,
    /** True when I am player 1 (host) in the current server match. */
    val isPlayer1: Boolean = true,
    /** Campaign level being played (null when not in campaign mode). */
    val campaignLevel: Int? = null,
    /** True while the LOCAL daily challenge is being played. */
    val localDaily: Boolean = false,
)

class QuizViewModel(
    private val repository: QuizRepository?,
    private val campaignDao: CampaignDao,
    private val dailyDao: DailyChallengeDao,
) : ViewModel() {

    private val _state = MutableStateFlow(QuizUiState(configured = repository != null))
    val state: StateFlow<QuizUiState> = _state.asStateFlow()

    private var timerJob: Job? = null
    private var randomJob: Job? = null
    private var realtimeJob: Job? = null
    private var pollJob: Job? = null
    private var currentQuestions: List<QuizQuestion> = emptyList()
    private var currentOptions = RoomOptions()

    /** Bot points per question for the current campaign level. */
    private var botPoints: List<Int> = emptyList()
    private var correctAnswers: Int = 0

    init {
        viewModelScope.launch {
            val progress = campaignDao.all()
            // Unlock = highest level finished with ≥1 star, +1 (capped at
            // 50). This is the CampaignProgress.withResult rule applied to
            // stored rows — a 0-star finish never unlocks (F10).
            val bestFinished = progress.filter { it.stars >= 1 }.maxOfOrNull { it.level } ?: 0
            _state.update {
                it.copy(
                    campaignUnlocked = (bestFinished + 1).coerceIn(1, Campaign.TOTAL_LEVELS),
                    campaignStars = progress.associate { p -> p.level to p.stars },
                    dailyPlayedToday = dailyDao.forDate(LocalDate.now().toString()) != null,
                )
            }
            repository?.let { repo ->
                repo.isSignedIn.collect { signedIn ->
                    _state.update { s -> s.copy(signedIn = signedIn) }
                    if (signedIn) loadProfile()
                }
            }
        }
        loadQuestions()
    }

    fun loadQuestions() {
        val repo = repository ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.fetchQuestions()
                .onSuccess { qs -> currentQuestions = qs; _state.update { it.copy(questions = qs, loading = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    private fun loadProfile() {
        viewModelScope.launch {
            repository?.currentProfile()?.let { p ->
                _state.update { it.copy(myRating = p.rating) }
            }
        }
    }

    fun signIn() {
        viewModelScope.launch {
            runCatching { repository?.signInWithGoogle() }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
        }
    }

    fun signOut() {
        viewModelScope.launch { repository?.signOut() }
    }

    // ---------- Friend rooms ----------

    fun createRoom(mode: QuizMode, options: RoomOptions) {
        val repo = repository ?: return
        currentOptions = options
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.createRoom(mode, options)
                .onSuccess { room -> _state.update { it.copy(room = room, loading = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun joinRoomByCode(code: String) {
        val repo = repository ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.joinRoomByCode(code)
                .onSuccess { room -> _state.update { it.copy(room = room, loading = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    // ---------- Random matchmaking (G1) ----------

    fun startRandomSearch(options: RoomOptions) {
        val repo = repository ?: return
        currentOptions = options
        randomJob?.cancel()
        _state.update { it.copy(waitingForRandom = true, error = null) }
        randomJob = viewModelScope.launch {
            val waitedStart = System.currentTimeMillis()
            // First create our own waiting room, then look for others.
            val myRoom = repo.createRoom(QuizMode.RANDOM, options).getOrNull()
            var waitedSeconds = 0
            while (waitedSeconds < 120) {
                val found = repo.findRandomRoom(_state.value.myRating, waitedSeconds).getOrNull()
                if (found != null) {
                    repo.claimRandomRoom(found)
                        .onSuccess { claimed ->
                            _state.update { it.copy(room = claimed, waitingForRandom = false) }
                            return@launch
                        }
                }
                delay(5000)
                waitedSeconds = ((System.currentTimeMillis() - waitedStart) / 1000).toInt()
            }
            // Nobody in the rating window joined us: keep our own room
            // waiting (lazy expiry handles it after 30 min) and report
            // honestly — the G1 filter never matches out-of-window.
            _state.update {
                it.copy(
                    room = myRoom,
                    waitingForRandom = false,
                    error = "لم نجد خصماً قريباً من تقييمك الآن — غرفتك بانتظار لاعب، جرّب لاحقاً",
                )
            }
        }
    }

    fun cancelRandomSearch() {
        randomJob?.cancel()
        _state.update { it.copy(waitingForRandom = false) }
    }

    // ---------- Match play ----------

    /** The question currently on screen (for the UI). */
    fun currentQuestion(): QuizQuestion? = currentQuestions.getOrNull(_state.value.questionIndex)

    fun currentQuestionCount(): Int = currentQuestions.size

    /** Starts the match for the room in state (host or joiner). The
     *  opponent is the other side of the room: the host's opponent is
     *  the joiner (room.claimed_by), the joiner's opponent is the host. */
    fun startMatchFromRoom() {
        val room = _state.value.room ?: return
        viewModelScope.launch {
            val myId = repository?.currentUserId()
            val opponentId = if (myId != null && myId == room.host_id) room.claimed_by else room.host_id
            if (opponentId == null) {
                _state.update { it.copy(error = "بانتظار انضمام الخصم إلى الغرفة أولاً") }
                return@launch
            }
            startMatch(room, opponentId)
        }
    }

    fun startMatch(room: RoomRow, opponentId: String?) {
        val repo = repository
        viewModelScope.launch {
            // Server matches draw ONLY from the server pool (S6): both
            // sides must see the same questions.
            val pool = _state.value.questions.ifEmpty { currentQuestions }
            if (pool.isEmpty()) {
                _state.update { it.copy(error = "الأسئلة غير متاحة بعد — تحقق من الاتصال") }
                return@launch
            }
            val count = RoomOptions.resolveCount(currentOptions.questionCount, pool.size)
            val qs = RoomSeed.questionOrder(room.code, round = 0, totalQuestions = pool.size, count = count)
                .map { pool[it] }
            currentQuestions = qs
            val myId = repo?.currentUserId()
            _state.update { it.copy(isPlayer1 = myId == null || myId == room.host_id, campaignLevel = null, localDaily = false) }
            if (repo != null && opponentId != null) {
                val questionIds = qs.map { it.id }
                repo.createMatch(room, opponentId, questionIds)
                    .onSuccess { match ->
                        _state.update { it.copy(match = match) }
                        subscribeToMatch(match.id)
                    }
            }
            startPlaying()
        }
    }

    /** Subscribes to the live match row (Realtime) AND polls it every
     *  5 s as a fallback — the opponent's score must move even if the
     *  Realtime channel drops or replication is off. */
    private fun subscribeToMatch(matchId: String) {
        val repo = repository ?: return
        realtimeJob?.cancel()
        pollJob?.cancel()
        realtimeJob = viewModelScope.launch {
            runCatching {
                repo.subscribeToMatch(matchId).collect { row -> applyOpponentRow(row) }
            }
        }
        pollJob = viewModelScope.launch {
            while (_state.value.playing || _state.value.match != null) {
                delay(5000)
                repo.getMatch(matchId).getOrNull()?.let { applyOpponentRow(it) }
                if (_state.value.matchFinished) break
            }
        }
    }

    private fun applyOpponentRow(row: MatchRow) {
        val s = _state.value
        val (oppScore, oppIndex) = if (s.isPlayer1) {
            row.player2_score to row.player2_question_index
        } else {
            row.player1_score to row.player1_question_index
        }
        _state.update {
            it.copy(
                match = row,
                opponentScore = oppScore,
                opponentAnswered = oppIndex > it.questionIndex,
            )
        }
    }

    private fun stopMatchFeeds() {
        realtimeJob?.cancel()
        pollJob?.cancel()
        realtimeJob = null
        pollJob = null
    }

    private fun startPlaying() {
        correctAnswers = 0
        _state.update {
            it.copy(playing = true, questionIndex = 0, myScore = 0, opponentScore = 0, matchFinished = false, secondsLeft = currentOptions.questionSeconds)
        }
        startTimer()
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var left = currentOptions.questionSeconds
            while (left > 0 && _state.value.playing) {
                _state.update { it.copy(secondsLeft = left) }
                delay(1000)
                left--
            }
            if (_state.value.playing) answer(null) // timeout = 0 points
        }
    }

    /**
     * Answers the current question. Live: 10 if the opponent/bot has not
     * answered yet, else 5. Async: 10 if elapsed ≤ half the time, else 5.
     * Wrong/timeout = 0. In campaign mode the bot's pre-computed answer
     * for this question is revealed as the opponent's score.
     */
    fun answer(selectedIndex: Int?) {
        val s = _state.value
        if (!s.playing) return
        val q = currentQuestions.getOrNull(s.questionIndex) ?: return
        val correct = selectedIndex != null && selectedIndex == q.correct_option
        if (correct) correctAnswers++
        val elapsed = currentOptions.questionSeconds - s.secondsLeft
        val points = when {
            !correct -> 0
            s.match?.match_type == "async" -> if (elapsed <= currentOptions.questionSeconds / 2) 10 else 5
            s.opponentAnswered -> 5
            else -> 10
        }
        val newScore = s.myScore + points
        // Campaign: reveal the bot's answer for this question.
        val newOpponentScore = if (s.campaignLevel != null) {
            botPoints.take(s.questionIndex + 1).sum()
        } else {
            s.opponentScore
        }
        val isP1 = s.isPlayer1
        val matchId = s.match?.id
        val questionIndex = s.questionIndex + 1
        timerJob?.cancel()
        viewModelScope.launch {
            matchId?.let { id ->
                // Player 2 writes to PLAYER 2's columns (S7) — never
                // always player 1 (F3).
                repository?.submitAnswer(id, isPlayer1 = isP1, questionIndex = questionIndex, score = newScore)
            }
        }
        val next = s.questionIndex + 1
        if (next >= currentQuestions.size) {
            finishMatch(newScore, newOpponentScore)
        } else {
            _state.update { it.copy(questionIndex = next, myScore = newScore, opponentScore = newOpponentScore, secondsLeft = currentOptions.questionSeconds, opponentAnswered = false) }
            startTimer()
        }
    }

    private fun finishMatch(finalScore: Int, finalOpponentScore: Int = _state.value.opponentScore) {
        timerJob?.cancel()
        stopMatchFeeds()
        val s = _state.value
        _state.update { it.copy(playing = false, matchFinished = true, myScore = finalScore, opponentScore = finalOpponentScore) }
        viewModelScope.launch {
            when {
                s.campaignLevel != null -> {
                    // Campaign (local): stars + save + unlock via
                    // CampaignProgress.withResult — 0 stars never unlocks.
                    val stars = Campaign.starsForResult(correctAnswers, currentQuestions.size)
                    saveCampaignResult(s.campaignLevel, stars)
                }
                s.localDaily -> {
                    completeLocalDaily(finalScore)
                }
                s.match != null -> {
                    val myId = repository?.currentUserId()
                    val winner = when {
                        finalScore > finalOpponentScore -> myId
                        finalScore < finalOpponentScore -> if (s.isPlayer1) s.match?.player2_id else s.match?.player1_id
                        else -> null
                    }
                    _state.update { it.copy(winnerId = winner) }
                    s.match?.let { m ->
                        repository?.finishMatch(m.id, winner)
                        repository?.applyElo(m.id, winner)
                    }
                }
            }
        }
    }

    // ---------- Campaign (local, bundled questions, no server) ----------

    fun playCampaignLevel(level: Int) {
        if (level > _state.value.campaignUnlocked) return
        if (level !in 1..Campaign.TOTAL_LEVELS) return
        val def = Campaign.level(level)
        val pool = BundledQuestions.ALL
        val count = def.questionCount.coerceAtMost(pool.size)
        val order = RoomSeed.questionOrder("RAFEEQ-CAMP-$level", round = 0, totalQuestions = pool.size, count = count)
        currentQuestions = order.map { pool[it] }
        currentOptions = RoomOptions(questionCount = count, questionSeconds = 15)
        // The bot answers every question in advance (seeded, so a replay
        // of the same level faces the same bot): correct with the
        // level's accuracy, 10 points per correct answer.
        val rng = Random(level * 7919L + 13L)
        botPoints = currentQuestions.map { q ->
            if (QuizBot.pickAnswer(q.correct_option, q.options.size, def.difficulty.botAccuracy, rng) == q.correct_option) 10 else 0
        }
        _state.update { it.copy(campaignLevel = level, localDaily = false, match = null, room = null) }
        startPlaying()
    }

    fun saveCampaignResult(level: Int, stars: Int) {
        viewModelScope.launch {
            val current = _state.value
            val progress = CampaignProgress(
                unlockedLevel = current.campaignUnlocked,
                completed = current.campaignStars,
            ).withResult(level, stars)
            campaignDao.save(
                CampaignProgressEntity(
                    level = level,
                    stars = progress.starsFor(level),
                    completedAtMillis = System.currentTimeMillis(),
                ),
            )
            _state.update {
                it.copy(
                    campaignUnlocked = progress.unlockedLevel,
                    campaignStars = progress.completed,
                )
            }
        }
    }

    // ---------- Daily challenge ----------

    /** Server daily challenge (signed-in): one match per player per day
     *  (unique partial index; error 23505 = "already played today"). */
    fun playServerDailyChallenge() {
        val repo = repository ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.playDailyChallenge()
                .onSuccess { match ->
                    val pool = _state.value.questions.ifEmpty { currentQuestions }
                    if (pool.isEmpty()) {
                        _state.update { it.copy(loading = false, error = "الأسئلة غير متاحة بعد — تحقق من الاتصال") }
                        return@onSuccess
                    }
                    val count = 10.coerceAtMost(pool.size)
                    val order = RoomSeed.questionOrder("RAFEEQ-SERVER-DAILY", round = 0, totalQuestions = pool.size, count = count)
                    currentQuestions = order.map { pool[it] }
                    currentOptions = RoomOptions(questionCount = count, questionSeconds = 15)
                    _state.update { it.copy(match = match, loading = false, campaignLevel = null, localDaily = false) }
                    startPlaying()
                }
                .onFailure { e ->
                    val msg = if ((e.message ?: "").contains("23505")) {
                        "لعبت تحدي اليوم على الخادم — عُد غداً لتحدٍ جديد"
                    } else {
                        e.message
                    }
                    _state.update { it.copy(loading = false, error = msg) }
                }
        }
    }

    /** Local daily challenge (bundled questions — works offline). */
    fun playLocalDailyChallenge() {
        val today = LocalDate.now().toString()
        viewModelScope.launch {
            if (dailyDao.forDate(today) != null) {
                _state.update { it.copy(dailyPlayedToday = true) }
                return@launch
            }
            val pool = BundledQuestions.ALL
            val count = 10.coerceAtMost(pool.size)
            val order = RoomSeed.questionOrder("RAFEEQ-DAILY-$today", round = 0, totalQuestions = pool.size, count = count)
            currentQuestions = order.map { pool[it] }
            currentOptions = RoomOptions(questionCount = count, questionSeconds = 15)
            _state.update { it.copy(dailyPlayedToday = false, campaignLevel = null, localDaily = true, match = null, room = null) }
            startPlaying()
        }
    }

    fun completeLocalDaily(score: Int) {
        viewModelScope.launch {
            dailyDao.save(
                DailyChallengeLocalEntity(
                    date = LocalDate.now().toString(),
                    score = score,
                    completedAtMillis = System.currentTimeMillis(),
                ),
            )
            _state.update { it.copy(dailyPlayedToday = true) }
        }
    }

    // ---------- Leaderboard ----------

    fun loadLeaderboard() {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.leaderboard()
                .onSuccess { rows -> _state.update { it.copy(leaderboard = rows.take(10)) } }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        randomJob?.cancel()
        stopMatchFeeds()
        super.onCleared()
    }
}
