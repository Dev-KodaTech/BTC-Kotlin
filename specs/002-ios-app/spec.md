# Feature Specification: Aplicativo iOS da Plataforma Bitcoins

**Feature Branch**: `002-ios-app`

**Created**: 2026-12-08

**Status**: Draft

**Input**: User description: "Aplicativo iOS da plataforma Bitcoins para iPhone e iPad, consumidor da API já existente especificada em specs/001-bitcoin-investment-platform. A spec.md e o contracts/openapi.yaml da 001 são a fonte autoritativa das regras de negócio, dos erros e do contrato da API; esta spec descreve apenas o que o aplicativo iOS faz e o que é diferente da web, sem repetir regras já definidas na 001 e sem alterar o contrato. Nome curto sugerido: ios-app."

## Visão Geral

O aplicativo iOS leva ao iPhone e ao iPad todas as funcionalidades que o cliente da plataforma Bitcoins já tem na web (FR-053 da 001): cadastro, login, tela inicial com saldo, cotação atual e volume do dia, depósito, compra, posição, venda, extrato com filtro de período e histórico de cotações das últimas 24 horas. Ele é apenas um consumidor da API existente; nenhuma regra de negócio, cálculo, mensagem de erro, formato ou contrato muda.

A diferença em relação à web está na experiência: o aplicativo segue os padrões de navegação, gestos e componentes que o usuário de iPhone e iPad espera, adapta-se a tamanhos de tela e orientações, respeita as preferências de aparência e acessibilidade do sistema e continua útil, em modo somente leitura, quando o aparelho está sem rede.

**Relação com a spec 001** (`specs/001-bitcoin-investment-platform`):

- A `spec.md` da 001 é a fonte autoritativa de todas as regras de negócio, validações, cálculos, arredondamentos, mensagens e causas de erro (FR-051), idempotência (FR-055), fuso horário (FR-048) e formatos de apresentação (FR-054).
- O `contracts/openapi.yaml` e o `contracts/errors.md` da 001 são a fonte autoritativa do contrato da API e dos códigos de erro. Esta funcionalidade MUST NOT alterar esse contrato.
- Esta spec descreve apenas o comportamento do aplicativo iOS e o que nele é diferente da web. Onde ela se cala, vale a 001.

**Atores**:

- **Cliente**: a mesma pessoa cadastrada da 001, usando a plataforma por um iPhone ou iPad.
- **Aplicativo**: o software instalado no aparelho, que coleta as entradas do cliente, envia os pedidos à API e apresenta os resultados.
- **Sistema**: a plataforma da 001 (API, coleta de cotações, envio de emails), inalterada.

**Vocabulário**: o aplicativo usa exatamente os termos da web e da 001: saldo, cotação, preço de compra, preço de venda, investimento, posição, movimentação, depósito, compra, resgate, reinvestimento, extrato, volume do dia e histórico de cotações.

## Clarifications

### Session 2026-12-08

- Q: Enquanto a sessão está ativa, onde a cópia local dos últimos valores usada no modo somente leitura deve ficar: apenas em memória ou gravada no armazenamento do aparelho? (FR-020, FR-022) → A: Apenas em memória (opção A): o modo somente leitura vale só enquanto o aplicativo estiver aberto na mesma sessão; encerrar o aplicativo descarta tudo.
- Q: Como o aplicativo deve detectar que a sessão de 2 horas expirou: só quando a API recusar uma chamada como não autenticado, ou também pelo próprio relógio, ao chegar o instante de expiração informado no login? (FR-017) → A: Pela API e pelo instante informado no login (opção B): ao chegar esse instante, o aplicativo encerra a sessão, descarta o cache e leva ao login, mesmo sem rede ou em segundo plano; uma recusa da API por não autenticado antes disso também encerra. Sem aviso prévio.
- Q: Enquanto a tela inicial está visível, a cotação atual deve ser atualizada sozinha em intervalo fixo, ou apenas quando o cliente abre a tela, puxa para atualizar ou volta do segundo plano? (US1) → A: Somente sob demanda (opção A): ao abrir a tela inicial, ao puxar para atualizar e ao voltar do segundo plano. Nenhuma atualização automática periódica.
- Q: Enquanto um depósito, compra ou venda está em envio e ainda sem resposta, o cliente pode sair da tela da operação, ou o aplicativo deve impedir a saída até receber a resposta ou esgotar o tempo de espera? (FR-025, FR-026) → A: Saída bloqueada durante o envio (opção B): voltar, gesto de voltar e troca de aba ficam desabilitados, com indicador visível, até chegar a resposta ou esgotar o tempo de espera; depois o cliente vê resultado, recusa ou a opção de tentar de novo com a mesma chave, e só então pode sair.
- Q: Como o aplicativo deve organizar as áreas principais na barra de abas, e de onde o cliente inicia depósito, compra e venda? (FR-006) → A: Quatro abas (opção A): Início (saldo, cotação, volume do dia, ações Depositar e Comprar, e Sair), Posição (lista de investimentos e ação Vender), Extrato e Cotações (histórico de 24 horas).
- Q: Antes de enviar um depósito, uma compra ou uma venda, o aplicativo deve mostrar um passo de confirmação com o valor digitado, ou enviar o pedido no mesmo toque em que o cliente conclui a digitação? (US2, US3) → A: Confirmação para as três operações (opção A): após digitar o valor, o cliente vê uma folha com o tipo da operação e o valor; só o toque em Confirmar gera a chave de idempotência e envia o pedido.
- Q: Depois que o cadastro é concluído com sucesso, o aplicativo deve entrar automaticamente com as credenciais recém-informadas ou levar o cliente à tela de login? (US1) → A: Login automático (opção A): após o cadastro, o aplicativo faz o login com as mesmas credenciais e abre a aba Início; se esse login falhar, mostra a tela de login com o email preenchido e a senha vazia.
- Q: Qual razão mínima de contraste entre texto e fundo o aplicativo deve garantir em modo claro e escuro, para que o critério de acessibilidade seja medível? (FR-012, SC-008) → A: 4,5:1 para texto normal e 3:1 para texto grande, ícones e linhas do gráfico (opção A, nível AA).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Entrar e ver a tela inicial no aparelho (Priority: P1)

