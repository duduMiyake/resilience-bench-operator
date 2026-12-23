# Injeção de falhas contínua e por janelas

No modo contínuo, o operador configura `FAULT_PERCENTAGE` antes da carga. No modo temporal, ele altera o filtro de falha do Envoy durante a execução, sem reiniciar o serviço. Um cenário pode usar o formato global ou declarar os perfis dos alvos em `serviceFaults`. O modo temporal parte do [ResilienceBench de referência](https://github.com/cmendesce/resilience-bench/pull/6).

## Forma global

Em `Benchmark.spec.scenarios[].fault`, `services` lista os alvos e cada entrada de `percentages` gera um cenário com uma taxa compartilhada entre eles.

```yaml
fault:
  provider: envoy
  services: [paymentservice]
  percentages: [50, 100]
  type: abort
  grpcStatus: 14 # UNAVAILABLE
  windows:
    - start: 2000
      duration: 5000
  repeat: true
```

O exemplo gera cenários separados de 50% e 100% **dentro** da janela: 2 s sem injeção, 5 s com falha, e repete até o fim da carga. Fora de cada janela, a taxa de injeção é zero. Cada `start` é uma espera desde o final da janela anterior (ou desde o início do cenário na primeira). Sem `repeat`, a lista roda uma única vez. Intervalos são inteiros em milissegundos, com `start >= 0` e `duration > 0`. Para repetir, pelo menos um intervalo saudável deve ser positivo.

Para `abort` use `status` (HTTP) ou `grpcStatus` (gRPC); para `type: delay`, use o campo `duration` diretamente dentro de `fault` como o atraso de cada requisição atingida. Esse atraso é independente da duração da janela. Carga, taxas e conectores continuam sendo definidos pelo benchmark; as heurísticas continuam escolhendo apenas configurações.

## Perfis por serviço

Use `serviceFaults` em `Benchmark.spec.scenarios[].fault` para declarar uma taxa de injeção por `ResilientService`. Cada template com `serviceFaults` descreve um perfil de falha para todas as configurações de resiliência que serão avaliadas naquele contexto. A admissão do CRD e a geração de cenários rejeitam a combinação de `serviceFaults` com `percentages`, `services`, `windows` ou `repeat` globais no mesmo cenário.

```yaml
fault:
  provider: envoy
  type: abort
  grpcStatus: 14
  seed: 42
  serviceFaults:
    paymentservice:
      percentage: 20
      randomWindow:
        start: { min: 2000, max: 5000 }
        duration: { min: 1000, max: 3000 }
      repeat: true
    shippingservice:
      percentage: 80
      windows: [{ start: 4000, duration: 4000 }]
      repeat: true
```

- No modo temporal, cada alvo escolhe `windows` fixas ou `randomWindow`. Todos usam o mesmo início de carga e compartilham o tipo e os parâmetros da falha. A duração e o intervalo saudável de um serviço podem diferir dos demais, e as janelas podem se sobrepor.
- `percentage` é a porcentagem de requisições selecionada pelo filtro. Dentro de uma janela, `100` aplica a falha a cada requisição elegível, e `80` corresponde a uma probabilidade de 80% por requisição. Entre janelas, a taxa de injeção é zero.
- `randomWindow` exige `fault.seed`. A cada ciclo o operador sorteia, de forma uniforme e independente por serviço, um inteiro em cada faixa inclusiva, em milissegundos. `start` mede o intervalo saudável desde o final da janela anterior ou desde o início da carga. `duration` é o tempo de injeção e deve ser positivo. Com `repeat: true`, o mínimo de `start` também deve ser positivo. O percentual fica fixo. A mesma seed reproduz os tempos planejados para o mesmo serviço e perfil.
- No modo contínuo, declare só `percentage` em cada entrada. Todos os alvos do cenário usam esse modo. O operador aplica `FAULT_PERCENTAGE` ao contêiner indicado por `resiliencebench.io/container` em cada `ResilientService` e restaura o ambiente após o cenário.
- O resultado inclui `fault_service_faults` e, quando definida, `fault_seed`. Nas execuções temporais, `faultTransitions` inclui `service`, `phase`, `plannedMs`, `acknowledgedMs` e `percentage` por transição. A ordem das entradas em `serviceFaults` não altera a identidade do contexto no cache. Mudanças nas janelas, percentuais ou seed distinguem novos contextos.

## Pré-requisitos e limites do modo temporal

- Use uma aplicação de teste isolada, com uma réplica pronta por serviço alvo. Cada `ResilientService` precisa da anotação `resiliencebench.io/envoy-service` indicando um Service ClusterIP seletor no mesmo namespace, com uma porta administrativa nomeada `envoy` que alcance a réplica. Restrinja o acesso administrativo do Envoy à infraestrutura do benchmark; não exponha a API para fora do cluster.
- O Envoy do alvo precisa de `admin_layer` e do filtro HTTP de injeção configurado para o tipo de falha. O operador envia as chaves de runtime padrão do Envoy. A API deve permitir `POST /runtime_modify` e `GET /runtime`. No Hipster Shop, os Services de pagamento, checkout e envio declaram a porta administrativa `envoy`. Confirme que as imagens implantadas atendem a essas chamadas e que a injeção altera o tráfego antes de coletar dados.
- Use um job com k6 que suporte `run --paused` e a REST API local. O Operator usa `pods/portforward` para alcançar a API ligada a `127.0.0.1` no pod; nenhum Service do k6 é criado. A linha do tempo começa imediatamente antes de liberar o k6 (o tempo de rede e a inicialização da carga ainda podem deslocar a primeira chamada; se o script tiver `setup()`, esse tempo conta antes da primeira iteração). O Operator espera até 5 minutos pelo início do k6 e o Job temporal tem prazo de 6 horas, sem repetição automática. Configure carga suficiente para atravessar pelo menos uma lista completa e também medir a recuperação.
- O resultado e o trace registram `faultWindowsStarted`, `faultWindowsCompleted`, `scenarioDurationMs` e `faultTransitions` (tempo planejado e confirmado). Uma resposta 2xx da API administrativa confirma a operação, não o efeito real sobre o cliente. Se uma transição não for confirmada, a carga terminar cedo, o Job falhar ou não houver resultado, o cenário marca a fila como falha e não agrega nem reutiliza o resultado. Os perfis temporais têm uma chave de cache distinta do modelo antigo.
- A limpeza tenta zerar a falha e cancelar as janelas restantes. Se o reset não puder ser confirmado, confira o Envoy e restaure o estado antes de repetir. Um desligamento forçado do operador pode interromper a limpeza. Na limpeza, o Operator zera a injeção e remove os overrides usados pelo modo temporal, devolvendo o controle à configuração de base. Reserve essas chaves administrativas para o Operator durante os ensaios. Como o Operator reutiliza a fila existente, para aplicar um perfil novo siga o [procedimento de nova rodada](running-experiments.md).

## Validação no cluster de teste

1. Use um único `paymentservice`, sem retry, a 100%, com uma janela de abort e duração da carga que cubra a recuperação. Compare sucesso, `UNAVAILABLE` durante a janela, e sucesso novamente (sem reinício do pod). Verifique as transições confirmadas e o tráfego, não apenas o status da API.
2. Repita com duas janelas de início relativo e `repeat: true`; confira os intervalos saudáveis e o número de ocorrências. Teste também 50%, atraso e o cenário legado sem janelas.
3. Cancele um Job durante a janela e simule indisponibilidade da API administrativa no ambiente de teste. Confirme que o Operator não agrega nem grava no cache uma execução inválida.
4. Para `serviceFaults`, envie tráfego a dois serviços e compare as taxas de cada um dentro e fora de suas janelas. Com `randomWindow`, repita o Benchmark com a mesma seed e compare `plannedMs` por alvo e fase. Compare as medições também com `acknowledgedMs`, pois a latência entre o início do operador e a primeira requisição pode variar.

Use os tempos de `faultTransitions` para reconstruir as janelas e suas sobreposições. Uma janela repetida pode começar perto do fim da carga e aparecer no resultado apenas com a transição de início. Nas sondagens com k6, o relógio do cliente pode começar na primeira requisição. Separe as amostras próximas das transições ao estimar a taxa de falhas dentro de cada janela.
