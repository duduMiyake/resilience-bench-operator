package io.resiliencebench.resources.scenario;

public class FaultRandomWindow {
  private FaultTimeRange start;
  private FaultTimeRange duration;

  public FaultRandomWindow() {}

  public FaultRandomWindow(FaultTimeRange start, FaultTimeRange duration) {
    this.start = start;
    this.duration = duration;
  }

  public FaultTimeRange getStart() { return start; }
  public FaultTimeRange getDuration() { return duration; }
}
