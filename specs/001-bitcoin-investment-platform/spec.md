# Feature Specification: Plataforma de Investimento em Bitcoin

**Feature Branch**: `001-bitcoin-investment-platform`

**Created**: 2026-12-06

**Status**: Draft

**Input**: User description: "Plataforma de investimento em bitcoin: aplicação multitenant onde cada cliente possui uma conta isolada com saldo em reais, compra e vende bitcoin usando esse saldo e acompanha seus investimentos. A plataforma expõe uma API REST e oferece telas para o cliente usar todas as funcionalidades. Não há movimentação financeira real: depósitos são apenas lançamentos de saldo na plataforma."

## Visão Geral

A plataforma permite que um cliente simule investimentos em bitcoin de forma transparente e auditável: ele deposita um saldo em reais (lançamento contábil, sem movimentação financeira real), compra bitcoin com esse saldo, acompanha a valorização de cada investimento, resgata quando quiser e consulta o histórico completo de operações no extrato. As cotações usadas são cotações de mercado reais, obtidas de uma fonte externa que publica preço de compra e preço de venda do bitcoin em reais.

**Atores**:

- **Cliente**: pessoa que se cadastra, autentica, deposita, compra, vende e consulta seus dados. Cada cliente é um *tenant*: seus dados e operações são isolados dos demais.
- **Sistema**: processos automáticos que coletam cotações periodicamente, enviam notificações por email e expurgam dados antigos.

**Convenções de vocabulário usadas nesta spec**:

- **Preço de compra (da fonte)**: preço pelo qual a fonte externa *compra* bitcoin, ou seja, quanto o cliente recebe ao vender. Usado em vendas e na avaliação da posição.
- **Preço de venda (da fonte)**: preço pelo qual a fonte externa *vende* bitcoin, ou seja, quanto o cliente paga ao comprar. Usado em compras.
- **Investimento**: lote de bitcoin adquirido em uma compra (ou gerado por reinvestimento), com data, valor investido, preço e quantidade.
- **Posição**: conjunto dos investimentos abertos (ainda não liquidados) de um cliente.
- **Movimentação**: qualquer evento registrado no extrato: depósito, compra, resgate ou reinvestimento.

## Clarifications

### Session 2026-12-06

- Q: A identidade contábil que a plataforma deve garantir após qualquer sequência de operações é "depósitos + resgates = saldo atual + total gasto em compras"? (SC-002) → A: Sim, identidade de caixa (opção A), complementada por SC-003 (bitcoin em aberto = comprado − vendido).
- Q: Quando o cliente abre a tela inicial e vê a "cotação atual", de onde vem esse valor: consulta ao vivo à fonte ou último ponto coletado pelo processo de 10 minutos? (FR-016, FR-017) → A: Consulta ao vivo com cache curto compartilhado de até 30 segundos (opção A); fallback para última cotação conhecida sinalizada como defasada; compra e venda sempre consultam ao vivo, ignorando o cache.
- Q: Quando uma única venda liquida vários investimentos, como ela deve aparecer no extrato: um lançamento de resgate por investimento liquidado ou um único lançamento com detalhamento? (FR-036) → A: Um lançamento de resgate por investimento liquidado (opção A), todos com a mesma data, hora e cotação, cada um informando o investimento de origem; o reinvestimento residual é um lançamento separado.
- Q: Quando a fonte externa está indisponível, como a tela de posição deve mostrar a variação percentual e o valor bruto atual? (FR-029) → A: Avalia com a última cotação conhecida, mostrando a data e hora dessa cotação e aviso de possível defasagem (opção A).
- Q: Por quanto tempo o token de acesso emitido no login deve permanecer válido? (FR-004) → A: 2 horas.
- Q: A plataforma deve limitar tentativas repetidas de login com senha errada para a mesma conta? (FR-005) → A: Sim, bloqueio temporário (opção B): após 5 tentativas erradas em 15 minutos para o mesmo email, novas tentativas são recusadas por 15 minutos, com mensagem clara.
- Q: Deve existir um valor máximo por operação de depósito, compra ou venda? (FR-011, FR-020, FR-030) → A: Sim, teto de R$ 10.000.000,00 por operação (opção B); acima disso, recusado como valor inválido.
- Q: Em que ordem a tela de posição deve listar os investimentos abertos? (FR-027) → A: Do mais antigo para o mais recente, pela data de compra original (opção A), a mesma ordem de liquidação da venda.
- Q: Em que idioma e formato as telas, as mensagens de erro e os emails devem ser apresentados ao cliente? (FR-051, FR-053) → A: Português do Brasil com formato brasileiro de moeda, número e data nas telas e emails (opção A); a API usa representação neutra de números e datas, com mensagens de erro em português.
- Q: Quantos clientes usando a plataforma ao mesmo tempo ela deve suportar mantendo as consultas em menos de 2 segundos? (SC-009) → A: 1.000 clientes simultâneos (opção B).

### Session 2026-12-07

- Q: Quando duas operações do mesmo cliente chegam juntas e a segunda fica esperando a primeira terminar por tempo demais, a plataforma deve recusar a segunda com um erro de "operação em andamento, tente novamente"? (FR-052) → A: Sim (opção A): após esperar até 5 segundos, a segunda operação é recusada com causa clara, sem alterar nada; toda operação aceita equivale à execução sequencial.
- Q: Qual é a idade máxima que a cotação pode ter no instante em que a compra ou a venda é efetivada, contada desde o momento em que a plataforma a recebeu da fonte? (FR-021, FR-031) → A: 5 segundos (opção A); acima disso a operação é recusada como "cotação indisponível".
- Q: Quando o valor pedido em uma venda é tão pequeno que, pela cotação do momento, corresponde a menos de 0,00000001 BTC, a venda deve ser recusada? (FR-034) → A: Sim (opção A): recusada como valor insuficiente para negociar a menor fração de bitcoin, igual à compra; nada muda.
- Q: Quando a variação percentual de um investimento é negativa e precisa ser reduzida a 2 casas decimais, o arredondamento deve ir para o valor mais baixo? (FR-028, FR-049) → A: Sim (opção A): sempre para o valor mais baixo; −5,1724% vira −5,18% e +5,1724% vira +5,17%.
- Q: Quais são os tamanhos máximos aceitos para o nome, o email e a senha no cadastro? (FR-003) → A: Nome até 120 caracteres, email até 254, senha de 8 a 128 (opção A); acima disso, recusado informando o campo e a causa.
- Q: Se o depósito, a compra ou a venda é efetivado mas a resposta não chega ao cliente (queda de rede, tempo esgotado) e ele repete o pedido, a operação deve ser executada de novo? (FR-055) → A: Não. Cada pedido de depósito, compra ou venda leva uma chave de idempotência gerada pelo cliente; repetir o mesmo pedido com a mesma chave devolve o resultado da primeira execução, sem mover saldo, investimentos ou extrato de novo e sem novo email. A chave é lembrada por 24 horas; reaproveitá-la para um pedido diferente é recusado.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Conta e acesso (Priority: P1)

