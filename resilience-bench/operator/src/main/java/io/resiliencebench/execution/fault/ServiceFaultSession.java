package io.resiliencebench.execution.fault;

import io.resiliencebench.resources.scenario.ServiceFault;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

/** A single scenario clock schedules independent service timelines. */
final class ServiceFaultSession implements FaultSession {
  private record Event(long offset, String name, boolean start) {}
  private final Object signal = new Object();
  private final Map<String, ServiceFaultTimeline> timelines = new LinkedHashMap<>();
  private final Map<String, Integer> percentages = new LinkedHashMap<>();
  private final Map<String, Integer> completed = new LinkedHashMap<>();
  private final PriorityQueue<Event> events = new PriorityQueue<>(Comparator.comparingLong(Event::offset)
          .thenComparing(Event::name).thenComparing(Event::start));
  private final BiConsumer<String, Integer> apply;
  private final Runnable release;
  private final JsonArray transitions = new JsonArray();
  private Thread worker;
  private long origin;
  private long duration;
  private volatile boolean stopped;
  private RuntimeException failure;
  private RuntimeException cleanupFailure;
  private int startedCount;
  private int completedCount;

  ServiceFaultSession(Map<String, ServiceFault> profiles, Long seed,
                      BiConsumer<String, Integer> apply, Runnable release) {
    this.apply = apply;
    this.release = release;
    profiles.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
      String name = entry.getKey();
      var timeline = new ServiceFaultTimeline(name, entry.getValue(), seed);
      timelines.put(name, timeline);
      percentages.put(name, entry.getValue().getPercentage());
      completed.put(name, 0);
      var window = timeline.next();
      currentWindow.put(name, window);
      events.add(new Event(window.start(), name, true));
    });
  }

  @Override
  public synchronized void start() {
    if (worker != null || stopped) throw new IllegalStateException("Fault session already started or stopped");
    // Arm zero-offset events while k6 is still paused.
    while (!events.isEmpty() && events.peek().offset() == 0) {
      var event = events.remove();
      apply.accept(event.name(), percentages.get(event.name()));
      record(event, 0);
      startedCount++;
      scheduleEnd(event);
    }
    origin = System.nanoTime();
    worker = new Thread(this::run, "resiliencebench-service-fault-timeline");
    worker.setDaemon(true);
    worker.start();
  }

  private void scheduleEnd(Event start) {
    var window = currentWindow.remove(start.name());
    events.add(new Event(Math.addExact(start.offset(), window.duration()), start.name(), false));
  }

  private final Map<String, io.resiliencebench.resources.fault.FaultWindow> currentWindow = new LinkedHashMap<>();

  private void scheduleStart(String name, long base) {
    var window = timelines.get(name).next();
    if (window != null) {
      currentWindow.put(name, window);
      events.add(new Event(Math.addExact(base, window.start()), name, true));
    }
  }

  private void run() {
    try {
      while (!events.isEmpty() && !stopped) {
        var event = events.remove();
        if (!await(event.offset())) return;
        apply.accept(event.name(), event.start() ? percentages.get(event.name()) : 0);
        synchronized (signal) {
          if (stopped) return;
          record(event, elapsed());
          if (event.start()) {
            startedCount++;
            scheduleEnd(event);
          } else {
            completedCount++;
            completed.compute(event.name(), (name, count) -> count + 1);
            scheduleStart(event.name(), event.offset());
          }
        }
      }
    } catch (RuntimeException error) {
      failure = error;
      try {
        release.run();
      } catch (RuntimeException cleanup) {
        error.addSuppressed(cleanup);
      }
    }
  }

  private boolean await(long offset) {
    synchronized (signal) {
      while (!stopped) {
        long remaining = TimeUnit.MILLISECONDS.toNanos(offset) - (System.nanoTime() - origin);
        if (remaining <= 0) return true;
        try {
          TimeUnit.NANOSECONDS.timedWait(signal, remaining);
        } catch (InterruptedException error) {
          Thread.currentThread().interrupt();
          throw new IllegalStateException("Fault scheduler interrupted", error);
        }
      }
      return false;
    }
  }

  private long elapsed() {
    return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - origin);
  }

  private void record(Event event, long acknowledged) {
    transitions.add(new JsonObject().put("service", event.name()).put("phase", event.start() ? "start" : "end")
            .put("plannedMs", event.offset()).put("acknowledgedMs", acknowledged)
            .put("percentage", event.start() ? percentages.get(event.name()) : 0));
  }

  @Override
  public synchronized void cancel() {
    if (stopped) {
      if (cleanupFailure != null) throw new IllegalStateException("Envoy reset failed", cleanupFailure);
      return;
    }
    synchronized (signal) {
      duration = worker == null ? 0 : elapsed();
      stopped = true;
      signal.notifyAll();
    }
    boolean interrupted = false;
    try {
      while (worker != null && worker.isAlive()) {
        try {
          worker.join();
        } catch (InterruptedException error) {
          interrupted = true;
        }
      }
      try {
        release.run();
      } catch (RuntimeException error) {
        cleanupFailure = error;
        throw error;
      }
    } finally {
      if (interrupted) Thread.currentThread().interrupt();
    }
  }

  @Override
  public synchronized JsonObject finish() {
    cancel();
    if (failure != null) throw new IllegalStateException("A service fault transition was not applied", failure);
    for (var entry : timelines.entrySet()) {
      if (completed.get(entry.getKey()) < entry.getValue().firstCycleSize()) {
        throw new IllegalStateException("Workload ended before the first fault cycle for " + entry.getKey());
      }
    }
    return new JsonObject().put("faultWindowsStarted", startedCount).put("faultWindowsCompleted", completedCount)
            .put("scenarioDurationMs", duration).put("faultTransitions", transitions.copy());
  }
}
