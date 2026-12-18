package io.resiliencebench.execution.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LocalFileProviderTest {

  @Test
  void createsParentDirectoriesWhenWritingFile(@TempDir Path tempDirectory) {
    var target = tempDirectory.resolve("cache/benchmark/run/result.json");
    var provider = new LocalFileProvider();

    provider.writeToFile(target.toString(), "{\"ok\":true}");

    assertEquals("{\"ok\":true}", provider.getFileAsString(target.toString()).orElseThrow());
  }
}
