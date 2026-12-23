package io.resiliencebench.resources.scenario;

public class FaultTimeRange {
  private Long min;
  private Long max;

  public FaultTimeRange() {}

  public FaultTimeRange(Long min, Long max) {
    this.min = min;
    this.max = max;
  }

  public Long getMin() { return min; }
  public Long getMax() { return max; }
}