O cliente abre o aplicativo no iPhone ou iPad, cria sua conta ou entra com email e senha, e vê a tela inicial com saldo, cotação atual (preço de compra, preço de venda, data e hora) e volume do dia. Quando a sessão de 2 horas expira, o aplicativo informa que a sessão expirou e leva ao login. Ao sair, nenhum dado do cliente permanece no aparelho.

**Why this priority**: sem acesso não existe nenhuma outra funcionalidade; a tela inicial é o ponto de partida de tudo e o primeiro lugar em que a paridade com a web e a adequação à plataforma se tornam visíveis.

**Independent Test**: pode ser testada por completo instalando o aplicativo em um simulador, cadastrando um cliente novo, entrando, verificando saldo, cotação e volume na tela inicial, provocando a expiração do token e saindo; entrega acesso à plataforma pelo aparelho.

**Acceptance Scenarios**:

1. **Given** o aplicativo instalado e nenhuma sessão ativa, **When** o cliente o abre, **Then** vê a tela de login com acesso visível ao cadastro, sem nenhuma informação de cliente anterior.
2. **Given** a tela de cadastro, **When** o cliente informa nome, email e senha válidos, **Then** a conta é criada conforme a 001, o aplicativo entra automaticamente com essas credenciais e abre a aba Início, sem pedir que o cliente as digite de novo.
2a. **Given** a conta recém-criada e o login automático recusado ou sem resposta (por exemplo, rede caiu logo após o cadastro), **When** a recusa ou a falta de resposta ocorre, **Then** o aplicativo mostra a tela de login com o email preenchido e a senha vazia, informando a causa; nenhuma credencial fica guardada.
3. **Given** a tela de cadastro ou de login, **When** o cliente envia dados inválidos ou recusados pela API (email já em uso, credenciais inválidas, acesso temporariamente bloqueado, campo fora da política), **Then** o aplicativo mostra a mesma causa definida na 001, junto ao campo quando o erro for de campo, e o cliente pode corrigir sem perder o que já digitou nos demais campos.
4. **Given** credenciais corretas e rede normal, **When** o cliente entra, **Then** em menos de 3 segundos vê a aba Início com saldo, cotação atual (os dois preços com data e hora) e volume do dia (bitcoin comprado e vendido), nos formatos da 001 (`R$ 1.234,56`, `0,00100000 BTC`, `dd/MM/yyyy HH:mm`), e a barra com as abas Início, Posição, Extrato e Cotações.
5. **Given** o cliente autenticado em qualquer tela, **When** o token de 2 horas expira e ele tenta qualquer ação que dependa da API, **Then** o aplicativo informa que a sessão expirou, leva ao login e não tenta renovar o token.
5a. **Given** o cliente autenticado, sem rede ou com o aplicativo em segundo plano, **When** o relógio do aparelho atinge o instante de expiração informado no login, **Then** ao voltar à tela o aplicativo informa que a sessão expirou, descarta a cópia local e leva ao login, sem precisar de nenhuma chamada à API.
6. **Given** o cliente autenticado, **When** escolhe sair, **Then** volta à tela de login e nenhum dado do cliente (token, saldo, cotação, posição, extrato, histórico, nome, email) permanece no aparelho.
7. **Given** o aplicativo fechado e reaberto, **When** o cliente o abre de novo, **Then** precisa entrar novamente; nenhuma credencial foi guardada.
8. **Given** o cliente parado na tela inicial com rede, **When** puxa a tela para baixo ou volta do segundo plano, **Then** saldo, cotação e volume do dia são atualizados; enquanto ele apenas observa a tela, nenhuma atualização automática ocorre e a data e hora da cotação mostram quando ela foi obtida.

---

### User Story 2 - Depositar e comprar pelo aparelho (Priority: P1)

O cliente deposita um valor em reais e, em seguida, compra bitcoin informando um valor em reais, tudo pelo aparelho. Cada operação exige rede, mostra o resultado (ou a causa da recusa) exatamente como define a 001 e atualiza saldo e extrato. Se a resposta de uma operação não chegar, o cliente pode tentar de novo e o aplicativo reenvia o mesmo pedido com a mesma chave de idempotência.

**Why this priority**: depósito e compra formam, junto com o acesso, o ciclo mínimo que já entrega um investimento verificável no extrato e por email.

**Independent Test**: pode ser testada com um cliente novo depositando valores válidos e inválidos, comprando com saldo suficiente e insuficiente, interrompendo a rede após o envio e repetindo o pedido; verificando saldo, posição, extrato e que a API recebeu uma única operação por intenção.

**Acceptance Scenarios**:

