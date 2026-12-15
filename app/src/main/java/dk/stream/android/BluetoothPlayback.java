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
 private static long focusLostAt=-1;

 private static final Runnable reconnect=()->{
  ExoPlayer player=state.take();
  routeChangedAt=-1;
  focusLostAt=-1;
  if(player!=null&&!outputOwnedElsewhere())resume(player);
 };

 private static final AudioDeviceCallback devices=new AudioDeviceCallback(){
  @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed){refreshOutputs();}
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
  if(state.pending()!=null)handler.postDelayed(reconnect,ROUTE_SETTLE_MS);
 }

 static boolean waitingForOutput(Player player){return player!=null&&state.pending()==player;}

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
  if(player.getPlayWhenReady())state.started(player);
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
  clear();
  for(ExoPlayer player:new java.util.ArrayList<>(players.keySet())){
   if(player.getPlayWhenReady())player.pause();
  }
 }

 static void clear(){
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
    state.started(player);
    return;
   }
   if(player!=state.owner()||!state.eligible())return;
   if(reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY){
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
   if(value==Player.STATE_IDLE||value==Player.STATE_ENDED){
    if(state.owner()==player)clear();
    else state.stopped(player);
   }
  }
 }
 private BluetoothPlayback(){}
}
