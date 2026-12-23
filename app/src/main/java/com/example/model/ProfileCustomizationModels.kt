package com.example.model

import androidx.compose.runtime.Immutable
import java.security.MessageDigest
import java.util.Locale

@Immutable
data class CountryInfo(
    val code: String,
    val nameEn: String,
    val nameAr: String,
    val flagEmoji: String
) {
    fun localizedName(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) nameAr else nameEn
}

object CountryCatalog {
    private val englishLocale = Locale.ENGLISH
    private val arabicLocale = Locale.forLanguageTag("ar")

    val allCountries: List<CountryInfo> by lazy {
        Locale.getISOCountries()
            .asSequence()
            .filter { it.length == 2 && it.all(Char::isLetter) }
            .map { rawCode ->
                val code = rawCode.uppercase(Locale.ROOT)
                val locale = Locale.Builder().setRegion(code).build()
                val nameEn = locale.getDisplayCountry(englishLocale).ifBlank { code }
                val nameAr = locale.getDisplayCountry(arabicLocale).ifBlank { nameEn }
                CountryInfo(
                    code = code,
                    nameEn = nameEn,
                    nameAr = nameAr,
                    flagEmoji = countryCodeToFlagEmoji(code)
                )
            }
            .sortedBy { it.nameEn.lowercase(Locale.ROOT) }
            .toList()
    }

    private val byCode: Map<String, CountryInfo> by lazy {
        allCountries.associateBy { it.code }
    }

    fun findByCode(code: String?): CountryInfo? {
        if (code.isNullOrBlank()) return null
        return byCode[code.trim().uppercase(Locale.ROOT)]
    }

    fun sortedFor(language: AppLanguage): List<CountryInfo> =
        if (language == AppLanguage.ARABIC) {
            allCountries.sortedBy { it.nameAr }
        } else {
            allCountries
        }

    fun search(query: String, language: AppLanguage): List<CountryInfo> {
        val base = sortedFor(language)
        val trimmed = query.trim().lowercase(Locale.ROOT)
        if (trimmed.isEmpty()) return base
        return base.filter { country ->
            country.code.lowercase(Locale.ROOT).contains(trimmed) ||
                country.nameEn.lowercase(Locale.ROOT).contains(trimmed) ||
                country.nameAr.lowercase(Locale.ROOT).contains(trimmed)
        }
    }

    fun countryCodeToFlagEmoji(code: String?): String {
        if (code.isNullOrBlank() || code.length != 2) return ""
        val upper = code.uppercase(Locale.ROOT)
        val first = upper[0]
        val second = upper[1]
        if (first !in 'A'..'Z' || second !in 'A'..'Z') return ""
        val regionalIndicatorBase = 0x1F1E6
        val firstCodePoint = regionalIndicatorBase + (first - 'A')
        val secondCodePoint = regionalIndicatorBase + (second - 'A')
        return String(intArrayOf(firstCodePoint, secondCodePoint), 0, 2)
    }

    fun normalizeCode(code: String?): String? {
        if (code.isNullOrBlank()) return null
        val upper = code.trim().uppercase(Locale.ROOT)
        return upper.takeIf { it in byCode }
    }
}

sealed interface NameValidationResult {
    data class Valid(val sanitizedName: String, val nameKey: String) : NameValidationResult
    data object TooShort : NameValidationResult
    data object TooLong : NameValidationResult
    data object InvalidCharacters : NameValidationResult
    data object Inappropriate : NameValidationResult
}

object PlayerNameValidator {
    const val NAME_CHANGE_COST_COINS: Long = 125L
    const val MIN_NAME_LENGTH: Int = 3
    const val MAX_NAME_LENGTH: Int = 24

    private val whitespaceRegex = Regex("\\s+")
    // Allow Latin letters, Arabic letters/marks, digits, spaces, underscore, hyphen
    private val allowedCharsRegex = Regex("^[\\p{L}\\p{N} _\\-]+$")
    private val urlLikeRegex = Regex("(https?://|www\\.|\\.com|\\.net|\\.org)", RegexOption.IGNORE_CASE)

    private val blockedSubstringsEn = listOf(
        "fuck", "shit", "bitch", "asshole", "bastard", "dick", "pussy",
        "cunt", "whore", "slut", "nigger", "nigga", "faggot", "rape",
        "hitler", "nazi", "terrorist", "porn", "sex", "kill yourself"
    )

