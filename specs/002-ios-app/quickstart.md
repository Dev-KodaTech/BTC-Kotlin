# Quickstart: Aplicativo iOS da Plataforma Bitcoins

**Feature**: `002-ios-app` | **Plan**: [plan.md](./plan.md)

Guia para subir a API, abrir o projeto Xcode, rodar o aplicativo no simulador e no aparelho e
validar a feature de ponta a ponta.

> **Mac Intel (a máquina de desenvolvimento atual)**: o Compose Multiplatform 1.13.0 não publica o
> alvo `iosX64`, que o simulador em Mac Intel exige (research.md R-01). Neste Mac o aplicativo roda
> **só no aparelho físico** (seção 5). As seções que dependem do simulador (4, 6, 7 com simulador, 8
> com `simctl`) valem para Mac Apple Silicon e para o job `ios` do CI; cada uma indica a alternativa
> no aparelho. Para saber qual é o seu caso: `uname -m` → `x86_64` é Intel, `arm64` é Apple Silicon. O contrato está em
[contracts/openapi.yaml](../001-bitcoin-investment-platform/contracts/openapi.yaml) e
[contracts/errors.md](../001-bitcoin-investment-platform/contracts/errors.md) da 001; o modelo em
memória, em [data-model.md](./data-model.md); as decisões, em [research.md](./research.md).

## 1. Pré-requisitos (macOS)

| Ferramenta | Versão | Para quê |
|---|---|---|
| macOS | 15.6 ou superior (verificado em 15.8.1, Intel) | exigência do Xcode 26.x |
| Xcode | 26.3 (última linha que instala em macOS 15; 26.4+ exige macOS 26) | compilar, assinar e rodar o app; simulador iOS 26.3; Accessibility Inspector |
| Apple ID | gratuito, adicionado em Xcode → Settings → Accounts | assinatura com **Personal Team** (sem Apple Developer Program) |
| Docker Desktop | recente, com Compose v2 | subir a API da 001 |
| JDK | 21 ou superior instalado (o Gradle provisiona o JDK 25 do toolchain pelo foojay) | rodar o Gradle fora e dentro do Xcode |
| Git, curl, jq | — | comandos deste guia |

Verificações rápidas:

```bash
xcodebuild -version                       # Xcode 26.3
xcrun simctl list runtimes | grep iOS     # iOS 26.3 instalado
uname -m                                  # x86_64 (Intel) → só aparelho; arm64 → simulador e aparelho
/usr/libexec/java_home -V                 # pelo menos um JDK 21+
```

> **Alvos Kotlin/Native**: `iosArm64` (aparelho) e `iosSimulatorArm64` (simulador em Apple Silicon).
> Não há `iosX64`. Os testes nativos (`iosSimulatorArm64Test`) e os testes de UI Compose rodam apenas
> em Apple Silicon e no CI; em Mac Intel, os testes de `commonTest` continuam rodando em
> `wasmJsNodeTest` (`./gradlew check`), e o framework do aparelho compila normalmente
> (`linkDebugFrameworkIosArm64`).

## 2. Subir a API (001)

Na raiz do repositório, com o `.env` preenchido como no [README](../../README.md):

```bash
docker compose up --build -d --wait
docker compose ps                                    # tudo "healthy"
curl -fsS http://localhost:8080/api/health           # 200
```

Para desenvolver sem a fonte real de cotação: `QUOTE_SOURCE_BASE_URL=http://quote-stub:8080 docker compose up -d --wait`.

## 3. Endereço da API para o aplicativo

O endereço é configuração de desenvolvimento, lida de `Info.plist` (chave `ApiBaseUrl`) a partir
do build setting `API_BASE_URL` (research.md R-10). Não há tela de configuração.

| Destino | Valor de `API_BASE_URL` | Onde |
|---|---|---|
| Simulador | `http://localhost:8080/api/v1` (padrão de `Configuration/Debug.xcconfig`) | nada a fazer |
| Aparelho | `http://<IP-do-Mac>:8080/api/v1` | `frontend/iosApp/Configuration/Local.xcconfig` (não versionado) |

