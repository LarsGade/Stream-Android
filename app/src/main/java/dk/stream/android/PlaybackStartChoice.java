package dk.stream.android;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;

final class PlaybackStartChoice {
 private PlaybackStartChoice(){}

 interface Start {void play(long position);}

 static void show(Activity activity,CharSequence title,long position,Start start){
  if(activity.isFinishing()||activity.isDestroyed())return;
  if(position<=0){
   start.play(0);
   return;
  }
  new AlertDialog.Builder(activity)
   .setTitle(title)
   .setPositiveButton(R.string.playback_continue,(dialog,which)->playIfOpen(activity,start,position))
   .setNegativeButton(R.string.playback_restart,(dialog,which)->playIfOpen(activity,start,0))
   .setNeutralButton(android.R.string.cancel,null)
   .show();
 }

 private static void playIfOpen(Activity activity,Start start,long position){
  if(!activity.isFinishing()&&!activity.isDestroyed())start.play(position);
 }
}
