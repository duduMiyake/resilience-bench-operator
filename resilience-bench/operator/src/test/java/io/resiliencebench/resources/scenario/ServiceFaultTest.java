package io.resiliencebench.resources.scenario;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.resiliencebench.resources.benchmark.ScenarioFaultTemplate;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ServiceFaultTest {
  private final ObjectMapper mapper = new ObjectMapper();

  @Test
  void preservesIndependentProfilesAndSeed() throws Exception {
    var template = mapper.readValue("""
            {"provider":"envoy","type":"abort","status":503,"seed":42,
             "serviceFaults":{
               "payment":{"percentage":80,"randomWindow":{"start":{"min":1,"max":5},
                 "duration":{"min":2,"max":9}},"repeat":true},
               "checkout":{"percentage":20,"windows":[{"start":0,"duration":10}]}
             }}
            """, ScenarioFaultTemplate.class);
    var fault = template.forServiceFaults();
    var roundTrip = mapper.readValue(mapper.writeValueAsString(fault), ScenarioFault.class);
    roundTrip.validateWindowProfile();
    assertTrue(roundTrip.hasWindows());
    assertNull(roundTrip.getPercentage());
    assertEquals(42L, roundTrip.getSeed());
    assertEquals(80, roundTrip.getServiceFaults().get("payment").getPercentage());
    assertEquals(5L, roundTrip.getServiceFaults().get("payment").getRandomWindow().getStart().getMax());
    assertTrue(roundTrip.toJson().containsKey("fault_service_faults"));
    assertEquals(42L, roundTrip.toJson().getLong("fault_seed"));
  }

  @Test
  void rejectsMixedModesAndInvalidRanges() throws Exception {
    for (var profiles : List.of(
            """
            "a":{"percentage":10},"b":{"percentage":20,"windows":[{"start":1,"duration":2}]}
            """,
            """
            "a":{"percentage":10,"randomWindow":{"start":{"min":3,"max":2},"duration":{"min":1,"max":2}}}
            """,
            """
            "a":{"percentage":10,"randomWindow":{"start":{"min":0,"max":2},"duration":{"min":1,"max":2}},"repeat":true}
            """,
            """
            "a":{"percentage":101}
            """,
            """
            "a":{"percentage":10,"windows":[{"start":1,"duration":2}],"randomWindow":{"start":{"min":1,"max":2},"duration":{"min":1,"max":2}}}
            """)) {
      var template = mapper.readValue("{\"type\":\"abort\",\"status\":503,\"seed\":1,\"serviceFaults\":{" + profiles + "}}",
              ScenarioFaultTemplate.class);
      assertThrows(IllegalArgumentException.class, template::forServiceFaults);
    }
  }

  @Test
  void rejectsGlobalSettingsAndMissingRandomSeed() throws Exception {
    for (var settings : List.of("\"percentages\":[50],", "")) {
      var template = mapper.readValue("{" + settings + """
              "type":"abort","status":503,"serviceFaults":{"a":{"percentage":10,
                "randomWindow":{"start":{"min":0,"max":2},"duration":{"min":1,"max":2}}}}}
              """, ScenarioFaultTemplate.class);
      assertThrows(IllegalArgumentException.class, template::forServiceFaults);
    }
  }

  @Test
  void rejectsAnExplicitlyEmptyGlobalListWithServiceFaults() throws Exception {
    var template = new ObjectMapper().readValue("""
            {"percentages":[],"serviceFaults":{"payment":{"percentage":20}}}
            """, ScenarioFaultTemplate.class);
    assertThrows(IllegalArgumentException.class, template::forServiceFaults);
  }
}