1. **Given** o cliente autenticado na aba Início com rede, **When** toca em Depositar, informa um valor válido e confirma, **Then** o aplicativo mostra o depósito efetivado e o novo saldo, e a movimentação aparece no extrato; a notificação segue sendo apenas por email, conforme a 001.
2. **Given** o cliente na tela de depósito ou de compra, **When** digita o valor, **Then** o aplicativo oferece um teclado adequado a valores em reais e apresenta o valor no formato brasileiro conforme é digitado.
2a. **Given** o cliente digitou um valor de depósito ou compra, **When** avança, **Then** vê uma folha de confirmação com o tipo da operação e o valor (por exemplo, "Depositar R$ 1.000,00"); Cancelar volta à digitação sem nenhum envio, e Confirmar é o único toque que gera a chave de idempotência e envia o pedido.
3. **Given** o cliente autenticado na aba Início com rede e saldo conhecido, **When** toca em Comprar e compra um valor dentro do saldo, **Then** vê o valor investido, a quantidade de bitcoin adquirida e a cotação usada, e a posição passa a exibir o novo investimento.
4. **Given** uma recusa prevista na 001 (valor inválido, saldo insuficiente, cotação indisponível, valor insuficiente para a menor fração de bitcoin, operação em andamento, chave de operação já usada, acima do teto por operação), **When** a API recusa, **Then** o aplicativo apresenta a causa da 001 de forma identificável, nada muda no saldo e o cliente permanece na tela com o valor digitado para corrigir ou repetir.
5. **Given** um depósito ou compra enviado cuja resposta não chegou (rede caiu ou tempo esgotado), **When** o cliente toca em tentar de novo, **Then** o aplicativo reenvia o pedido com a mesma chave de idempotência e o mesmo valor, e mostra o resultado da primeira execução; o saldo muda uma única vez e o extrato tem uma única movimentação.
6. **Given** uma operação concluída, **When** o cliente inicia uma nova operação (mesmo com o mesmo valor), **Then** o aplicativo gera uma chave de idempotência nova.
7. **Given** o aplicativo em uma tela de depósito ou compra, **When** o cliente gira o aparelho ou o aplicativo vai para segundo plano e volta, **Then** o valor digitado e o estado da operação (em envio, concluída, recusada) são preservados.
8. **Given** um depósito ou compra em envio e ainda sem resposta, **When** o cliente tenta voltar, deslizar para trás ou trocar de aba, **Then** a saída é impedida, um indicador de envio em andamento permanece visível e, assim que chega a resposta ou se esgota o tempo de espera, o cliente vê o resultado, a recusa ou a opção de tentar de novo, e só então consegue sair.

---

### User Story 3 - Acompanhar a posição e vender (Priority: P2)

O cliente vê seus investimentos abertos, cada um com data da compra, valor investido, preço de compra, variação percentual e valor bruto atual, e resgata um valor em reais. Quando a cotação atual não está disponível, a posição é mostrada avaliada com a última cotação conhecida, sinalizada como possivelmente defasada, conforme a 001.

**Why this priority**: fecha o ciclo do investimento; depende de compra e acesso já existirem.

**Independent Test**: pode ser testada com um cliente que tem investimentos conhecidos, verificando a lista, os valores calculados pela API e vendas com liquidação total, parcial e acima da posição.

**Acceptance Scenarios**:

1. **Given** o cliente autenticado com investimentos abertos, **When** abre a posição, **Then** vê a lista na ordem definida pela 001 (do mais antigo para o mais recente), com data da compra, valor investido, preço de compra, variação percentual com sinal e valor bruto atual, nos formatos da 001; variação negativa e positiva são distinguíveis sem depender apenas de cor.
2. **Given** o cliente sem investimentos abertos, **When** abre a posição, **Then** vê indicação clara de que não há investimentos e um caminho direto para comprar.
3. **Given** a API informa que a avaliação usou cotação possivelmente defasada, **When** a posição é exibida, **Then** o aplicativo mostra o aviso e a data e hora da cotação usada, de forma visível e lida pelo leitor de tela.
4. **Given** o cliente autenticado na aba Posição com rede, **When** toca em Vender, informa um valor de resgate dentro do valor da posição e confirma, **Then** vê a quantidade de bitcoin vendida e o valor efetivamente resgatado (que pode ser alguns centavos menor que o pedido, conforme a 001), e saldo, posição e extrato refletem a venda, inclusive o reinvestimento residual quando houver.
5. **Given** uma recusa prevista na 001 para venda (valor acima da posição, cotação indisponível, valor inválido, valor insuficiente para a menor fração, operação em andamento), **When** a API recusa, **Then** o aplicativo apresenta a causa de forma identificável e nada muda.
6. **Given** uma venda enviada cuja resposta não chegou, **When** o cliente tenta de novo, **Then** o aplicativo reenvia com a mesma chave de idempotência e nenhum investimento é liquidado duas vezes.
7. **Given** o cliente na lista da posição, **When** puxa a lista para baixo, **Then** a posição e a cotação são atualizadas.
8. **Given** o cliente digitou um valor de resgate, **When** avança, **Then** vê uma folha de confirmação com "Vender" e o valor pedido; só Confirmar envia o pedido, e Cancelar volta à digitação sem gerar chave.

---

### User Story 4 - Consultar extrato e histórico de cotações (Priority: P2)

O cliente lista suas movimentações com o período padrão da 001 ou um período escolhido por ele, navega pelas páginas e vê o histórico de cotações das últimas 24 horas.

**Why this priority**: é o instrumento de auditoria e de decisão do cliente; depende de haver movimentações e cotações coletadas.

**Independent Test**: pode ser testada com um cliente com movimentações de todos os tipos em datas distintas, aplicando filtros de período, percorrendo as páginas e abrindo o histórico de 24 horas.

**Acceptance Scenarios**:

