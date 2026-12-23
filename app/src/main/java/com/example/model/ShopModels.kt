package com.example.model

import androidx.compose.runtime.Immutable

enum class ShopCategory {
    POWER_UPS,
    AVATARS,
    FRAMES,
    TITLES,
    BANNERS
}

enum class ShopItemType {
    CONSUMABLE_HINT,
    CONSUMABLE_HINT_BUNDLE,
    CONSUMABLE_REMOVE_TWO,
    CONSUMABLE_EXTRA_TIME,
    AVATAR,
    FRAME,
    TITLE,
    BANNER
}

enum class CosmeticSlot {
    AVATAR,
    FRAME,
    TITLE,
    BANNER
}

enum class ShopAccentStyle {
    GOLD,
    SILVER,
    EMBER,
    CYAN,
    PURPLE,
    EMERALD
}

@Immutable
data class ShopItem(
    val id: String,
    val category: ShopCategory,
    val type: ShopItemType,
    val priceCoins: Long,
    val quantityGranted: Int = 1,
    val nameEn: String,
    val nameAr: String,
    val descriptionEn: String,
    val descriptionAr: String,
    val accentStyle: ShopAccentStyle,
    val requiredCorrectAnswers: Int = 0,
    val badgeEn: String? = null,
    val badgeAr: String? = null
) {
    val isUnique: Boolean
        get() = category != ShopCategory.POWER_UPS

    val hasUnlockRequirement: Boolean
        get() = requiredCorrectAnswers > 0

    fun isUnlockedFor(totalCorrectAnswers: Int): Boolean =
        totalCorrectAnswers >= requiredCorrectAnswers

    val cosmeticSlot: CosmeticSlot?
        get() = when (type) {
            ShopItemType.AVATAR -> CosmeticSlot.AVATAR
            ShopItemType.FRAME -> CosmeticSlot.FRAME
            ShopItemType.TITLE -> CosmeticSlot.TITLE
            ShopItemType.BANNER -> CosmeticSlot.BANNER
            else -> null
        }

    fun localizedName(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) nameAr else nameEn

    fun localizedDescription(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) descriptionAr else descriptionEn

    fun localizedBadge(language: AppLanguage): String? =
        if (language == AppLanguage.ARABIC) badgeAr else badgeEn
}

@Immutable
data class PlayerShopInventory(
    val playerId: String = "",
    val hintCount: Int = 0,
    val removeTwoCount: Int = 0,
    val extraTimeCount: Int = 0,
    val ownedItemIds: Set<String> = emptySet(),
    val equippedAvatarId: String? = null,
    val equippedFrameId: String? = null,
    val equippedTitleId: String? = null,
    val equippedBannerId: String? = null,
    val updatedAtMs: Long = 0L
) {
    fun isOwned(itemId: String): Boolean = itemId in ownedItemIds

    fun isEquipped(itemId: String): Boolean =
        equippedAvatarId == itemId ||
            equippedFrameId == itemId ||
            equippedTitleId == itemId ||
            equippedBannerId == itemId

    fun countFor(type: ShopItemType): Int = when (type) {
        ShopItemType.CONSUMABLE_HINT,
        ShopItemType.CONSUMABLE_HINT_BUNDLE -> hintCount
        ShopItemType.CONSUMABLE_REMOVE_TWO -> removeTwoCount
        ShopItemType.CONSUMABLE_EXTRA_TIME -> extraTimeCount
        else -> 0
    }

    fun equippedTitleItem(): ShopItem? = equippedTitleId?.let { ShopCatalog.findById(it) }

    fun equippedFrameItem(): ShopItem? = equippedFrameId?.let { ShopCatalog.findById(it) }

    fun equippedAvatarItem(): ShopItem? = equippedAvatarId?.let { ShopCatalog.findById(it) }

    fun equippedBannerItem(): ShopItem? = equippedBannerId?.let { ShopCatalog.findById(it) }

    companion object {
        fun emptyFor(playerId: String = ""): PlayerShopInventory =
            PlayerShopInventory(playerId = playerId)
    }
}

