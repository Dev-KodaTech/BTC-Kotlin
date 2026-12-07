// Simulação de carga Gatling em Kotlin (SC-009; research.md R-14). Não entra no artefato do backend.
// Roda contra o ambiente do docker-compose com a fonte de cotação simulada:
//   ./gradlew :load-tests:gatlingRun [-DbaseUrl=http://localhost:8080/api/v1] [-Dusers=1000] [-DdurationSeconds=180]
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.gatling)
}

dependencies {
    // Contratos da API e o mesmo Json do backend e do frontend.
    gatlingImplementation(libs.shared)
    gatlingImplementation(libs.kotlinx.serialization.json)
}

// Parâmetros da simulação repassados da linha de comando ao processo do Gatling.
// O mapa da tarefa começa nulo: é atribuído inteiro, e só com os parâmetros informados.
tasks.named<io.gatling.gradle.GatlingRunTask>("gatlingRun") {
    val parameters =
        listOf("baseUrl", "users", "rampSeconds", "durationSeconds")
            .mapNotNull { name -> System.getProperty(name)?.let { name to it } }
            .toMap()
    if (parameters.isNotEmpty()) systemProperties = parameters
}
