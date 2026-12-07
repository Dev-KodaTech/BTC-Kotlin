# Bitcoins Constitution

Esta Constitution define os princípios permanentes de engenharia e arquitetura do projeto
**Bitcoins**, um aplicativo multitenant de investimento em bitcoins. Ela estabelece *o que* deve
ser sempre verdadeiro no projeto; *como* isso é realizado pertence ao Plan.

As palavras MUST, MUST NOT, SHOULD, SHOULD NOT e MAY são normativas: MUST e MUST NOT são
obrigatórias; SHOULD e SHOULD NOT admitem exceção apenas com justificativa registrada; MAY indica
opção livre.

## Core Principles

### I. Arquitetura em Camadas

- A aplicação MUST ser organizada em camadas com responsabilidades distintas e explícitas.
- As dependências MUST apontar sempre em direção ao domínio; o domínio MUST NOT depender de
  nenhuma outra camada.
- A lógica de negócio MUST permanecer independente da interface do usuário e da infraestrutura.
- Camadas externas MUST se comunicar com as internas apenas por contratos definidos pelas
  camadas internas.
- A composição das dependências MUST ocorrer exclusivamente na borda da aplicação.

**Rationale**: evita que mudanças de interface ou de infraestrutura se propaguem para as regras
de negócio, e que o sistema se torne um bloco acoplado impossível de testar ou evoluir em partes.

### II. Lógica de Negócio Isolada

- Toda regra de negócio MUST residir em uma camada própria, independente da interface do usuário
  e da infraestrutura.
- A interface MUST limitar-se a coletar entradas do usuário e apresentar resultados.
- A interface MUST NOT conter decisões de negócio, incluindo validações de regra, cálculos e
  políticas.
- A infraestrutura MUST NOT conter decisões de negócio; ela apenas executa o que o domínio
  determina.
- Cada regra de negócio SHOULD existir em um único lugar.

**Rationale**: evita regras duplicadas e divergentes espalhadas por telas e integrações, o que em
uma aplicação financeira resulta em comportamento inconsistente e difícil de auditar.

### III. Erro como Valor

- Falhas previsíveis MUST ser representadas por resultados explícitos de sucesso ou erro.
- Exceções MUST NOT ser propagadas entre camadas.
- Exceções MUST permanecer restritas às fronteiras com a infraestrutura, onde MUST ser
  convertidas em resultados explícitos antes de cruzarem para dentro da aplicação.
- Os erros possíveis de uma operação MUST fazer parte do seu contrato.
- Um erro MUST NOT ser descartado silenciosamente; quem o recebe MUST tratá-lo ou repassá-lo
  explicitamente.

**Rationale**: evita fluxos de falha invisíveis e não tratados, tornando cada caminho de erro
visível no contrato e obrigatório de ser considerado por quem o consome.

### IV. Desenvolvimento Guiado por Testes

- Todo comportamento novo MUST ser especificado por testes automatizados antes ou durante sua
  implementação, nunca depois de concluída.
- O desenvolvimento MUST avançar em pequenas iterações, cada uma validada por testes.
- Uma alteração MUST NOT ser considerada concluída enquanto houver teste falhando.
- Refatorações MUST preservar o comportamento coberto pelos testes existentes.
- Os testes SHOULD verificar comportamento observável, não detalhes internos de implementação.
- A correção de um defeito SHOULD começar por um teste que o reproduza.

**Rationale**: evita regressões e comportamento não verificado, e garante uma rede de segurança
que permite refatorar com confiança.

### V. Simplicidade

- O projeto MUST permanecer deliberadamente simples.
- Funcionalidades, abstrações e pontos de extensão não exigidos pelo escopo atual MUST NOT ser
  implementados (YAGNI).
- O código MUST priorizar legibilidade, baixo acoplamento e facilidade de manutenção.
- Entre duas soluções que atendem ao requisito, a mais simples SHOULD ser a escolhida.
- Toda complexidade adicional MUST ser justificada por uma necessidade concreta e registrada.

**Rationale**: evita complexidade especulativa, que aumenta o custo de manutenção e a superfície
de defeitos sem entregar valor ao escopo.

### VI. Agnosticismo Tecnológico

- Esta Constitution MUST NOT impor linguagem, framework, biblioteca, banco de dados, arquitetura
  de interface, padrão de gerenciamento de estado ou qualquer tecnologia específica.
- Escolhas tecnológicas MUST ser feitas e registradas exclusivamente no Plan.
- Uma escolha tecnológica MUST NOT violar os demais princípios desta Constitution.
- Emendas que introduzam tecnologia específica neste documento MUST ser rejeitadas.

**Rationale**: evita que a Constitution se torne obsoleta a cada troca de tecnologia e mantém os
princípios válidos independentemente das ferramentas adotadas.