O cliente cria sua conta informando nome, email e senha, e depois entra na plataforma com email e senha, recebendo um token de acesso com prazo de expiração. Todas as demais funcionalidades exigem que o cliente esteja autenticado.

**Why this priority**: sem conta e autenticação não existe isolamento entre clientes nem qualquer outra funcionalidade. É a base de tudo.

**Independent Test**: pode ser testada por completo cadastrando um cliente, fazendo login, obtendo um token e verificando que uma chamada protegida é aceita com token válido e recusada sem token ou com token expirado.

**Acceptance Scenarios**:

1. **Given** nenhum cliente cadastrado com o email `ana@exemplo.com`, **When** Ana se cadastra com nome, esse email e uma senha válida, **Then** a conta é criada e Ana pode fazer login em seguida.
2. **Given** já existe um cliente com o email `ana@exemplo.com`, **When** alguém tenta se cadastrar com esse mesmo email, **Then** o cadastro é recusado com mensagem clara de que o email já está em uso, e nenhuma conta nova é criada.
3. **Given** um cliente cadastrado, **When** ele informa email e senha corretos no login, **Then** recebe um token de acesso e a informação do prazo de expiração.
4. **Given** um cliente cadastrado, **When** ele informa senha incorreta ou email inexistente, **Then** o login é recusado com mensagem clara de credenciais inválidas, sem revelar se o email existe.
5. **Given** uma requisição a qualquer funcionalidade protegida, **When** ela chega sem token, com token inválido ou com token expirado, **Then** é recusada com indicação clara de não autenticado.
6. **Given** um cliente na tela de cadastro ou de login, **When** envia dados incompletos (nome vazio, email malformado, senha fora da política), **Then** a tela e a API informam o campo e a causa do erro.
7. **Given** 5 tentativas de login com senha errada para `ana@exemplo.com` nos últimos 15 minutos, **When** ocorre uma nova tentativa para esse email (mesmo com a senha correta), **Then** ela é recusada com mensagem de bloqueio temporário; 15 minutos após o início do bloqueio, o login com a senha correta volta a ser aceito.

---

### User Story 2 - Depósito e saldo (Priority: P1)

O cliente informa um valor em reais e seu saldo aumenta imediatamente nesse valor. Ele recebe um email confirmando o depósito e pode consultar o saldo disponível a qualquer momento.

**Why this priority**: o saldo é o pré-requisito para comprar bitcoin. Junto com a conta, forma o MVP mínimo que já entrega algo verificável e auditável.

**Independent Test**: pode ser testada depositando valores válidos e inválidos em uma conta nova e verificando o saldo resultante, o registro no extrato e o envio da notificação.

**Acceptance Scenarios**:

1. **Given** um cliente autenticado com saldo R$ 0,00, **When** deposita R$ 1.000,00, **Then** o saldo passa a R$ 1.000,00 imediatamente e um depósito aparece no extrato com data, hora e valor.
2. **Given** um cliente autenticado, **When** tenta depositar R$ 0,00 ou um valor negativo, **Then** o depósito é recusado com causa clara e o saldo não muda.
3. **Given** um cliente autenticado, **When** deposita um valor com mais de 2 casas decimais, **Then** o depósito é recusado com causa clara (valores em reais têm exatamente até 2 casas decimais).
4. **Given** um depósito concluído, **When** a operação termina, **Then** o cliente recebe um email informando o valor depositado.
5. **Given** um depósito concluído e o serviço de email indisponível, **When** o envio falha, **Then** o depósito permanece válido, o saldo permanece atualizado e a falha de envio é registrada para diagnóstico.
6. **Given** um cliente autenticado, **When** consulta o saldo, **Then** vê o saldo disponível em reais com 2 casas decimais.
7. **Given** dois clientes distintos, **When** o cliente A deposita, **Then** o saldo do cliente B não é alterado e B não consegue ver o depósito de A.
8. **Given** um depósito de R$ 100,00 efetivado cuja resposta não chegou à tela, **When** o cliente repete o depósito e a tela reenvia o pedido com a mesma chave de idempotência, **Then** recebe o resultado do primeiro depósito, o saldo aumenta uma única vez, o extrato tem um único depósito e um único email é enviado.

---

### User Story 3 - Cotação atual (Priority: P2)

O cliente vê a cotação atual do bitcoin em reais, com preço de compra e preço de venda publicados pela fonte externa, acompanhados da data e hora da cotação. Se a fonte estiver indisponível, vê a última cotação conhecida, sinalizada como possivelmente defasada.

**Why this priority**: é a informação que dá sentido às decisões de compra e venda, e é pré-requisito funcional para elas.

**Independent Test**: pode ser testada consultando a cotação com a fonte externa disponível e indisponível, verificando os dois preços, a data/hora e o sinalizador de defasagem.

**Acceptance Scenarios**:

1. **Given** a fonte externa disponível, **When** o cliente autenticado consulta a cotação, **Then** vê preço de compra, preço de venda e a data e hora da cotação, sem sinalização de defasagem.
2. **Given** a fonte externa indisponível e uma cotação conhecida anteriormente, **When** o cliente consulta a cotação, **Then** vê a última cotação conhecida, com a data e hora dela e uma sinalização explícita de que pode estar defasada.
3. **Given** a fonte externa indisponível e nenhuma cotação jamais obtida, **When** o cliente consulta a cotação, **Then** a tela e a API informam que não há cotação disponível no momento.
4. **Given** um cliente na tela inicial, **When** a tela carrega, **Then** a cotação atual é exibida junto com o saldo.

