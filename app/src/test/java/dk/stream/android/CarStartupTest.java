package dk.stream.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class CarStartupTest {
 @Test public void readyImmediatelyOnceBothSignalsArrive(){
  assertFalse(CarStartup.ready(false,false,false));
  assertTrue(CarStartup.ready(true,false,false));
 }
 @Test public void phoneSpeakerBlocksStartUntilRouteChanges(){
  assertFalse(CarStartup.ready(true,false,true));
  assertTrue(CarStartup.ready(true,false,false));
 }
 @Test public void disconnectedOrDetachedCannotResume(){
  assertFalse(CarStartup.ready(false,false,true));
  assertFalse(CarStartup.ready(true,true,false));
 }
 @Test public void sameControllerCanResumeAfterProjectionReturns(){
  assertTrue(CarStartup.shouldResume(true,true,false,false));
  assertFalse(CarStartup.shouldResume(false,true,false,false));
  assertTrue(CarStartup.shouldResume(true,true,false,false));
 }
 @Test public void controllerMayArriveAfterProjection(){
  assertFalse(CarStartup.shouldResume(true,false,false,false));
  assertTrue(CarStartup.shouldResume(true,true,false,false));
 }
 @Test public void activeOrDetachedPlayerIsLeftAlone(){
  assertFalse(CarStartup.shouldResume(true,true,false,true));
  assertFalse(CarStartup.shouldResume(true,true,true,false));
 }
 @Test public void pausedQueueIsReusedOnlyForTheMostRecentSelection(){
  assertTrue(CarStartup.reuseQueue("file:episode","file:episode"));
  assertTrue(CarStartup.reuseQueue("radio:p1","radio:p1"));
  assertFalse(CarStartup.reuseQueue("file:episode","radio:p1"));
  assertFalse(CarStartup.reuseQueue(null,"file:episode"));
 }
}
