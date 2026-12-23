package com.example.model

enum class AppLanguage(
    val code: String,
    val nativeLabel: String,
    val shortBadge: String
) {
    ARABIC("ar", "العربية", "عربي"),
    ENGLISH("en", "English", "EN");

    fun toggled(): AppLanguage = if (this == ARABIC) ENGLISH else ARABIC

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ARABIC
    }
}

enum class QuestionCategory(
    val displayNameEn: String,
    val displayNameAr: String
) {
    PUZZLES("Puzzles", "ألغاز"),
    LOGIC("Logic", "المنطق"),
    MATHEMATICS("Mathematics", "الرياضيات"),
    SCIENCE("Science", "العلوم"),
    GENERAL_KNOWLEDGE("General Knowledge", "معلومات عامة"),
    OBSERVATION("Observation", "قوة الملاحظة"),
    TRICKY("Tricky Questions", "أسئلة خادعة");

    fun displayName(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) displayNameAr else displayNameEn
}

enum class DifficultyLevel(
    val displayNameEn: String,
    val displayNameAr: String
) {
    EASY("Easy", "سهل"),
    MEDIUM("Medium", "متوسط"),
    HARD("Hard", "صعب"),
    EXPERT("Expert", "خبير");

    fun displayName(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) displayNameAr else displayNameEn

    companion object {
        fun forDifficulty(difficulty: Int): DifficultyLevel = when {
            difficulty <= 250 -> EASY
            difficulty <= 500 -> MEDIUM
            difficulty <= 750 -> HARD
            else -> EXPERT
        }
    }
}

data class Question(
    val id: Int,
    val category: QuestionCategory,
    val difficulty: Int, // Progressive difficulty from 1 (easiest) upward
    val prompt: String,
    val choices: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val promptAr: String = prompt,
    val choicesAr: List<String> = choices,
    val explanationAr: String = explanation
) {
    init {
        require(choices.size == 4) { "Question $id must have exactly 4 English choices" }
        require(choicesAr.size == 4) { "Question $id must have exactly 4 Arabic choices" }
        require(correctIndex in 0..3) { "Question $id correctIndex out of range" }
        require(difficulty >= 1) { "Question $id difficulty must be >= 1" }
    }

    val difficultyLevel: DifficultyLevel
        get() = DifficultyLevel.forDifficulty(difficulty)

    fun localizedPrompt(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) promptAr else prompt

    fun localizedChoices(language: AppLanguage): List<String> =
        if (language == AppLanguage.ARABIC) choicesAr else choices

    fun localizedExplanation(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) explanationAr else explanation
}

enum class DifficultyTier(
    val level: Int,
    val titleEn: String,
    val titleAr: String,
    val basePoints: Int,
    val timeBonusPerSecond: Int
) {
    APPRENTICE(1, "Initiation", "المبتدئ", 100, 5),
    SEEKER(2, "Shadow Seeker", "باحث الظلال", 140, 7),
    TACTICIAN(3, "Mind Tactician", "مخطط العقول", 180, 9),
    ORACLE(4, "Cipher Oracle", "عراف الشفرات", 230, 12),
    GRANDMASTER(5, "Grandmaster", "الأستاذ الأعظم", 300, 15);

    fun title(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) titleAr else titleEn

    companion object {
        fun forRound(roundNumber: Int): DifficultyTier = when {
            roundNumber <= 5 -> APPRENTICE
            roundNumber <= 15 -> SEEKER
            roundNumber <= 35 -> TACTICIAN
            roundNumber <= 75 -> ORACLE
            else -> GRANDMASTER
        }
    }
}
