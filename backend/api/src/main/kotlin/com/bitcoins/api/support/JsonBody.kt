package com.bitcoins.api.support

import com.bitcoins.shared.contracts.ApiJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import org.springframework.http.ResponseEntity

/**
 * Converte o corpo em [JsonElement] com o `Json` de `/shared`. Um handler que devolve o DTO de
 * sucesso ou o `ErrorResponse` declara `ResponseEntity<JsonElement>`: o conversor kotlinx escolhe o
 * serializador pelo tipo declarado e não consegue serializar `ResponseEntity<*>` (research.md R-07).
 */
fun <T : Any> ResponseEntity<T>.toJsonBody(serializer: KSerializer<T>): ResponseEntity<JsonElement> =
    ResponseEntity(body?.let { ApiJson.encodeToJsonElement(serializer, it) }, headers, statusCode)
