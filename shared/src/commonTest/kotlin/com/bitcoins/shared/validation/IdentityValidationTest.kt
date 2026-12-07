package com.bitcoins.shared.validation

import com.bitcoins.shared.constants.FieldErrorCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IdentityValidationTest {
    @Test
    fun nameIsRequiredAndUpTo120Characters() {
        assertNull(IdentityValidation.validateName("Ana Souza"))
        assertNull(IdentityValidation.validateName("a".repeat(120)))
        // O limite vale para o nome sem os espaços das pontas.
        assertNull(IdentityValidation.validateName("  ${"a".repeat(120)}  "))
        listOf(null, "", "   ").forEach {
            assertEquals(FieldErrorCode.REQUIRED, IdentityValidation.validateName(it), "nome: '$it'")
        }
        assertEquals(FieldErrorCode.TOO_LONG, IdentityValidation.validateName("a".repeat(121)))
    }

    @Test
    fun nameLengthCountsCharactersNotUtf16Units() {
        // "😀" ocupa duas unidades UTF-16, mas é um caractere.
        assertNull(IdentityValidation.validateName("😀".repeat(120)))
        assertEquals(FieldErrorCode.TOO_LONG, IdentityValidation.validateName("😀".repeat(121)))
    }

    @Test
    fun emailIsRequiredWellFormedAndUpTo254Characters() {
        listOf("ana@exemplo.com", "Ana.Souza+bitcoins@sub.exemplo.com.br", "  ana@exemplo.com  ").forEach {
            assertNull(IdentityValidation.validateEmail(it), "email: '$it'")
        }
        listOf(null, "", "   ").forEach {
            assertEquals(FieldErrorCode.REQUIRED, IdentityValidation.validateEmail(it), "email: '$it'")
        }
        listOf("ana", "ana@", "@exemplo.com", "ana@exemplo", "ana souza@exemplo.com", "ana@@exemplo.com").forEach {
            assertEquals(FieldErrorCode.INVALID_EMAIL, IdentityValidation.validateEmail(it), "email: '$it'")
        }
    }

    @Test
    fun emailAbove254CharactersIsTooLongBeforeFormat() {
        val domain = "@exemplo.com"
        val exactly254 = "a".repeat(254 - domain.length) + domain
        assertNull(IdentityValidation.validateEmail(exactly254))
        assertEquals(FieldErrorCode.TOO_LONG, IdentityValidation.validateEmail("a$exactly254"))
    }

    @Test
    fun passwordHasBetween8And128Characters() {
        listOf("12345678", "senha-segura", "a".repeat(128), "        ").forEach {
            assertNull(IdentityValidation.validatePassword(it), "senha: '$it'")
        }
        listOf(null, "").forEach {
            assertEquals(FieldErrorCode.REQUIRED, IdentityValidation.validatePassword(it))
        }
        assertEquals(FieldErrorCode.PASSWORD_TOO_SHORT, IdentityValidation.validatePassword("1234567"))
        assertEquals(FieldErrorCode.TOO_LONG, IdentityValidation.validatePassword("a".repeat(129)))
    }

    @Test
    fun loginPasswordIsOnlyRequiredAndBounded() {
        // No login a política de tamanho mínimo não é revelada: senha curta é credencial inválida.
        assertNull(IdentityValidation.validateLoginPassword("123"))
        assertEquals(FieldErrorCode.REQUIRED, IdentityValidation.validateLoginPassword(null))
        assertEquals(FieldErrorCode.REQUIRED, IdentityValidation.validateLoginPassword(""))
        assertEquals(FieldErrorCode.TOO_LONG, IdentityValidation.validateLoginPassword("a".repeat(129)))
    }
}
