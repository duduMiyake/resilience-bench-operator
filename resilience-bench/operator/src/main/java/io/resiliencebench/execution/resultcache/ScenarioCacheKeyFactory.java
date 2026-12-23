package io.resiliencebench.execution.resultcache;

import io.resiliencebench.resources.scenario.Scenario;
import io.resiliencebench.resources.scenario.ScenarioFault;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;

@Component
public class ScenarioCacheKeyFactory {

  public String hash(Scenario scenario) {
    var normalized = normalizedScenario(scenario).encode();
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      var bytes = digest.digest(normalized.getBytes(StandardCharsets.UTF_8));
      var builder = new StringBuilder();
      for (byte b : bytes) {
        builder.append(String.format("%02x", b));
      }
      return builder.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }

  public JsonObject normalizedScenario(Scenario scenario) {
    var spec = scenario.getSpec();
    var json = new JsonObject();
    json.put("workload_name", spec.getWorkload().getWorkloadName());
    json.put("workload_users", spec.getWorkload().getUsers());
    if (spec.getFault() != null) {
      json.put("fault", faultContext(spec.getFault()));
    }
    json.put("connectors", sortedConnectors(spec.toConnectorsInJson()));
    return json;
  }

  public String hashFromResult(JsonObject result) {
    if (result.getString("scenarioHash") != null) {
      return result.getString("scenarioHash");
    }
    var normalized = new JsonObject();
    normalized.put("workload_name", result.getString("workload_name"));
    normalized.put("workload_users", result.getValue("workload_users"));
    if (result.containsKey("fault_service_faults")) {
      normalized.put("fault", serviceFaultContext(result));
    } else if (result.containsKey("fault_percentage") || result.containsKey("fault_provider") || result.containsKey("fault_services")) {
      normalized.put("fault", new JsonObject()
              .put("provider", result.getValue("fault_provider"))
              .put("percentage", result.getValue("fault_percentage"))
              .put("services", result.getValue("fault_services"))
              .mergeIn(result.getJsonObject("fault_profile", new JsonObject())));
    }
    normalized.put("connectors", sortedConnectors(result.getJsonArray("connectors", new JsonArray())));
    return sha256(normalized.encode());
  }

  static JsonObject faultContext(ScenarioFault fault) {
    if (fault.getServiceFaults() != null) {
      return serviceFaultContext(fault.toJson());
    }
    return new JsonObject()
            .put("provider", fault.getProvider())
            .put("percentage", fault.getPercentage())
            .put("services", new JsonArray(fault.getServices()))
            .mergeIn(fault.windowProfileJson());
  }

  private static JsonObject serviceFaultContext(JsonObject result) {
    var json = new JsonObject()
            .put("provider", result.getValue("fault_provider"))
            .put("serviceFaults", sortFaultFields(result.getJsonObject("fault_service_faults")));
    if (result.getValue("fault_seed") != null) {
      json.put("seed", result.getValue("fault_seed"));
    }
    return json.mergeIn(sortFaultFields(result.getJsonObject("fault_profile", new JsonObject())));
  }

  private static JsonObject sortFaultFields(JsonObject object) {
    var sorted = new JsonObject();
    object.fieldNames().stream().sorted().forEach(key -> {
      var value = object.getValue(key);
      if (value instanceof JsonObject nested) {
        value = sortFaultFields(nested);
      } else if (value instanceof JsonArray array) {
        // Window order is part of the schedule.
        value = new JsonArray(array.stream()
                .map(item -> item instanceof JsonObject window ? sortFaultFields(window) : item)
                .toList());
      }
      sorted.put(key, value);
    });
    return sorted;
  }

  private static JsonArray sortedConnectors(JsonArray connectors) {
    var sorted = connectors.stream()
            .filter(JsonObject.class::isInstance)
            .map(JsonObject.class::cast)
            .map(ScenarioCacheKeyFactory::sortedJson)
            .sorted(Comparator.comparing(JsonObject::encode))
            .toList();
    return new JsonArray(sorted);
  }

  private static JsonObject sortedJson(JsonObject json) {
    var sorted = new JsonObject();
    json.fieldNames().stream().sorted().forEach(key -> {
      var value = json.getValue(key);
      if (value instanceof JsonObject object) {
        sorted.put(key, sortedJson(object));
      } else if (value instanceof JsonArray array) {
        sorted.put(key, sortedArray(array));
      } else {
        sorted.put(key, value);
      }
    });
    return sorted;
  }

  private static JsonArray sortedArray(JsonArray array) {
    var normalized = array.stream()
            .map(value -> value instanceof JsonObject object ? sortedJson(object) : value)
            .sorted(Comparator.comparing(String::valueOf))
            .toList();
    return new JsonArray(normalized);
  }

  private static String sha256(String value) {
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      var bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
      var builder = new StringBuilder();
      for (byte b : bytes) {
        builder.append(String.format("%02x", b));
      }
      return builder.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
