package io.resiliencebench.resources.benchmark;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.resiliencebench.resources.fault.FaultWindow;
import io.resiliencebench.resources.scenario.ScenarioFault;
import io.resiliencebench.resources.scenario.ServiceFault;

import java.util.List;
import java.util.Map;

import static com.fasterxml.jackson.annotation.JsonInclude.Include.NON_EMPTY;
import static com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL;

public class ScenarioFaultTemplate {

  private String provider;

  @JsonInclude(NON_EMPTY)
  private List<Integer> percentages;
  @JsonInclude(NON_EMPTY)
  private List<String> services;

  @JsonInclude(NON_NULL)
  private String type;
  @JsonInclude(NON_NULL)
  private Integer status;
  @JsonInclude(NON_NULL)
  private Integer duration;
  @JsonInclude(NON_NULL)
  private Integer grpcStatus;
  @JsonInclude(NON_NULL)
  @JsonPropertyDescription("Fault windows with relative starts, in milliseconds")
  private List<FaultWindow> windows;
  @JsonInclude(NON_NULL)
  private Boolean repeat;
  @JsonInclude(NON_NULL)
  private Map<String, ServiceFault> serviceFaults;
  @JsonInclude(NON_NULL)
  private Long seed;

  public ScenarioFaultTemplate(String provider, List<Integer> percentages, List<String> services) {
    this.provider = provider;
    this.percentages = percentages;
    this.services = services;
  }

  public ScenarioFaultTemplate() {
  }

  public String getProvider() {
    return provider;
  }

  public List<Integer> getPercentages() {
    return percentages;
  }

  public List<String> getServices() {
    return services;
  }

  public String getType() { return type; }
  public Integer getStatus() { return status; }
  public Integer getDuration() { return duration; }
  public Integer getGrpcStatus() { return grpcStatus; }
  public List<FaultWindow> getWindows() { return windows; }
  public Boolean getRepeat() { return repeat; }
  public Map<String, ServiceFault> getServiceFaults() { return serviceFaults; }
  public Long getSeed() { return seed; }

  public ScenarioFault forServiceFaults() {
    if (serviceFaults == null || serviceFaults.isEmpty()) {
      throw new IllegalArgumentException("serviceFaults must contain at least one service profile");
    }
    if (percentages != null || services != null || windows != null || repeat != null) {
      throw new IllegalArgumentException("serviceFaults cannot be combined with global fault settings");
    }
    var fault = new ScenarioFault(provider, 0, null, type, status, duration, grpcStatus, null, null);
    fault.setPercentage(null);
    fault.setServiceFaults(serviceFaults);
    fault.setSeed(seed);
    fault.validateWindowProfile();
    return fault;
  }

  public ScenarioFault forPercentage(int percentage) {
    if (seed != null || serviceFaults != null) {
      throw new IllegalArgumentException("Service fault settings cannot be combined with global percentages");
    }
    var fault = new ScenarioFault(provider, percentage, services, type, status, duration, grpcStatus, windows, repeat);
    fault.validateWindowProfile();
    return fault;
  }
}