sealed interface ShopPurchaseResult {
    data class Success(
        val item: ShopItem,
        val wallet: CoinWallet,
        val inventory: PlayerShopInventory,
        val purchaseId: String
    ) : ShopPurchaseResult

    data class AlreadyOwned(
        val item: ShopItem
    ) : ShopPurchaseResult

    data class InsufficientCoins(
        val item: ShopItem,
        val currentBalance: Long
    ) : ShopPurchaseResult

    data class Locked(
        val item: ShopItem,
        val requiredCorrectAnswers: Int,
        val currentCorrectAnswers: Int
    ) : ShopPurchaseResult

    data class Rejected(
        val reason: String
    ) : ShopPurchaseResult
}

object ShopCatalog {
    const val ITEM_HINT = "consumable_hint"
    const val ITEM_HINT_BUNDLE = "consumable_hint_bundle"
    const val ITEM_REMOVE_TWO = "consumable_remove_two"
    const val ITEM_EXTRA_TIME = "consumable_extra_time"

    const val AVATAR_PHOENIX = "avatar_phoenix"
    const val AVATAR_COSMIC = "avatar_cosmic"
    const val AVATAR_ROYAL_OWL = "avatar_royal_owl"
    const val AVATAR_QUANTUM_SAGE = "avatar_cyber_sage"

    const val FRAME_SILVER_AURORA = "frame_silver_aurora"
    const val FRAME_MOLTEN_GOLD = "frame_molten_gold"
    const val FRAME_IMPERIAL_GOLD = "frame_imperial_gold"
    const val FRAME_OBSIDIAN_CROWN = "frame_obsidian_crown"

    const val TITLE_PUZZLE_MASTER = "title_puzzle_master"
    const val TITLE_GRAND_STRATEGIST = "title_grand_strategist"
    const val TITLE_MIND_CHAMPION = "title_mind_champion"
    const val TITLE_GOLDEN_ORACLE = "title_golden_oracle"

    const val BANNER_ELITE = "banner_elite"
    const val BANNER_HERO = "banner_hero"
    const val BANNER_GENIUS = "banner_genius"
    const val BANNER_LEGEND = "banner_legend"

    const val EXTRA_TIME_SECONDS = 15