1. **Given** o cliente autenticado, **When** abre o extrato sem filtro, **Then** vê as movimentações do período padrão da 001, da mais recente para a mais antiga, cada uma com tipo, data e hora e os valores que a 001 define para o seu tipo.
2. **Given** o cliente no extrato, **When** escolhe um período usando o seletor de datas padrão do sistema, **Then** vê exatamente as movimentações desse período; um período com início posterior ao fim é recusado com a causa da 001 antes de qualquer envio.
3. **Given** mais movimentações do que cabem em uma página, **When** o cliente rola até o fim da lista, **Then** a página seguinte é carregada e acrescentada, até acabarem as movimentações, com indicação do total.
4. **Given** o cliente no extrato, **When** toca em uma movimentação, **Then** vê todos os seus dados em detalhe, inclusive o investimento de origem quando aplicável.
5. **Given** o cliente autenticado, **When** abre a aba Cotações, **Then** vê os pontos das últimas 24 horas em gráfico, com os dois preços, e consegue obter data, hora, preço de compra e preço de venda de cada ponto; a mesma informação está disponível em forma de lista para o leitor de tela.
6. **Given** menos de 144 pontos nas últimas 24 horas (coletas que falharam ou sistema recém-iniciado), **When** o histórico é exibido, **Then** os pontos ausentes aparecem como lacunas; nenhum valor é inventado ou repetido.

---

### User Story 5 - Usar sem rede em modo somente leitura (Priority: P2)

Sem rede, o cliente autenticado continua vendo os últimos valores obtidos de saldo, cotação, volume do dia, posição, extrato e histórico, sempre marcados como possivelmente defasados com a data e hora em que foram obtidos. Depósito, compra e venda são recusados antes de qualquer envio, com causa clara.

**Why this priority**: diferencia o aplicativo da web e protege o cliente de operações duplicadas ou perdidas em rede instável; depende de os dados já terem sido vistos uma vez.

**Independent Test**: pode ser testada entrando com rede, visitando as telas, desligando a rede do aparelho e verificando cada tela, cada tentativa de operação e o comportamento quando a rede volta.

**Acceptance Scenarios**:

1. **Given** o cliente autenticado que já viu saldo, cotação, posição, extrato e histórico nesta execução do aplicativo, **When** o aparelho perde a rede, **Then** cada uma dessas telas mostra os últimos valores obtidos com um aviso de que podem estar defasados e a data e hora em que foram obtidos.
1a. **Given** o aparelho sem rede, **When** o cliente encerra e reabre o aplicativo, **Then** vê a tela de login sem nenhum valor anterior; não há modo somente leitura sem sessão.
2. **Given** o aparelho sem rede, **When** o cliente tenta depositar, comprar ou vender, **Then** o aplicativo recusa antes de enviar qualquer pedido, informa que a operação exige rede e nenhuma chave de idempotência é consumida.
3. **Given** o aparelho sem rede e uma tela que o cliente nunca abriu nesta sessão, **When** ele a abre, **Then** vê indicação clara de que não há dados disponíveis sem rede, sem mensagem de erro genérica.
4. **Given** o aparelho sem rede, **When** a rede volta, **Then** o aplicativo atualiza os dados da tela em uso, remove o aviso de defasagem e volta a permitir operações.
5. **Given** o aparelho com rede mas a plataforma inacessível, **When** o cliente consulta ou opera, **Then** o aplicativo distingue "sem rede" de "plataforma indisponível" na causa apresentada, e trata as consultas da mesma forma que sem rede (últimos valores, marcados como defasados).
6. **Given** o cliente sai do aplicativo, **When** outro cliente entra no mesmo aparelho, **Then** nenhum valor em cache do cliente anterior é exibido.

---

### User Story 6 - Usar em iPhone e iPad, em qualquer orientação, com as preferências do sistema (Priority: P2)

Todas as telas funcionam em iPhone e iPad, em retrato e paisagem, adaptando o layout ao tamanho da tela; respeitam modo claro e escuro, o tamanho de fonte escolhido pelo cliente no sistema e são utilizáveis por completo com o leitor de tela.

**Why this priority**: são requisitos obrigatórios da funcionalidade, mas transversais: cada tela das histórias anteriores precisa cumpri-los para ser considerada pronta.

**Independent Test**: pode ser testada percorrendo todas as telas em um iPhone pequeno e em um iPad, nas duas orientações, alternando modo claro e escuro, selecionando o maior tamanho de fonte do sistema e completando o fluxo da SC-001 apenas com o leitor de tela.

**Acceptance Scenarios**:

1. **Given** qualquer tela, **When** exibida em iPhone e em iPad, em retrato e paisagem, **Then** todo o conteúdo é alcançável e legível, sem corte, sobreposição ou necessidade de rolagem horizontal, e o iPad aproveita a tela maior em vez de esticar o layout do iPhone.
2. **Given** qualquer tela, **When** o sistema está em modo escuro, **Then** textos normais têm contraste de pelo menos 4,5:1 e textos grandes, ícones, símbolos de variação e linhas do gráfico pelo menos 3:1; o mesmo em modo claro.
3. **Given** o maior tamanho de fonte do sistema, **When** qualquer tela é exibida, **Then** valores como `R$ 10.000.000,00` e `0,00000001 BTC` aparecem inteiros, sem truncamento, e todos os controles continuam acionáveis.
4. **Given** o leitor de tela ativo, **When** o cliente percorre uma tela, **Then** cada valor é anunciado com significado (por exemplo, "saldo, mil duzentos e trinta e quatro reais e cinquenta e seis centavos", e não dígitos soltos), cada controle tem nome e papel claros, avisos de defasagem e erros são anunciados, e nenhuma informação é transmitida apenas por cor ou posição.
5. **Given** qualquer tela, **When** o cliente usa gestos e navegação padrão da plataforma (voltar deslizando, puxar para atualizar, tocar fora para fechar), **Then** o aplicativo responde como o usuário de iPhone e iPad espera.

