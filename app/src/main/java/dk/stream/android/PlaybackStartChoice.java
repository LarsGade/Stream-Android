package dk.stream.android;

import android.content.Context;
import androidx.appcompat.app.AlertDialog;
import java.util.function.LongConsumer;

final class PlaybackStartChoice {
 private PlaybackStartChoice(){}

 static void show(Context context,CharSequence title,long position,LongConsumer play){
  if(position<=0){
   play.accept(0);
   return;
  }
  new AlertDialog.Builder(context)
   .setTitle(title)
   .setPositiveButton(R.string.playback_continue,(dialog,which)->play.accept(position))
   .setNegativeButton(R.string.playback_restart,(dialog,which)->play.accept(0))
   .setNeutralButton(android.R.string.cancel,null)
   .show();
 }
}
