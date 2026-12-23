# Melhorias e rastreabilidade

Este e o registro de propostas e evolucao do projeto. O comportamento em funcionamento fica nos [guias funcionais](../README.md). Uma proposta neste registro nao significa funcionalidade disponivel nem decisao de implementacao aprovada.

Revisao de codigo de referencia para esta discussao: `8773e83`. MEL-001 a MEL-005 surgiram na discussao inicial; MEL-006 a MEL-008 foram adicionadas no realinhamento do catalogo. Ao retomar o trabalho, confira as mudancas posteriores; essa referencia registra a origem da proposta, nao congela seu desenho.

## Registro de melhorias

O estado e a data de revisao ficam somente nesta tabela; as descricoes e discussoes ficam no documento vinculado. Os IDs sao permanentes e nao devem ser renumerados ou reutilizados.

### Heuristicas do catalogo inicial em discussao

Random Sampling e KNN Adaptive ja existem e sao concorrentes na comparacao; exhaustive e a referencia. As novas candidatas abaixo sao propostas, com prioridade inicial para Pattern Search e Simulated Annealing. O responsavel aprovou registrar esse caminho para discussao futura, sem iniciar implementacoes.

| ID | Melhoria | Estado | Revisado em | Evidencia atual |
| --- | --- | --- | --- | --- |
| MEL-006 | [Pattern Search](heuristics.md#mel-006-pattern-search) | proposta | 2026-10-20 | Primeira etapa sugerida; variante discreta, direcoes e passo ainda a definir. |
| MEL-007 | [Simulated Annealing](heuristics.md#mel-007-simulated-annealing) | proposta | 2026-10-20 | Primeira etapa sugerida; vizinhanca, temperatura e resfriamento ainda a definir. |
| MEL-008 | [Algoritmo Genetico (GA)](heuristics.md#mel-008-algoritmo-genetico-ga) | proposta | 2026-10-20 | Etapa posterior sugerida; representacao, populacao e operadores ainda a definir. |
| MEL-005 | [Otimizacao sequencial com TPE](heuristics.md#mel-005-otimizacao-sequencial-com-tpe) | proposta | 2026-10-20 | Mantida no catalogo proposto; representacao e integracao ainda nao decididas. |

### Infraestrutura de avaliacao (nao e heuristica)

| ID | Melhoria | Estado | Revisado em | Evidencia atual |
| --- | --- | --- | --- | --- |
| MEL-001 | [Avaliador offline e protocolo de comparacao](evaluation.md#mel-001-avaliador-offline) | proposta | 2026-10-20 | Separado dos concorrentes; sem implementacao ou campanha de validacao. |
| MEL-009 | [Percentual de falha por servico](#mel-009-percentual-de-falha-por-servico) | concluida | 2026-12-22 | `db8cb16` e 182 testes Java. No Kind, trafego confirmou modo continuo, janelas fixas por alvo e formato global. |
| MEL-010 | [Falhas com valores sorteados](#mel-010-falhas-com-valores-sorteados) | concluida | 2026-12-22 | `db8cb16`. No Kind, seed 42 reproduziu 12 transicoes planejadas no intervalo comparado, com tempos dentro dos limites. |

### Propostas anteriores adiadas

Preservadas por rastreabilidade, fora da prioridade inicial apos o realinhamento. Retomar se uma pergunta experimental justificar um comparador ou variante adicional; nao sao funcionalidades disponiveis.

| ID | Melhoria | Estado | Revisado em | Motivo / condicao de retomada |
| --- | --- | --- | --- | --- |
| MEL-002 | [Selecao por diversidade: space-filling](heuristics.md#mel-002-selecao-por-diversidade) | adiada | 2026-10-20 | Possivel comparador da inicializacao do KNN, fora do catalogo inicial escolhido. |
| MEL-003 | [Busca local com reinicios](heuristics.md#mel-003-busca-local-com-reinicios) | adiada | 2026-10-20 | Proposta generica anterior; priorizar discutir a variante definida de Pattern Search. IDs distintos preservam a diferenca. |
| MEL-004 | [KNN com exploracao epsilon-greedy](heuristics.md#mel-004-knn-com-exploracao-epsilon-greedy) | adiada | 2026-10-20 | Retomar se o estudo incluir analise especifica do mecanismo de exploracao do KNN. |

## MEL-009: Percentual de falha por servico

O Benchmark ja seleciona os servicos que recebem injecao, mas cada cenario usa a mesma taxa para todos esses alvos. A proposta e permitir taxas distintas por servico no Benchmark, preservando a declaracao do Hipster Shop usada no estudo. As taxas continuam pertencendo ao contexto experimental definido pelo Benchmark.

**2026-12-22 — Discussao inicial.** A confirmar a combinacao de taxas, os modos suportados e os parametros compartilhados entre alvos. Validacao proposta em Kubernetes local com Docker: observar trafego em pelo menos dois servicos sob taxas distintas e conferir a compatibilidade do formato atual.

**2026-12-22 — Escopo em refinamento.** Um cenario pode aplicar taxas distintas simultaneamente. No modo temporal, cada alvo pode ter sua propria linha do tempo de falha e recuperacao. No modo continuo, cada alvo pode ter sua propria taxa. Permanecem em discussao o formato da declaracao, os parametros compartilhados e a possibilidade de misturar modos na mesma execucao.

**2026-12-22 — Execucao acordada.** Cada cenario usa um unico modo de injecao e compartilha o tipo de falha e o codigo de erro. No modo temporal, os alvos partem do mesmo inicio da carga, com intervalos saudaveis, duracoes e repeticao definidos por alvo. Falta confirmar o formato da declaracao e sua relacao com o formato global.

**2026-12-22 — Formato aprovado.** `fault.serviceFaults` mapeia cada servico a sua taxa e, no modo temporal, a suas janelas e repeticao. O Benchmark aceita o formato global existente ou `serviceFaults`. Declarar ambos gera erro. O Benchmark do Hipster Shop permanece como esta. O aceite inclui observar no Kind local taxas e janelas distintas em dois alvos, verificar o modo continuo e confirmar a compatibilidade do formato atual.

**2026-12-22 — Verificacao.** Os CRDs de Benchmark e Scenario armazenam os perfis. No Kind local, a admissao rejeitou a declaracao mista inclusive com uma lista global vazia. O Envoy registrou 19,2% e 79,2% de respostas HTTP 503 durante as janelas fixas de 20% e 80%, e 0% fora delas. As taxas observadas no modo continuo foram 0% e 100%, com restauracao do ambiente. Na declaracao global, ambos os alvos tiveram 100% durante a janela e 0% fora dela. A verificacao aguardou os Jobs e os resultados gravados porque a fila chegou a indicar `finished` antes da gravacao.

**2026-12-22 — Migracao do overlay.** O Benchmark Hipster Shop passou a usar `serviceFaults` com 100% para Checkout, Payment e Shipping. As janelas fixas mantiveram 5 s saudaveis e 10 s de injecao em repeticao. O manifesto passou na admissao em dry-run no Kind local. A campanha Hipster Shop ainda depende de uma execucao com as imagens da aplicacao alvo.

## MEL-010: Falhas com valores sorteados

Janelas fixas por servico permitem deslocar as falhas entre alvos, mas mantem os mesmos tempos a cada repeticao. A proposta e permitir que valores do perfil sejam sorteados durante o experimento. Se os sorteios forem independentes, janelas podem coincidir por acaso. O Benchmark usado no estudo permanece com o perfil existente.

**2026-12-22 — Discussao inicial.** Definir quais valores variam por ciclo, se a sobreposicao casual e permitida e como reproduzir os sorteios para comparar configuracoes. Validacao proposta: conferir a variacao no trafego e, se houver seed, reproduzir a linha do tempo planejada em uma nova execucao.

**2026-12-22 — Escopo aprovado.** Sortear os tempos saudavel e com injecao por servico a cada ciclo. O percentual permanece fixo. A distribuicao e uniforme entre limites inteiros inclusivos e a seed reproduz a sequencia planejada de cada alvo. As janelas podem coincidir. Os criterios de aceite e a declaracao suportada estao no [guia de injecao de falhas](../fault-windows.md).

**2026-12-22 — Verificacao.** Duas execucoes com seed 42 reproduziram as 12 transicoes planejadas antes de 12,5 s, incluindo suas taxas e alvos. Os tempos saudaveis e de injecao variaram por alvo dentro dos limites, com 0% de falhas observadas nos intervalos saudaveis medidos. Na primeira execucao da imagem final, as taxas observadas em janela foram 19,3% e 77,7%, ante 20% e 80% configurados. O teste tambem executou cenarios que exigiram limitar o comprimento do nome do Job.

## Como discutir e executar uma melhoria

1. Registre uma nova ideia com o proximo ID, problema/hipotese, proposta minima, limites e criterio de verificacao. Pode comecar como uma secao em um documento existente; crie um arquivo proprio apenas se a discussao precisar desse espaco.
2. Antes de implementar, registre o escopo acordado no pedido ou na discussao com o responsavel: comportamento esperado, parametros, criterio de aceite e questoes pendentes. Esclareca decisoes que bloqueiem o trabalho; nao exija nova confirmacao do que ja foi autorizado. Registre a decisao na secao da proposta e atualize o estado. Uma sugestao isolada nao equivale a um compromisso de implementacao.
3. Referencie o ID na issue/PR, quando houver, ou na mensagem do commit de implementacao. Registre os links/hashes resultantes na proposta para fechar a ligacao entre motivacao, codigo e evidencia. Uma issue externa nao e obrigatoria.
4. Na mesma alteracao que implementar, modificar, adiar ou descartar a melhoria, atualize a linha do registro, a data de revisao e a secao afetada. Registre a razao de mudancas de escopo e os itens pendentes. Mude tambem a documentacao funcional quando o comportamento implementado mudar.
5. Ao retomar uma proposta, confira a revisao atual do codigo antes de seguir o texto. Atualize a data somente depois dessa revisao ou de uma mudanca real. Se a solucao ja existir, ligue a evidencia e ajuste o estado em vez de implementa-la novamente.

## Estados

- `proposta`: ideia em discussao; escopo ou implementacao ainda nao aprovados.
- `planejada`: escopo e criterios de aceite acordados, ainda sem implementacao iniciada.
- `em-andamento`: implementacao iniciada; registre issue/branch/commit quando disponivel.
- `em-validacao`: comportamento implementado, mas ainda ha verificacoes acordadas pendentes.
- `concluida`: escopo acordado entregue, com evidencia das verificacoes e guias funcionais atualizados.
- `adiada` ou `descartada`: registre o motivo e, para adiamento, a condicao para retomar. Preserve a proposta e sua historia.

`Concluida` nao significa superioridade cientifica sobre outra estrategia. O resultado pode ser neutro ou desfavoravel; registre o que os dados sustentam, sem alterar retroativamente a hipotese para esconder um resultado negativo.

## Evidencia e atualizacao

Ao evoluir uma proposta, acrescente uma entrada curta de discussao: data, ID, decisao/observacao, justificativa e proximo passo. Corrija o resumo vigente, preservando o motivo das decisoes anteriores quando ele ainda for relevante. O historico detalhado de edicoes permanece no Git.

Para uma implementacao, registre os arquivos/interfaces afetados, commit/PR e verificacoes executadas. Para um experimento, registre a revisao, parametros, seeds, datasets e artefatos publicaveis, distinguindo execucao real de replay; veja [execucao de experimentos](../running-experiments.md). Nao inclua destinos SSH, credenciais ou identificadores particulares de infraestrutura.

Um ADR so e necessario quando houver uma decisao arquitetural duravel com trade-offs; nao crie um ADR para cada melhoria. Antes de encerrar o trabalho, confira se a proposta descreve o estado real e se os campos pendentes continuam explicitos. Nao marque como validado um resultado que nao foi observado.