---

### Edge Cases

- **Sessão expira durante uma operação em voo**: a API recusa como não autenticado; o aplicativo informa que a sessão expirou, leva ao login e orienta o cliente a conferir o extrato antes de repetir; a chave pendente é descartada.
- **Sessão expira com o aplicativo em segundo plano ou sem rede**: ao voltar ao primeiro plano, o aplicativo compara o relógio com o instante de expiração informado no login; se já passou, informa que a sessão expirou, descarta a cópia local e leva ao login sem chamar a API. Sem sessão nada do cliente é mostrado.
- **Relógio do aparelho errado**: se o relógio estiver adiantado, o aplicativo pode encerrar a sessão antes do prazo real (o cliente entra de novo); se estiver atrasado, a sessão local dura mais, mas a primeira chamada à API é recusada como não autenticado e encerra a sessão. Em nenhum caso o aplicativo renova ou prolonga o token.
- **Rede cai entre o envio e a resposta**: a operação pode ter sido efetivada; o aplicativo informa que a resposta não chegou, mantém o pedido pendente com sua chave e oferece tentar de novo (mesma chave) ou conferir o extrato. Nunca gera chave nova para o mesmo pedido.
- **Cliente tenta sair da tela durante o envio**: a saída é impedida até a resposta ou o tempo de espera (FR-026a). Depois do aviso de resposta não recebida, o cliente pode optar por sair sem tentar de novo; nesse caso o pedido é considerado abandonado, e o aplicativo avisa que a operação pode ter sido efetivada e orienta a conferir saldo e extrato antes de repetir.
- **Aplicativo encerrado pelo sistema com pedido pendente**: ao reabrir, o cliente precisa entrar de novo (nada fica no aparelho) e confere o extrato; a plataforma impede duplicidade apenas se a mesma chave for reenviada, o que não ocorre, portanto o aplicativo não repete o pedido sozinho.
- **Rede volta no meio da digitação de um valor**: o valor digitado é preservado; o aviso de "sem rede" desaparece e a operação passa a ser permitida sem o cliente precisar recomeçar.
- **Rede oscila durante a rolagem do extrato**: páginas já carregadas permanecem; a página seguinte fica marcada como indisponível até a rede voltar.
- **Valores extremos em telas pequenas**: `R$ 10.000.000,00`, variação `−100,00%` e quantidades com 8 casas decimais nunca são truncados ou quebrados no meio dos dígitos; o layout se adapta com quebra de linha antes da unidade, em vez de cortar; a fonte não é reduzida abaixo do tamanho escolhido pelo cliente no sistema (FR-013).
- **Operação em andamento (FR-052 da 001)**: a recusa é mostrada como tal e o cliente pode repetir; a repetição usa a mesma chave, pois é o mesmo pedido.
- **Troca de cliente no mesmo aparelho**: ao sair, todo o cache é apagado; um login de outra conta nunca vê dados do cliente anterior, nem como "possivelmente defasados".
- **Fonte externa de cotação indisponível com rede normal**: o aplicativo apenas reflete o que a API informa (última cotação conhecida sinalizada como defasada, ou "sem cotação disponível"); não há tratamento próprio.
- **Mudança de tamanho de fonte ou de aparência com o aplicativo aberto**: as telas se ajustam imediatamente, sem perder o estado nem exigir reabrir.
- **Leitor de tela e gráfico de 24 horas**: o gráfico tem um resumo falado (primeiro e último ponto, maior e menor preço) e a lista equivalente é a forma de navegar ponto a ponto.
- **Idioma e região do aparelho diferentes de pt-BR**: o aplicativo permanece em português do Brasil, com formato brasileiro de moeda, número e data, independentemente das configurações do sistema.

## Requirements *(mandatory)*

### Functional Requirements

**Paridade com a web e obediência à 001**

- **FR-001**: O aplicativo MUST oferecer todas as funcionalidades do cliente listadas na FR-053 da 001 (cadastro, login, tela inicial com saldo, cotação atual e volume do dia, depósito, compra, posição, venda, extrato com filtro de período e histórico de cotações de 24 horas) e MUST NOT oferecer funcionalidade, tela ou regra que não exista na web.
- **FR-002**: O aplicativo MUST consumir exclusivamente a API definida em `contracts/openapi.yaml` da 001, sem alteração do contrato, e MUST apresentar as regras, cálculos, validações, causas de erro e resultados exatamente como a API os devolve; MUST NOT reimplementar, antecipar ou alterar regras de negócio da 001, exceto as verificações locais explicitamente previstas nesta spec (rede disponível, período com início posterior ao fim, formato do valor digitado).
- **FR-003**: Todo erro previsível listado na FR-051 da 001 MUST ser apresentado no aplicativo com a causa definida na 001, de forma identificável pelo cliente e pelo leitor de tela, junto ao campo quando se referir a um campo.
- **FR-004**: Telas, mensagens e avisos MUST estar em português do Brasil, com os formatos da FR-054 da 001 (`R$ 1.234,56`, `0,00100000 BTC`, `dd/MM/yyyy HH:mm`, fuso America/Sao_Paulo), independentemente do idioma e da região configurados no aparelho. Nenhum outro idioma é oferecido.
- **FR-005**: O aplicativo MUST usar o mesmo vocabulário da web e da 001 (saldo, cotação, preço de compra, preço de venda, investimento, posição, movimentação, depósito, compra, resgate, reinvestimento, extrato, volume do dia, histórico de cotações) em todos os textos visíveis e falados.

