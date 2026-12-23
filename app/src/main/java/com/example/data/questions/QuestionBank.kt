package com.example.data.questions

import com.example.model.DifficultyLevel
import com.example.model.Question
import com.example.model.QuestionCategory
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.random.Random

object QuestionBank {

    private const val DATABASE_RESOURCE = "questions_db.tsv"
    private const val EXPECTED_CAPACITY = 10_000
    private const val READ_BUFFER_BYTES = 64 * 1024

    val allQuestions: List<Question> by lazy {
        loadQuestionsFromResource()
    }

    private val questionById: Map<Int, Question> by lazy {
        val map = HashMap<Int, Question>(allQuestions.size * 2)
        for (q in allQuestions) {
            map[q.id] = q
        }
        map
    }

    private val sortedDifficultyBuckets: List<List<Question>> by lazy {
        allQuestions
            .groupBy { it.difficulty }
            .toSortedMap()
            .values
            .toList()
    }

    private val sortedCategoryBuckets: Map<QuestionCategory, List<List<Question>>> by lazy {
        val byCat = allQuestions.groupBy { it.category }
        val map = HashMap<QuestionCategory, List<List<Question>>>(byCat.size * 2)
        for ((cat, list) in byCat) {
            map[cat] = list
                .groupBy { it.difficulty }
                .toSortedMap()
                .values
                .toList()
        }
        map
    }

    private val countByCategoryMap: Map<QuestionCategory, Int> by lazy {
        allQuestions.groupingBy { it.category }.eachCount()
    }

    private val countByLevelMap: Map<DifficultyLevel, Int> by lazy {
        allQuestions.groupingBy { it.difficultyLevel }.eachCount()
    }

    private val byCategoryAndLevel: Map<Pair<QuestionCategory, DifficultyLevel>, List<Question>> by lazy {
        allQuestions.groupBy { it.category to it.difficultyLevel }
    }

    val dailyChallengeCategories: List<QuestionCategory> = listOf(
        QuestionCategory.PUZZLES,
        QuestionCategory.LOGIC,
        QuestionCategory.MATHEMATICS,
        QuestionCategory.SCIENCE,
        QuestionCategory.GENERAL_KNOWLEDGE
    )

    fun getQuestionById(id: Int): Question? = questionById[id]

    fun totalQuestionCount(): Int = allQuestions.size

    fun countForCategory(category: QuestionCategory): Int = countByCategoryMap[category] ?: 0

    fun countForDifficultyLevel(level: DifficultyLevel): Int = countByLevelMap[level] ?: 0

    fun countUnseenForCategory(category: QuestionCategory, excludedIds: Set<Int>): Int {
        val buckets = sortedCategoryBuckets[category] ?: return 0
        var count = 0
        for (bucket in buckets) {
            for (q in bucket) {
                if (q.id !in excludedIds) count++
            }
        }
        return count
    }

