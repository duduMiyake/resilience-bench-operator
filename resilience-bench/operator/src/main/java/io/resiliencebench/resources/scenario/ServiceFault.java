package io.resiliencebench.resources.scenario;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.resiliencebench.resources.fault.FaultWindow;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class ServiceFault {
  private Integer percentage;
  private List<FaultWindow> windows;
  private FaultRandomWindow randomWindow;
  private Boolean repeat;

  public ServiceFault() {}

  public ServiceFault(Integer percentage, List<FaultWindow> windows, FaultRandomWindow randomWindow, Boolean repeat) {
    this.percentage = percentage;
    this.windows = windows;
    this.randomWindow = randomWindow;
    this.repeat = repeat;
  }

  public Integer getPercentage() { return percentage; }
  public List<FaultWindow> getWindows() { return windows; }
  public FaultRandomWindow getRandomWindow() { return randomWindow; }
  public Boolean getRepeat() { return repeat; }

  public boolean hasWindows() { return windows != null || randomWindow != null; }

  public void validate() {
    if (percentage == null || percentage < 0 || percentage > 100) {
      throw new IllegalArgumentException("Service fault percentage must be between 0 and 100");
    }
    if (windows != null && randomWindow != null || !hasWindows() && repeat != null) {
      throw new IllegalArgumentException("Service fault window settings are incompatible");
    }
    if (windows != null && (windows.isEmpty() || windows.stream().anyMatch(w -> w == null
            || w.start() == null || w.start() < 0 || w.duration() == null || w.duration() <= 0))) {
      throw new IllegalArgumentException("Fault windows require start >= 0 and duration > 0");
    }
    if (windows != null && Boolean.TRUE.equals(repeat) && windows.stream().noneMatch(w -> w.start() > 0)) {
      throw new IllegalArgumentException("Repeating windows require a healthy interval");
    }
    if (randomWindow != null) {
      validateRange(randomWindow.getStart(), Boolean.TRUE.equals(repeat) ? 1 : 0);
      validateRange(randomWindow.getDuration(), 1);
    }
  }

  private static void validateRange(FaultTimeRange range, long minimum) {
    if (range == null || range.getMin() == null || range.getMax() == null
            || range.getMin() < minimum || range.getMax() < range.getMin()) {
      throw new IllegalArgumentException("Invalid random fault time range");
    }
  }
}
