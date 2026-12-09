package com.bitcoins.frontend.core.accessibility

import kotlin.test.Test
import kotlin.test.assertEquals

/** Valores anunciados em português pelo leitor de tela (FR-014; US6 cenário 4; research.md R-06). */
class SpokenValuesTest {
    @Test
    fun currency() {
        assertEquals(
            "mil duzentos e trinta e quatro reais e cinquenta e seis centavos",
            SpokenValues.currency("R$ 1.234,56"),
        )
        assertEquals("zero reais", SpokenValues.currency("R$ 0,00"))
        assertEquals("dez milhões de reais", SpokenValues.currency("R$ 10.000.000,00"))
        assertEquals("um real", SpokenValues.currency("R$ 1,00"))
        assertEquals("cinquenta centavos", SpokenValues.currency("R$ 0,50"))
        assertEquals("um centavo", SpokenValues.currency("R$ 0,01"))
        assertEquals("mil e cem reais", SpokenValues.currency("R$ 1.100,00"))
        assertEquals("um milhão e quinhentos mil reais", SpokenValues.currency("R$ 1.500.000,00"))
        assertEquals("cento e um reais", SpokenValues.currency("R$ 101,00"))
        assertEquals("cem reais", SpokenValues.currency("R$ 100,00"))
        assertEquals("menos cinco reais", SpokenValues.currency("R$ -5,00"))
    }

    @Test
    fun percent() {
        assertEquals("menos cinco vírgula dezoito por cento", SpokenValues.percent("-5,18%"))
        assertEquals("mais doze por cento", SpokenValues.percent("+12,00%"))
        assertEquals("menos cem por cento", SpokenValues.percent("−100,00%"))
        assertEquals("zero vírgula zero cinco por cento", SpokenValues.percent("0,05%"))
    }

    @Test
    fun bitcoin() {
        assertEquals("zero vírgula zero zero um bitcoin", SpokenValues.bitcoin("0,00100000 BTC"))
        assertEquals(
            "zero vírgula zero zero zero zero zero zero zero um bitcoin",
            SpokenValues.bitcoin("0,00000001 BTC"),
        )
        assertEquals("um vírgula cinco bitcoin", SpokenValues.bitcoin("1,50000000 BTC"))
        assertEquals(
            "zero vírgula um dois três quatro cinco seis sete oito bitcoin",
            SpokenValues.bitcoin("0,12345678 BTC"),
        )
    }

    @Test
    fun dateTime() {
        assertEquals("7 de dezembro de 2026 às 14 horas e 30 minutos", SpokenValues.dateTime("07/12/2026 14:30"))
        assertEquals("1 de janeiro de 2027 às 9 horas", SpokenValues.dateTime("01/01/2027 09:00"))
        assertEquals("7 de dezembro de 2026 à 1 hora e 1 minuto", SpokenValues.dateTime("07/12/2026 01:01"))
    }

    @Test
    fun date() {
        assertEquals("7 de dezembro de 2026", SpokenValues.date("07/12/2026"))
    }

    @Test
    fun unreadableTextIsSpokenAsIs() {
        assertEquals("—", SpokenValues.currency("—"))
        assertEquals("ontem", SpokenValues.date("ontem"))
    }
}
