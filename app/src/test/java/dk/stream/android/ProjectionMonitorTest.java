package dk.stream.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProjectionMonitorTest {
 @Test public void explicitLossIsImmediate(){
  ProjectionMonitor monitor=new ProjectionMonitor();
  assertFalse(monitor.disconnected(2));
  assertTrue(monitor.disconnected(0));
 }
 @Test public void disappearingProviderCannotLeavePlaybackRunning(){
  ProjectionMonitor monitor=new ProjectionMonitor();
  assertFalse(monitor.disconnected(-1));
  assertTrue(monitor.disconnected(-1));
 }
 @Test public void successfulReadClearsTransientFailure(){
  ProjectionMonitor monitor=new ProjectionMonitor();
  assertFalse(monitor.disconnected(-1));
  assertFalse(monitor.disconnected(2));
  assertFalse(monitor.disconnected(-1));
  assertTrue(monitor.disconnected(1));
 }
}
