package io.resiliencebench.execution.steps.k6;

import io.fabric8.kubernetes.api.model.*;
import io.fabric8.kubernetes.api.model.batch.v1.Job;
import io.fabric8.kubernetes.api.model.batch.v1.JobBuilder;
import io.resiliencebench.resources.queue.ExecutionQueueItem;
import io.resiliencebench.resources.scenario.Scenario;
import io.resiliencebench.resources.scenario.ScenarioWorkload;
import io.resiliencebench.resources.workload.Workload;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.resiliencebench.support.Annotations.*;

@Service
public class K6JobFactory {

  static final long TEMPORAL_JOB_DEADLINE_SECONDS = 6 * 60 * 60;

  private static final String DEFAULT_AWS_CREDENTIALS_SECRET = "aws-credentials";
  private static final int MAX_JOB_NAME_LENGTH = 63;

  public K6JobFactory() {
  }

  public Job create(Scenario scenario, Workload workload, ExecutionQueueItem executionQueueItem) {
    var meta = createMeta(scenario, workload);
    var fault = scenario.getSpec().getFault();
    var temporal = fault != null && fault.hasWindows();
    var container = createK6Container(scenario.getSpec().getWorkload(), workload, executionQueueItem);
    var k6Command = temporal
            ? List.of("k6", "run", "--paused", "--address", "127.0.0.1:6565", "/scripts/k6.js")
            : List.of("k6", "run", "/scripts/k6.js");
    if (temporal) {
      // The operator opens a pod-local port-forward after the scheduler is ready.
      container.setCommand(k6Command);
    }
    if (!isCloudStorageEnabled()) {
      container.setCommand(localStorageCommand(k6Command));
    }
    return new JobBuilder()
            .withMetadata(meta)
            .withNewSpec()
            .withNewTemplate()
            .withNewMetadata()
            .addToAnnotations("sidecar.istio.io/inject", "false")
            .endMetadata()
            .withNewSpec()
            .withRestartPolicy("Never")
            .withNodeSelector(resolveNodeSelector())
            .withContainers(container)
            .withVolumes(createVolumes(workload))
            .endSpec()
            .endTemplate()
            .withBackoffLimit(temporal ? 0 : 4)
            .withActiveDeadlineSeconds(temporal ? TEMPORAL_JOB_DEADLINE_SECONDS : null)
            .endSpec()
            .build();
  }

  public ObjectMeta createMeta(Scenario scenario, Workload workload) {
    var name = workload.getMetadata().getName() + "-" + scenario.getMetadata().getName();
    var fault = scenario.getSpec().getFault();
    if (fault != null && fault.getServiceFaults() != null && name.length() > MAX_JOB_NAME_LENGTH) {
      var suffix = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
      name = name.substring(0, MAX_JOB_NAME_LENGTH - suffix.length() - 1) + "-" + suffix;
    }
    return new ObjectMetaBuilder()
            .withName(name)
            .withNamespace(workload.getMetadata().getNamespace())
            .withLabels(Map.of("app", "k6"))
            .addToAnnotations(CREATED_BY, "resiliencebench-operator")
            .addToAnnotations(SCENARIO, scenario.getMetadata().getName())
            .addToAnnotations(WORKLOAD, workload.getMetadata().getName())
            .build();
  }

  private List<EnvVar> resolveEnvVars(Workload workload, ScenarioWorkload scenarioWorkload, ExecutionQueueItem executionQueueItem) {
    List<EnvVar> envs = new ArrayList<>();

    envs.add(new EnvVar("OUTPUT_PATH", executionQueueItem.getResultFile(), null));
    envs.add(new EnvVar("VIRTUAL_USERS", String.valueOf(scenarioWorkload.getUsers()), null));
    for (var item : workload.getSpec().getOptions()) {
      envs.add(new EnvVar(item.getName(), item.getValue().asText(), null));
    }
    addCloudStorageEnvVars(envs);
    return envs;
  }

