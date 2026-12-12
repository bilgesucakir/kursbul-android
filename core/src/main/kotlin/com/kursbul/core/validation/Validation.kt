package com.kursbul.core.validation

import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId

/**
 * Form checks that mirror the API (`Text.PERSON_NAME`, `Text.EMAIL`, password rules, `AgePolicy`) and the web
 * `src/validation.ts`. The API always checks again; these only give a clear message before sending.
 * A check returns the problem, or null when the value is fine; the app maps each problem to its own text.
 */
public enum class ValidationError {
    NAME_REQUIRED,
    NAME_TOO_LONG,
    NAME_INVALID,
    EMAIL_REQUIRED,
    EMAIL_INVALID,
    PASSWORD_WEAK,
    BIRTH_DATE_REQUIRED,
    BIRTH_DATE_INVALID,

    /** Under 18: "Hesap açmak için 18 yaşında veya daha büyük olmalısınız." */
    ADULT_REQUIRED,
}

public const val PASSWORD_MIN: Int = 10
public const val PASSWORD_MAX: Int = 128
public const val NAME_MAX: Int = 100
public const val EMAIL_MAX: Int = 254
public const val MIN_AGE: Long = 18

/** 18+ is checked against today's date in Istanbul, like the API. */
private val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")

/** Starts with a letter; then letters (any language), marks, spaces, apostrophes, hyphens and dots. */
private val NAME_RE = Regex("^\\p{L}[\\p{L}\\p{M} .'\\u2019-]*$")

/** One @, no spaces, a dot in the domain. */
private val EMAIL_RE = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

/** Any run of white space, no-break and other Unicode spaces. */
private val SPACES_RE = Regex("[\\s\\p{Z}\\uFEFF]+")

/** Trim and collapse repeated spaces (also no-break spaces), as the API does. */
public fun normalizeName(value: String): String = value.replace(SPACES_RE, " ").trim()

public fun checkName(value: String): ValidationError? {
    val v = normalizeName(value)
    if (v.isEmpty()) return ValidationError.NAME_REQUIRED
    if (v.length > NAME_MAX) return ValidationError.NAME_TOO_LONG
    if (!NAME_RE.matches(v)) return ValidationError.NAME_INVALID
    return null
}

public fun checkEmail(value: String): ValidationError? {
    val v = value.trim()
    if (v.isEmpty()) return ValidationError.EMAIL_REQUIRED
    if (v.length > EMAIL_MAX || !EMAIL_RE.matches(v)) return ValidationError.EMAIL_INVALID
    return null
}

/** 10 to 128 characters with at least one letter and one digit. */
public fun checkNewPassword(value: String): ValidationError? {
    val ok = value.length in PASSWORD_MIN..PASSWORD_MAX &&
        value.codePoints().anyMatch { Character.isLetter(it) } &&
        Regex("\\p{Nd}").containsMatchIn(value)
    return if (ok) null else ValidationError.PASSWORD_WEAK
}

/** [value] is `yyyy-MM-dd`, or "" while incomplete or impossible (31 Şubat). */
public fun checkBirthDate(value: String, today: LocalDate = LocalDate.now(ISTANBUL)): ValidationError? {
    if (value.isEmpty()) return ValidationError.BIRTH_DATE_REQUIRED
    val birth = try {
        LocalDate.parse(value)
    } catch (e: DateTimeException) {
        return ValidationError.BIRTH_DATE_INVALID
    }
    if (birth.year < 1900 || birth.isAfter(today)) return ValidationError.BIRTH_DATE_INVALID
    if (birth.plusYears(MIN_AGE).isAfter(today)) return ValidationError.ADULT_REQUIRED
    return null
}

/**
 * The `yyyy-MM-dd` text for [checkBirthDate] from the three pickers (day, month, year). "" while one is missing or when the
 * day does not exist in that month (31 Şubat), like the web's `BirthDateSelect`.
 */
public fun birthDateIso(day: Int?, month: Int?, year: Int?): String {
    if (day == null || month == null || year == null) return ""
    return try {
        LocalDate.of(year, month, day).toString()
    } catch (e: DateTimeException) {
        ""
    }
}
