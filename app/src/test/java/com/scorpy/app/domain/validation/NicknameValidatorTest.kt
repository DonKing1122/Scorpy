package com.scorpy.app.domain.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NicknameValidatorTest {

    @Test
    fun `valid nicknames pass`() {
        assertEquals(NicknameValidation.Valid, NicknameValidator.validate("Аня"))
        assertEquals(NicknameValidation.Valid, NicknameValidator.validate("Scorpion_77"))
        assertEquals(NicknameValidation.Valid, NicknameValidator.validate("  Кот  "))
        assertEquals(NicknameValidation.Valid, NicknameValidator.validate("a".repeat(20)))
        assertEquals(NicknameValidation.Valid, NicknameValidator.validate("Ник с пробелом"))
    }

    @Test
    fun `empty and whitespace nicknames are rejected`() {
        assertEquals(NicknameValidation.Invalid(NicknameError.EMPTY), NicknameValidator.validate(""))
        assertEquals(NicknameValidation.Invalid(NicknameError.EMPTY), NicknameValidator.validate("   \n\t "))
    }

    @Test
    fun `short nicknames are rejected`() {
        assertEquals(NicknameValidation.Invalid(NicknameError.TOO_SHORT), NicknameValidator.validate("ab"))
        assertEquals(NicknameValidation.Invalid(NicknameError.TOO_SHORT), NicknameValidator.validate("  a  "))
    }

    @Test
    fun `long nicknames are rejected`() {
        assertEquals(NicknameValidation.Invalid(NicknameError.TOO_LONG), NicknameValidator.validate("a".repeat(21)))
    }

    @Test
    fun `emoji count as single code points`() {
        assertEquals(NicknameValidation.Valid, NicknameValidator.validate("🦂".repeat(3)))
        assertEquals(NicknameValidation.Valid, NicknameValidator.validate("🦂".repeat(20)))
        assertEquals(NicknameValidation.Invalid(NicknameError.TOO_LONG), NicknameValidator.validate("🦂".repeat(21)))
        assertEquals(20, NicknameValidator.codePointLength("🦂".repeat(20)))
    }

    @Test
    fun `sanitize removes control chars and collapses whitespace`() {
        assertEquals("Аня Кот ", NicknameValidator.sanitizeInput("  Аня \n \t Кот  "))
        assertEquals("Scorp", NicknameValidator.sanitizeInput("Scorp\u0000\u0007"))
    }

    @Test
    fun `sanitize trims leading spaces but keeps a trailing space for typing`() {
        assertEquals("Аня ", NicknameValidator.sanitizeInput("   Аня "))
        assertEquals("", NicknameValidator.sanitizeInput("     "))
    }

    @Test
    fun `sanitize limits length without splitting surrogate pairs`() {
        val sanitized = NicknameValidator.sanitizeInput("🦂".repeat(25))
        assertEquals(20, sanitized.codePointCount(0, sanitized.length))
        assertTrue(sanitized.codePoints().allMatch { it == 0x1F982 })
    }

    @Test
    fun `normalized trims both sides`() {
        assertEquals("Аня Кот", NicknameValidator.normalized("  Аня   Кот  "))
        assertEquals("", NicknameValidator.normalized("   "))
    }

    @Test
    fun `first letter is upper case and handles unicode`() {
        assertEquals("А", NicknameValidator.firstLetter("аня"))
        assertEquals("S", NicknameValidator.firstLetter("scorpion"))
        assertEquals("🦂", NicknameValidator.firstLetter("🦂 scorp"))
        assertEquals("?", NicknameValidator.firstLetter("   "))
    }
}
