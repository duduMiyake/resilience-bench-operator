package io.resiliencebench.execution.steps.k6;

import io.fabric8.kubernetes.api.model.ObjectMetaBuilder;
import io.resiliencebench.resources.scenario.Scenario;
import io.resiliencebench.resources.scenario.ScenarioFault;
import io.resiliencebench.resources.scenario.ScenarioSpec;
import io.resiliencebench.resources.scenario.ServiceFault;
import io.resiliencebench.resources.workload.Workload;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static io.resiliencebench.support.Annotations.SCENARIO;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class K6JobFactoryTest {

  @Test
  void localStorageCreatesOutputDirectoryBeforeRunningK6() {
    var k6Command = List.of("k6", "run", "--paused", "--address", "127.0.0.1:6565", "/scripts/k6.js");

    var command = K6JobFactory.localStorageCommand(k6Command);

    assertEquals(List.of(
            "/bin/sh",
            "-c",
            "mkdir -p \"$(dirname \"$OUTPUT_PATH\")\" && exec \"$@\"",
            "prepare-output-directory",
            "k6", "run", "--paused", "--address", "127.0.0.1:6565", "/scripts/k6.js"), command);
  }

  @Test
  void keepsLongProfileJobNamesDistinctAndRetainsTheScenarioReference() {
    var fault = new ScenarioFault();
    fault.setServiceFaults(Map.of("payment", new ServiceFault(20, null, null, null)));
    var scenario = new Scenario();
    scenario.setSpec(new ScenarioSpec(null, null, List.of(), fault));
    var workload = new Workload();
    workload.setMetadata(new ObjectMetaBuilder().withName("checkout-workload").build());
    var factory = new K6JobFactory();
    var prefix = "checkout-with-independent-service-faults-1000vu-";
    scenario.setMetadata(new ObjectMetaBuilder().withName(prefix + "00001").build());
    var first = factory.createMeta(scenario, workload);
    assertEquals(63, first.getName().length());
    assertEquals(prefix + "00001", first.getAnnotations().get(SCENARIO));
    assertEquals(first.getName(), factory.createMeta(scenario, workload).getName());

    scenario.getMetadata().setName(prefix + "00002");
    assertNotEquals(first.getName(), factory.createMeta(scenario, workload).getName());
  }
}
