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
 @Test public void rapidReconnectDoesNotRequireACooldown(){
  assertTrue(CarStartup.ready(true,false,false));
  assertFalse(CarStartup.ready(false,false,false));
  assertTrue(CarStartup.ready(true,false,false));
 }
}
