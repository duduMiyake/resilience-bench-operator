package io.resiliencebench.execution.fault;

import io.vertx.core.json.JsonObject;

public interface FaultSession {
  void start();
  void cancel();
  JsonObject finish();
}
