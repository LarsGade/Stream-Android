package dk.stream.android;

import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Looper;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import java.time.Duration;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.AudioDeviceInfoBuilder;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class BluetoothPlaybackTest {
 @Test public void outputPickerKeepsOneRowAndPrefersTheSelectedProfile(){
  AudioDeviceInfo speaker=AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build();
  AudioDeviceInfo classic=namedDevice(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,"GalaxyBuds-LG");
  AudioDeviceInfo lowEnergy=namedDevice(AudioDeviceInfo.TYPE_BLE_HEADSET,"GalaxyBuds-LG");
  AudioDeviceInfo other=namedDevice(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,"Højttaler");
  var choices=BluetoothOutputButton.choices(new AudioDeviceInfo[]{speaker,classic,lowEnergy,other},lowEnergy);
  assertEquals(List.of(speaker,lowEnergy,other),choices);
 }

 private static AudioDeviceInfo namedDevice(int type,String name){
  AudioDeviceInfo device=AudioDeviceInfoBuilder.newBuilder().setType(type).build();
  Object port=org.robolectric.util.ReflectionHelpers.getField(device,"mPort");
  org.robolectric.util.ReflectionHelpers.setField(port,"mName",name);
  return device;
 }

 @Test public void aBriefProjectionNeverQualifiesForAutoplay(){
  var looper=Shadows.shadowOf(Looper.getMainLooper());
  AndroidAutoConnection.updateProjection(0);
  try{
   AndroidAutoConnection.updateProjection(2);
   looper.idleFor(Duration.ofSeconds(2));
   assertFalse(AndroidAutoConnection.stableProjection(3000));
   AndroidAutoConnection.updateProjection(0);
   looper.idleFor(Duration.ofSeconds(2));
   assertFalse(AndroidAutoConnection.stableProjection(3000));

   AndroidAutoConnection.updateProjection(2);
   looper.idleFor(Duration.ofSeconds(3));
   assertTrue(AndroidAutoConnection.stableProjection(3000));
  }finally{AndroidAutoConnection.updateProjection(0);}
 }

 @Test public void projectionDisconnectCancelsPendingRouteResumeAndPausesEvenWithTheSessionOpen(){
  Context context=RuntimeEnvironment.getApplication();
  ExoPlayer player=new ExoPlayer.Builder(context).build();
  var looper=Shadows.shadowOf(Looper.getMainLooper());
  try{
   BluetoothPlayback.register(context,player,player::play);
   player.setMediaItem(MediaItem.fromUri("file:///playing.mp3"),12000);
   player.play();
   AndroidAutoConnection.updateProjection(0);
   assertTrue(player.getPlayWhenReady());
   AndroidAutoConnection.updateProjection(2);
   assertTrue(player.getPlayWhenReady());
   interrupt(player,androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY);
   assertTrue(BluetoothPlayback.waitingForOutput(player));
   AndroidAutoConnection.updateProjection(0);
   looper.idleFor(Duration.ofSeconds(1));
   assertFalse(player.getPlayWhenReady());
   assertFalse(BluetoothPlayback.waitingForOutput(player));
   assertEquals(12000,player.getCurrentPosition());

   player.play();
   AndroidAutoConnection.updateProjection(2);
   AndroidAutoConnection.updateProjection(0);
   assertFalse(player.getPlayWhenReady());
  }finally{
   BluetoothPlayback.unregister(player);
   player.release();
  }
 }

 @Test public void resumesSameMediaAfterFocusLossAndSwitchToAnotherOutput(){
  Context context=RuntimeEnvironment.getApplication();
  var audio=Shadows.shadowOf(context.getSystemService(AudioManager.class));
  var looper=Shadows.shadowOf(Looper.getMainLooper());
  AudioDeviceInfo car=namedDevice(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,"Bil");
  AudioDeviceInfo headphones=namedDevice(AudioDeviceInfo.TYPE_BLE_HEADSET,"Hovedtelefoner");
  audio.setOutputDevices(List.of(car));
  ExoPlayer player=new ExoPlayer.Builder(context).build();
  try{
   BluetoothPlayback.register(context,player,player::play);
   MediaItem item=MediaItem.fromUri("file:///playing.mp3");
   player.setMediaItem(item,12000);
   player.play();
   interrupt(player,androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS);
   assertFalse(player.getPlayWhenReady());
   assertFalse(BluetoothPlayback.waitingForOutput(player));
   audio.addOutputDevice(headphones,true);
   audio.removeOutputDevice(car,true);
   looper.idleFor(Duration.ofSeconds(1));
   assertTrue(player.getPlayWhenReady());
   assertEquals(item,player.getCurrentMediaItem());
   assertEquals(12000,player.getCurrentPosition());
  }finally{
   BluetoothPlayback.unregister(player);
   player.release();
  }
 }

 @Test public void losingTheCarOutputDoesNotResumeOnThePhoneSpeaker(){
  Context context=RuntimeEnvironment.getApplication();
  var audio=Shadows.shadowOf(context.getSystemService(AudioManager.class));
  audio.setOutputDevices(List.of(namedDevice(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,"Telefon")));
  ExoPlayer player=new ExoPlayer.Builder(context).build();
  try{
   BluetoothPlayback.register(context,player,player::play);
   player.setMediaItem(MediaItem.fromUri("file:///playing.mp3"));
   player.play();
   interrupt(player,androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY);
   Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
   assertFalse(player.getPlayWhenReady());
   assertFalse(BluetoothPlayback.waitingForOutput(player));
   player.play();
   assertTrue(player.getPlayWhenReady());
  }finally{
   BluetoothPlayback.unregister(player);
   player.release();
  }
 }

 @Test public void selectingSpeakerKeepsPendingResumeButManualPauseCancelsIt(){
  Context context=RuntimeEnvironment.getApplication();
  var audio=Shadows.shadowOf(context.getSystemService(AudioManager.class));
  var looper=Shadows.shadowOf(Looper.getMainLooper());
  AudioDeviceInfo speaker=namedDevice(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,"Telefon");
  AudioDeviceInfo car=namedDevice(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,"Bil");
  audio.setOutputDevices(List.of(speaker,car));
  ExoPlayer player=new ExoPlayer.Builder(context).build();
  try {
   BluetoothPlayback.register(context,player,player::play);
   player.setMediaItem(MediaItem.fromUri("file:///playing.mp3"));
   player.play();
   interrupt(player,androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY);
   assertTrue(BluetoothPlayback.waitingForOutput(player));
   BluetoothPlayback.selectedOutput();
   looper.idleFor(Duration.ofSeconds(1));
   assertTrue(player.getPlayWhenReady());

   player.pause();
   audio.removeOutputDevice(car,true);
   looper.idleFor(Duration.ofSeconds(1));
   assertFalse(player.getPlayWhenReady());
   assertFalse(BluetoothPlayback.waitingForOutput(player));
  } finally {
   BluetoothPlayback.unregister(player);
   player.release();
  }
 }

 private static void interrupt(ExoPlayer player,int reason){
  // Deliver the same player-state transition that Media3 emits for the system event.
  var booleanArgument=org.robolectric.util.ReflectionHelpers.ClassParameter.from(boolean.class,false);
  var command=org.robolectric.util.ReflectionHelpers.ClassParameter.from(int.class,-1);
  var changeReason=org.robolectric.util.ReflectionHelpers.ClassParameter.from(int.class,reason);
  org.robolectric.util.ReflectionHelpers.callInstanceMethod(player,"updatePlayWhenReady",booleanArgument,command,changeReason);
 }
}
