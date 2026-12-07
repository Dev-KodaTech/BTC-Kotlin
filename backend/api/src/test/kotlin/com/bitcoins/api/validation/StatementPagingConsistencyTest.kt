package com.bitcoins.api.validation

import com.bitcoins.application.account.GetStatement
import com.bitcoins.shared.validation.StatementValidation
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * O tamanho de página padrão e o máximo existem na borda (`/shared`, também usados pela tela) e no
 * caso de uso (`GetStatement`, que não depende de `/shared`). Os valores devem ser iguais (D-12).
 */
class StatementPagingConsistencyTest {
    @Test
    fun `tamanho padrao e maximo de shared sao os mesmos de GetStatement`() {
        assertEquals(StatementValidation.DEFAULT_PAGE_SIZE, GetStatement.DEFAULT_PAGE_SIZE)
        assertEquals(StatementValidation.MAX_PAGE_SIZE, GetStatement.MAX_PAGE_SIZE)
    }
}
