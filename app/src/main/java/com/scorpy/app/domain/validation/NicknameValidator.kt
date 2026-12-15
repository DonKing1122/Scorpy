package com.scorpy.app.domain.validation

import java.util.Locale

enum class NicknameError {
    EMPTY,
    TOO_SHORT,
    TOO_LONG,
}

sealed interface NicknameValidation {
    data object Valid : NicknameValidation
    data class Invalid(val error: NicknameError) : NicknameValidation
}

fun NicknameValidation.errorOrNull(): NicknameError? = (this as? NicknameValidation.Invalid)?.error

/**
 * Pure nickname rules shared by onboarding, settings and tests.
 * Length is measured in Unicode code points, so an emoji counts as one character.
 */
object NicknameValidator {
    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 20

    /** Clean text while typing or pasting: no control characters, single spaces, hard limit. */
    fun sanitizeInput(raw: String): String {
        val cleaned = raw
            .filterNot { it.isISOControl() || it == '\uFEFF' }
            .replace(WHITESPACE, " ")
            .trimStart()
        return takeCodePoints(cleaned, MAX_LENGTH)
    }

    /** Final value that is written to storage. */
    fun normalized(raw: String): String = sanitizeInput(raw).trim()

    fun validate(raw: String): NicknameValidation {
        val value = raw.filterNot { it.isISOControl() }.trim()
        val length = value.codePointCount(0, value.length)
        return when {
            length == 0 -> NicknameValidation.Invalid(NicknameError.EMPTY)
            length < MIN_LENGTH -> NicknameValidation.Invalid(NicknameError.TOO_SHORT)
            length > MAX_LENGTH -> NicknameValidation.Invalid(NicknameError.TOO_LONG)
            else -> NicknameValidation.Valid
        }
    }

    /** First visible character in upper case, used as the avatar initial. */
    fun firstLetter(nickname: String): String {
        val value = nickname.trim()
        if (value.isEmpty()) return "?"
        val first = String(Character.toChars(value.codePointAt(0)))
        val upper = first.uppercase(Locale.ROOT)
        if (upper.isEmpty()) return "?"
        return String(Character.toChars(upper.codePointAt(0)))
    }

    fun codePointLength(value: String): Int = value.codePointCount(0, value.length)

    private fun takeCodePoints(text: String, max: Int): String {
        if (text.codePointCount(0, text.length) <= max) return text
        val end = text.offsetByCodePoints(0, max)
        return text.substring(0, end)
    }

    private val WHITESPACE = Regex("[\\s\\u00A0]+")
}