---

### User Story 4 - Compra de bitcoin (Priority: P2)

O cliente informa um valor em reais a investir. A plataforma obtém a cotação no momento, converte o valor em bitcoin pelo preço de venda da fonte, debita o saldo e registra um investimento. O cliente recebe um email com o valor investido e a quantidade comprada.

**Why this priority**: é a operação central da plataforma; sem ela não há investimento para acompanhar nem vender.

**Independent Test**: pode ser testada com um cliente com saldo conhecido, comprando valores válidos e inválidos e verificando saldo, investimento gerado, extrato e notificação.

**Acceptance Scenarios**:

1. **Given** um cliente com saldo R$ 1.000,00 e preço de venda da fonte R$ 500.000,00, **When** compra R$ 500,00, **Then** o saldo passa a R$ 500,00 e é criado um investimento com data e hora da operação, valor investido R$ 500,00, preço R$ 500.000,00 e quantidade 0,00100000 BTC.
2. **Given** um cliente com saldo R$ 100,00 e preço de venda R$ 333.333,33, **When** compra R$ 100,00, **Then** a quantidade de bitcoin é arredondada para baixo na 8ª casa decimal (0,00030000 BTC, e não 0,000300000003), nunca favorecendo o cliente.
3. **Given** um cliente com saldo R$ 100,00, **When** tenta comprar R$ 100,01, **Then** a compra é recusada por saldo insuficiente e nada muda.
4. **Given** um cliente autenticado, **When** tenta comprar R$ 0,00 ou valor negativo, **Then** a compra é recusada por valor inválido.
5. **Given** a fonte externa indisponível (mesmo havendo uma última cotação conhecida), **When** o cliente tenta comprar, **Then** a compra é recusada com causa "cotação indisponível"; a plataforma nunca compra com cotação defasada.
6. **Given** uma compra concluída, **When** a operação termina, **Then** a compra aparece no extrato com data, hora, valor em reais, quantidade em bitcoin e a cotação usada, e o cliente recebe um email com o valor investido e a quantidade comprada.
7. **Given** um cliente com saldo R$ 100,00, **When** envia duas compras simultâneas de R$ 100,00 cada, **Then** exatamente uma é aceita e a outra é recusada por saldo insuficiente; o saldo nunca fica negativo.

---

### User Story 5 - Posição dos investimentos (Priority: P2)

O cliente vê a lista dos seus investimentos abertos, cada um com data da compra, valor investido, preço de compra, percentual de variação em relação ao preço atual e valor bruto atual.

**Why this priority**: é o acompanhamento que motiva o uso da plataforma: saber quanto vale hoje o que foi comprado.

**Independent Test**: pode ser testada criando investimentos com preços conhecidos e verificando os cálculos de variação e valor bruto frente a uma cotação conhecida.

**Acceptance Scenarios**:

1. **Given** um investimento de 0,00100000 BTC comprado a R$ 500.000,00 e preço de compra da fonte hoje R$ 550.000,00, **When** o cliente consulta a posição, **Then** vê data da compra, valor investido R$ 500,00, preço de compra R$ 500.000,00, variação +10,00% e valor bruto atual R$ 550,00.
2. **Given** o preço de compra da fonte hoje R$ 450.000,00 para o mesmo investimento, **When** o cliente consulta a posição, **Then** vê variação −10,00% e valor bruto atual R$ 450,00.
3. **Given** um cliente sem investimentos abertos, **When** consulta a posição, **Then** vê uma lista vazia com indicação clara de que não há investimentos.
3a. **Given** investimentos comprados em 1/jan, 3/jan e 2/jan (este último um reinvestimento criado hoje com data original 2/jan), **When** o cliente consulta a posição, **Then** a ordem exibida é 1/jan, 2/jan, 3/jan.
4. **Given** um investimento liquidado por completo em uma venda, **When** o cliente consulta a posição, **Then** esse investimento não aparece.
5. **Given** a fonte externa indisponível e uma última cotação conhecida, **When** o cliente consulta a posição, **Then** a avaliação usa a última cotação conhecida e a tela sinaliza que os valores podem estar defasados, com a data e hora da cotação usada.
6. **Given** dois clientes com investimentos, **When** o cliente A consulta a posição, **Then** vê apenas os seus investimentos.

---

### User Story 6 - Venda de bitcoin (Priority: P3)

O cliente informa o valor em reais que deseja resgatar. A plataforma liquida os investimentos do mais antigo para o mais recente, pelo preço de compra da fonte no momento, até atingir o valor pedido. O dinheiro volta ao saldo. Quando um investimento é necessário apenas em parte, ele é liquidado por inteiro e a sobra de bitcoin é reinvestida como um novo investimento com o preço e a data de compra originais.

**Why this priority**: completa o ciclo do investimento. Depende de compra e posição já existirem.

**Independent Test**: pode ser testada com um cliente que possui investimentos em datas e preços conhecidos, vendendo valores que exigem liquidação total, parcial e acima da posição, e verificando saldo, investimentos restantes, extrato e notificação.

**Acceptance Scenarios**:

