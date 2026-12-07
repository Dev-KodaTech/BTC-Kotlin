package com.bitcoins.shared.validation

import com.bitcoins.shared.constants.FieldErrorCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Parâmetros de `GET /statement` (contracts/errors.md; data-model.md seção 6; research.md D-12). */
class StatementValidationTest {
    @Test
    fun dateIsOptionalAndAcceptsOnlyTheIsoCalendarDate() {
        assertNull(StatementValidation.validateDate(null))
        assertNull(StatementValidation.validateDate(""))
        assertNull(StatementValidation.validateDate("2026-12-07"))
        assertNull(StatementValidation.validateDate("2024-02-29"))
        listOf("07/12/2026", "2026-12-7", "2026-13-01", "2026-02-30", "2025-02-29", "abc", "+2026-12-07", " 2026-12-07")
            .forEach { assertEquals(FieldErrorCode.INVALID_DATE, StatementValidation.validateDate(it), it) }
    }

    @Test
    fun pageIsOptionalAndMustBeAnIntegerFromZero() {
        assertNull(StatementValidation.validatePage(null))
        assertNull(StatementValidation.validatePage("0"))
        assertNull(StatementValidation.validatePage("42"))
        listOf("", "-1", "1.5", "a", "99999999999")
            .forEach { assertEquals(FieldErrorCode.INVALID_PAGE, StatementValidation.validatePage(it), it) }
    }

    @Test
    fun sizeIsOptionalAndMustBeBetweenOneAndOneHundred() {
        assertNull(StatementValidation.validateSize(null))
        assertNull(StatementValidation.validateSize("1"))
        assertNull(StatementValidation.validateSize("100"))
        listOf("", "0", "101", "-5", "20.0", "x")
            .forEach { assertEquals(FieldErrorCode.INVALID_PAGE_SIZE, StatementValidation.validateSize(it), it) }
    }

    @Test
    fun periodIsInvertedOnlyWhenBothDatesAreValidAndStartIsAfterEnd() {
        assertTrue(StatementValidation.isInvertedPeriod("2026-12-31", "2026-12-01"))
        assertFalse(StatementValidation.isInvertedPeriod("2026-12-01", "2026-12-01"))
        assertFalse(StatementValidation.isInvertedPeriod("2026-11-30", "2026-12-01"))
        assertFalse(StatementValidation.isInvertedPeriod(null, "2026-12-01"))
        assertFalse(StatementValidation.isInvertedPeriod("2026-12-31", null))
        assertFalse(StatementValidation.isInvertedPeriod("invalida", "2026-12-01"))
    }

    @Test
    fun paginationDefaultsMatchThePlan() {
        assertEquals(20, StatementValidation.DEFAULT_PAGE_SIZE)
        assertEquals(100, StatementValidation.MAX_PAGE_SIZE)
    }
}
