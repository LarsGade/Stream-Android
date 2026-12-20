package dk.stream.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackProgressTest {
 @Test public void pauseSavesOnceAndLaterFlushCannotOverwriteAnotherPlayer(){
  PlaybackProgress phone=new PlaybackProgress(),car=new PlaybackProgress();
  assertTrue(phone.capture(true));
  assertTrue(phone.capture(false));
  assertTrue(car.capture(true));
  assertTrue(car.capture(false));
  assertFalse(phone.capture(false));
  assertFalse(phone.canSavePrevious());
  assertFalse(car.capture(false));
 }
 @Test public void deliberateBackwardSeekWhilePausedIsSavedOnce(){
  PlaybackProgress progress=new PlaybackProgress();
  progress.capture(true);
  progress.capture(false);
  progress.seekRequested();
  assertTrue(progress.capture(false));
  assertFalse(progress.capture(false));
 }
 @Test public void inactivePlayerDoesNotReplaceSavedProgressOnPreparation(){
  PlaybackProgress progress=new PlaybackProgress();
  assertFalse(progress.capture(false));
  assertTrue(progress.capture(true));
  assertTrue(progress.canSavePrevious());
 }
}
