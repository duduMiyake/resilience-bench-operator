package io.resiliencebench.execution.steps;

import io.fabric8.kubernetes.api.model.ObjectMetaBuilder;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientException;
import io.resiliencebench.resources.queue.ExecutionQueue;
import io.resiliencebench.resources.queue.ExecutionQueueItem;
import io.resiliencebench.resources.queue.ExecutionQueueSpec;
import io.resiliencebench.resources.scenario.Scenario;
import io.resiliencebench.support.CustomResourceRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class UpdateStatusQueueStepTest {
  @Test
  @SuppressWarnings("unchecked")
  void retriesPublishingStatusWithoutCompletingTheItemDuringPreparation() {
    CustomResourceRepository<ExecutionQueue> repository = mock(CustomResourceRepository.class);
    var scenario = new Scenario();
    scenario.setMetadata(new ObjectMetaBuilder().withName("scenario").withNamespace("test").build());
    var item = new ExecutionQueueItem("scenario", "/results/item.json");
    var spec = new ExecutionQueueSpec("/results/results.json", List.of(item), "benchmark");
    var queueMeta = new ObjectMetaBuilder().withName("queue").withNamespace("test");
    var original = new ExecutionQueue(spec, queueMeta.withResourceVersion("1").build());
    var persisted = new ExecutionQueue(spec, queueMeta.withResourceVersion("2").build());
    when(repository.get("test", "queue")).thenReturn(original, persisted);
    when(repository.update(original)).thenReturn(persisted);
    when(repository.updateStatus(persisted))
            .thenThrow(new KubernetesClientException("status conflict"))
            .thenReturn(persisted);
    var step = new UpdateStatusQueueStep(mock(KubernetesClient.class), repository);

    step.execute(scenario, original);

    assertEquals(ExecutionQueueItem.Status.RUNNING, item.getStatus());
    assertEquals(1, persisted.getStatus().getRunning());
    verify(repository).update(original);
    verify(repository, times(2)).updateStatus(persisted);

    when(repository.update(persisted)).thenReturn(persisted);
    step.finish(scenario, persisted);
    step.finish(scenario, persisted);

    assertEquals(ExecutionQueueItem.Status.FINISHED, item.getStatus());
    assertEquals(1, persisted.getStatus().getFinished());
    verify(repository).update(persisted);
  }
}
