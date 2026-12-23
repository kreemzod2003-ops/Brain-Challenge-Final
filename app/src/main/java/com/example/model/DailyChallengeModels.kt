package com.example.model

data class DailyAnswerRecord(
    val questionId: Int,
    val selectedChoiceIndex: Int?,
    val isCorrect: Boolean
)

data class DailyChallengeProgress(
    val dateIso: String,
    val playerId: String = "",
    val questionIds: List<Int> = emptyList(),
    val answers: List<DailyAnswerRecord> = emptyList(),
    val score: Int = 0,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val currentStreak: Int = 0,
    val maxStreak: Int = 0,
    val isCompleted: Boolean = false,
    val submissionId: String = "",
    val startedAtMs: Long = 0L
) {
    val answeredCount: Int
        get() = answers.size

    val totalQuestions: Int
        get() = if (questionIds.isNotEmpty()) questionIds.size else DEFAULT_QUESTION_COUNT

    val isInProgress: Boolean
        get() = !isCompleted && answers.isNotEmpty() && answers.size < totalQuestions

    fun answerFor(questionId: Int): DailyAnswerRecord? =
        answers.firstOrNull { it.questionId == questionId }

    fun encode(): String {
        val safePlayerId = playerId.replace(FIELD_SEP, "_").replace(RECORD_SEP, "_")
        val safeSubmissionId = submissionId.replace(FIELD_SEP, "_").replace(RECORD_SEP, "_")
        val qIds = questionIds.joinToString(",")
        val ansCsv = answers.joinToString(RECORD_SEP) { rec ->
            val sel = rec.selectedChoiceIndex?.toString() ?: TIMEOUT_TOKEN
            val ok = if (rec.isCorrect) "1" else "0"
            "${rec.questionId}:$sel:$ok"
        }
        val done = if (isCompleted) "1" else "0"
        return listOf(
            FORMAT_VERSION,
            dateIso,
            safePlayerId,
            score.toString(),
            correctCount.toString(),
            wrongCount.toString(),
            currentStreak.toString(),
            maxStreak.toString(),
            done,
            safeSubmissionId,
            startedAtMs.toString(),
            qIds,
            ansCsv
        ).joinToString(FIELD_SEP)
    }

    companion object {
        const val DEFAULT_QUESTION_COUNT = 10
        private const val FORMAT_VERSION = "v1"
        private const val FIELD_SEP = "|"
        private const val RECORD_SEP = ";"
        private const val TIMEOUT_TOKEN = "T"

        fun emptyFor(dateIso: String, playerId: String = "", questionIds: List<Int> = emptyList()) =
            DailyChallengeProgress(
                dateIso = dateIso,
                playerId = playerId,
                questionIds = questionIds
            )

        fun decode(raw: String?): DailyChallengeProgress? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split(FIELD_SEP)
            if (parts.size < 13 || parts[0] != FORMAT_VERSION) return null
            return runCatching {
                val qIds = if (parts[11].isBlank()) {
                    emptyList()
                } else {
                    parts[11].split(",").mapNotNull { it.trim().toIntOrNull() }
                }
                val answers = if (parts[12].isBlank()) {
                    emptyList()
                } else {
                    parts[12].split(RECORD_SEP).mapNotNull { token ->
                        val items = token.split(":")
                        if (items.size != 3) return@mapNotNull null
                        val qId = items[0].toIntOrNull() ?: return@mapNotNull null
                        val sel = if (items[1] == TIMEOUT_TOKEN) null else items[1].toIntOrNull()
                        val isCorrect = items[2] == "1"
                        DailyAnswerRecord(
                            questionId = qId,
                            selectedChoiceIndex = sel,
                            isCorrect = isCorrect
                        )
                    }
                }
                DailyChallengeProgress(
                    dateIso = parts[1],
                    playerId = parts[2],
                    score = parts[3].toIntOrNull() ?: 0,
                    correctCount = parts[4].toIntOrNull() ?: 0,
                    wrongCount = parts[5].toIntOrNull() ?: 0,
                    currentStreak = parts[6].toIntOrNull() ?: 0,
                    maxStreak = parts[7].toIntOrNull() ?: 0,
                    isCompleted = parts[8] == "1",
                    submissionId = parts[9],
                    startedAtMs = parts[10].toLongOrNull() ?: 0L,
                    questionIds = qIds,
                    answers = answers
                )
            }.getOrNull()
        }
    }
}
