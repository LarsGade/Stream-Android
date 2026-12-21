package dk.stream.android;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.core.content.ContextCompat;
import java.util.concurrent.Executors;

/** Observes the same projection state as the AndroidX CarConnection API. */
final class AndroidAutoConnection {
 private static final String AUTHORITY="androidx.car.app.connection";
 static final String UPDATED=AUTHORITY+".action.CAR_CONNECTION_UPDATED";
 private static final String STATE="CarConnectionState";
 private static final Handler main=new Handler(Looper.getMainLooper());
 private static final java.util.concurrent.ExecutorService worker=Executors.newSingleThreadExecutor();
 private static Context application;
 private static int clients,generation;
 private static boolean projected,streamDetached;
 private static final Runnable verifyConnection=AndroidAutoConnection::readState;
 private static boolean reading,readAgain;
 private static final ProjectionMonitor monitor=new ProjectionMonitor();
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
  main.removeCallbacks(verifyConnection);
  reading=readAgain=false;
  monitor.reset();
  application.unregisterReceiver(receiver);
  application=null;
  projected=false;
  streamDetached=false;
 }

 // Some head units keep the media session open after projection ends.
 static void playbackChanged(){
  main.removeCallbacks(verifyConnection);
  if(application!=null&&projected&&!reading&&(BluetoothPlayback.hasPlaybackRequest()||connection!=null))
   main.postDelayed(verifyConnection,500);
 }

 static void refresh(){readState();}

 private static void readState(){
  Context context=application;
  if(context==null)return;
  main.removeCallbacks(verifyConnection);
  if(reading){readAgain=true;return;}
  reading=true;
  int request=generation;
  worker.execute(()->{
   int state=queryState(context);
   main.post(()->{
    if(request!=generation)return;
    reading=false;
    if(monitor.disconnected(state))updateProjection(0);
    else if(state==2)updateProjection(2);
    if(readAgain){readAgain=false;readState();}
    else playbackChanged();
   });
  });
 }

 private static int queryState(Context context){
  try(var cursor=context.getContentResolver().query(Uri.parse("content://"+AUTHORITY),new String[]{STATE},null,null,null)){
   if(cursor==null||!cursor.moveToFirst())return -1;
   int column=cursor.getColumnIndex(STATE);
   return column<0||cursor.isNull(column)?-1:cursor.getInt(column);
  }catch(RuntimeException unavailable){return -1;}
 }

 static boolean projected(){return projected;}

 static boolean readyForPlayback(){
  return CarStartup.ready(projected,streamDetached,BluetoothPlayback.routesToPhone());
 }

 static boolean blockStart(androidx.media3.session.MediaSession session,androidx.media3.session.MediaSession.ControllerInfo controller){
  if(controller==null)return false;
  String name=controller.getPackageName();
  boolean companion=session.isAutoCompanionController(controller)||"com.google.android.projection.gearhead".equals(name);
  if(companion)return !readyForPlayback();
  if(session.isAutomotiveController(controller))return streamDetached;
  return ("com.android.bluetooth".equals(name)
    ||"android.media.session.MediaController".equals(name))&&(available()?!readyForPlayback():BluetoothPlayback.recentlyDisconnected());
 }

 static boolean available(){return projected||RadioPlaybackService.hasCarController();}
 static boolean streamDetached(){return streamDetached;}

 static void setStreamDetached(boolean detached){
  if(detached==streamDetached)return;
  streamDetached=detached;
  if(detached)BluetoothPlayback.pauseForCarDisconnect();
  BluetoothOutputButton.useCarRoute(projected&&!detached);
  RadioPlaybackService.carOutputChanged();
 }

 static void updateProjection(int state){
  if(state==2&&!projected){
   projected=true;
   BluetoothOutputButton.useCarRoute(true);
   RadioPlaybackService.phonePlaybackChanged();
   RadioPlaybackService.projectionChanged();
   if(application!=null&&!RadioPlaybackService.running())connectForResume(application);
  }else if(state!=2&&projected){
   projected=false;
   streamDetached=false;
   main.removeCallbacks(verifyConnection);
   BluetoothPlayback.pauseForCarDisconnect();
   BluetoothOutputButton.useCarRoute(false);
   releaseConnection();
   RadioPlaybackService.projectionChanged();
   RadioPlaybackService.carOutputChanged();
  }
 }

 private static com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.MediaController> connection;
 private static final Runnable release=AndroidAutoConnection::releaseConnection;
 private static void releaseConnection(){
  main.removeCallbacks(release);
  if(connection!=null)androidx.media3.session.MediaController.releaseFuture(connection);
  connection=null;
 }

 private static void connectForResume(Context context){
  worker.execute(()->{
   try{
    if(LastAudio.read(context)==null||!new LibraryStore(context).load().androidAutoAutoPlay)return;
   }catch(Exception failure){
    android.util.Log.w("StreamAuto","Cannot read playback settings",failure);
    return;
   }
   main.post(()->{
    if(!projected||streamDetached||RadioPlaybackService.running()||connection!=null)return;
    var token=new androidx.media3.session.SessionToken(context,new android.content.ComponentName(context,RadioPlaybackService.class));
    connection=new androidx.media3.session.MediaController.Builder(context,token).buildAsync();
    // Media3 owns the foreground service once playback starts.
    main.postDelayed(release,25000);
    playbackChanged();
   });
  });
 }

 private AndroidAutoConnection(){}
}
