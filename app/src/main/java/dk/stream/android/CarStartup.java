package dk.stream.android;

/** Times are elapsed realtime milliseconds. A missing signal has timestamp -1. */
final class CarStartup {
 static final long SETTLE_MS=8000;
 static long remaining(long now,long controllerSince,long projectedSince){
  long latest=Math.max(controllerSince,projectedSince);
  return latest<0?0:Math.max(0,SETTLE_MS-(now-latest));
 }
 private CarStartup(){}
}