    private fun loadQuestionsFromResource(): List<Question> {
        val stream = QuestionBank::class.java.classLoader?.getResourceAsStream(DATABASE_RESOURCE)
            ?: Thread.currentThread().contextClassLoader?.getResourceAsStream(DATABASE_RESOURCE)
            ?: error("Question database resource '$DATABASE_RESOURCE' not found on classpath")

        val loaded = ArrayList<Question>(EXPECTED_CAPACITY)
        val seenIds = HashSet<Int>(EXPECTED_CAPACITY * 2)
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8), READ_BUFFER_BYTES).use { reader ->
            var lineNumber = 0
            while (true) {
                val rawLine = reader.readLine() ?: break
                lineNumber++
                if (rawLine.isEmpty() || rawLine.isBlank()) continue
                val cols = rawLine.split('\t')
                require(cols.size == 16) {
                    "Invalid column count (${cols.size}) at line $lineNumber in $DATABASE_RESOURCE"
                }
                val id = cols[0].toInt()
                require(seenIds.add(id)) {
                    "Duplicate question ID $id found at line $lineNumber in $DATABASE_RESOURCE"
                }
                val category = QuestionCategory.valueOf(cols[1])
                val difficulty = cols[2].toInt()
                val prompt = cols[3]
                val choices = listOf(cols[4], cols[5], cols[6], cols[7])
                val correctIndex = cols[8].toInt()
                val explanation = cols[9]
                val promptAr = cols[10]
                val choicesAr = listOf(cols[11], cols[12], cols[13], cols[14])
                val explanationAr = cols[15]

                loaded.add(
                    Question(
                        id = id,
                        category = category,
                        difficulty = difficulty,
                        prompt = prompt,
                        choices = choices,
                        correctIndex = correctIndex,
                        explanation = explanation,
                        promptAr = promptAr,
                        choicesAr = choicesAr,
                        explanationAr = explanationAr
                    )
                )
            }
        }

        loaded.sortWith(compareBy<Question> { it.difficulty }.thenBy { it.id })
        return loaded
    }

    /**
     * Selects exactly [count] unseen questions starting from the easiest unseen difficulty
     * and escalating smoothly across rounds.
     *
     * Uses pre-indexed difficulty buckets so selection stops as soon as [count] unseen
     * questions are gathered instead of scanning and re-grouping all 10,000 items.
     *
     * Never repeats any question ID in [excludedIds].
     * Returns an empty list if fewer than [count] unseen questions remain so callers
     * can display an explicit notice instead of repeating old questions or issuing short rounds.
     */
    fun selectRoundQuestions(
        roundNumber: Int,
        excludedIds: Set<Int>,
        count: Int = 10,
        categoryFilter: QuestionCategory? = null,
        random: Random = Random.Default
    ): List<Question> {
        val buckets = if (categoryFilter != null) {
            sortedCategoryBuckets[categoryFilter] ?: return emptyList()
        } else {
            sortedDifficultyBuckets
        }

        val chosen = ArrayList<Question>(count)
        for (bucket in buckets) {
            if (chosen.size >= count) break
            val unseenInBucket = ArrayList<Question>(bucket.size)
            for (q in bucket) {
                if (q.id !in excludedIds) {
                    unseenInBucket.add(q)
                }
            }
            if (unseenInBucket.isEmpty()) continue
            val needed = count - chosen.size
            val pickedFromBucket = if (unseenInBucket.size <= needed) {
                interleaveCategories(unseenInBucket, random)
            } else {
                interleaveCategories(unseenInBucket, random).take(needed)
            }
            chosen.addAll(pickedFromBucket)
        }

        if (chosen.size < count) return emptyList()

        // Preserve non-decreasing difficulty inside the round while varying categories
        return chosen
            .groupBy { it.difficulty }
            .toSortedMap()
            .values
            .flatMap { sameLevel -> interleaveCategories(sameLevel, random) }
    }

    /**
     * Deterministically selects exactly [count] (default 10) unique questions for a given calendar
     * day ([dateIso], e.g. "2026-12-19").
     *
     * Guarantees for every day:
     * - Identical question set for ALL players regardless of individual history.
     * - Fresh challenge automatically when [dateIso] changes to the next calendar day.
     * - Covers all 5 core categories (Riddles/Puzzles, Logic, Math, Science, General Knowledge)
     *   with 2 questions each when [count] == 10.
     * - Balanced difficulty mix: 4 Easy, 4 Medium, and 2 Hard questions ordered Easy -> Medium -> Hard.
     * - Zero duplicate question IDs within the same daily challenge.
     */
    fun selectDailyChallengeQuestions(
        dateIso: String,
        count: Int = 10
    ): List<Question> {
        val random = Random(dailyChallengeSeed(dateIso))
        val shuffledCategories = dailyChallengeCategories.shuffled(random)
        val pickedIds = HashSet<Int>(count * 2)
        val picked = ArrayList<Question>(count)

        // Balanced 4 Easy, 4 Medium, 2 Hard distributed as 2 questions per each of the 5 core categories
        val slotPlan: List<Pair<QuestionCategory, DifficultyLevel>> = listOf(
            shuffledCategories[0] to DifficultyLevel.EASY,
            shuffledCategories[1] to DifficultyLevel.EASY,
            shuffledCategories[2] to DifficultyLevel.EASY,
            shuffledCategories[3] to DifficultyLevel.EASY,
            shuffledCategories[0] to DifficultyLevel.MEDIUM,
            shuffledCategories[1] to DifficultyLevel.MEDIUM,
            shuffledCategories[2] to DifficultyLevel.MEDIUM,
            shuffledCategories[4] to DifficultyLevel.MEDIUM,
            shuffledCategories[3] to DifficultyLevel.HARD,
            shuffledCategories[4] to DifficultyLevel.HARD
        )

        for ((category, targetLevel) in slotPlan) {
            if (picked.size >= count) break
            val candidate = pickUniqueForSlot(category, targetLevel, pickedIds, random)
            if (candidate != null && pickedIds.add(candidate.id)) {
                picked.add(candidate)
            }
        }

        // Fallback safety net if pool ever had fewer than count matching slots
        if (picked.size < count) {
            val remainingPool = allQuestions
                .filter { it.id !in pickedIds && it.difficultyLevel != DifficultyLevel.EXPERT }
                .shuffled(random)
            for (q in remainingPool) {
                if (picked.size >= count) break
                if (pickedIds.add(q.id)) picked.add(q)
            }
        }

        // Present Easy -> Medium -> Hard with category variety within each tier
        return picked
            .sortedBy { it.difficultyLevel.ordinal }
            .groupBy { it.difficultyLevel }
            .toSortedMap(compareBy { it.ordinal })
            .values
            .flatMap { sameTier -> interleaveCategories(sameTier, random) }
            .take(count)
    }

    private fun pickUniqueForSlot(
        category: QuestionCategory,
        targetLevel: DifficultyLevel,
        pickedIds: Set<Int>,
        random: Random
    ): Question? {
        val exactPool = byCategoryAndLevel[category to targetLevel].orEmpty()
        val exactMatch = exactPool.filter { it.id !in pickedIds }
        if (exactMatch.isNotEmpty()) {
            return exactMatch[random.nextInt(exactMatch.size)]
        }
        val fallbackLevels = listOf(DifficultyLevel.EASY, DifficultyLevel.MEDIUM, DifficultyLevel.HARD)
            .filter { it != targetLevel }
        for (level in fallbackLevels) {
            val pool = byCategoryAndLevel[category to level].orEmpty().filter { it.id !in pickedIds }
            if (pool.isNotEmpty()) {
                return pool[random.nextInt(pool.size)]
            }
        }
        return null
    }

    private fun dailyChallengeSeed(dateIso: String): Long {
        // Stable 64-bit FNV-1a hash so every device/JVM computes the exact same daily seed
        val bytes = "brain-challenge-daily:$dateIso".toByteArray(Charsets.UTF_8)
        var hash = -0x340d631b7bdddcdbL
        for (b in bytes) {
            hash = hash xor (b.toLong() and 0xffL)
            hash *= 0x100000001b3L
        }
        return hash
    }

    private fun interleaveCategories(questions: List<Question>, random: Random): List<Question> {
        if (questions.size <= 1) return questions
        val byCategory = questions
            .groupBy { it.category }
            .values
            .map { it.shuffled(random).toMutableList() }
            .toMutableList()

        val result = ArrayList<Question>(questions.size)
        while (byCategory.isNotEmpty()) {
            byCategory.shuffle(random)
            val iterator = byCategory.iterator()
            while (iterator.hasNext()) {
                val list = iterator.next()
                if (list.isNotEmpty()) {
                    result.add(list.removeAt(0))
                }
                if (list.isEmpty()) {
                    iterator.remove()
                }
            }
        }
        return result
    }
}