```bash
ipconfig getifaddr en0                                                  # IP do Mac na rede Wi-Fi
cd frontend/iosApp/Configuration && cp Local.xcconfig.example Local.xcconfig
# edite Local.xcconfig: API_BASE_URL = http:/$()/192.168.0.10:8080/api/v1  (o "$()" impede que "//" vire comentário)
```

O Mac e o aparelho precisam estar na mesma rede, e o firewall do macOS deve permitir a porta 8080.
A exceção de ATS para `http://` (`NSAllowsLocalNetworking`) existe apenas na configuração Debug.
No aparelho, a primeira conexão ao IP da rede local dispara o aviso do sistema de "rede local";
aceite (o simulador não mostra esse aviso).

## 4. Abrir no Xcode e rodar no simulador (Mac Apple Silicon ou CI)

> Em Mac Intel, pule para a seção 5: o destino de simulador não compila (não existe framework
> `iosX64`). Abrir o projeto e configurar a assinatura (passo 1) vale para os dois casos.

```bash
open frontend/iosApp/iosApp.xcodeproj
```

1. Em Signing & Capabilities do target `iosApp`, marque **Automatically manage signing** e escolha
   o seu **Personal Team**. O bundle identifier precisa ser único por desenvolvedor: ajuste
   `BUNDLE_ID` em `Local.xcconfig` (por exemplo `com.bitcoins.ios.seunome`).
2. Escolha um simulador (por exemplo **iPhone 17** ou **iPad Pro 11-inch (M5)**) e **Run** (⌘R).
   A fase "Compile Kotlin Framework" chama `./gradlew :ios-app:embedAndSignAppleFrameworkForXcode`
   no build `frontend/`; a primeira execução baixa o Kotlin/Native e demora alguns minutos.

Linha de comando equivalente:

```bash
cd frontend/iosApp
xcodebuild -project iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination 'platform=iOS Simulator,name=iPhone 17' build
xcrun simctl boot "iPhone 17" 2>/dev/null; open -a Simulator
xcrun simctl install booted "$(xcodebuild -project iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination 'platform=iOS Simulator,name=iPhone 17' -showBuildSettings | awk '/ BUILT_PRODUCTS_DIR/ {print $3}')/iosApp.app"
xcrun simctl launch booted "$(defaults read "$PWD/iosApp/Info.plist" CFBundleIdentifier 2>/dev/null || echo com.bitcoins.ios)"
```

Esperado: a tela de login em português, sem nenhum dado de cliente, com acesso ao cadastro (US1,
cenário 1).

Se o Xcode não encontrar o `java`: o script de build usa `JAVA_HOME` quando definido e, senão,
`/usr/libexec/java_home`. Garanta um JDK 21+ instalado (seção 1).

## 5. Rodar no aparelho (FR-028)

1. No iPhone ou iPad: Ajustes → Privacidade e Segurança → **Modo Desenvolvedor** → ativar e reiniciar
   (iOS 16+; exigido pelo Xcode para instalar builds de desenvolvimento).
2. Conecte por cabo (ou habilite "Connect via network" em Devices and Simulators), selecione o
   aparelho como destino e **Run**.
3. Na primeira instalação: Ajustes → Geral → VPN e Gerenciamento de Dispositivo → confie no
   desenvolvedor (seu Apple ID).
4. Confirme o endereço da API da seção 3 (IP do Mac).

Limites do time pessoal gratuito: perfis de provisionamento expiram em **7 dias** (basta rodar de
novo pelo Xcode), até **3 aplicativos** por aparelho e até **3 aparelhos**; sem push, iCloud,
TestFlight ou App Store (fora de escopo, FR-027 e FR-028).

Linha de comando (aparelho conectado, `UDID` em `xcrun xctrace list devices`):

