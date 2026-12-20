package dk.stream.android;

/** An explicit disconnect is final. Retry a failed provider read once. */
final class ProjectionMonitor {
 private boolean failed;
 boolean disconnected(int state){
  boolean disconnected=state>=0?state!=2:failed;
  failed=state<0;
  return disconnected;
 }
 void reset(){failed=false;}
}
