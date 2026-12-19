package dk.stream.android;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.MediaMetadata;
import android.media.VolumeProvider;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import com.google.android.gms.cast.MediaStatus;
import com.google.android.gms.cast.MediaSeekOptions;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;
import java.util.ArrayList;
import java.util.List;

@androidx.media3.common.util.UnstableApi
public final class CastMediaNotice {
 private static final String CHANNEL="stream_cast_playback";
 private static final String TOGGLE="dk.stream.android.cast.PLAY_PAUSE";
 private static final int ID=2005;
 private static final AudioPrevious previous=new AudioPrevious();
 private static MediaSession session;
 private static VolumeProvider receiverVolume;

 private CastMediaNotice(){}

 private record Controls(boolean playing,boolean seek,boolean previous,boolean next){
  static Controls read(Context context,RemoteMediaClient remote){
   boolean audio=CastPlayback.audio(context);
   RadioStation radio=CastPlayback.radioStation(context);
   return new Controls(remote.isPlaying()||remote.isBuffering(),
    !remote.isLiveStream()&&remote.getStreamDuration()>0,
    audio&&(radio==null?AudioPrevious.available(remote):stationTarget(context,radio,-1)!=null),
    audio&&(radio==null?PlaybackNavigation.canMove(remote,1):stationTarget(context,radio,1)!=null));
  }
 }

