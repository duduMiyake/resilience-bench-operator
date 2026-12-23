package io.resiliencebench.execution.resultcache;

import io.fabric8.kubernetes.api.model.ObjectMeta;
import io.fabric8.kubernetes.client.utils.Serialization;
import io.resiliencebench.resources.benchmark.Benchmark;
import io.resiliencebench.resources.benchmark.BenchmarkSpec;
import io.resiliencebench.resources.benchmark.ResultCacheSpec;
import io.resiliencebench.resources.benchmark.ScenarioSelectionStrategySpec;
import io.resiliencebench.resources.fault.FaultWindow;
import io.resiliencebench.resources.scenario.Connector;
import io.resiliencebench.resources.scenario.ScenarioFault;
import io.resiliencebench.resources.scenario.IstioPattern;
import io.resiliencebench.resources.scenario.Scenario;
import io.resiliencebench.resources.scenario.ScenarioSpec;
import io.resiliencebench.resources.scenario.ScenarioWorkload;
import io.resiliencebench.resources.scenario.Service;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static java.util.List.of;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ScenarioCacheKeyFactoryTest {

  private final ScenarioCacheKeyFactory keyFactory = new ScenarioCacheKeyFactory();

  @Test
  void should_generate_same_hash_for_same_configuration_even_when_scenario_name_changes() {
    var first = scenario("scenario-a", 300, 3);
    var second = scenario("scenario-b", 300, 3);

    assertEquals(keyFactory.hash(first), keyFactory.hash(second));
  }

  @Test
  void should_change_hash_when_workload_changes() {
    var first = scenario("scenario", 300, 3);
    var second = scenario("scenario", 400, 3);

    assertNotEquals(keyFactory.hash(first), keyFactory.hash(second));
  }

  @Test
  void should_change_hash_when_connector_configuration_changes() {
    var first = scenario("scenario", 300, 3);
    var second = scenario("scenario", 300, 4);

    assertNotEquals(keyFactory.hash(first), keyFactory.hash(second));
  }

  @Test
  void keepsOrderedFaultWindowsSeparateFromLegacyCacheAndReconstructsTheHash() {
    var firstWindow = new FaultWindow(100L, 200L);
    var secondWindow = new FaultWindow(250L, 400L);
    var legacy = new ScenarioFault("envoy", 50, of("payment"));
    var temporal = new ScenarioFault("envoy", 50, of("payment"), "abort", null, null, 14,
            of(firstWindow, secondWindow), false);
    var reordered = new ScenarioFault("envoy", 50, of("payment"), "abort", null, null, 14,
            of(secondWindow, firstWindow), false);
    var first = scenario("one", 50, 3, temporal);
    assertNotEquals(keyFactory.hash(first), keyFactory.hash(scenario("two", 50, 3, legacy)));
    assertNotEquals(keyFactory.hash(first), keyFactory.hash(scenario("two", 50, 3, reordered)));
    var resultWithoutHash = temporal.toJson()
            .put("workload_name", "k6-loadtest")
            .put("workload_users", 50)
            .put("connectors", first.getSpec().toConnectorsInJson());
    assertEquals(keyFactory.hash(first), keyFactory.hashFromResult(resultWithoutHash));
  }

  @Test
  void identifiesServiceFaultsByTheirProfilesAndSeed() {
    var payment = "payment: {percentage: 20, randomWindow: {start: {min: 100, max: 200}, duration: {min: 250, max: 300}}}";
    var shipping = "shipping: {percentage: 80, windows: [{start: 50, duration: 100}, {start: 200, duration: 300}]}";
    var fault = serviceFault(42, payment, shipping);
    var scenario = scenario("first", 50, 3, fault);
    var hash = keyFactory.hash(scenario);

    assertEquals(hash, keyFactory.hash(scenario("reordered", 50, 3, serviceFault(42, shipping, payment))));
    assertNotEquals(hash, keyFactory.hash(scenario("different-seed", 50, 3, serviceFault(43, payment, shipping))));
    assertNotEquals(hash, keyFactory.hash(scenario("different-rate", 50, 3,
            serviceFault(42, payment, shipping.replace("80", "70")))));
    assertNotEquals(hash, keyFactory.hash(scenario("different-window-order", 50, 3,
            serviceFault(42, payment, "shipping: {percentage: 80, windows: [{start: 200, duration: 300}, {start: 50, duration: 100}]}"))));
    assertEquals(hash, keyFactory.hashFromResult(fault.toJson()
            .put("workload_name", "k6-loadtest")
            .put("workload_users", 50)
            .put("connectors", scenario.getSpec().toConnectorsInJson())));
  }

  private static ScenarioFault serviceFault(int seed, String first, String second) {
    return Serialization.unmarshal("""
            provider: envoy
            type: abort
            status: 503
            seed: %d
            serviceFaults:
              %s
              %s
            """.formatted(seed, first, second), ScenarioFault.class);
  }

  private static Scenario scenario(String name, int users, int maxAttempts) {
    return scenario(name, users, maxAttempts, null);
  }

  private static Scenario scenario(String name, int users, int maxAttempts, ScenarioFault fault) {
    var connector = new Connector.Builder()
            .name("retry-frontend-checkout")
            .source(new Service("frontend", Map.of("GRPC_MAX_ATTEMPTS", maxAttempts)))
            .destination(new Service("checkout"))
            .istio(new IstioPattern(Map.of("attempts", maxAttempts), Map.of(), Map.of()))
            .build();
    var scenario = new Scenario();
    scenario.setSpec(new ScenarioSpec(name, new ScenarioWorkload("k6-loadtest", users), of(connector), fault));
    var meta = new ObjectMeta();
    meta.setName(name);
    scenario.setMetadata(meta);
    return scenario;
  }
}
