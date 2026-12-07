package com.bitcoins.application.shared

/**
 * Uma dependência técnica (banco, Redis, recurso de hash) não respondeu. O adaptador converte a
 * falha da sua tecnologia neste valor; o caso de uso o traduz no seu próprio erro.
 */
data object DependencyUnavailable
