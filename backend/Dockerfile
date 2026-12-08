# syntax=docker/dockerfile:1
# Backend: build do jar executável com o JDK e execução no JRE (research.md R-11).
# /shared entra como contexto nomeado:
#   docker build --build-context shared=./shared ./backend
FROM eclipse-temurin:25-jdk-noble AS build
WORKDIR /workspace
COPY --from=shared . shared
COPY . backend
WORKDIR /workspace/backend
# Cache do Gradle próprio desta imagem: o lock do Gradle não coordena processos de contêineres
# diferentes, e o compose constrói backend e frontend em paralelo.
RUN --mount=type=cache,id=gradle-backend,target=/root/.gradle \
    ./gradlew --no-daemon --console=plain :bootstrap:bootJar

FROM eclipse-temurin:25-jre-noble
# curl só para o healthcheck do contêiner.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 app
WORKDIR /app
COPY --from=build /workspace/backend/bootstrap/build/libs/bootstrap-0.1.0.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