1. **Given** um cliente com um único investimento de 0,00100000 BTC e preço de compra da fonte R$ 500.000,00, **When** resgata R$ 500,00, **Then** o investimento é liquidado por completo, o saldo aumenta R$ 500,00, não há reinvestimento e a posição fica vazia.
2. **Given** um cliente com investimento I1 (0,00100000 BTC, comprado em 1/jan a R$ 400.000,00) e I2 (0,00100000 BTC, comprado em 2/jan a R$ 450.000,00), e preço de compra da fonte R$ 500.000,00, **When** resgata R$ 750,00, **Then** I1 é liquidado por inteiro (R$ 500,00), I2 é liquidado por inteiro e a parte necessária (0,00050000 BTC = R$ 250,00) é resgatada; a sobra de 0,00050000 BTC vira um novo investimento com preço R$ 450.000,00 e data de compra 2/jan. O saldo aumenta R$ 750,00. No extrato aparecem dois resgates (um para I1, um para I2), ambos com a mesma data, hora e cotação, e um reinvestimento ligado a I2.
3. **Given** o reinvestimento criado no cenário anterior, **When** o cliente faz uma nova venda, **Then** esse reinvestimento é liquidado na ordem da sua data de compra original (2/jan), não da data em que foi criado.
4. **Given** um cliente cuja posição inteira vale R$ 1.000,00 ao preço de compra atual, **When** tenta resgatar R$ 1.000,01, **Then** a venda é recusada por valor superior à posição e nada muda.
5. **Given** a fonte externa indisponível, **When** o cliente tenta vender, **Then** a venda é recusada com causa "cotação indisponível".
6. **Given** um cliente autenticado, **When** tenta resgatar R$ 0,00 ou valor negativo, **Then** a venda é recusada por valor inválido.
7. **Given** uma venda em que a conversão produz frações, **When** a quantidade de bitcoin vendida e o valor resgatado são calculados, **Then** a quantidade é arredondada para baixo na 8ª casa decimal e o valor resgatado é arredondado para baixo na 2ª casa decimal; o valor creditado nunca excede o valor pedido.
8. **Given** uma venda concluída, **When** a operação termina, **Then** o cliente recebe um email informando a quantidade de bitcoin vendida e o valor resgatado em reais.
9. **Given** um cliente com posição que vale R$ 500,00, **When** envia duas vendas simultâneas de R$ 500,00 cada, **Then** exatamente uma é aceita e a outra é recusada; nenhum investimento é liquidado duas vezes.

---

### User Story 7 - Extrato (Priority: P3)

O cliente lista suas movimentações (depósitos, compras, resgates e reinvestimentos), cada uma com data e hora, valores em reais e em bitcoin quando aplicável, e a cotação usada. Sem filtro, vê os últimos 90 dias; pode informar um intervalo customizado de datas. O resultado é paginado.

**Why this priority**: é o instrumento de auditoria da plataforma. Depende de haver movimentações para listar.

**Independent Test**: pode ser testada gerando movimentações de cada tipo em datas distintas e verificando a listagem padrão, o filtro customizado e a paginação.

**Acceptance Scenarios**:

1. **Given** um cliente com movimentações nos últimos 100 dias, **When** consulta o extrato sem filtro, **Then** vê apenas as dos últimos 90 dias (no fuso America/Sao_Paulo), da mais recente para a mais antiga.
2. **Given** o mesmo cliente, **When** informa um intervalo de 120 dias atrás até hoje, **Then** vê todas as movimentações desse intervalo, sem limite de 90 dias.
3. **Given** um cliente com um depósito, uma compra, um resgate e um reinvestimento, **When** consulta o extrato, **Then** cada movimentação exibe seu tipo, data e hora; o depósito exibe valor em reais; a compra exibe valor em reais, quantidade em bitcoin e a cotação usada; o resgate exibe valor em reais, quantidade em bitcoin e a cotação usada; o reinvestimento exibe quantidade em bitcoin, valor em reais a preço original e o preço original.
4. **Given** um cliente com mais movimentações do que cabem em uma página, **When** consulta o extrato, **Then** recebe a primeira página, o total de itens e a forma de obter as páginas seguintes.
5. **Given** um cliente, **When** informa um intervalo com data inicial posterior à data final, **Then** a consulta é recusada com causa clara.
6. **Given** dois clientes, **When** o cliente A consulta o extrato, **Then** nenhuma movimentação de B aparece.

---

### User Story 8 - Volume do dia (Priority: P3)

O cliente autenticado vê, na tela inicial, o total de bitcoin comprado e o total de bitcoin vendido na plataforma inteira (todos os clientes) no dia corrente.

**Why this priority**: indicador informativo e agregado; não bloqueia nenhuma operação individual.

**Independent Test**: pode ser testada com compras e vendas de clientes distintos no dia e no dia anterior, verificando que apenas as do dia corrente são somadas e que reinvestimentos não contam.

**Acceptance Scenarios**:

1. **Given** no dia corrente (America/Sao_Paulo) o cliente A comprou 0,00100000 BTC e o cliente B comprou 0,00200000 BTC e vendeu 0,00050000 BTC, **When** qualquer cliente autenticado consulta o volume do dia, **Then** vê total comprado 0,00300000 BTC e total vendido 0,00050000 BTC.
2. **Given** uma venda parcial que gerou um reinvestimento hoje, **When** o volume do dia é consultado, **Then** a quantidade reinvestida não é contada como compra.
3. **Given** operações realizadas ontem às 23:59 (America/Sao_Paulo), **When** o volume do dia é consultado hoje às 00:01, **Then** elas não são contadas.
4. **Given** nenhuma operação no dia, **When** o volume é consultado, **Then** ambos os totais são 0,00000000 BTC.
5. **Given** uma requisição sem autenticação, **When** tenta consultar o volume do dia, **Then** é recusada.

---

### User Story 9 - Histórico de cotações (Priority: P3)

O sistema coleta a cotação (preço de compra e preço de venda) a cada 10 minutos, alinhado às marcas de relógio, e armazena cada ponto. O cliente consulta o histórico das últimas 24 horas. Pontos com mais de 90 dias são expurgados automaticamente.

**Why this priority**: enriquece a decisão do cliente, mas não é necessário para operar.

**Independent Test**: pode ser testada observando coletas em marcas de 10 minutos, consultando o histórico de 24 horas (incluindo ausência de pontos quando uma coleta falha) e verificando o expurgo de pontos antigos.

**Acceptance Scenarios**:

1. **Given** o sistema em funcionamento, **When** o relógio (America/Sao_Paulo) atinge 08:00, 08:10, 08:20 e assim por diante, **Then** uma cotação é coletada e armazenada com preço de compra, preço de venda e a marca de tempo correspondente.
2. **Given** 24 horas de coletas bem-sucedidas, **When** o cliente consulta o histórico, **Then** vê 144 pontos, um a cada 10 minutos, em ordem cronológica.
3. **Given** que a coleta das 08:20 falhou porque a fonte estava indisponível, **When** o cliente consulta o histórico, **Then** o ponto das 08:20 está ausente; nenhum valor é inventado ou repetido no lugar dele.
4. **Given** pontos armazenados com mais de 90 dias, **When** o expurgo automático roda, **Then** esses pontos são removidos sem intervenção manual e os pontos com até 90 dias permanecem.
5. **Given** um cliente na tela de histórico, **When** a tela carrega, **Then** vê os pontos das últimas 24 horas em gráfico ou tabela, cada um com data, hora, preço de compra e preço de venda.

