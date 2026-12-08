package com.bitcoins.frontend.state

import com.bitcoins.shared.constants.FieldErrorCode
import kotlin.test.Test
import kotlin.test.assertEquals

/** Entrada das telas no formato brasileiro, convertida para a representação neutra da API (FR-054). */
class BrInputTest {
    @Test
    fun brazilianAmountsBecomeNeutralDecimals() {
        mapOf(
            "1.234,56" to "1234.56",
            "1234,56" to "1234.56",
            "100" to "100",
            "0,5" to "0.5",
            " 10.000.000,00 " to "10000000.00",
        ).forEach { (typed, neutral) ->
            assertEquals(ScreenInput.Valid(neutral), BrInput.amount(typed), typed)
        }
    }

    @Test
    fun amountRulesAreStillTheOnesOfSharedValidation() {
        mapOf(
            "" to FieldErrorCode.REQUIRED.message,
            "0" to FieldErrorCode.AMOUNT_NOT_POSITIVE.message,
            "-1,00" to FieldErrorCode.AMOUNT_NOT_POSITIVE.message,
            "10,001" to FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS.message,
            "10.000.000,01" to FieldErrorCode.AMOUNT_ABOVE_LIMIT.message,
        ).forEach { (typed, message) ->
            assertEquals(ScreenInput.Invalid(message), BrInput.amount(typed), typed)
        }
    }

    @Test
    fun pointAsDecimalSeparatorOrBrokenGroupingIsNotAccepted() {
        // O ponto só separa milhares: "1234.56" e "10.5" seriam ambíguos para quem lê em pt-BR.
        listOf("1234.56", "10.5", "1.23,00", "12.3456", "1,2,3", "abc", "R$ 10").forEach { typed ->
            assertEquals(ScreenInput.Invalid(BrInput.INVALID_AMOUNT_FORMAT), BrInput.amount(typed), typed)
        }
    }

    @Test
    fun brazilianDatesBecomeIsoDates() {
        assertEquals(ScreenInput.Valid("2026-12-07"), BrInput.date("07/12/2026"))
        assertEquals(ScreenInput.Valid("2024-02-29"), BrInput.date(" 29/02/2024 "))
        assertEquals(ScreenInput.Valid(null), BrInput.date(""))
        assertEquals(ScreenInput.Valid(null), BrInput.date("   "))
    }

    @Test
    fun datesOutOfTheFormatOrOutOfTheCalendarAreRejected() {
        listOf("2026-12-07", "7/12/2026", "07-12-2026", "30/02/2026", "31/04/2026", "hoje").forEach { typed ->
            assertEquals(ScreenInput.Invalid(BrInput.INVALID_DATE), BrInput.date(typed), typed)
        }
    }

    @Test
    fun fieldMessagesFromTheApiAreShownWithTheScreenFormat() {
        assertEquals(BrInput.INVALID_AMOUNT_FORMAT, BrInput.fieldMessage(FieldErrorCode.INVALID_AMOUNT_FORMAT))
        assertEquals(BrInput.INVALID_DATE, BrInput.fieldMessage(FieldErrorCode.INVALID_DATE))
        assertEquals(FieldErrorCode.AMOUNT_ABOVE_LIMIT.message, BrInput.fieldMessage(FieldErrorCode.AMOUNT_ABOVE_LIMIT))
    }
}