    val allItems: List<ShopItem> = listOf(
        // CATEGORY 1: HELPERS (stackable per-use consumables)
        ShopItem(
            id = ITEM_HINT,
            category = ShopCategory.POWER_UPS,
            type = ShopItemType.CONSUMABLE_HINT,
            priceCoins = 10L,
            quantityGranted = 1,
            nameEn = "One Hint",
            nameAr = "تلميح واحد",
            descriptionEn = "Reveals a smart clue for any question without removing choices.",
            descriptionAr = "يكشف تلميحاً ذكياً لأي سؤال دون حذف أي خيارات.",
            accentStyle = ShopAccentStyle.GOLD
        ),
        ShopItem(
            id = ITEM_REMOVE_TWO,
            category = ShopCategory.POWER_UPS,
            type = ShopItemType.CONSUMABLE_REMOVE_TWO,
            priceCoins = 20L,
            quantityGranted = 1,
            nameEn = "Remove Two Answers",
            nameAr = "حذف إجابتين خاطئتين",
            descriptionEn = "Eliminates exactly two incorrect answer choices while keeping the correct answer.",
            descriptionAr = "يحذف إجابتين خاطئتين تماماً مع إبقاء الإجابة الصحيحة.",
            accentStyle = ShopAccentStyle.CYAN
        ),

        // CATEGORY 2: PROFILE PICTURES (unique, equippable)
        ShopItem(
            id = AVATAR_PHOENIX,
            category = ShopCategory.AVATARS,
            type = ShopItemType.AVATAR,
            priceCoins = 1_250L,
            nameEn = "Golden Phoenix",
            nameAr = "العنقاء الذهبية",
            descriptionEn = "Rising flame emblem crafted for fearless challengers.",
            descriptionAr = "شعار العنقاء المشتعلة بالذهب للمتحدين الشجعان.",
            accentStyle = ShopAccentStyle.EMBER,
            requiredCorrectAnswers = 0
        ),
        ShopItem(
            id = AVATAR_COSMIC,
            category = ShopCategory.AVATARS,
            type = ShopItemType.AVATAR,
            priceCoins = 3_500L,
            nameEn = "Cosmic Mind",
            nameAr = "العقل الكوني",
            descriptionEn = "Luminous nebula intellect pulsing with starlight energy.",
            descriptionAr = "أيقونة العقل الكوني المضيئة بطاقة النجوم والمجرات.",
            accentStyle = ShopAccentStyle.CYAN,
            requiredCorrectAnswers = 0
        ),
        ShopItem(
            id = AVATAR_ROYAL_OWL,
            category = ShopCategory.AVATARS,
            type = ShopItemType.AVATAR,
            priceCoins = 5_000L,
            nameEn = "Royal Owl",
            nameAr = "البومة الملكية",
            descriptionEn = "Timeless emblem of wisdom, focus, and keen observation.",
            descriptionAr = "رمز الحكمة والتركيز الحاد وقوة الملاحظة.",
            accentStyle = ShopAccentStyle.PURPLE,
            requiredCorrectAnswers = 2_000
        ),
        ShopItem(
            id = AVATAR_QUANTUM_SAGE,
            category = ShopCategory.AVATARS,
            type = ShopItemType.AVATAR,
            priceCoins = 8_000L,
            nameEn = "Quantum Sage",
            nameAr = "حكيم الكم",
            descriptionEn = "Obsidian and gold sage portrait reserved for dedicated masters.",
            descriptionAr = "صورة حكيم الكم المصاغة من السبج والذهب لأساتذة التحدي.",
            accentStyle = ShopAccentStyle.GOLD,
            requiredCorrectAnswers = 5_000
        ),

        // CATEGORY 3: PROFILE FRAMES (unique, equippable)
        ShopItem(
            id = FRAME_SILVER_AURORA,
            category = ShopCategory.FRAMES,
            type = ShopItemType.FRAME,
            priceCoins = 800L,
            nameEn = "Silver Aurora Frame",
            nameAr = "إطار الفضة المتألق",
            descriptionEn = "Brushed metallic silver ring with a crisp aurora sheen.",
            descriptionAr = "إطار فضي مصقول بلمعان بارد وأنيق حول صورتك.",
            accentStyle = ShopAccentStyle.SILVER,
            requiredCorrectAnswers = 0
        ),
        ShopItem(
            id = FRAME_MOLTEN_GOLD,
            category = ShopCategory.FRAMES,
            type = ShopItemType.FRAME,
            priceCoins = 1_300L,
            nameEn = "Molten Gold Frame",
            nameAr = "إطار الذهب المصهور",
            descriptionEn = "Polished 24k gold rim radiating warm ember brilliance.",
            descriptionAr = "إطار ذهبي فاخر يتوهج ببريق العنبر الدافئ.",
            accentStyle = ShopAccentStyle.GOLD,
            requiredCorrectAnswers = 0
        ),
        ShopItem(
            id = FRAME_IMPERIAL_GOLD,
            category = ShopCategory.FRAMES,
            type = ShopItemType.FRAME,
            priceCoins = 1_900L,
            nameEn = "Imperial Gold Frame",
            nameAr = "الإطار الذهبي الإمبراطوري",
            descriptionEn = "Double-ring royal gilded halo forged for proven thinkers.",
            descriptionAr = "هالة ملكية مزدوجة من الذهب الخالص للمفكرين المتميزين.",
            accentStyle = ShopAccentStyle.GOLD,
            requiredCorrectAnswers = 1_000
        ),
        ShopItem(
            id = FRAME_OBSIDIAN_CROWN,
            category = ShopCategory.FRAMES,
            type = ShopItemType.FRAME,
            priceCoins = 2_500L,
            nameEn = "Obsidian Crown Frame",
            nameAr = "إطار تاج الأوبسيديان",
            descriptionEn = "Royal obsidian and amethyst crown ring for elite challengers.",
            descriptionAr = "إطار ملكي من الأوبسيديان والأرجواني والذهب للنخبة.",
            accentStyle = ShopAccentStyle.PURPLE,
            requiredCorrectAnswers = 2_500
        ),

        // CATEGORY 4: PLAYER TITLES (unique, equippable)
        ShopItem(
            id = TITLE_PUZZLE_MASTER,
            category = ShopCategory.TITLES,
            type = ShopItemType.TITLE,
            priceCoins = 300L,
            nameEn = "Puzzle Master",
            nameAr = "سيد الألغاز",
            descriptionEn = "Display this exclusive badge title beneath your profile name.",
            descriptionAr = "اعرض هذا اللقب الحصري تحت اسمك في الملف الشخصي.",
            accentStyle = ShopAccentStyle.PURPLE,
            requiredCorrectAnswers = 0
        ),
        ShopItem(
            id = TITLE_GRAND_STRATEGIST,
            category = ShopCategory.TITLES,
            type = ShopItemType.TITLE,
            priceCoins = 600L,
            nameEn = "Grand Strategist",
            nameAr = "المخطط الأعظم",
            descriptionEn = "Show off your sharp tactical thinking on your profile.",
            descriptionAr = "أبرز براعتك الاستراتيجية وتفكيرك المنطقي في ملفك.",
            accentStyle = ShopAccentStyle.CYAN,
            requiredCorrectAnswers = 0
        ),
        ShopItem(
            id = TITLE_MIND_CHAMPION,
            category = ShopCategory.TITLES,
            type = ShopItemType.TITLE,
            priceCoins = 1_500L,
            nameEn = "Mind Champion",
            nameAr = "بطل العقول",
            descriptionEn = "A prestigious champion title earned strictly with gold coins.",
            descriptionAr = "لقب بطولي مرموق يُقتنى بالعملات الذهبية المكتسبة.",
            accentStyle = ShopAccentStyle.EMBER,
            requiredCorrectAnswers = 0
        ),
        ShopItem(
            id = TITLE_GOLDEN_ORACLE,
            category = ShopCategory.TITLES,
            type = ShopItemType.TITLE,
            priceCoins = 3_500L,
            nameEn = "Golden Oracle",
            nameAr = "عرّاف الذهب",
            descriptionEn = "The rarest gilded title in the entire Brain Challenge vault.",
            descriptionAr = "أندر الألقاب الذهبية في خزنة تحدي العقول.",
            accentStyle = ShopAccentStyle.GOLD,
            requiredCorrectAnswers = 2_000
        ),

        // CATEGORY 5: BANNERS (unique, equippable profile backdrops)
        ShopItem(
            id = BANNER_ELITE,
            category = ShopCategory.BANNERS,
            type = ShopItemType.BANNER,
            priceCoins = 500L,
            nameEn = "Elite Banner",
            nameAr = "بنر النخبة",
            descriptionEn = "Emerald and champagne-gold geometric backdrop crafted for rising contenders.",
            descriptionAr = "خلفية زمردية مذهّبة بتصميم هندسي راقٍ للمنافسين المتميزين.",
            accentStyle = ShopAccentStyle.EMERALD,
            requiredCorrectAnswers = 0
        ),
        ShopItem(
            id = BANNER_HERO,
            category = ShopCategory.BANNERS,
            type = ShopItemType.BANNER,
            priceCoins = 1_100L,
            nameEn = "Hero Banner",
            nameAr = "بنر البطل",
            descriptionEn = "Blazing crimson and bronze winged-shield crest forged for bold challengers.",
            descriptionAr = "راية قرمزية وبرونزية مشتعلة بشعار الدرع المجنّح للمتحدين الأبطال.",
            accentStyle = ShopAccentStyle.EMBER,
            requiredCorrectAnswers = 0
        ),
        ShopItem(
            id = BANNER_GENIUS,
            category = ShopCategory.BANNERS,
            type = ShopItemType.BANNER,
            priceCoins = 1_600L,
            nameEn = "Genius Banner",
            nameAr = "بنر العبقري",
            descriptionEn = "Sapphire aurora and luminous neural constellation celebrating sharp intellect.",
            descriptionAr = "شفق ياقوتي أزرق وشبكة نجوم مضيئة تحتفي بذكاء العباقرة.",
            accentStyle = ShopAccentStyle.CYAN,
            requiredCorrectAnswers = 2_000
        ),
        ShopItem(
            id = BANNER_LEGEND,
            category = ShopCategory.BANNERS,
            type = ShopItemType.BANNER,
            priceCoins = 2_200L,
            nameEn = "Legend Banner",
            nameAr = "بنر الأسطورة",
            descriptionEn = "Imperial amethyst and 24k solar sunburst halo reserved for true legends.",
            descriptionAr = "هالة إمبراطورية أرجوانية وشمس ذهبية خالصة مخصصة للأساطير الحقيقيين.",
            accentStyle = ShopAccentStyle.GOLD,
            requiredCorrectAnswers = 4_500
        )
    )

