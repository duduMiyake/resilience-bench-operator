# Modelo de dominio

Os conceitos abaixo correspondem aos recursos e objetos usados pelo operador. A declaracao concreta fica nos manifests Kubernetes; os modelos Java estao em `resilience-bench/operator/src/main/java/io/resiliencebench/resources`.

| Conceito | Papel |
| --- | --- |
| `Benchmark` | Define o experimento: workload, espaco de configuracao, falhas e estrategia de selecao. |
| `Workload` | Define a carga executada, incluindo configuracao do script e parametros de execucao. |
| `Scenario` | Uma execucao concreta que combina workload/carga, falha e configuracoes aplicadas aos servicos/conectores. |
| `ExecutionQueue` (`Queue`) | Mantem a ordem e o estado dos cenarios selecionados para um benchmark. |
| `ResilientService` | Identifica o Deployment alvo por selector e declara variaveis de ambiente do servico. |
| `Connector` | Relaciona servicos no contexto do cenario e carrega configuracoes/padroes aplicaveis. |
| `Fault` | Descreve a falha injetada, como atraso ou aborto de requisicoes. |
| Janela de falha | Periodo em que um alvo recebe injecao de falha, precedido por um intervalo saudavel. |
| Perfil de falha por servico | Taxa de injecao de um servico alvo e, no modo temporal, suas janelas fixas ou sorteadas e a regra de repeticao. |
| `IstioPattern` | Descreve uma configuracao de resiliencia aplicada via Istio, como retry, timeout ou circuit breaker. |
| `ResilienceConfiguration` | Chave dos conectores e parametros de resiliencia usada para agrupar configuracoes equivalentes. |
| `HeuristicDecision` | Registro de uma escolha da estrategia para avaliar uma configuracao de resiliencia. |

## Relacoes e ciclo

Um `Benchmark` referencia um `Workload` e declara templates que o `ScenarioFactory` expande em `Scenario`s. A estrategia pode selecionar cenarios diretamente ou selecionar configuracoes de resiliencia, que entao correspondem aos cenarios concretos obrigatorios. Os cenarios selecionados entram numa `ExecutionQueue`; a execucao produz resultados por cenario e, para estrategias adaptativas, resultados agregados por configuracao.

Carga e configuracao de falha definem o contexto experimental. O formato global gera um contexto por taxa declarada. Com `serviceFaults`, o conjunto dos perfis de todos os alvos do template compoe um contexto de falha. Os alvos recebem a injecao na mesma execucao e os sorteios de tempo ocorrem dentro dela. As estrategias mantem os contextos declarados fixos e escolhem as configuracoes de resiliencia a avaliar.

Os schemas autoritativos dos recursos estao em [`crd/`](../crd/); exemplos completos estao em [`samples/`](../samples/).

## Nomes conceituais e nomes no codigo

Somente `Benchmark`, `Workload`, `Scenario`, `Queue` e `ResilientService` sao CRDs do projeto. O Kind `Queue` corresponde a classe Java `ExecutionQueue`; `ResilienceConfiguration` e `HeuristicDecision` sao conceitos do processo de selecao/trace, nao recursos que se aplicam com `kubectl`. No codigo, procure `ResilienceConfigurationKey` e `ConfigurationSelectionDecision`.

Cada item de fila usa os valores serializados `pending`, `running` e `finished`. Os identificadores Java `PENDING`, `RUNNING` e `FINISHED` representam essas strings em minusculas. Um item finalizado por cache nao representa uma nova medicao.

Duas configuracoes de retry avaliadas em duas cargas e tres contextos de falha geram doze cenarios concretos. O orcamento e de duas configuracoes, e a fila precisa concluir doze execucoes ou replays. Consulte [heuristicas de selecao](heuristicas-de-selecao.md) para agregacao e parametros de orcamento.