```bash
xcodebuild -project iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination "platform=iOS,id=<UDID>" -allowProvisioningUpdates build
xcrun devicectl device install app --device <UDID> <caminho>/iosApp.app
```

## 6. Testes e lint (Constitution IV)

Todos os comandos abaixo rodam dentro de `frontend/` (os ViewModels e o cliente HTTP têm os testes em
`commonTest`, que agora rodam também no alvo iOS). O simulador usado pelos testes nativos é
configurável: `-PiosSimulatorDevice="iPhone 17"` (padrão do build).

Em qualquer Mac (e em Linux, para a parte web):

```bash
cd frontend
./gradlew ktlintCheck detekt                                     # lint de todos os módulos, inclusive ios-ui e ios-app
./gradlew check                                                  # commonTest de data e state em wasmJsNodeTest; web continua passando
./gradlew :ios-app:linkDebugFrameworkIosArm64                    # o framework do aparelho compila (também em Mac Intel)
(cd ../shared && ./gradlew check)                                # /shared com os alvos iOS declarados
```

Só em Mac Apple Silicon e no CI (job `ios`, research.md R-12):

```bash
./gradlew :data:iosSimulatorArm64Test :state:iosSimulatorArm64Test   # cliente HTTP (ktor-client-mock) e ViewModels no Kotlin/Native
./gradlew :core:iosSimulatorArm64Test                                # contraste dos dois esquemas (SC-008) e valores falados
./gradlew :ios-ui:iosSimulatorArm64Test                              # testes de UI Compose no simulador (SC-001, FR-026a)
./gradlew :ios-app:linkDebugFrameworkIosSimulatorArm64               # o framework do simulador compila
(cd ../shared && ./gradlew iosSimulatorArm64Test)                    # fuso America/Sao_Paulo no Kotlin/Native (FR-004)
```

Esperado: tudo verde. `./gradlew check` em Linux ignora os alvos iOS (Kotlin/Native só os compila
em macOS). Em Mac Intel, a tarefa `iosSimulatorArm64Test` falha ao iniciar o simulador arm64; não a
execute localmente, confie no CI.

## 7. Validação pelas telas (SC-001 a SC-005, SC-009)

Com a API no ar e o app no simulador, em menos de 10 minutos (SC-001):

1. **Cadastro e login automático** (US1): Cadastre-se → nome, email, senha → Criar conta. Esperado:
   abre a aba **Início** sem pedir credenciais; saldo `R$ 0,00`, cotação com os dois preços e
   `dd/MM/yyyy HH:mm`, volume do dia; barra com Início, Posição, Extrato e Cotações. Tempo até a tela
   inicial com saldo e cotação < 3 s (SC-002). Medido em T063 (26 logins no iPhone, p95 531 ms) com
   marcações temporárias no console, retiradas depois (T120); para medir de novo, cronometre do toque
   em Entrar até saldo e cotação visíveis.
