package io.resiliencebench.execution.steps.k6;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class K6JobFactoryTest {

  @Test
  void localStorageCreatesOutputDirectoryBeforeRunningK6() {
    var k6Command = List.of("k6", "run", "--paused", "--address", "127.0.0.1:6565", "/scripts/k6.js");

    var command = K6JobFactory.localStorageCommand(k6Command);

    assertEquals(List.of(
            "/bin/sh",
            "-c",
            "mkdir -p \"$(dirname \"$OUTPUT_PATH\")\" && exec \"$@\"",
            "prepare-output-directory",
            "k6", "run", "--paused", "--address", "127.0.0.1:6565", "/scripts/k6.js"), command);
  }
}
