package com.bitcoins.shared.contracts

import kotlinx.serialization.json.Json

/** Configuração única do JSON, usada pelo backend e pelo frontend (research.md R-07). */
val ApiJson: Json =
    Json {
        explicitNulls = true
        encodeDefaults = true
    }