    private val blockedExactOrReservedEn = setOf(
        "admin", "administrator", "moderator", "mod", "staff", "support",
        "system", "official", "google", "firebase", "brain challenge",
        "null", "undefined", "owner", "developer", "dev"
    )

    private val blockedSubstringsAr = listOf(
        "كس", "زب", "شرموط", "قحبة", "منيك", "عرص", "خول", "ابن الكلب",
        "يلعن", "حمار", "كلب", "خنزير", "اباحي", "سكس", "لعنه", "حقير",
        "متخلف", "ارهابي"
    )

    private val blockedExactOrReservedAr = setOf(
        "ادمن", "أدمن", "مدير", "المشرف", "مشرف", "الدعم", "النظام",
        "رسمي", "مطور", "جوجل"
    )

    fun sanitize(raw: String): String =
        raw.trim().replace(whitespaceRegex, " ")

    fun normalizeKey(raw: String): String {
        val canonical = sanitize(raw).lowercase(Locale.ROOT)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun normalizedLower(raw: String): String =
        sanitize(raw).lowercase(Locale.ROOT)

    fun validate(raw: String): NameValidationResult {
        val clean = sanitize(raw)
        if (clean.length < MIN_NAME_LENGTH) return NameValidationResult.TooShort
        if (clean.length > MAX_NAME_LENGTH) return NameValidationResult.TooLong
        if (!allowedCharsRegex.matches(clean)) return NameValidationResult.InvalidCharacters
        if (clean.none { it.isLetterOrDigit() }) return NameValidationResult.InvalidCharacters
        if (urlLikeRegex.containsMatchIn(clean)) return NameValidationResult.Inappropriate

        val lower = clean.lowercase(Locale.ROOT)
        val collapsed = lower.replace(Regex("[\\s_\\-]+"), "")

        if (lower in blockedExactOrReservedEn || lower in blockedExactOrReservedAr) {
            return NameValidationResult.Inappropriate
        }
        if (blockedSubstringsEn.any { lower.contains(it) || collapsed.contains(it.replace(" ", "")) }) {
            return NameValidationResult.Inappropriate
        }
        if (blockedSubstringsAr.any { lower.contains(it) || collapsed.contains(it.replace(" ", "")) }) {
            return NameValidationResult.Inappropriate
        }
        return NameValidationResult.Valid(
            sanitizedName = clean,
            nameKey = normalizeKey(clean)
        )
    }
}

sealed interface NameChangeResult {
    data class Success(val newName: String, val remainingCoins: Long) : NameChangeResult
    data class InvalidName(val reason: NameValidationResult) : NameChangeResult
    data object SameName : NameChangeResult
    data object NameTaken : NameChangeResult
    data class InsufficientCoins(val currentCoins: Long, val requiredCoins: Long) : NameChangeResult
    data class Error(val message: String) : NameChangeResult
}

@Immutable
data class ProfileCoverOption(
    val id: String,
    val titleEn: String,
    val titleAr: String
) {
    fun localizedTitle(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) titleAr else titleEn
}

object ProfileCoverCatalog {
    const val DEFAULT_COVER_ID = "cover_obsidian_nebula"

    val allCovers: List<ProfileCoverOption> = listOf(
        ProfileCoverOption("cover_obsidian_nebula", "Obsidian Nebula", "سديم الأوبسيديان"),
        ProfileCoverOption("cover_aurora_peaks", "Aurora Peaks", "قمم الشفق"),
        ProfileCoverOption("cover_crimson_forge", "Crimson Forge", "المصهر القرمزي"),
        ProfileCoverOption("cover_golden_vault", "Golden Vault", "الخزينة الذهبية"),
        ProfileCoverOption("cover_emerald_circuit", "Emerald Circuit", "الدائرة الزمردية"),
        ProfileCoverOption("cover_royal_cosmos", "Royal Cosmos", "الكون الملكي")
    )

    private val byId = allCovers.associateBy { it.id }

    fun findById(id: String?): ProfileCoverOption =
        if (id != null) byId[id] ?: allCovers.first() else allCovers.first()

    fun isValidId(id: String?): Boolean =
        id != null && id in byId
}
