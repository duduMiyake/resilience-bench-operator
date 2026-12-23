package io.resiliencebench.execution.fault;

import io.resiliencebench.resources.fault.FaultWindow;
import io.resiliencebench.resources.scenario.FaultTimeRange;
import io.resiliencebench.resources.scenario.ServiceFault;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.SplittableRandom;

/** Produces relative windows independently for each service. */
final class ServiceFaultTimeline {
  private final List<FaultWindow> windows;
  private final ServiceFault profile;
  private final SplittableRandom random;
  private int index;

  ServiceFaultTimeline(String name, ServiceFault profile, Long seed) {
    profile.validate();
    this.profile = profile;
    this.windows = profile.getWindows();
    this.random = profile.getRandomWindow() == null ? null : new SplittableRandom(deriveSeed(name, seed));
  }

  private static long deriveSeed(String name, Long seed) {
    if (seed == null) throw new IllegalArgumentException("Random fault windows require a seed");
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      digest.update(ByteBuffer.allocate(Long.BYTES).putLong(seed).array());
      return ByteBuffer.wrap(digest.digest(name.getBytes(StandardCharsets.UTF_8))).getLong();
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  private long sample(FaultTimeRange range) {
    long min = range.getMin();
    long max = range.getMax();
    // Bounds are nonnegative. Avoid overflowing the inclusive upper bound.
    if (max == Long.MAX_VALUE) {
      if (min == 0) return random.nextLong() >>> 1;
      return min + random.nextLong(Long.MAX_VALUE - min + 1);
    }
    return random.nextLong(min, max + 1);
  }

  FaultWindow next() {
    if (random != null) {
      if (index > 0 && !Boolean.TRUE.equals(profile.getRepeat())) return null;
      index++;
      return new FaultWindow(sample(profile.getRandomWindow().getStart()),
              sample(profile.getRandomWindow().getDuration()));
    }
    if (index == windows.size()) {
      if (!Boolean.TRUE.equals(profile.getRepeat())) return null;
      index = 0;
    }
    return windows.get(index++);
  }

  int firstCycleSize() {
    return windows == null ? 1 : windows.size();
  }
}