## Engineering Standards

Os padrões abaixo consolidam as práticas gerais do projeto. Eles detalham os princípios e, em
caso de conflito, os princípios prevalecem.

- **SOLID**: o código MUST respeitar responsabilidade única, aberto/fechado, substituição de
  Liskov, segregação de interfaces e inversão de dependência.
- **Clean Code**: nomes MUST revelar intenção; unidades de código SHOULD ser pequenas e coesas;
  duplicação de conhecimento SHOULD ser eliminada; código morto MUST NOT ser mantido.
- **Clean Architecture**: aplica-se conforme o Princípio I; regras de negócio no centro,
  detalhes na periferia.
- **Test-Driven Development**: aplica-se conforme o Princípio IV.
- **Error as Value**: aplica-se conforme o Princípio III.
- **Separação de Responsabilidades**: cada módulo MUST ter um propósito único e claro. Por ser
  uma aplicação multitenant, o isolamento entre tenants MUST ser garantido como regra do sistema:
  dados e operações de um tenant MUST NOT ser acessíveis a outro.
- **Padrões de Arquitetura**: padrões reconhecidos (DDD, Hexagonal, Onion, Clean, CQRS, entre
  outros) MAY ser adotados quando resolverem um problema concreto. A escolha MUST ser registrada
  no Plan e MUST respeitar os Princípios I, II e V.
- **Semântica HTTP**: toda interface exposta via HTTP MUST usar os verbos conforme sua semântica
  (leitura, criação, substituição, alteração parcial, remoção), respeitando segurança e
  idempotência, e MUST retornar códigos de resposta que reflitam com precisão o resultado da
  operação. Um erro MUST NOT ser retornado com código de sucesso.
- **Padronização e Sintaxe**: o código MUST seguir um único padrão de estilo, nomenclatura e
  formatação, definido no Plan e verificado de forma automatizada. Código fora do padrão
  MUST NOT ser integrado.

## Workflow

O desenvolvimento segue as etapas abaixo, nesta ordem. Uma etapa MUST NOT começar sem que a
anterior esteja concluída.

1. **Constitution**: define os princípios permanentes; é a referência para todas as etapas.
2. **Spec**: descreve o que será construído e por quê, sem decisões de tecnologia.
3. **Plan**: define como construir, incluindo todas as escolhas tecnológicas, e MUST demonstrar
   conformidade com esta Constitution.
4. **Tasks**: decompõe o Plan em tarefas pequenas, ordenadas e verificáveis.
5. **Implementação**: executa as tasks em pequenas iterações, conforme o Princípio IV.
6. **Testes**: valida que todo o comportamento especificado está coberto e que todos os testes
   passam.
7. **Revisão**: verifica a conformidade da entrega com a Spec, o Plan e esta Constitution antes
   da integração.

## Governance

Esta Constitution prevalece sobre qualquer outra prática, documento ou convenção do projeto. Em
caso de conflito, a Constitution vence.

**Versionamento semântico** (MAJOR.MINOR.PATCH):

- **MAJOR**: remoção ou redefinição incompatível de um princípio ou regra de governança.
- **MINOR**: adição de princípio ou seção, ou expansão material de orientação existente.
- **PATCH**: esclarecimentos, correções de redação e ajustes sem mudança de significado.

**Emendas**:

1. Toda emenda MUST ser proposta por escrito, contendo o texto alterado, a motivação e o impacto
   esperado.
2. A proposta MUST indicar o tipo de incremento de versão e justificá-lo.
3. A emenda MUST ser revisada e aprovada pelos responsáveis pelo projeto antes de entrar em
   vigor.
4. Uma vez aprovada, a versão e a data de última emenda MUST ser atualizadas neste documento.

**Compatibilidade entre versões**:

- Versões MINOR e PATCH MUST ser compatíveis com a anterior: artefatos conformes à versão
  anterior permanecem conformes.
- Uma versão MAJOR MAY quebrar compatibilidade; nesse caso, a emenda MUST incluir um plano de
  migração para Specs, Plans e código afetados.
- Todo Plan MUST declarar a versão da Constitution com a qual está conforme.

**Revisão obrigatória**:

- A Constitution MUST ser revisada sempre que ocorrer uma alteração arquitetural permanente no
  projeto. Se a alteração contrariar o texto vigente, ela MUST NOT ser adotada antes da
  aprovação da emenda correspondente.
- Toda revisão de entrega MUST verificar a conformidade com esta Constitution.
- Desvios MUST ser corrigidos ou formalizados por emenda; desvios MUST NOT ser tolerados
  informalmente.

**Version**: 1.0.0 | **Ratified**: 2026-12-06 | **Last Amended**: 2026-12-06