---

### Edge Cases

- **Bloqueio temporário de login e tentativa com email inexistente**: tentativas para um email não cadastrado também contam e também bloqueiam, para não revelar se o email existe.
- **Email com variação de caixa**: `Ana@Exemplo.com` e `ana@exemplo.com` são considerados o mesmo email; o segundo cadastro é recusado.
- **Token expirado no meio de uma sessão de tela**: a tela informa que a sessão expirou e leva o cliente ao login, sem perder a clareza sobre o que aconteceu.
- **Depósito, compra ou venda com valor em formato inválido** (texto, mais de 2 casas decimais, separador incorreto) ou acima de R$ 10.000.000,00: recusado como valor inválido, com a causa indicando o problema.
- **Compra cujo valor convertido resulta em menos de 0,00000001 BTC**: a quantidade arredondada para baixo seria zero; a compra é recusada como valor insuficiente para adquirir a menor fração de bitcoin, e o saldo não é debitado.
- **Venda cujo valor pedido corresponde a menos de 0,00000001 BTC**: a quantidade vendida seria zero; a venda é recusada como valor insuficiente para negociar a menor fração de bitcoin, e nenhum investimento é liquidado.
- **Venda em que a sobra de bitcoin de um investimento parcial é zero após arredondamento**: não é criado reinvestimento.
- **Venda em que a quantidade a liquidar da última parcela, após arredondamento para baixo, produz valor resgatado alguns centavos abaixo do pedido**: o valor creditado é o calculado (menor), e a tela/API mostram o valor efetivamente resgatado.
- **Fonte externa retorna dados inconsistentes** (preço zero, negativo, preço de compra maior que preço de venda, resposta malformada): tratado como cotação indisponível; nada é armazenado como ponto do histórico.
- **Fonte externa responde lentamente**: há um tempo máximo de espera; estourado o prazo, tratado como cotação indisponível.
- **Mudança de horário ou dia em America/Sao_Paulo**: "dia corrente" do volume e o corte de 90 dias do extrato seguem o calendário civil de São Paulo, não o horário universal.
- **Intervalo do extrato com apenas data inicial ou apenas data final**: o lado ausente assume, respectivamente, "sem limite inferior" ou "hoje".
- **Operações simultâneas do mesmo cliente** (dois depósitos, compra e venda ao mesmo tempo, duas vendas): o resultado final é o mesmo que se as operações aceitas tivessem ocorrido em sequência; saldo e investimentos nunca ficam negativos ou duplicados. Uma operação que espere mais de 5 segundos por outra do mesmo cliente é recusada como "operação em andamento" e pode ser repetida. Se a espera fizer a cotação de uma compra ou venda ultrapassar 5 segundos, a recusa é por "cotação indisponível".
- **Pedido repetido após resposta perdida**: depósito, compra ou venda repetido com a mesma chave de idempotência devolve o resultado da primeira execução, com os valores daquele momento (inclusive o saldo de então), sem nova movimentação nem novo email. Se a primeira execução ainda estiver em andamento, a repetição é recusada como "operação em andamento". Se a primeira execução foi recusada (saldo insuficiente, cotação indisponível etc.), nada foi registrado e a repetição é processada como pedido novo. A mesma chave usada em outro tipo de operação ou com outro valor é recusada como "chave de operação já usada", sem alterar nada. Passadas 24 horas, a chave é esquecida e um pedido com ela é tratado como novo.
- **Falha de envio de email**: nunca desfaz ou bloqueia a operação; a falha é registrada com identificação da operação para diagnóstico.
- **Histórico de cotações logo após a primeira execução do sistema**: mostra apenas os pontos coletados até então, possivelmente menos de 144.
- **Processo de coleta atrasado** (executa às 08:10:30 em vez de 08:10:00): o ponto é registrado na marca de 10 minutos a que pertence (08:10), nunca gerando dois pontos para a mesma marca.

## Requirements *(mandatory)*

### Functional Requirements

**Conta e acesso**

- **FR-001**: O sistema MUST permitir cadastro de cliente com nome, email e senha.
- **FR-002**: O sistema MUST garantir que o email seja único na plataforma, comparado sem distinção de maiúsculas e minúsculas, e MUST recusar cadastro com email já usado informando a causa.
- **FR-003**: O sistema MUST validar o formato do email, exigir nome não vazio com no máximo 120 caracteres, exigir email com no máximo 254 caracteres e exigir senha com no mínimo 8 e no máximo 128 caracteres, informando o campo e a causa de cada recusa.
- **FR-004**: O sistema MUST permitir login com email e senha e, em caso de sucesso, MUST emitir um token de acesso válido por 2 horas a partir do login, com o instante de expiração informado ao cliente.
- **FR-005**: O sistema MUST recusar login com credenciais inválidas sem revelar se o email está cadastrado. Após 5 tentativas de login malsucedidas para o mesmo email em uma janela de 15 minutos, o sistema MUST recusar novas tentativas para esse email por 15 minutos, informando que o acesso está temporariamente bloqueado; o bloqueio MUST expirar sozinho, sem ação manual. Um login bem-sucedido zera a contagem de tentativas.
- **FR-006**: O sistema MUST exigir token válido e não expirado em todas as funcionalidades exceto cadastro e login, e MUST recusar requisições sem ele com indicação clara de não autenticado.
- **FR-007**: O sistema MUST NOT oferecer refresh token, recuperação de senha nem confirmação de email neste escopo.
- **FR-008**: O sistema MUST armazenar senhas de forma que não seja possível recuperar a senha original.

**Isolamento entre clientes**

- **FR-009**: Toda consulta e toda operação MUST atuar exclusivamente sobre os dados do cliente autenticado; um cliente MUST NOT conseguir ler, alterar ou afetar dados de outro cliente, inclusive informando identificadores de outro cliente.
- **FR-010**: A única informação agregada entre clientes MUST ser o volume do dia (FR-041 a FR-043).

**Depósito e saldo**