**Experiência própria da plataforma iOS**

- **FR-006**: O aplicativo MUST organizar a navegação, os gestos e os componentes segundo os padrões que o usuário de iPhone e iPad espera da plataforma (navegação hierárquica com retorno por gesto, atualização ao puxar a lista, seletores de data e teclados do sistema, folhas e alertas padrão), e MUST NOT reproduzir o layout das telas web.
- **FR-006a**: Após o login, o aplicativo MUST apresentar quatro abas, nesta ordem: **Início** (saldo, cotação atual, volume do dia, ações Depositar e Comprar, e Sair), **Posição** (investimentos abertos e ação Vender), **Extrato** (movimentações com filtro de período) e **Cotações** (histórico das últimas 24 horas). Depósito, compra e venda MUST ser iniciados a partir dessas ações e apresentados como telas próprias dentro da aba de origem; MUST NOT existir outra aba nem outra funcionalidade.
- **FR-007**: O aplicativo MUST funcionar em iPhone e iPad, em retrato e paisagem, adaptando o layout ao tamanho da tela: no iPad, MUST aproveitar a área maior (por exemplo, lista e detalhe lado a lado) em vez de ampliar o layout do iPhone.
- **FR-008**: Entrada de valores em reais MUST usar teclado adequado a números decimais e apresentar o valor no formato brasileiro durante a digitação; o período do extrato MUST ser escolhido com o seletor de datas do sistema.
- **FR-008a**: Depósito, compra e venda MUST ter um passo de confirmação: após o cliente informar o valor, o aplicativo MUST apresentar uma folha com o tipo da operação e o valor no formato brasileiro, com as ações Confirmar e Cancelar. A chave de idempotência MUST ser gerada e o pedido enviado somente no toque em Confirmar; Cancelar MUST voltar à digitação sem gerar chave nem envio. A verificação de rede (FR-021) MUST ocorrer antes de abrir a confirmação.
- **FR-009**: Giro do aparelho, mudança de tamanho de fonte ou de aparência e ida ao segundo plano MUST preservar o estado da tela em uso, incluindo valores digitados e o estado de um pedido em andamento.
- **FR-010**: O extrato MUST carregar as páginas seguintes conforme o cliente rola até o fim da lista, usando a paginação da API, e MUST informar o total de movimentações.
- **FR-011**: O histórico de 24 horas MUST ser apresentado em gráfico com os dois preços e MUST permitir obter data, hora, preço de compra e preço de venda de cada ponto; pontos ausentes MUST aparecer como lacunas.
- **FR-011a**: Saldo, cotação atual e volume do dia na tela inicial MUST ser atualizados ao abrir a tela, ao puxar a tela para baixo e ao voltar do segundo plano; o aplicativo MUST NOT atualizar esses dados automaticamente em intervalo fixo nem em segundo plano.

**Aparência e acessibilidade (obrigatórias em todas as telas)**

- **FR-012**: Todas as telas MUST funcionar em modo claro e escuro, seguindo a preferência do sistema, com razão de contraste mínima de 4,5:1 para texto normal e de 3:1 para texto grande, ícones, símbolos de variação e linhas do gráfico, em ambos os modos.
- **FR-013**: Todas as telas MUST respeitar o tamanho de fonte dinâmico do sistema até o maior tamanho disponível, sem truncar valores nem tornar controles inacionáveis.
- **FR-014**: Todas as telas MUST ser utilizáveis por completo com o leitor de tela do sistema: cada controle com nome e papel, cada valor anunciado com significado (moeda, quantidade de bitcoin, percentual, data e hora), avisos e erros anunciados quando surgem, e nenhuma informação transmitida apenas por cor, ícone ou posição.
- **FR-015**: Variações positivas e negativas, avisos de defasagem e estados de erro MUST ser distinguíveis por texto ou símbolo, além de cor.

**Sessão e dados no aparelho**

- **FR-015a**: Após cadastro concluído com sucesso, o aplicativo MUST efetuar o login automaticamente com as credenciais informadas e abrir a aba Início; se esse login for recusado ou não obtiver resposta, MUST apresentar a tela de login com o email preenchido e a senha vazia, informando a causa. As credenciais usadas no login automático MUST existir apenas em memória e apenas até a resposta.
- **FR-016**: O aplicativo MUST manter a sessão exatamente como a web: o token de 2 horas da 001 é usado até expirar, sem renovação automática e sem refresh token; MUST NOT oferecer desbloqueio por biometria.
- **FR-017**: O aplicativo MUST considerar a sessão expirada em qualquer destes dois eventos, o que ocorrer primeiro: (a) a API recusar uma requisição como não autenticado (token expirado ou inválido); (b) o relógio do aparelho atingir o instante de expiração informado pela API no login, inclusive sem rede ou com o aplicativo em segundo plano (verificado ao voltar ao primeiro plano). Em ambos os casos, MUST informar que a sessão expirou, levar ao login, descartar o token e a cópia local, e deixar de exibir qualquer dado do cliente. MUST NOT exibir aviso prévio de expiração.
- **FR-018**: O aplicativo MUST NOT guardar credenciais (email, senha ou token) no aparelho de forma que sobrevivam ao encerramento do aplicativo; a cada abertura, o cliente entra novamente.
- **FR-019**: Ao sair, o aplicativo MUST apagar todo dado do cliente presente no aparelho (token, nome, email, saldo, cotação, volume, posição, extrato, histórico, pedidos pendentes e qualquer cache), de modo que nada do cliente seja encontrado após a saída e que um login seguinte, de qualquer conta, não veja dados anteriores.
- **FR-020**: Dados vistos durante a sessão MUST ser mantidos apenas em memória, exclusivamente para o modo somente leitura (FR-022) e apenas enquanto a sessão durar; MUST NOT ser gravados no armazenamento do aparelho e MUST ser descartados ao sair (FR-019), ao detectar sessão expirada (FR-017) e ao encerrar o aplicativo.

