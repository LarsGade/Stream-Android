package dk.stream.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class CarStartupTest {
 @Test public void noCarLeavesNormalPlaybackAlone(){
  assertEquals(0,CarStartup.remaining(100,-1,-1));
 }
 @Test public void routeResumeAndShortPowerPulsesAreTooEarly(){
  assertTrue(CarStartup.remaining(650,-1,0)>0);
  assertTrue(CarStartup.remaining(1000,0,-1)>0);
  assertTrue(CarStartup.remaining(4000,0,500)>0);
 }
 @Test public void laterSignalStartsTheFullWaitInEitherOrder(){
  assertEquals(1,CarStartup.remaining(9999,100,2000));
  assertEquals(1,CarStartup.remaining(9999,2000,100));
  assertEquals(0,CarStartup.remaining(10000,100,2000));
  assertEquals(0,CarStartup.remaining(10000,2000,100));
 }
 @Test public void newProjectionResetsTheWaitEvenIfTheSessionStayedOpen(){
  assertEquals(0,CarStartup.remaining(20000,0,0));
  assertEquals(8000,CarStartup.remaining(20000,0,20000));
 }
}
