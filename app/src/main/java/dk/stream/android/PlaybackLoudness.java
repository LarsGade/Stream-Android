package dk.stream.android;

import android.media.audiofx.LoudnessEnhancer;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;

@UnstableApi
final class PlaybackLoudness implements Player.Listener {
 private static final int GAIN_MILLIBELS=300;
 private static final int ANDROID_AUTO_GAIN_MILLIBELS=500;
 private int gain=GAIN_MILLIBELS;
 private ExoPlayer player;
 private LoudnessEnhancer enhancer;

 void attach(ExoPlayer player){
  this.player=player;
  player.addListener(this);
  onAudioSessionIdChanged(player.getAudioSessionId());
 }

 @Override public void onAudioSessionIdChanged(int audioSessionId){
  releaseEffect();
  if(audioSessionId<=0)return;
  try{
   enhancer=new LoudnessEnhancer(audioSessionId);
   enhancer.setTargetGain(gain);
   enhancer.setEnabled(true);
  }catch(RuntimeException unsupported){
   releaseEffect();
  }
 }

 void updateForOutput(){
  int target=targetGain(AndroidAutoConnection.available()&&!AndroidAutoConnection.streamDetached());
  if(gain==target)return;
  gain=target;
  if(enhancer!=null){
   try{enhancer.setTargetGain(gain);}
   catch(RuntimeException unsupported){releaseEffect();}
  }
 }

 static int targetGain(boolean androidAuto){
  return androidAuto?ANDROID_AUTO_GAIN_MILLIBELS:GAIN_MILLIBELS;
 }

 void detach(){
  if(player!=null){
   player.removeListener(this);
   player=null;
  }
  releaseEffect();
 }

 private void releaseEffect(){
  if(enhancer!=null){
   enhancer.release();
   enhancer=null;
  }
 }
}