    private val itemsById: Map<String, ShopItem> = allItems.associateBy { it.id }

    fun findById(id: String?): ShopItem? = if (id.isNullOrBlank()) null else itemsById[id]

    fun itemsForCategory(category: ShopCategory): List<ShopItem> =
        allItems.filter { it.category == category }
}

/**
 * Generates concise, non-spoiling clues for the Question Hint power-up.
 */
object QuestionClueGenerator {
    private val numericEqualityRegex = Regex("""([=≈]\s*)(-?\d+(?:[.,]\d+)?)""")
    private val englishPrefixRegex = Regex("""^(?:the\s+correct\s+answer\s+is|the\s+answer\s+is|it\s+is|answer:\s*)""", RegexOption.IGNORE_CASE)
    private val arabicPrefixRegex = Regex("""^(?:الإجابة\s+الصحيحة\s+هي|الإجابة\s+هي|الجواب\s+هو|الجواب:\s*)""")

    fun generateClue(question: Question, language: AppLanguage): String {
        val correctAnswer = question.localizedChoices(language)
            .getOrElse(question.correctIndex) { "" }
            .trim()
        val categoryLabel = question.category.displayName(language)
        val rawExplanation = question.localizedExplanation(language).trim()

        // Try crafting a helpful concept clue from the explanation without leaking the answer.
        val maskedClue = buildMaskedExplanationClue(
            explanation = rawExplanation,
            correctAnswer = correctAnswer,
            language = language
        )
        if (maskedClue != null) {
            return if (language == AppLanguage.ARABIC) {
                "تلميح ($categoryLabel): $maskedClue"
            } else {
                "Hint ($categoryLabel): $maskedClue"
            }
        }

        if (correctAnswer.isBlank()) {
            return if (language == AppLanguage.ARABIC) {
                "تلميح ($categoryLabel): ركّز على الفكرة الأساسية في السؤال واستبعد الخيارات غير المنطقية."
            } else {
                "Hint ($categoryLabel): Focus on the core concept asked and eliminate choices that contradict it."
            }
        }

        val hasDigits = correctAnswer.any { it.isDigit() }
        val wordCount = correctAnswer.split(Regex("\\s+")).filter { it.isNotBlank() }.size
        val firstChar = correctAnswer.first()
        val charCount = correctAnswer.replace(" ", "").length

        return if (language == AppLanguage.ARABIC) {
            if (hasDigits) {
                val categoryTip = when (question.category) {
                    QuestionCategory.MATHEMATICS -> "راجع العملية الحسابية خطوة بخطوة"
                    QuestionCategory.LOGIC -> "ابحث عن العلاقة أو الفرق الثابت بين الأرقام"
                    else -> "تحقق من القيمة العددية المرتبطة بالسؤال"
                }
                "تلميح ($categoryLabel): $categoryTip — الإجابة رقم يبدأ بـ «$firstChar» ويتكون من $charCount رموز."
            } else {
                val wordInfo = when (wordCount) {
                    1 -> "كلمة واحدة"
                    2 -> "كلمتين"
                    else -> "$wordCount كلمات"
                }
                val categoryTip = when (question.category) {
                    QuestionCategory.PUZZLES -> "فكّر في المعنى المجازي للكلمات"
                    QuestionCategory.LOGIC -> "حلّل النمط أو الشرط بدقة"
                    QuestionCategory.SCIENCE -> "استحضر المبدأ العلمي الأساسي"
                    QuestionCategory.GENERAL_KNOWLEDGE -> "تذكّر الحقيقة المرتبطة بموضوع السؤال"
                    else -> "اقرأ تفاصيل السؤال بعناية"
                }
                "تلميح ($categoryLabel): $categoryTip — الإجابة تتكون من $wordInfo وتبدأ بحرف «$firstChar» ($charCount أحرف)."
            }
        } else {
            if (hasDigits) {
                val categoryTip = when (question.category) {
                    QuestionCategory.MATHEMATICS -> "Work through the arithmetic step by step"
                    QuestionCategory.LOGIC -> "Check the pattern or difference between consecutive values"
                    else -> "Recall the key number tied to this fact"
                }
                "Hint ($categoryLabel): $categoryTip — numeric answer starting with '$firstChar' ($charCount characters)."
            } else {
                val wordInfo = if (wordCount == 1) "1 word" else "$wordCount words"
                val categoryTip = when (question.category) {
                    QuestionCategory.PUZZLES -> "Think about figurative or double meanings"
                    QuestionCategory.LOGIC -> "Test the rule against the clue conditions"
                    QuestionCategory.SCIENCE -> "Recall the underlying scientific principle"
                    QuestionCategory.GENERAL_KNOWLEDGE -> "Link the prompt to the core historical or cultural fact"
                    else -> "Read every detail of the prompt closely"
                }
                "Hint ($categoryLabel): $categoryTip — $wordInfo starting with '$firstChar' ($charCount letters)."
            }
        }
    }