- **FR-011**: O sistema MUST permitir que o cliente deposite um valor em reais positivo, com até 2 casas decimais e no máximo R$ 10.000.000,00, aumentando o saldo nesse valor imediatamente.
- **FR-012**: O sistema MUST recusar depósito com valor zero, negativo, acima do teto por operação ou em formato inválido, informando a causa.
- **FR-013**: O sistema MUST registrar cada depósito como movimentação no extrato com data, hora e valor.
- **FR-014**: O sistema MUST enviar ao cliente, após o depósito, um email informando o valor depositado.
- **FR-015**: O sistema MUST permitir que o cliente consulte seu saldo disponível em reais a qualquer momento.

**Cotação**

- **FR-016**: O sistema MUST obter de uma fonte externa a cotação do bitcoin em reais contendo preço de compra, preço de venda e data e hora da cotação.
- **FR-017**: O sistema MUST apresentar ao cliente a cotação atual com os dois preços e a data e hora, obtida da fonte externa no momento da consulta; uma cotação obtida há no máximo 30 segundos MAY ser reaproveitada entre consultas e clientes (cache curto compartilhado) sem ser considerada defasada. Essa reutilização MUST NOT se aplicar a compra e venda (FR-021, FR-031).
- **FR-018**: Quando a fonte externa estiver indisponível, o sistema MUST apresentar a última cotação conhecida com sua data e hora e com sinalização explícita de que pode estar defasada; se nunca houve cotação, MUST informar que não há cotação disponível.
- **FR-019**: O sistema MUST tratar como indisponível uma resposta da fonte que seja malformada, exceda o tempo máximo de espera ou contenha preços inválidos (zero, negativos ou preço de compra maior que preço de venda).

**Compra**

- **FR-020**: O sistema MUST permitir que o cliente compre bitcoin informando um valor em reais positivo com até 2 casas decimais e no máximo R$ 10.000.000,00.
- **FR-021**: A compra MUST usar o preço de venda da fonte externa obtido no momento da operação; o sistema MUST NOT usar cotação armazenada anteriormente para compra e MUST recusar a compra se a cotação não puder ser obtida. No instante em que a compra é efetivada, a cotação usada MUST ter sido recebida da fonte há no máximo 5 segundos; caso contrário, a compra MUST ser recusada como cotação indisponível.
- **FR-022**: O sistema MUST recusar compra com valor superior ao saldo disponível, informando saldo insuficiente, e MUST recusar valor zero, negativo ou inválido.
- **FR-023**: A quantidade de bitcoin adquirida MUST ser calculada como valor investido dividido pelo preço de venda, arredondada para baixo na 8ª casa decimal; se o resultado for zero, a compra MUST ser recusada.
- **FR-024**: Cada compra aceita MUST debitar o valor do saldo e criar um investimento com data e hora da operação, valor investido em reais, preço do bitcoin usado e quantidade de bitcoin adquirida.
- **FR-025**: O sistema MUST registrar a compra no extrato com data, hora, valor em reais, quantidade em bitcoin e cotação usada.
- **FR-026**: O sistema MUST enviar ao cliente, após a compra, um email informando o valor investido em reais e a quantidade de bitcoin comprada.

**Posição**

- **FR-027**: O sistema MUST listar os investimentos abertos do cliente, ordenados do mais antigo para o mais recente pela data de compra original (a mesma ordem usada na liquidação de vendas), com: data da compra, valor investido em reais, preço do bitcoin na compra, percentual de variação e valor bruto atual.
- **FR-028**: O preço atual usado na avaliação MUST ser o preço de compra da fonte externa; o percentual de variação MUST ser ((preço atual − preço de compra do investimento) / preço de compra do investimento) × 100, apresentado com 2 casas decimais e arredondado sempre para o valor mais baixo (por exemplo, −5,1724% é apresentado como −5,18% e +5,1724% como +5,17%); o valor bruto atual MUST ser quantidade de bitcoin × preço atual, com 2 casas decimais.
- **FR-029**: Quando a cotação atual não puder ser obtida, a posição MUST ser avaliada com a última cotação conhecida e sinalizada como possivelmente defasada, com a data e hora dessa cotação; se nunca houve cotação, os campos de variação e valor bruto MUST ser apresentados como indisponíveis.

**Venda**

- **FR-030**: O sistema MUST permitir que o cliente resgate um valor em reais positivo com até 2 casas decimais e no máximo R$ 10.000.000,00.
- **FR-031**: A venda MUST usar o preço de compra da fonte externa obtido no momento da operação e MUST ser recusada se a cotação não puder ser obtida. No instante em que a venda é efetivada, a cotação usada MUST ter sido recebida da fonte há no máximo 5 segundos; caso contrário, a venda MUST ser recusada como cotação indisponível.
- **FR-032**: O sistema MUST recusar a venda quando o valor pedido superar o valor bruto atual da posição inteira, informando a causa, e MUST recusar valor zero, negativo ou inválido. Se a quantidade total de bitcoin a vender, após o arredondamento para baixo na 8ª casa decimal, for zero, a venda MUST ser recusada como valor insuficiente para negociar a menor fração de bitcoin, sem alterar nada.
- **FR-033**: A venda MUST liquidar os investimentos abertos do cliente em ordem crescente de data de compra até atingir o valor pedido; cada investimento alcançado MUST ser liquidado por completo (deixa de ser aberto).
- **FR-034**: Quando apenas parte do último investimento alcançado for necessária, a quantidade de bitcoin vendida dele MUST ser a necessária para atingir o valor restante, arredondada para baixo na 8ª casa decimal; a sobra de bitcoin MUST ser reinvestida como um novo investimento com o preço de compra original e a data de compra original do investimento liquidado, preservando sua ordem de liquidação futura. Se a sobra for zero, não há reinvestimento.
- **FR-035**: O valor resgatado MUST ser a quantidade de bitcoin vendida × preço de compra da fonte, arredondado para baixo na 2ª casa decimal, e MUST ser creditado ao saldo; o valor creditado MUST NOT exceder o valor pedido.
- **FR-036**: O sistema MUST registrar no extrato um resgate por investimento liquidado (com data, hora, valor em reais, quantidade em bitcoin, cotação usada e identificação do investimento de origem); todos os resgates de uma mesma venda MUST compartilhar data, hora e cotação. Quando houver, o reinvestimento MUST ser registrado como lançamento separado (com data, hora, quantidade em bitcoin, valor em reais a preço original, preço original e identificação do investimento de origem).
- **FR-037**: O sistema MUST enviar ao cliente, após a venda, um email informando a quantidade de bitcoin vendida e o valor resgatado em reais.

