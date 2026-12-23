package io.resiliencebench.execution.fault;

import io.resiliencebench.resources.fault.FaultWindow;
import io.resiliencebench.resources.scenario.FaultRandomWindow;
import io.resiliencebench.resources.scenario.FaultTimeRange;
import io.resiliencebench.resources.scenario.ServiceFault;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ServiceFaultSessionTest {
  private static ServiceFault randomProfile() {
    return new ServiceFault(70, null, new FaultRandomWindow(
            new FaultTimeRange(1L, 10L), new FaultTimeRange(11L, 20L)), true);
  }

  @Test
  void randomSequencesAreStableAndIndependent() {
    var a = new ServiceFaultTimeline("payment", randomProfile(), 42L);
    var same = new ServiceFaultTimeline("payment", randomProfile(), 42L);
    var other = new ServiceFaultTimeline("checkout", randomProfile(), 42L);
    var differentSeed = new ServiceFaultTimeline("payment", randomProfile(), 43L);
    boolean differsByName = false;
    boolean differsBySeed = false;
    for (int i = 0; i < 100; i++) {
      var window = a.next();
      assertEquals(window, same.next());
      differsByName |= !window.equals(other.next());
      differsBySeed |= !window.equals(differentSeed.next());
      assertTrue(window.start() >= 1 && window.start() <= 10);
      assertTrue(window.duration() >= 11 && window.duration() <= 20);
    }
    assertTrue(differsByName);
    assertTrue(differsBySeed);
  }

  @Test
  void independentWindowsCanOverlapAndAreTraced() throws Exception {
    var calls = new CopyOnWriteArrayList<String>();
    var ended = new CountDownLatch(1);
    var session = new ServiceFaultSession(Map.of(
            "a", new ServiceFault(30, List.of(new FaultWindow(0L, 40L)), null, false),
            "b", new ServiceFault(80, List.of(new FaultWindow(0L, 80L)), null, false)), null,
            (name, percentage) -> {
              calls.add(name + "=" + percentage);
              if (name.equals("b") && percentage == 0) ended.countDown();
            }, () -> {});
    try {
      session.start();
      assertEquals(List.of("a=30", "b=80"), calls.subList(0, 2));
      assertTrue(ended.await(5, TimeUnit.SECONDS));
      // Allow the scheduler to record the acknowledged callback before cancellation.
      Thread.sleep(20);
    } finally {
      session.cancel();
    }
    var result = session.finish();
    assertTrue(result.getInteger("faultWindowsCompleted") >= 2);
    assertEquals("a", result.getJsonArray("faultTransitions").getJsonObject(0).getString("service"));
    assertEquals("start", result.getJsonArray("faultTransitions").getJsonObject(0).getString("phase"));
  }

  @Test
  void failureAndIncompleteFirstCycleInvalidateResult() {
    var session = new ServiceFaultSession(Map.of(
            "a", new ServiceFault(30, List.of(new FaultWindow(0L, 60_000L)), null, false)), null,
            (name, value) -> {}, () -> {});
    session.start();
    assertThrows(IllegalStateException.class, session::finish);
  }
}
