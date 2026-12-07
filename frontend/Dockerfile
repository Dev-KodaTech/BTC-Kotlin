# syntax=docker/dockerfile:1
# Frontend: build Wasm com o JDK (o Node e o Binaryen baixados pelo KGP exigem glibc) e
# arquivos estáticos servidos pelo NGINX. /shared entra como contexto nomeado:
#   docker build --build-context shared=./shared ./frontend
FROM eclipse-temurin:25-jdk-noble AS build
# O Node baixado pelo plugin do Kotlin depende de libatomic, ausente na imagem do JDK.
RUN apt-get update \
    && apt-get install -y --no-install-recommends libatomic1 \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /workspace
COPY --from=shared . shared
COPY . frontend
WORKDIR /workspace/frontend
# Cache do Gradle próprio desta imagem: o lock do Gradle não coordena processos de contêineres
# diferentes, e o compose constrói backend e frontend em paralelo.
RUN --mount=type=cache,id=gradle-frontend,target=/root/.gradle \
    ./gradlew --no-daemon --console=plain :app:wasmJsBrowserDistribution

FROM nginx:1.30.8-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /workspace/frontend/app/build/dist/wasmJs/productionExecutable /usr/share/nginx/html