**Extrato**

- **FR-038**: O sistema MUST listar as movimentações do cliente (depósitos, compras, resgates e reinvestimentos) com tipo, data e hora, valores em reais e em bitcoin quando aplicável, e cotação usada quando aplicável, ordenadas da mais recente para a mais antiga.
- **FR-039**: Sem filtro, o extrato MUST cobrir os últimos 90 dias no fuso America/Sao_Paulo; com intervalo customizado de datas, MUST cobrir exatamente o intervalo informado, sem limite de 90 dias; intervalo com início posterior ao fim MUST ser recusado.
- **FR-040**: O extrato MUST ser paginado, informando o total de itens e como obter as demais páginas.

**Volume do dia**

- **FR-041**: O sistema MUST disponibilizar, apenas a cliente autenticado, o total de bitcoin comprado e o total de bitcoin vendido na plataforma inteira no dia corrente (America/Sao_Paulo).
- **FR-042**: Reinvestimentos residuais de venda parcial MUST NOT ser contados como compra no volume do dia.
- **FR-043**: Sem operações no dia, os totais MUST ser apresentados como zero.

**Histórico de cotações**

- **FR-044**: O sistema MUST coletar a cotação (preço de compra e preço de venda) a cada 10 minutos, alinhado às marcas de relógio de America/Sao_Paulo (hh:00, hh:10, hh:20, ...), armazenando um único ponto por marca.
- **FR-045**: Quando uma coleta falhar, o sistema MUST NOT armazenar ponto para aquela marca, nem inventar ou repetir valores.
- **FR-046**: O sistema MUST permitir que o cliente consulte os pontos das últimas 24 horas, em ordem cronológica, cada um com marca de tempo, preço de compra e preço de venda.
- **FR-047**: O sistema MUST expurgar automaticamente, sem intervenção manual, os pontos com mais de 90 dias.

**Regras transversais**

- **FR-048**: Todas as datas e horas apresentadas ao cliente, o "dia corrente", os intervalos do extrato e as marcas de 10 minutos MUST usar o fuso America/Sao_Paulo.
- **FR-049**: Valores em reais MUST ter 2 casas decimais e quantidades de bitcoin MUST ter 8 casas decimais; todo arredondamento MUST ser para baixo, nunca favorecendo o cliente. O valor de uma única operação de depósito, compra ou venda MUST NOT exceder R$ 10.000.000,00; o saldo acumulado não tem teto.
- **FR-050**: Falha no envio de email MUST NOT desfazer nem bloquear a operação que a originou e MUST ser registrada para diagnóstico com identificação da operação.
- **FR-051**: Todo erro previsível (saldo insuficiente, cotação indisponível, valor inválido, valor insuficiente para a menor fração de bitcoin, valor acima da posição, período inválido no extrato, email duplicado, credenciais inválidas, acesso temporariamente bloqueado, não autenticado, operação em andamento, chave de operação já usada) MUST ser informado ao cliente com causa clara, tanto na API quanto nas telas, com código de resposta que reflita o erro.
- **FR-052**: Saldo e investimentos MUST NOT ficar negativos ou inconsistentes mesmo sob operações simultâneas do mesmo cliente; o resultado de toda operação aceita MUST equivaler ao de uma execução sequencial. Uma operação que aguardar mais de 5 segundos pelo término de outra operação do mesmo cliente MUST ser recusada com a causa "operação em andamento", sem alterar saldo, investimentos ou extrato.
- **FR-053**: A plataforma MUST oferecer telas para todas as funcionalidades do cliente: cadastro, login, tela inicial (saldo, cotação atual, volume do dia), depósito, compra, posição, venda, extrato com filtro de período e histórico de cotações de 24 horas.
- **FR-055**: Todo pedido de depósito, compra ou venda MUST trazer uma chave de idempotência gerada pelo cliente, única por intenção de operação. O sistema MUST guardar a chave junto com a operação efetivada, por cliente, por no mínimo 24 horas, e um pedido repetido com a mesma chave, o mesmo tipo de operação e o mesmo valor MUST devolver o resultado original sem executar a operação de novo (sem alterar saldo, investimentos ou extrato e sem novo email). A mesma chave com outro tipo de operação ou outro valor MUST ser recusada sem alterar nada. Pedidos recusados MUST NOT consumir a chave. As telas MUST reenviar a mesma chave ao repetir um pedido cuja resposta não chegou e MUST gerar uma chave nova para cada nova operação.
- **FR-054**: Telas, mensagens de erro e emails MUST ser apresentados em português do Brasil, com formato brasileiro de moeda, número e data (por exemplo `R$ 1.234,56`, `0,00100000 BTC`, `06/12/2026 14:30`). A API MUST usar representação neutra e independente de idioma para números e datas, e MUST retornar mensagens de erro em português do Brasil.

### Key Entities *(include if feature involves data)*