    private fun buildMaskedExplanationClue(
        explanation: String,
        correctAnswer: String,
        language: AppLanguage
    ): String? {
        if (explanation.isBlank() || correctAnswer.isBlank()) return null

        var candidate = explanation
            .replace(if (language == AppLanguage.ARABIC) arabicPrefixRegex else englishPrefixRegex, "")
            .trim()

        // Replace arithmetic results after "=" so the formula helps without revealing the answer.
        candidate = numericEqualityRegex.replace(candidate) { match ->
            "${match.groupValues[1]}?"
        }

        // Mask the exact answer string (case-insensitive for Latin text, word-boundary safe for short tokens).
        val escapedAnswer = Regex.escape(correctAnswer)
        val answerPattern = if (correctAnswer.length <= 2 || correctAnswer.all { it.isDigit() || it.isLetter() && it.code < 128 }) {
            Regex("""(?<![A-Za-z0-9])$escapedAnswer(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)
        } else {
            Regex(escapedAnswer, RegexOption.IGNORE_CASE)
        }
        candidate = answerPattern.replace(candidate, "___")

        // Also mask Arabic definite article variant if applicable (e.g. "الزجاجة" vs "زجاجة").
        if (language == AppLanguage.ARABIC && correctAnswer.startsWith("ال") && correctAnswer.length > 3) {
            val bare = Regex.escape(correctAnswer.removePrefix("ال"))
            candidate = Regex("""(?<!\p{L})(?:ال)?$bare(?!\p{L})""").replace(candidate, "___")
        }

        // Reject clues that still contain the exact answer, are mostly blank, or are too short to help.
        val normalizedCandidate = candidate.lowercase()
        val normalizedAnswer = correctAnswer.lowercase()
        val leaksAnswer = if (correctAnswer.length <= 2) {
            answerPattern.containsMatchIn(candidate)
        } else {
            normalizedCandidate.contains(normalizedAnswer)
        }
        if (leaksAnswer) return null

        val meaningfulText = candidate.replace("___", "").replace(Regex("""[.,!?؟،:;()\s]"""), "")
        if (meaningfulText.length < 8) return null

        return candidate
    }
}

