package io.resiliencebench.execution.steps;

import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientException;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.resiliencebench.resources.queue.ExecutionQueue;
import io.resiliencebench.resources.queue.ExecutionQueueItem;
import io.resiliencebench.resources.queue.ExecutionQueueStatus;
import io.resiliencebench.resources.scenario.Scenario;
import io.resiliencebench.support.CustomResourceRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;

import static io.resiliencebench.resources.queue.ExecutionQueueItem.Status.*;
import static java.time.Duration.ofSeconds;
import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;

@Service
public class UpdateStatusQueueStep extends ExecutorStep {
  private final CustomResourceRepository<ExecutionQueue> executionRepository;
  private final RetryConfig retryConfig;

  public UpdateStatusQueueStep(KubernetesClient kubernetesClient, CustomResourceRepository<ExecutionQueue> executionRepository) {
    super(kubernetesClient);
    this.executionRepository = executionRepository;
    this.retryConfig = RetryConfig.custom()
            .retryExceptions(KubernetesClientException.class)
            .waitDuration(ofSeconds(1))
            .maxAttempts(3)
            .build();
  }

  @Override
  protected boolean isApplicable(Scenario scenario) {
    return true;
  }

  @Override
  public void internalExecute(Scenario scenario, ExecutionQueue executionQueue) {
    transition(scenario, executionQueue, PENDING, RUNNING);
  }

  public void finish(Scenario scenario, ExecutionQueue executionQueue) {
    transition(scenario, executionQueue, RUNNING, FINISHED);
  }

  private void transition(Scenario scenario, ExecutionQueue executionQueue, String expected, String target) {
    var namespace = scenario.getMetadata().getNamespace();
    var queueName = executionQueue.getMetadata().getName();
    var scenarioName = scenario.getMetadata().getName();
    Retry.of("updateQueueItem", retryConfig).executeRunnable(() -> {
      var queue = executionRepository.get(namespace, queueName);
      var item = queue.getItem(scenarioName);
      if (expected.equals(item.getStatus())) {
        var now = Instant.now().toString();
        if (RUNNING.equals(target)) {
          item.setStartedAt(now);
        } else {
          item.setFinishedAt(now);
        }
        item.setStatus(target);
        queue = executionRepository.update(queue);
      } else if (!target.equals(item.getStatus())) {
        throw new IllegalStateException("Cannot move scenario " + scenarioName + " from "
                + item.getStatus() + " to " + target);
      }
      var counts = queue.getSpec().getItems().stream().collect(groupingBy(ExecutionQueueItem::getStatus, counting()));
      queue.setStatus(new ExecutionQueueStatus(
              counts.getOrDefault(RUNNING, 0L),
              counts.getOrDefault(PENDING, 0L),
              counts.getOrDefault(FINISHED, 0L),
              counts.getOrDefault(FAILED, 0L)));
      executionRepository.updateStatus(queue);
    });
  }
}