 @SuppressLint("MissingPermission")
 static void update(Context context,RemoteMediaClient remote){
  if(remote==null||remote.getMediaInfo()==null||CastPlayback.image(context)
    ||remote.getPlayerState()==MediaStatus.PLAYER_STATE_IDLE&&!CastPlayback.hasMedia(context)){
   clear(context);
   return;
  }
  NotificationManager manager=context.getSystemService(NotificationManager.class);
  if(session==null){
   session=new MediaSession(context,"Stream Cast");
   session.setSessionActivity(PlaybackNotices.openCast(context));
   receiverVolume=new VolumeProvider(VolumeProvider.VOLUME_CONTROL_ABSOLUTE,100,0){
    @Override public void onSetVolumeTo(int value){setReceiverVolume(context,value);}
    @Override public void onAdjustVolume(int direction){setReceiverVolume(context,getCurrentVolume()+direction*5);}
   };
   session.setPlaybackToRemote(receiverVolume);
   session.setCallback(new MediaSession.Callback(){
    @Override public void onPlay(){setPlaying(context,true);}
    @Override public void onPause(){setPlaying(context,false);}
    @Override public void onSeekTo(long position){
     RemoteMediaClient current=CastPlayback.remote(context);
     if(current!=null&&Controls.read(context,current).seek())seek(current,position);
    }
    @Override public void onSkipToPrevious(){execute(context,SystemPlaybackControls.PREVIOUS);}
    @Override public void onSkipToNext(){execute(context,SystemPlaybackControls.NEXT);}
    @Override public void onCustomAction(String action,android.os.Bundle extras){execute(context,action);}
   });
   if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(
    new NotificationChannel(CHANNEL,UiText.text("Afspilning via Cast"),NotificationManager.IMPORTANCE_LOW));
  }
  var receiver=CastPlayback.session(context);
  if(receiver!=null){
   double volume=receiver.getVolume();
   if(volume>=0&&volume<=1)receiverVolume.setCurrentVolume((int)Math.round(volume*100));
  }
  Controls controls=Controls.read(context,remote);
  long position=Math.max(0,remote.getApproximateStreamPosition());
  String title=CastPlayback.title(context);
  var castMetadata=remote.getMediaInfo().getMetadata();
  String description=description(castMetadata);
  String artwork=castMetadata==null||castMetadata.getImages().isEmpty()?""
   :castMetadata.getImages().get(0).getUrl().toString();
  session.setMetadata(mediaMetadata(title,description,artwork,controls.seek()?remote.getStreamDuration():0));
  session.setPlaybackState(playbackState(context,controls.playing(),remote.isBuffering(),
   controls.seek(),controls.previous(),controls.next(),position));
  if(!session.isActive())session.setActive(true);

  Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,CHANNEL):new Notification.Builder(context);
  builder.setSmallIcon(R.drawable.brand_icon).setContentTitle(title).setSubText(UiText.text("Casting"))
   .setContentText(description).setContentIntent(PlaybackNotices.openCast(context)).setVisibility(Notification.VISIBILITY_PUBLIC)
   .setOnlyAlertOnce(true).setOngoing(controls.playing()).setShowWhen(false);
  List<Integer> compact=new ArrayList<>(3);
  int index=0;
  if(controls.previous()){
   addAction(context,builder,SystemPlaybackControls.PREVIOUS,R.drawable.ic_previous,R.string.previous_action);
   if(!controls.seek())compact.add(index);
   index++;
  }
  if(controls.seek()){
   addAction(context,builder,SystemPlaybackControls.BACK,R.drawable.ic_transport_rewind_10,R.string.seek_back_10);
   compact.add(index++);
  }
  addAction(context,builder,TOGGLE,controls.playing()?R.drawable.ic_pause:R.drawable.ic_play,
   controls.playing()?R.string.pause_action:R.string.play_action);
  compact.add(index++);
  if(controls.seek()){
   addAction(context,builder,SystemPlaybackControls.FORWARD,R.drawable.ic_transport_forward_10,R.string.seek_forward_10);
   compact.add(index++);
  }
  if(controls.next()){
   addAction(context,builder,SystemPlaybackControls.NEXT,R.drawable.ic_next,R.string.next_action);
   if(!controls.seek())compact.add(index);
  }
  builder.setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())
   .setShowActionsInCompactView(compact.stream().mapToInt(Integer::intValue).toArray()));
  manager.notify(ID,builder.build());
 }

 static String description(com.google.android.gms.cast.MediaMetadata metadata){
  if(metadata==null)return "";
  for(String key:List.of("programmeTitle",com.google.android.gms.cast.MediaMetadata.KEY_ARTIST,
    com.google.android.gms.cast.MediaMetadata.KEY_SUBTITLE,com.google.android.gms.cast.MediaMetadata.KEY_SERIES_TITLE)){
   String value=metadata.getString(key);
   if(value!=null&&!value.trim().isEmpty()&&!value.equals(PlaybackText.SOURCE)
     &&!value.equals(UiText.text(PlaybackText.SOURCE)))return value;
  }
  return "";
 }

 static MediaMetadata mediaMetadata(String title,String description,String artwork,long duration){
  MediaMetadata.Builder metadata=new MediaMetadata.Builder()
   .putString(MediaMetadata.METADATA_KEY_TITLE,title)
   .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE,title);
  if(!description.isEmpty())metadata.putString(MediaMetadata.METADATA_KEY_ARTIST,description)
   .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,description);
  if(!artwork.isEmpty())metadata.putString(MediaMetadata.METADATA_KEY_ART_URI,artwork)
   .putString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,artwork);
  if(duration>0)metadata.putLong(MediaMetadata.METADATA_KEY_DURATION,duration);
  return metadata.build();
 }

 static PlaybackState playbackState(Context context,boolean playing,boolean buffering,boolean seek,
     boolean previous,boolean next,long position){
  long actions=PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE;
  if(seek)actions|=PlaybackState.ACTION_SEEK_TO;
  if(previous)actions|=PlaybackState.ACTION_SKIP_TO_PREVIOUS;
  if(next)actions|=PlaybackState.ACTION_SKIP_TO_NEXT;
  PlaybackState.Builder state=new PlaybackState.Builder().setActions(actions)
   .setState(buffering?PlaybackState.STATE_BUFFERING:playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,
    position,playing&&!buffering?1f:0f);
  if(seek){
   state.addCustomAction(SystemPlaybackControls.BACK,context.getString(R.string.seek_back_10),R.drawable.ic_transport_rewind_10);
   state.addCustomAction(SystemPlaybackControls.FORWARD,context.getString(R.string.seek_forward_10),R.drawable.ic_transport_forward_10);
  }
  return state.build();
 }

 static void clear(Context context){
  if(session==null)return;
  session.release();
  session=null;
  receiverVolume=null;
  context.getSystemService(NotificationManager.class).cancel(ID);
 }

 private static void addAction(Context context,Notification.Builder builder,String action,int icon,int label){
  Intent intent=new Intent(context,Receiver.class).setAction(action);
  PendingIntent command=PendingIntent.getBroadcast(context,0,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  builder.addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context,icon),
   context.getString(label),command).build());
 }

 private static void setReceiverVolume(Context context,int value){
  androidx.core.content.ContextCompat.getMainExecutor(context).execute(()->{
   var receiver=CastPlayback.session(context);
   if(receiver==null||receiverVolume==null)return;
   int level=Math.max(0,Math.min(100,value));
   try{
    receiver.setVolume(level/100.0);
    receiverVolume.setCurrentVolume(level);
   }catch(java.io.IOException|IllegalStateException unavailable){
    android.util.Log.w("StreamCast","Could not set receiver volume",unavailable);
   }
  });
 }

 private static void setPlaying(Context context,boolean playing){
  RemoteMediaClient remote=CastPlayback.remote(context);
  if(remote==null||remote.getMediaInfo()==null)return;
  if(playing){
   if(remote.isPlaying()||remote.isBuffering())return;
   if(remote.isLiveStream())CastPlayback.toggleRadio(remote,remote.getMediaInfo());
   else remote.play();
  }else remote.pause();
 }

 private static void seek(RemoteMediaClient remote,long position){
  remote.seek(new MediaSeekOptions.Builder().setPosition(Math.max(0,Math.min(position,remote.getStreamDuration()))).build());
 }

 private static void execute(Context context,String action){
  RemoteMediaClient remote=CastPlayback.remote(context);
  if(action==null||remote==null||remote.getMediaInfo()==null)return;
  Controls controls=Controls.read(context,remote);
  switch(action){
   case TOGGLE -> setPlaying(context,!controls.playing());
   case SystemPlaybackControls.BACK,SystemPlaybackControls.FORWARD -> {
    if(controls.seek())seek(remote,AudioSeek.target(remote.getApproximateStreamPosition(),remote.getStreamDuration(),
     SystemPlaybackControls.BACK.equals(action)?-1:1));
   }
   case SystemPlaybackControls.PREVIOUS,SystemPlaybackControls.NEXT -> {
    int direction=SystemPlaybackControls.PREVIOUS.equals(action)?-1:1;
    if(direction<0?!controls.previous():!controls.next())return;
    RadioStation radio=CastPlayback.radioStation(context);
    if(radio!=null){
     RadioStation station=stationTarget(context,radio,direction);
     if(station!=null)CastPlayback.playRadio(context,station);
    }else if(direction<0)previous.press(remote);
    else PlaybackNavigation.move(remote,direction);
   }
  }
 }

 private static RadioStation stationTarget(Context context,RadioStation radio,int direction){
  try{return RadioFavoriteNavigation.adjacent(new LibraryStore(context).load(),radio.id,direction);}
  catch(Exception unavailable){return null;}
 }

 public static final class Receiver extends BroadcastReceiver {
  @Override public void onReceive(Context context,Intent intent){execute(context,intent.getAction());}
 }
}
