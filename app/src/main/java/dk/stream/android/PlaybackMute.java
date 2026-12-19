package dk.stream.android;

import android.content.Context;
import android.media.AudioManager;
import android.widget.ImageButton;
import com.google.android.gms.cast.framework.CastSession;

final class PlaybackMute {
 private static int audiblePhoneVolume=1;
 private static double audibleCastVolume=0.25;

 private PlaybackMute(){}

 static void update(ImageButton button,CastSession receiver){
  Context context=button.getContext();
  AudioManager audio=context.getSystemService(AudioManager.class);
  try{
   boolean muted;
   if(receiver!=null){
    double level=receiver.getVolume();
    if(level>0&&level<=1)audibleCastVolume=level;
    muted=receiver.isMute()||level==0;
   }else{
    int level=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
    if(level>0)audiblePhoneVolume=level;
    muted=audio.isStreamMute(AudioManager.STREAM_MUSIC)||level==0;
   }
   int icon=muted?R.drawable.ic_mute:R.drawable.ic_volume;
   if(!Integer.valueOf(icon).equals(button.getTag())){
    button.setTag(icon);
    button.setImageResource(icon);
   }
   button.setContentDescription(context.getString(muted?R.string.unmute_action:R.string.mute_action));
   button.setEnabled(receiver!=null||!audio.isVolumeFixed());
  }catch(IllegalStateException unavailable){
   button.setEnabled(false);
  }
 }

 static void toggle(Context context,CastSession receiver){
  AudioManager audio=context.getSystemService(AudioManager.class);
  try{
   if(receiver!=null){
    double level=receiver.getVolume();
    boolean muted=receiver.isMute();
    if(level>0&&level<=1)audibleCastVolume=level;
    if(level==0)receiver.setVolume(audibleCastVolume);
    if(muted||level!=0)receiver.setMute(!muted);
   }else if(!audio.isVolumeFixed()){
    int stream=AudioManager.STREAM_MUSIC;
    int level=audio.getStreamVolume(stream);
    if(level>0&&!audio.isStreamMute(stream)){
     audiblePhoneVolume=level;
     audio.setStreamVolume(stream,0,0);
    }else{
     audio.adjustStreamVolume(stream,AudioManager.ADJUST_UNMUTE,0);
     if(audio.getStreamVolume(stream)==0)
      audio.setStreamVolume(stream,Math.min(audio.getStreamMaxVolume(stream),audiblePhoneVolume),0);
    }
   }
  }catch(java.io.IOException|IllegalStateException|SecurityException unavailable){
   UiText.toast(context,R.string.volume_failed,android.widget.Toast.LENGTH_SHORT).show();
  }
 }
}
