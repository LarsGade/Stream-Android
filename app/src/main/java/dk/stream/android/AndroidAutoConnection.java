package dk.stream.android;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.core.content.ContextCompat;
import java.util.concurrent.Executors;

/** Observes the same projection state as the AndroidX CarConnection API. */
final class AndroidAutoConnection {
 private static final String AUTHORITY="androidx.car.app.connection";
 private static final String UPDATED=AUTHORITY+".action.CAR_CONNECTION_UPDATED";
 private static final String STATE="CarConnectionState";
 private static final Handler main=new Handler(Looper.getMainLooper());
 private static final java.util.concurrent.ExecutorService worker=Executors.newSingleThreadExecutor();
 private static Context application;
 private static int clients,generation;
 private static boolean projected,streamDetached;
 private static long projectedSince=-1;
 private static final BroadcastReceiver receiver=new BroadcastReceiver(){
  @Override public void onReceive(Context context,Intent intent){readState();}
 };

 static void attach(Context context){
  if(clients++>0)return;
  application=context.getApplicationContext();
  ContextCompat.registerReceiver(application,receiver,new IntentFilter(UPDATED),ContextCompat.RECEIVER_EXPORTED);
  readState();
 }

 static void detach(){
  if(clients==0||--clients>0)return;
  generation++;
  application.unregisterReceiver(receiver);
  application=null;
  projected=false;
  projectedSince=-1;
  streamDetached=false;
 }

 private static void readState(){
  Context context=application;
  if(context==null)return;
  int request=generation;
  worker.execute(()->{
   try(var cursor=context.getContentResolver().query(Uri.parse("content://"+AUTHORITY),new String[]{STATE},null,null,null)){
    if(cursor==null||!cursor.moveToFirst())return;
    int column=cursor.getColumnIndex(STATE);
    if(column<0||cursor.isNull(column))return;
    int state=cursor.getInt(column);
    main.post(()->{if(request==generation)updateProjection(state);});
   }catch(RuntimeException unavailable){/* MediaSession disconnect remains available. */}
  });
 }

 static boolean projected(){return projected;}

 static boolean stableProjection(long milliseconds){
  return projected&&SystemClock.elapsedRealtime()-projectedSince>=milliseconds;
 }

 static long startupRemaining(){
  return CarStartup.remaining(SystemClock.elapsedRealtime(),RadioPlaybackService.carControllerSince(),projectedSince);
 }

 static boolean blockStart(androidx.media3.session.MediaSession session,androidx.media3.session.MediaSession.ControllerInfo controller){
  if(controller==null)return false;
  String name=controller.getPackageName();
  boolean companion=session.isAutoCompanionController(controller)||"com.google.android.projection.gearhead".equals(name);
  if(companion)return streamDetached||!stableProjection(CarStartup.SETTLE_MS)||startupRemaining()>0||BluetoothPlayback.routesToPhone();
  if(session.isAutomotiveController(controller))return streamDetached||startupRemaining()>0;
  return ("com.android.bluetooth".equals(name)
    ||"android.media.session.MediaController".equals(name))&&(startupRemaining()>0||BluetoothPlayback.recentlyDisconnected());
 }

 static boolean available(){return projected||RadioPlaybackService.hasCarController();}
 static boolean streamDetached(){return streamDetached;}

 static void setStreamDetached(boolean detached){
  if(detached==streamDetached)return;
  streamDetached=detached;
  if(detached)BluetoothPlayback.pauseForCarDisconnect();
  RadioPlaybackService.carOutputChanged();
 }

 static void updateProjection(int state){
  if(state==2&&!projected){
   projected=true;
   projectedSince=SystemClock.elapsedRealtime();
   RadioPlaybackService.phonePlaybackChanged();
  }else if(state!=2&&projected){
   projected=false;
   projectedSince=-1;
   streamDetached=false;
   BluetoothPlayback.pauseForCarDisconnect();
   RadioPlaybackService.carOutputChanged();
  }
 }

 private AndroidAutoConnection(){}
}
