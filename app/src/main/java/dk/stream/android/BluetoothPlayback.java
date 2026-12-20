package dk.stream.android;

import android.content.Context;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Keeps the current phone player across audio output changes. */
@androidx.media3.common.util.UnstableApi
final class BluetoothPlayback {
 private static final long ROUTE_SETTLE_MS=650;
 private static final long ROUTE_FOCUS_WINDOW_MS=3000;
 private static final BluetoothResumeState<ExoPlayer> state=new BluetoothResumeState<>();
 private static final Map<ExoPlayer,Registration> players=new IdentityHashMap<>();
 private static final Handler handler=new Handler(Looper.getMainLooper());
 private static AudioManager manager;
 private static Context application;
 private static Set<String> outputs;
 private static long routeChangedAt=-1;
 private static long carDisconnectedAt=-1;
 private static boolean lostExternalOutput;

 private static boolean phoneDevice(AudioDeviceInfo device){
  int type=device.getType();
  return type==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER||type==AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
   ||type==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE;
 }

 static boolean routesToPhone(){
  if(manager==null)return true;
  try{
   AudioDeviceInfo preferred=BluetoothOutputButton.preferred(application);
   if(preferred!=null)return phoneDevice(preferred);
   if(android.os.Build.VERSION.SDK_INT>=33){
    var attributes=new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build();
    var routes=manager.getAudioDevicesForAttributes(attributes);
    if(!routes.isEmpty())return routes.stream().anyMatch(BluetoothPlayback::phoneDevice);
   }
   for(AudioDeviceInfo device:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
    if(!phoneDevice(device)&&device.getType()!=AudioDeviceInfo.TYPE_BUILTIN_MIC
      &&device.getType()!=AudioDeviceInfo.TYPE_TELEPHONY&&device.getType()!=AudioDeviceInfo.TYPE_BLUETOOTH_SCO)return false;
   }
   return true;
  }catch(RuntimeException unavailable){return true;}
 }

 static boolean recentlyDisconnected(){return recent(carDisconnectedAt);}

 static void selectedOutput(){
  lostExternalOutput=false;
  outputChanged();
 }
 private static long focusLostAt=-1;

 private static final Runnable reconnect=BluetoothPlayback::resumeAfterRouteChange;
 private static void resumeAfterRouteChange(){
  boolean car=AndroidAutoConnection.available();
  boolean waitingForCar=car&&!AndroidAutoConnection.readyForPlayback();
  if(waitingForCar&&!AndroidAutoConnection.streamDetached()&&recent(routeChangedAt)){
   handler.postDelayed(reconnect,100);
   return;
  }
  if(waitingForCar||!car&&(recentlyDisconnected()||lostExternalOutput&&routesToPhone())){
   clear();
   return;
  }
  ExoPlayer player=state.take();
  routeChangedAt=-1;
  focusLostAt=-1;
  if(player!=null&&!outputOwnedElsewhere())resume(player);
 }

