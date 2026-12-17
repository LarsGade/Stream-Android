package dk.stream.android;

import android.app.*;
import android.content.Context;
import android.graphics.BitmapFactory;
import android.os.Build;
import androidx.media3.common.Player;
import androidx.media3.session.MediaSession;

/** A real MediaStyle notification, with artwork and a session token for lock-screen transport controls. */
@androidx.media3.common.util.UnstableApi
public final class PlaybackNotification {
 private PlaybackNotification() { }
 public static Notification create(Context context,String channel,MediaSession session,PendingIntent toggle,PendingIntent stop) {
  return create(context,channel,session,toggle,stop,null,null,null);
 }
 public static Notification radio(Context context,MediaSession session,PendingIntent toggle,PendingIntent stop){return create(context,"stream_radio",session,toggle,stop);}
 public static Notification video(Context context,MediaSession session,PendingIntent toggle,PendingIntent stop,PendingIntent goLive,PendingIntent back,PendingIntent forward){
  return create(context,"stream_video",session,toggle,stop,goLive,back,forward);
 }
 static Notification local(Context context,MediaSession session,PendingIntent toggle,PendingIntent stop){return create(context,"stream_local",session,toggle,stop);}
 @SuppressWarnings("deprecation")
 private static Notification create(Context context,String channel,MediaSession session,PendingIntent toggle,PendingIntent stop,PendingIntent live,PendingIntent back,PendingIntent forward){
  if(Build.VERSION.SDK_INT>=26) {
   NotificationChannel settings=new NotificationChannel(channel,UiText.text(PlaybackNotices.channelName(channel)),NotificationManager.IMPORTANCE_LOW);settings.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
   ((NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(settings);
  }
  Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,channel):new Notification.Builder(context);
  Player player=session.getPlayer();androidx.media3.common.MediaMetadata metadata=player.getMediaMetadata();boolean playing=player.getPlayWhenReady();
  boolean radio="stream_radio".equals(channel),local="stream_local".equals(channel),car="stream_car_audio".equals(channel);
  String source=UiText.text(PlaybackText.SOURCE);
  CharSequence title=metadata.title==null?context.getString(R.string.app_name):metadata.title;
  if(radio&&metadata.displayTitle!=null)title=metadata.displayTitle;
  CharSequence programme=radio&&metadata.subtitle!=null&&metadata.subtitle.length()>0?metadata.subtitle:null;
  builder.setColor(0xFF3686FF).setSmallIcon(R.drawable.brand_icon).setContentTitle(title)
   .setContentText(radio?programme:source).setSubText(programme==null?null:source).setContentIntent(PlaybackNotices.open(context,2000)).setVisibility(Notification.VISIBILITY_PUBLIC).setOnlyAlertOnce(true).setOngoing(playing).setDeleteIntent(stop).setShowWhen(false);
  PendingIntent previous=null,next=null;
  if(local&&LocalAudioService.current()!=null&&LocalAudioService.current().audio()){if(player.hasPreviousMediaItem())previous=PendingIntent.getService(context,34,LocalAudioService.command(context,LocalAudioService.PREVIOUS),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);if(player.hasNextMediaItem())next=PendingIntent.getService(context,35,LocalAudioService.command(context,LocalAudioService.NEXT),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
  if(radio&&SystemPlaybackControls.canMove(player,-1)){
   previous=PendingIntent.getService(context,2034,RadioPlaybackService.internalIntent(context,RadioPlaybackService.PREVIOUS),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  }
  if(radio&&SystemPlaybackControls.canMove(player,1))next=PendingIntent.getService(context,2035,RadioPlaybackService.internalIntent(context,RadioPlaybackService.NEXT),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  if(car){if(player.hasPreviousMediaItem())previous=PendingIntent.getService(context,2034,RadioPlaybackService.internalIntent(context,RadioPlaybackService.PREVIOUS),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);if(player.hasNextMediaItem())next=PendingIntent.getService(context,2035,RadioPlaybackService.internalIntent(context,RadioPlaybackService.NEXT),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
  boolean seekableAudio=(car||local&&LocalAudioService.current()!=null)&&SystemPlaybackControls.canSeek(player);
  java.util.List<Integer> compact=new java.util.ArrayList<>();int index=0;
  if(previous!=null){
   builder.addAction(R.drawable.ic_previous,"Forrige",previous);
   if(!seekableAudio)compact.add(index);
   index++;
  }
  if(seekableAudio||back!=null){
   addSeekAction(context,builder,local,true,back);
   compact.add(index++);
  }
  int icon=playing?R.drawable.ic_pause:R.drawable.ic_play;
  int label=playing?R.string.pause_action:R.string.play_action;
  builder.addAction(icon,context.getString(label),toggle);compact.add(index++);
  if(seekableAudio||forward!=null){
   addSeekAction(context,builder,local,false,forward);
   compact.add(index++);
  }
  if(next!=null){
   builder.addAction(R.drawable.ic_next,"Næste",next);
   if(!seekableAudio)compact.add(index);
   index++;
  }
  if(live!=null){
   builder.addAction(R.drawable.ic_live,context.getString(R.string.live),live);
   if(compact.size()<3)compact.add(index);
   index++;
  }
  int[] visible=new int[compact.size()];for(int i=0;i<visible.length;i++)visible[i]=compact.get(i);builder.setStyle(new Notification.MediaStyle().setMediaSession(session.getPlatformToken()).setShowActionsInCompactView(visible));
  if(Build.VERSION.SDK_INT>=26) builder.setColorized(true);
  if(metadata.artworkData!=null) {android.graphics.Bitmap artwork=BitmapFactory.decodeByteArray(metadata.artworkData,0,metadata.artworkData.length);if(artwork!=null) builder.setLargeIcon(artwork);}
  return builder.build();
 }
 private static void addSeekAction(Context context,Notification.Builder builder,boolean local,boolean back,PendingIntent seek){
  String action=back?SystemPlaybackControls.BACK:SystemPlaybackControls.FORWARD;
  android.content.Intent intent=local?LocalAudioService.command(context,action):RadioPlaybackService.internalIntent(context,action);
  if(seek==null)seek=PendingIntent.getService(context,back?2036:2037,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  builder.addAction(back?androidx.media3.session.R.drawable.media3_icon_skip_back_10:androidx.media3.session.R.drawable.media3_icon_skip_forward_10,
      context.getString(back?R.string.seek_back_10:R.string.seek_forward_10),seek);
 }
}
