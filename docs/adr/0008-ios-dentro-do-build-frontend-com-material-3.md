# 0008. Aplicativo iOS dentro do build `frontend`, em Material 3 sem biblioteca de estilo iOS

- **Status**: Aceita
- **Data**: 2026-12-08
- **Referências**: specs/002-ios-app/plan.md, "Structure Decision" e Complexity Tracking;
  specs/002-ios-app/research.md R-01, R-04, R-05, R-12 e R-15; ADR 0002

## Contexto

A spec 002 leva ao iPhone e ao iPad as funcionalidades da web, consumindo a mesma API da 001 sem
alterar o contrato. O monorepo tem três builds Gradle autônomos (ADR 0002): `backend`, `frontend`
(Compose Multiplatform para Web) e `shared`. Os módulos `core`, `data` e `state` do `frontend`
já mantêm o código em `commonMain` justamente para não impedir outros alvos. A spec exige que o
aplicativo siga os padrões de navegação e gestos da plataforma (FR-006) e proíbe reproduzir o layout
das telas web, mas não exige a aparência nativa de iOS; exige acessibilidade completa (FR-012 a
FR-015) e contraste medível (SC-008) nos modos claro e escuro.

## Decisão

1. **O iOS vive dentro do build `frontend`**, não num quarto build. Os módulos `core`, `data` e
   `state` ganham os alvos `iosArm64` e `iosSimulatorArm64`; `/shared` ganha os mesmos alvos. Não há
   `iosX64`: o Compose Multiplatform removeu os alvos Apple x86_64 na 1.11.0, e a 1.13.0 (e as
   bibliotecas `lifecycle`, `navigation` e `ui-test` correspondentes) não os publica. Dois módulos novos, só iOS:
   `ios-ui` (telas) e `ios-app` (ponto de entrada, framework estático `BitcoinsApp`, composição manual
   e adaptadores de plataforma). O projeto Xcode fica em `frontend/iosApp` e consome o framework por
   integração direta (`embedAndSignAppleFrameworkForXcode`). Os módulos web `ui` e `app` continuam só
   `wasmJs`; `ios-ui` e `ios-app` são só iOS.
2. **Toda a interface em Material 3** (`org.jetbrains.compose.material3`) com a suíte de navegação
   adaptativa do Material 3 (`material3-adaptive-navigation-suite`, mesma versão do `material3`) para
   as abas (barra inferior no iPhone, barra lateral no iPad) e um layout próprio de duas colunas para
   lista e detalhe no iPad (sem os artefatos alpha `adaptive-layout`/`adaptive-navigation`),
   **sem biblioteca Cupertino nem imitação visual do iOS**. A experiência da plataforma vem dos
   padrões, não da aparência: pilha hierárquica com gesto de voltar por deslize (Navigation Compose),
   puxar para atualizar, teclado decimal do sistema, folha modal de confirmação, diálogos e seletor de
   datas do Material 3.

## Consequências

- Um só catálogo de versões e uma só configuração de lint para web e iOS; as versões de Compose,
  Ktor, lifecycle e navigation não podem divergir entre as duas plataformas.
- `./gradlew check` do `frontend` em Linux ignora os alvos iOS (`kotlin.native.ignoreDisabledTargets`);
  a verificação iOS roda em macOS, num job `macos-latest` (Apple Silicon) do CI.
- **A máquina de desenvolvimento atual é um Mac Intel**, cujo simulador exigiria `iosX64`. Nela o
  aplicativo roda apenas no aparelho físico (previsto em FR-028) e o framework `iosArm64` compila
  normalmente; simulador, testes nativos `iosSimulatorArm64Test` e testes de UI Compose dependem do
  CI ou de um Mac Apple Silicon. Os testes de `commonTest` continuam rodando localmente em
  `wasmJsNodeTest`.
- Mudanças em `core`, `data` e `state` passam a afetar a web e o iOS no mesmo commit; os testes de
  `commonTest` rodam nos dois alvos (`wasmJsNodeTest` e `iosSimulatorArm64Test`).
- O tema (claro e escuro), os componentes comuns e o gráfico de cotações ficam em `core` e são
  compartilhados; o que é layout web permanece em `ui` e não é reaproveitado.
- Uma biblioteca de estilo iOS poderia ser adotada depois sem tocar em `state` e `data`; hoje seria
  uma dependência a mais (Constitution V) para um requisito que a spec não faz.

## Alternativas consideradas

- **Quarto build `ios/`**: precisaria consumir `core`, `data` e `state` por composite build de
  outro build, duplicaria catálogo e lint e incluiria `/shared` duas vezes; não dá nenhuma
  independência real, porque esses módulos são compartilhados por definição.
- **Biblioteca de componentes estilo iOS (Cupertino) sobre Compose Multiplatform**: aparência
  nativa, mas dependência adicional fora do Material 3 já adotado, cobertura de acessibilidade a
  verificar e paridade visual que a spec não pede.
- **SwiftUI consumindo só `state` e `data`**: duas implementações de interface para manter (web e
  iOS) em linguagens diferentes, contra o reaproveitamento pedido pela spec e pelo plano.