**Conectividade**

- **FR-021**: Depósito, compra e venda MUST exigir rede disponível; sem rede, o aplicativo MUST recusar a operação antes de qualquer envio, informando que a operação exige rede, sem consumir chave de idempotência e sem gerar pedido à API.
- **FR-022**: Sem rede, o aplicativo MUST funcionar em modo somente leitura: exibe a cópia local da FR-020 (últimos valores obtidos de saldo, cotação, volume do dia, posição, extrato e histórico), cada um marcado como possivelmente defasado com a data e hora em que foi obtido; telas nunca abertas na sessão MUST indicar que não há dados disponíveis sem rede.
- **FR-023**: Ao recuperar a rede, o aplicativo MUST atualizar os dados da tela em uso, remover a marcação de defasagem e voltar a permitir operações.
- **FR-024**: O aplicativo MUST distinguir, na causa apresentada, "sem rede no aparelho" de "plataforma indisponível", tratando as consultas nos dois casos pelo modo somente leitura.
- **FR-025**: Para cada intenção de depósito, compra ou venda, o aplicativo MUST gerar uma chave de idempotência nova e única, conforme a FR-055 da 001; ao repetir um pedido cuja resposta não chegou, MUST reenviar a mesma chave, o mesmo tipo e o mesmo valor; MUST NOT reutilizar uma chave para outra intenção.
- **FR-026**: Quando a resposta de uma operação não chegar, o aplicativo MUST informar que a operação pode ter sido efetivada, oferecer tentar de novo (mesma chave) e conferir o extrato, e MUST NOT repetir o pedido por conta própria.
- **FR-026a**: Enquanto um depósito, compra ou venda estiver em envio e sem resposta, o aplicativo MUST impedir a saída da tela da operação (botão de voltar, gesto de voltar e troca de aba desabilitados) e MUST exibir um indicador de envio em andamento, anunciado pelo leitor de tela; a saída só é liberada após a resposta (sucesso ou recusa) ou após o aviso de resposta não recebida com a opção de tentar de novo.

**Notificações**

- **FR-027**: O aplicativo MUST NOT enviar nem solicitar permissão para notificações push; depósito, compra e venda continuam notificados apenas por email, conforme a 001.

**Distribuição**

- **FR-028**: Nesta versão, o aplicativo MUST ser executável no simulador e em aparelho do próprio desenvolvedor; publicação em loja e distribuição a testadores externos estão fora de escopo.

### Key Entities *(include if feature involves data)*

O aplicativo não possui entidades de negócio próprias; todas são as da 001. Mantém no aparelho apenas estado transitório:

- **Sessão local**: token de acesso e instante de expiração informados pela API no login, mais nome do cliente (saudação) e email (identificação do pedido pendente). Existe apenas em memória durante a sessão; descartada ao sair, ao expirar ou ao encerrar o aplicativo.
- **Cópia local para leitura**: último valor obtido de cada consulta (saldo, cotação, volume do dia, posição, páginas do extrato com seus filtros, histórico de 24 horas), cada um com a data e hora em que foi obtido. Existe apenas em memória, serve apenas ao modo somente leitura, pertence a um único cliente e é descartada junto com a sessão (sair, expiração ou encerramento do aplicativo).
- **Pedido pendente**: intenção de depósito, compra ou venda já enviada e sem resposta: tipo, valor, chave de idempotência e instante do envio. Existe apenas até receber resposta, ser abandonado ou a sessão terminar.
- **Estado de conectividade**: se o aparelho tem rede e se a plataforma respondeu na última tentativa; determina o modo somente leitura e a recusa local de operações.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Um cliente novo completa cadastro, login, depósito, compra, consulta de posição e venda no aparelho em menos de 10 minutos, e todas essas operações aparecem no extrato ao final.
- **SC-002**: Com rede normal, a tela inicial com saldo e cotação aparece em menos de 3 segundos após o login em 95% das tentativas.
- **SC-003**: 100% dos erros previsíveis da FR-051 da 001 aparecem no aplicativo com causa identificável, e as mensagens coincidem com as definidas na 001.
- **SC-004**: 100% das tentativas de depósito, compra e venda sem rede são recusadas antes de qualquer envio: nenhum pedido chega à API e nenhuma chave de idempotência é consumida.
- **SC-005**: Em 100% dos testes de resposta perdida (rede interrompida após o envio) seguidos de nova tentativa, a API recebe a mesma chave e o saldo, a posição e o extrato refletem uma única operação.
- **SC-006**: Após sair, nenhum dado do cliente (token, nome, email, saldo, cotação, posição, extrato, histórico, pedidos pendentes) é encontrado no aparelho, verificado por inspeção do armazenamento do aplicativo em 100% dos casos de teste.
- **SC-007**: Todas as telas são utilizáveis apenas com o leitor de tela e com o maior tamanho de fonte do sistema, em iPhone e iPad, em retrato e paisagem: o fluxo da SC-001 é concluído nessas condições sem ajuda visual, e nenhum valor aparece truncado.
- **SC-008**: Todas as telas são legíveis em modo claro e escuro: 100% dos textos normais têm razão de contraste de pelo menos 4,5:1 e 100% dos textos grandes, ícones, símbolos de variação e linhas do gráfico têm pelo menos 3:1, medidos em ambos os modos.
- **SC-009**: Sem rede, 100% das telas já visitadas na sessão exibem os últimos valores obtidos com a marcação de defasagem e a data e hora de obtenção; 0% exibem erro genérico.

