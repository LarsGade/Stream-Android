package dk.stream.android;

/** A paused player must not keep writing over another player's progress. */
final class PlaybackProgress {
 private boolean active;
 private boolean seek;
 void seekRequested(){seek=true;}
 boolean canSavePrevious(){return active;}
 boolean capture(boolean playing){
  boolean save=playing||active||seek;
  active=playing;
  seek=false;
  return save;
 }
}
