package dk.stream.android;

import android.app.NotificationManager;
import android.content.Context;

/** Playback cleanup for activity closure and settings replacement. */
@androidx.media3.common.util.UnstableApi
public final class PlaybackShutdown {
 public static void stopPhone(Context context){
  BluetoothPlayback.clear();
  LocalAudioService.stopForSourceSwitch(context);
  RadioPlaybackService.stopForSourceSwitch(context);
  NotificationManager notifications=context.getSystemService(NotificationManager.class);
  for(int id:new int[]{2001,2002,2003})notifications.cancel(id);
 }

 static void stopAll(Context context){
  stopPhone(context);
  CastPlayback.closeWithApp(context);
  context.getSystemService(NotificationManager.class).cancel(2004);
 }

 private PlaybackShutdown(){}
}