 private static final AudioDeviceCallback devices=new AudioDeviceCallback(){
  @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed){
   for(AudioDeviceInfo device:removed)if(device.isSink()&&!phoneDevice(device))lostExternalOutput=true;
   refreshOutputs();
  }
  @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added){refreshOutputs();}
 };

 private static Set<String> outputKeys(){
  Set<String> ids=new HashSet<>();
  for(AudioDeviceInfo device:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS))ids.add(device.getType()+":"+device.getId()+":"+device.getProductName());
  return ids;
 }

 private static void refreshOutputs(){
  if(manager==null)return;
  Set<String> available=outputKeys();
  if(available.equals(outputs))return;
  outputs=available;
  if(lostExternalOutput&&AndroidAutoConnection.available()&&routesToPhone()){
   pauseForCarDisconnect();
   return;
  }
  outputChanged();
 }

 static void outputChanged(){
  if(manager==null)return;
  routeChangedAt=SystemClock.elapsedRealtime();
  if(recent(focusLostAt))state.interrupted(state.owner());
  scheduleResume();
 }

 private static boolean recent(long time){
  return time>=0&&SystemClock.elapsedRealtime()-time<=ROUTE_FOCUS_WINDOW_MS;
 }

 private static boolean outputOwnedElsewhere(){
  return ExternalOutputState.pending()||application!=null&&CastPlayback.connected(application);
 }

 private static void scheduleResume(){
  handler.removeCallbacks(reconnect);
  if(state.pending()==null)return;
  if(AndroidAutoConnection.available())handler.post(reconnect);
  else handler.postDelayed(reconnect,ROUTE_SETTLE_MS);
 }

 static boolean waitingForOutput(Player player){return player!=null&&state.pending()==player;}

 static boolean hasPlaybackRequest(){
  for(ExoPlayer player:players.keySet())
   if(player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED)return true;
  return false;
 }

 static boolean hasActivePlayback(){
  ExoPlayer owner=state.owner();
  return state.eligible()&&owner.getMediaItemCount()>0
   &&(owner.getPlayWhenReady()||waitingForOutput(owner));
 }

 static void register(Context context,ExoPlayer player,Runnable resume){
  if(players.containsKey(player))return;
  if(manager==null){
   application=context.getApplicationContext();
   manager=application.getSystemService(AudioManager.class);
   outputs=outputKeys();
   manager.registerAudioDeviceCallback(devices,handler);
  }
  Registration entry=new Registration(player,resume);
  players.put(player,entry);
  player.addListener(entry);
  if(player.getPlayWhenReady()){state.started(player);AndroidAutoConnection.playbackChanged();}
 }

 static void unregister(ExoPlayer player){
  Registration entry=players.remove(player);
  if(entry!=null)player.removeListener(entry);
  if(state.owner()==player)clear();
  if(players.isEmpty()&&manager!=null){
   manager.unregisterAudioDeviceCallback(devices);
   manager=null;
   application=null;
   outputs=null;
  }
 }

 static void pauseForCarDisconnect(){
  carDisconnectedAt=SystemClock.elapsedRealtime();
  clear();
  for(ExoPlayer player:new java.util.ArrayList<>(players.keySet())){
   if(player.getPlayWhenReady())player.pause();
  }
 }

 static void clear(){
  lostExternalOutput=false;
  state.clear();
  routeChangedAt=-1;
  focusLostAt=-1;
  handler.removeCallbacks(reconnect);
 }

 private static void resume(ExoPlayer player){
  Registration entry=players.get(player);
  if(entry==null||player.getMediaItemCount()==0||player.getPlaybackState()==Player.STATE_ENDED)return;
  try{player.setPreferredAudioDevice(BluetoothOutputButton.preferred(application));}
  catch(RuntimeException unsupported){/* Android can still route automatically. */}
  entry.resume.run();
 }

 static boolean resumeOther(ExoPlayer requester){
  ExoPlayer owner=state.owner();
  if(owner==null||owner==requester||!players.containsKey(owner)||owner.getMediaItemCount()==0)return false;
  if(!outputOwnedElsewhere()&&!waitingForOutput(owner))resume(owner);
  return true;
 }

 private static final class Registration implements Player.Listener {
  final ExoPlayer player;
  final Runnable resume;

  Registration(ExoPlayer player,Runnable resume){this.player=player;this.resume=resume;}

  @Override public void onPlayWhenReadyChanged(boolean ready,int reason){
   if(ready){
    focusLostAt=-1;
    lostExternalOutput=false;
    state.started(player);
    AndroidAutoConnection.playbackChanged();
    return;
   }
   if(player!=state.owner()||!state.eligible())return;
   if(reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY){
    if(AndroidAutoConnection.projected()){
     pauseForCarDisconnect();
     return;
    }
    lostExternalOutput=true;
    state.interrupted(player);
    scheduleResume();
   }else if(reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS){
    focusLostAt=SystemClock.elapsedRealtime();
    if(recent(routeChangedAt)){
     state.interrupted(player);
     scheduleResume();
    }
   }else{
    focusLostAt=-1;
    state.paused(player);
    handler.removeCallbacks(reconnect);
   }
  }

  @Override public void onPlaybackStateChanged(int value){
   if(value==Player.STATE_READY&&player.getPlayWhenReady())AndroidAutoConnection.playbackChanged();
   if(value==Player.STATE_IDLE||value==Player.STATE_ENDED){
    if(state.owner()==player)clear();
    else state.stopped(player);
   }
  }
 }
 private BluetoothPlayback(){}
}