## Assumptions

- **Fonte autoritativa**: a `spec.md`, o `contracts/openapi.yaml` e o `contracts/errors.md` da 001 estão estáveis e completos para todas as funcionalidades do cliente; qualquer lacuna percebida durante o Plan é tratada como alteração da 001, não desta spec.
- **Plataforma em execução local**: nesta versão, a API da 001 roda em ambiente acessível ao simulador e ao aparelho do desenvolvedor; o endereço da plataforma é configuração de desenvolvimento, decidida no Plan, e não é exposto ao cliente como funcionalidade.
- **Sessão expirada e cache**: dados em cache só são exibidos com sessão válida. A expiração da sessão tem, para os dados no aparelho, o mesmo efeito de sair: tudo é descartado. Sem sessão não há modo somente leitura.
- **Cache apenas em memória** (definido em Clarifications): como a sessão não sobrevive ao encerramento do aplicativo, uma cópia em disco nunca seria exibida; manter tudo em memória elimina a camada de armazenamento e torna SC-006 verificável diretamente. O modo somente leitura, portanto, cobre apenas a execução corrente do aplicativo.
- **Detecção de expiração** (definido em Clarifications): o instante de expiração informado pela API no login é gatilho local de encerramento da sessão, necessário porque sem rede não há chamada à API para recusar. A recusa da API por não autenticado continua valendo como referência final quando há rede. Não há aviso prévio ao cliente, para manter paridade com a web e simplicidade.
- **Pedido pendente**: existe apenas em memória, enquanto o cliente permanece na tela da operação. Durante o envio a saída da tela é bloqueada (definido em Clarifications), de modo que o abandono só pode ocorrer por decisão explícita após o aviso de resposta não recebida, ou por encerramento do aplicativo; em ambos os casos o cliente é orientado a conferir o extrato. Persistir pedidos pendentes entre execuções foi descartado pela simplicidade e porque nenhum dado do cliente deve sobreviver ao encerramento.
- **Atualização da tela inicial** (definido em Clarifications): saldo, cotação e volume do dia são atualizados apenas sob demanda, ao abrir a tela, ao puxar para atualizar e ao voltar do segundo plano, em paridade com a web, que carrega a cotação ao abrir a página. Não há temporizador nem atualização periódica; a data e hora da cotação exibida informa ao cliente quão recente ela é.
- **Detecção de rede**: "sem rede" é a condição informada pelo sistema do aparelho; "plataforma indisponível" é rede presente com a plataforma sem responder ou respondendo com erro de servidor. Tempo máximo de espera por resposta é decisão do Plan.
- **Verificações locais**: o aplicativo só verifica localmente o que é necessário para não enviar pedidos inúteis ou impossíveis: rede disponível, campos vazios, formato do valor digitado e período com início posterior ao fim. Todas as demais validações e recusas vêm da API, para que a regra exista em um único lugar.
- **Login automático após cadastro** (definido em Clarifications): o cliente acabou de digitar email e senha; reutilizá-los uma única vez para o login evita atrito e encurta o fluxo de SC-001. A API não muda: são as duas chamadas da 001, cadastro e login, em sequência. Não é uma funcionalidade nova, apenas uma transição de tela.
- **Passo de confirmação** (definido em Clarifications): as três operações têm uma folha de confirmação com tipo e valor. Ela não mostra quantidade de bitcoin estimada nem cotação, porque esses cálculos pertencem à API (FR-002) e só são conhecidos após a execução; o resultado exibido após a resposta traz esses dados.
- **Estrutura de navegação** (definido em Clarifications): quatro abas espelham as quatro consultas da web; as três operações são ações de um toque a partir do contexto que elas alteram (depósito e compra no Início, venda na Posição). No iPad, a forma de apresentar as mesmas quatro áreas (barra de abas ou barra lateral) é decisão de design no Plan, desde que as áreas e as ações sejam as mesmas. O estado vazio da Posição oferece um atalho "Comprar" que leva à aba Início e abre a compra nela (US3, cenário 2); não é uma nova forma de iniciar operação, apenas um caminho direto para a ação já existente.
- **Layout no iPad**: o aproveitamento da tela maior (lista e detalhe lado a lado, mais colunas no histórico) é decisão de design no Plan; a exigência desta spec é que o conteúdo não seja apenas esticado.
- **Leitor de tela e gráfico**: a lista equivalente ao gráfico de 24 horas é a forma de acesso ponto a ponto; o gráfico oferece um resumo falado.
- **Versão mínima do sistema e aparelhos suportados**: decisão do Plan, desde que inclua iPhone e iPad atuais e não exclua recursos de acessibilidade exigidos aqui.
- **Fora de escopo confirmado**: alterações na API, notificações push, refresh token, biometria, publicação em loja, distribuição a testadores externos, qualquer tela ou regra não existente na web, qualquer idioma além do português do Brasil, widgets, extensões, Apple Watch e Mac.