2. **Depósito** (US2): Início → Depositar → digite `1000` → o campo mostra `1.000,00` → Avançar →
   folha "Depositar R$ 1.000,00" → Cancelar (nada é enviado) → Avançar → **Confirmar**. Esperado:
   depósito efetivado, novo saldo; Mailpit (http://localhost:8025) recebeu o email.
3. **Compra** (US2): Início → Comprar → `500` → Confirmar. Esperado: valor investido, quantidade em
   `0,00000000 BTC`, cotação usada. Recusas (US2, cenário 4): compre `100000` com saldo menor →
   mensagem "Saldo insuficiente para esta compra." igual à de errors.md (SC-003).
4. **Posição e venda** (US3): aba Posição → lista com data, investido, preço de compra, variação com
   sinal (`+`/`−`, não só cor) e valor bruto; puxe para baixo para atualizar → Vender → `100` →
   Confirmar. Esperado: quantidade vendida, valor resgatado, saldo e posição atualizados.
5. **Extrato e histórico** (US4): aba Extrato → filtro pelo seletor de datas → período invertido é
   recusado com "A data inicial não pode ser posterior à data final." **sem** chamada à API (confira
   em `docker compose logs backend` que nenhum `GET /statement` ocorreu); role até o fim → próxima
   página. Aba Cotações → gráfico com os dois preços e a lista equivalente.
6. **Bloqueio de saída** (FR-026a) e **resposta perdida** (SC-005): no simulador, pause a API
   (`docker compose pause backend`) e confirme um depósito. Esperado: indicador de envio; voltar, gesto
   e abas desabilitados até o tempo de espera (15 s); depois, "a operação pode ter sido efetivada" com
   **Tentar de novo**. `docker compose unpause backend` → Tentar de novo → o resultado da primeira
   execução; saldo mudou uma vez; o extrato tem uma única movimentação.
7. **Sem rede** (US5, SC-004, SC-009): Simulador → Settings do simulador não desliga a rede; use o
   Mac: desligue o Wi-Fi (ou `networksetup -setairportpower en0 off`). Esperado: cada tela já visitada
   mostra os últimos valores com "possivelmente defasado, obtido em …"; uma tela nunca aberta mostra
   "não há dados disponíveis sem rede"; Depositar/Comprar/Vender são recusados **antes** da folha, com
   "esta operação exige rede" (nenhuma linha nova em `docker compose logs backend`). Ligue a rede →
   a tela em uso atualiza sozinha e volta a permitir operações.
8. **Plataforma indisponível** (US5, cenário 5, FR-024): com rede, `docker compose stop nginx`.
   Esperado: a causa diz "plataforma indisponível" (não "sem rede") e as consultas ficam em modo
   somente leitura. `docker compose start nginx` para seguir.
9. **Expiração local** (FR-017b): no simulador, ajuste o relógio do Mac para 2 h à frente (ou use um
   token já vencido) e volte ao app do segundo plano. Esperado: "sessão expirou" e tela de login, sem
   chamada à API. Restaure o relógio.
10. **Sair** (US1, cenário 6) e troca de cliente (US5, cenário 6): Sair → login de outra conta.
    Esperado: nenhum valor da conta anterior, nem como "defasado".

## 8. Inspeção do contêiner do app após sair (SC-006)

Com o app aberto no simulador, após executar o passo 10 (Sair) e também após encerrar o app:

> **No aparelho (Mac Intel)**: Xcode → Window → Devices and Simulators → selecione o aparelho e o
> app `Bitcoins` → ⚙ → **Download Container…**. Clique com o botão direito no `.xcappdata` baixado →
> Show Package Contents → `AppData/` tem a mesma estrutura de `$APP_DATA` abaixo; aplique os mesmos
> `find` e `grep` nessa pasta. O `defaults` do app aparece em `AppData/Library/Preferences/`.

```bash
BUNDLE_ID=com.bitcoins.ios          # o seu BUNDLE_ID
APP_DATA=$(xcrun simctl get_app_container booted "$BUNDLE_ID" data)
find "$APP_DATA" -type f -newer /tmp -print 2>/dev/null; find "$APP_DATA" -type f | head -50
xcrun simctl spawn booted defaults read "$BUNDLE_ID" 2>&1      # esperado: "does not exist"
grep -rIl --exclude-dir=SplashBoard -e "accessToken" -e "customerName" -e "balance" "$APP_DATA" ; echo "grep saiu com $? (1 = nada encontrado)"
```

Esperado: nenhum arquivo em `Documents/`, `Library/Preferences/` ou `Library/Caches/` com dados do
cliente; em particular **nenhum `Cache.db`** do `NSURLSession` (o motor Darwin é configurado sem cache,
cookies ou credenciais em disco, research.md R-13), e nenhum `defaults`. As capturas do seletor de
aplicativos (`Library/SplashBoard/Snapshots`) mostram a cobertura com a marca, não dados (R-14):
abra o seletor de apps no simulador (⌘⇧H duas vezes) e confira visualmente.

## 9. Acessibilidade e contraste (SC-007, SC-008)

Procedimento manual reproduzível, nos dois modos (claro e escuro) e nos dois aparelhos (iPhone 17
e iPad Pro 11-inch), retrato e paisagem:

1. **Modo escuro**: Simulador → Features → Toggle Appearance (⌘⇧A). Esperado: todas as telas trocam
   sem perder estado (FR-009, FR-012).
2. **Maior tamanho de fonte**: Settings do simulador → Accessibility → Display & Text Size → Larger
   Text → maior valor (ou Xcode → Open Developer Tool → **Accessibility Inspector** → Settings →
   Dynamic Type no máximo). Esperado: `R$ 10.000.000,00` e `0,00000001 BTC` inteiros, sem corte;
   todos os botões acionáveis (SC-007).
3. **VoiceOver** (SC-007): no Accessibility Inspector, alvo = simulador, aba **Inspection**: percorra
   cada tela. Esperado: saldo lido como "saldo, mil duzentos e trinta e quatro reais e cinquenta e
   seis centavos" (não dígitos soltos); percentuais com "por cento" e sinal; datas como "7 de dezembro
   de 2026 às 14 horas e 30 minutos"; avisos de defasagem e erros anunciados ao surgir; cada
   controle com nome e papel; gráfico com resumo falado e lista equivalente ponto a ponto. Em
   aparelho real: Ajustes → Acessibilidade → VoiceOver e complete o fluxo da seção 7 só com o leitor.
   Repita com o aparelho em inglês (Ajustes → Geral → Idioma e Região → English, `en-US`). Esperado:
   na folha de confirmação e no seletor de período do extrato, tudo anunciado em português (véu sem
   descrição; "Mês anterior", "Próximo mês", "Ano anterior", "Próximo ano"; "9 de dezembro de 2026,
   hoje"); nenhum "Close sheet", "Change to next month" ou "Today" (FR-004; research.md R-06, T119).
4. **Auditoria automática**: Accessibility Inspector → aba **Audit** → Run Audit em cada tela.
   Esperado: nenhum aviso de "element has no description", "hit area too small" ou "insufficient
   contrast" (a auditoria mede contraste de texto).
5. **Contraste medido** (SC-008): além da auditoria, o teste `ContrastTest` de `core` (`:core:iosSimulatorArm64Test` no CI) calcula a razão WCAG
   de cada par texto/fundo e ícone/fundo dos dois esquemas (4,5:1 e 3:1). Para uma medição visual de
   um caso específico: Digital Color Meter (em Aplicativos → Utilitários) nas duas cores e a fórmula de
   contraste em https://www.w3.org/WAI/GL/wiki/Contrast_ratio, ou o Color Contrast Calculator do
   Accessibility Inspector (Window → Show Color Contrast Calculator).
6. **iPad**: no iPad Pro, retrato e paisagem. Esperado: barra lateral de navegação (não barra
   inferior) e, em Posição e Extrato, lista e detalhe lado a lado (FR-007).

## 10. Antes de abrir o PR

```bash
.github/scripts/check-version-alignment.sh          # Kotlin e kotlinx.serialization iguais nos três builds
(cd frontend && ./gradlew ktlintCheck detekt check)  # web
(cd frontend && ./gradlew :ios-app:linkDebugFrameworkIosArm64)   # iOS: framework do aparelho (qualquer Mac)
# Em Apple Silicon, também:
# (cd frontend && ./gradlew :data:iosSimulatorArm64Test :state:iosSimulatorArm64Test :core:iosSimulatorArm64Test :ios-ui:iosSimulatorArm64Test)
# Em Mac Intel, esses testes rodam no job `ios` do CI ao abrir o PR.
```

Não versione `Local.xcconfig`, `*.xcuserstate`, `xcuserdata/` nem `DerivedData/`.