- **Cliente (tenant)**: pessoa cadastrada. Atributos: nome, email (único), credencial de acesso, data de cadastro. Possui exatamente uma conta de saldo, zero ou mais investimentos e zero ou mais movimentações. É a fronteira de isolamento de todos os dados.
- **Saldo**: valor em reais disponível de um cliente, com 2 casas decimais, nunca negativo. Alterado por depósitos (aumenta), compras (diminui) e resgates (aumenta).
- **Cotação**: preço de compra, preço de venda e data e hora, conforme publicados pela fonte externa. A "última cotação conhecida" é a mais recente obtida com sucesso.
- **Investimento**: lote de bitcoin de um cliente. Atributos: data de compra (original, preservada em reinvestimentos), valor investido em reais, preço do bitcoin na compra, quantidade de bitcoin (8 casas), estado (aberto ou liquidado), origem (compra ou reinvestimento). Investimentos abertos formam a posição.
- **Movimentação**: registro imutável do extrato. Tipos: depósito, compra, resgate, reinvestimento. Atributos comuns: cliente, tipo, data e hora. Atributos por tipo: valor em reais, quantidade em bitcoin, cotação usada, investimento relacionado (obrigatório em compra, resgate e reinvestimento; cada movimentação refere-se a no máximo um investimento).
- **Ponto de histórico de cotação**: cotação coletada em uma marca de 10 minutos. Atributos: marca de tempo (única), preço de compra, preço de venda. Compartilhado por todos os clientes; expurgado após 90 dias.
- **Volume do dia**: visão agregada (não armazenada necessariamente) do total de bitcoin comprado e vendido na plataforma no dia corrente.
- **Chave de idempotência**: identificador gerado pelo cliente para um pedido de depósito, compra ou venda. Atributos: cliente, chave, tipo de operação, valor pedido, operação efetivada e seu resultado, data e hora. Única por cliente; lembrada por 24 horas.
- **Registro de falha de notificação**: evidência de email que não pôde ser enviado, com a operação de origem, para diagnóstico.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Um cliente novo consegue cadastrar-se, fazer login, depositar, comprar, ver a posição e vender em uma única sessão, pelas telas, em menos de 10 minutos, e todas essas operações aparecem no extrato ao final.
- **SC-002**: Após qualquer sequência de depósitos, compras e vendas de um cliente, vale a identidade contábil: soma dos depósitos + soma dos valores resgatados = saldo atual + soma dos valores investidos em compras. Verificada em 100% dos cenários de teste, inclusive os com operações simultâneas e os com pedidos repetidos com a mesma chave de idempotência.
- **SC-003**: Após qualquer sequência de compras e vendas, a soma das quantidades de bitcoin dos investimentos abertos é igual à soma do bitcoin comprado menos a soma do bitcoin vendido, com precisão de 8 casas decimais.
- **SC-004**: Nenhum cliente consegue ler ou alterar dados de outro cliente: 100% das tentativas de acesso cruzado em testes são recusadas e nenhuma informação do outro cliente aparece na resposta.
- **SC-005**: O histórico das últimas 24 horas tem no máximo 144 pontos, e nenhum ponto com mais de 90 dias permanece armazenado após o expurgo automático.
- **SC-006**: Com a fonte externa indisponível, 100% das tentativas de compra e venda são recusadas, enquanto a tela de cotação continua exibindo a última cotação conhecida sinalizada como defasada.
- **SC-007**: 100% dos erros previsíveis listados em FR-051 resultam em mensagem com causa identificável para o cliente, tanto na API quanto nas telas.
- **SC-008**: Toda operação de depósito, compra e venda bem-sucedida gera uma tentativa de notificação por email; falhas de envio são registradas em 100% dos casos e nunca alteram o resultado da operação.
- **SC-009**: Com 1.000 clientes autenticados usando a plataforma ao mesmo tempo, consultas de saldo, cotação, posição e extrato (primeira página) respondem em menos de 2 segundos para 95% das requisições, e operações de depósito, compra e venda continuam respeitando SC-002 e SC-003.

## Assumptions

- **Fonte externa de cotação**: existe uma fonte pública que publica preço de compra e preço de venda do bitcoin em reais com data e hora. A escolha da fonte é decisão do Plan. Se a fonte não informar data e hora, a plataforma usa o instante em que obteve a cotação.
- **Cotação "no momento da operação"**: para compra e venda, a cotação é obtida da fonte durante a própria operação e precisa ter sido recebida há no máximo 5 segundos quando a operação é efetivada (definido em Clarifications). Qualquer valor armazenado anteriormente (inclusive o cache de 30 segundos da tela e os pontos do histórico) é considerado defasado para esse fim.
- **Cotação atual na tela**: consulta ao vivo à fonte com cache curto compartilhado de até 30 segundos, para não gerar uma chamada à fonte por cliente que abre a tela. O último ponto do histórico de 10 minutos não é usado como "cotação atual".
- **Tempo máximo de espera pela fonte**: há um limite de tempo para resposta da fonte; o valor exato é decisão do Plan (ordem de poucos segundos).
- **Prazo de expiração do token**: 2 horas a partir do login (definido em Clarifications). Sem refresh token, o cliente refaz login após esse prazo.
- **Política de senha**: de 8 a 128 caracteres, sem outras exigências de composição.
- **Comparação de email**: sem distinção de maiúsculas e minúsculas; espaços nas extremidades são ignorados.
- **Paginação do extrato**: tamanho de página padrão de 20 itens, máximo de 100, com total de itens informado. Valores ajustáveis no Plan.
- **Posição com cotação indisponível**: diferente de compra e venda, a posição é informativa; portanto é avaliada com a última cotação conhecida e sinalizada como defasada, de forma consistente com a tela de cotação (confirmado em Clarifications).
- **Registro de resgate no extrato**: quando uma venda liquida vários investimentos, o extrato mostra um resgate por investimento liquidado (confirmado em Clarifications); a soma dos valores e quantidades desses resgates é a da venda.
- **Valor investido do reinvestimento**: quantidade residual × preço original de compra, arredondado para baixo a 2 casas decimais. O reinvestimento não é cash flow: não altera saldo e não entra em SC-002.
- **Critério de conservação**: o critério original ("saldo + valor investido a preço de compra + valor resgatado = soma dos depósitos") não se sustenta aritmeticamente, pois o valor resgatado já retorna ao saldo e a valorização do bitcoin faria o lado esquerdo divergir dos depósitos. Foi substituído, com confirmação do autor (ver Clarifications), por SC-002 (identidade de caixa) e SC-003 (conservação de bitcoin).
- **Coleta periódica**: o processo de coleta roda enquanto a plataforma estiver em operação; interrupções da plataforma resultam em pontos ausentes, não em preenchimento retroativo.
- **Escala alvo**: 1.000 clientes simultâneos (definido em Clarifications). Não há meta definida para número total de clientes cadastrados ou de movimentações por cliente; o extrato paginado e o expurgo de 90 dias do histórico limitam o crescimento das consultas.
- **Volume do dia**: calculado a partir das movimentações de compra e resgate do dia corrente, sem necessidade de armazenamento próprio.
- **Notificações**: a plataforma possui um meio de envio de email configurado; o remetente e o conteúdo exato das mensagens são decisão do Plan, respeitando os dados mínimos exigidos em FR-014, FR-026 e FR-037.
- **Fora de escopo confirmado**: transferência financeira real, confirmação de email no cadastro, recuperação de senha, refresh token, outras criptomoedas, administração da plataforma, encerramento de conta e edição de perfil.