  private void addCloudStorageEnvVars(List<EnvVar> envs) {
    if (!isCloudStorageEnabled()) {
      return;
    }
    addEnvIfPresent(envs, "AWS_REGION", System.getenv("AWS_REGION"));
    addEnvIfPresent(envs, "BUCKET_NAME", System.getenv("AWS_BUCKET_NAME"));
    addEnvIfPresent(envs, "AWS_BUCKET_NAME", System.getenv("AWS_BUCKET_NAME"));
    addEnvIfPresent(envs, "AWS_S3_PREFIX", System.getenv("AWS_S3_PREFIX"));

    var secretName = System.getenv().getOrDefault("AWS_CREDENTIALS_SECRET", DEFAULT_AWS_CREDENTIALS_SECRET);
    envs.add(new EnvVar("AWS_ACCESS_KEY_ID", null,
            new EnvVarSourceBuilder()
                    .withNewSecretKeyRef("access-key-id", secretName, false)
                    .build()));
    envs.add(new EnvVar("AWS_SECRET_ACCESS_KEY", null,
            new EnvVarSourceBuilder()
                    .withNewSecretKeyRef("secret-access-key", secretName, false)
                    .build()));
  }

  private boolean isCloudStorageEnabled() {
    var storageType = System.getenv("STORAGE_TYPE");
    return storageType != null && "CLOUD".equalsIgnoreCase(storageType);
  }

  static List<String> localStorageCommand(List<String> k6Command) {
    var command = new ArrayList<>(List.of(
            "/bin/sh",
            "-c",
            "mkdir -p \"$(dirname \"$OUTPUT_PATH\")\" && exec \"$@\"",
            "prepare-output-directory"));
    command.addAll(k6Command);
    return command;
  }

  private void addEnvIfPresent(List<EnvVar> envs, String name, String value) {
    if (value != null && !value.isBlank()) {
      envs.add(new EnvVar(name, value, null));
    }
  }

  private Map<String, String> resolveNodeSelector() {
    var rawNodeSelector = System.getenv("K6_NODE_SELECTOR");
    if (rawNodeSelector == null || rawNodeSelector.isBlank()) {
      return null;
    }

    Map<String, String> nodeSelector = new HashMap<>();
    for (var item : rawNodeSelector.split(",")) {
      var pair = item.trim().split("=", 2);
      if (pair.length == 2 && !pair[0].isBlank() && !pair[1].isBlank()) {
        nodeSelector.put(pair[0].trim(), pair[1].trim());
      }
    }
    return nodeSelector.isEmpty() ? null : nodeSelector;
  }

  public Container createK6Container(ScenarioWorkload scenarioWorkload, Workload workload, ExecutionQueueItem executionQueueItem) {
    var container = new ContainerBuilder()
            .withName("k6")
            .withImage(workload.getSpec().getK6ContainerImage())
            .withCommand("k6", "run", "/scripts/k6.js")
            .withImagePullPolicy("IfNotPresent")
            .withPorts(new ContainerPortBuilder().withContainerPort(6565).build())
            .withNewSecurityContext()
            .withRunAsUser(0L)
            .endSecurityContext()
            .withVolumeMounts(createVolumeMounts())
            .withEnv(resolveEnvVars(workload, scenarioWorkload, executionQueueItem));

    return container.build();
  }

  public List<Volume> createVolumes(Workload workload) {
    var volumes = new ArrayList<Volume>();
    volumes.add(createScriptVolume(workload));
    if (!isCloudStorageEnabled()) {
      volumes.add(createResultsVolume());
    }
    return volumes;
  }

  public List<VolumeMount> createVolumeMounts() {
    var volumeMounts = new ArrayList<VolumeMount>();
    volumeMounts.add(new VolumeMount("/scripts", "None", "script-volume", false, null, null));
    if (!isCloudStorageEnabled()) {
      volumeMounts.add(new VolumeMount("/results", "HostToContainer", "test-results", false, null, null));
    }
    return volumeMounts;
  }

  public Volume createResultsVolume() {
    return new VolumeBuilder()
            .withName("test-results") // TODO receive it from the workload
            .withNewPersistentVolumeClaim("test-results", false)
            .build();
  }

  public Volume createScriptVolume(Workload workload) {
    return new VolumeBuilder()
            .withName("script-volume") // TODO receive it from the workload
            .withNewConfigMap()
            .withName(workload.getSpec().getScript().getConfigMap().getName())
            .endConfigMap()
            .build();
  }
}
