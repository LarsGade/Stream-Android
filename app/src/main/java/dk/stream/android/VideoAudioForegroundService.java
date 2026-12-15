package dk.stream.android;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

/** Holds the existing video media session in the foreground during audio-only playback. */
public final class VideoAudioForegroundService extends Service {
 static final int NOTIFICATION_ID=2002;
 private static VideoAudioForegroundService running;
 private static Notification pending;

 static boolean show(Context context,Notification notification){
  boolean starting=pending==null;
  pending=notification;
  if(running!=null){
   context.getSystemService(android.app.NotificationManager.class).notify(NOTIFICATION_ID,notification);
  }else if(starting){
   try{
    ContextCompat.startForegroundService(context,new Intent(context,VideoAudioForegroundService.class));
   }catch(IllegalStateException|SecurityException unavailable){
    pending=null;
    return false;
   }
  }
  return true;
 }

 static void hide(Context context){
  if(pending==null&&running==null)return;
  pending=null;
  if(running!=null){
   ServiceCompat.stopForeground(running,ServiceCompat.STOP_FOREGROUND_REMOVE);
   running=null;
  }
  context.stopService(new Intent(context,VideoAudioForegroundService.class));
 }

 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(pending==null){
   stopSelf(startId);
  }else{
   running=this;
   promote(pending);
  }
  return START_NOT_STICKY;
 }

 private void promote(Notification notification){
  ServiceCompat.startForeground(this,NOTIFICATION_ID,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
 }

 @Override public void onDestroy(){
  if(running==this){
   running=null;
   pending=null;
   ServiceCompat.stopForeground(this,ServiceCompat.STOP_FOREGROUND_REMOVE);
  }
  super.onDestroy();
 }

 @Override public IBinder onBind(Intent intent){return null;}
}
