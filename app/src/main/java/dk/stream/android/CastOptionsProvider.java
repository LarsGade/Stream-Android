package dk.stream.android;
import android.content.Context;
import android.content.Intent;
import com.google.android.gms.cast.framework.CastOptions;
import com.google.android.gms.cast.framework.CastSession;
import com.google.android.gms.cast.framework.Session;
import com.google.android.gms.cast.framework.OptionsProvider;
import com.google.android.gms.cast.framework.SessionProvider;
import com.google.android.gms.cast.framework.media.CastMediaOptions;
import com.google.android.gms.cast.framework.media.MediaIntentReceiver;
import com.google.android.gms.cast.framework.media.NotificationOptions;
import com.google.android.gms.cast.framework.media.NotificationAction;
import com.google.android.gms.cast.framework.media.NotificationActionsProvider;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;
import java.util.List;
@androidx.media3.common.util.UnstableApi
public final class CastOptionsProvider implements OptionsProvider {
 private static final String TOGGLE="dk.stream.android.cast.PLAY_PAUSE";

 public CastOptions getCastOptions(Context context) {
  NotificationOptions notification=new NotificationOptions.Builder()
   .setSmallIconDrawableResId(R.drawable.brand_icon)
   .setTargetActivityClassName(PlayerEntry.class.getName())
   .setNotificationActionsProvider(new NotificationActionsProvider(context){
    private int[] compact=new int[0];
    @Override public List<NotificationAction> getNotificationActions(){
     Context app=getApplicationContext();
     CastSession session=CastPlayback.session(app);
     RemoteMediaClient remote=session==null?null:session.getRemoteMediaClient();
     if(remote==null||remote.getMediaInfo()==null||CastPlayback.image(app)){
      compact=new int[0];
      return List.of();
     }
     boolean playing=remote.isPlaying()||remote.isBuffering();
     boolean audio=CastPlayback.audio(app);
     boolean seek=canSeek(remote);
     boolean previous=audio&&canNavigate(app,remote,-1);
     boolean next=audio&&canNavigate(app,remote,1);
     var buttons=new java.util.ArrayList<NotificationAction>();
     if(previous)buttons.add(action(app,SystemPlaybackControls.PREVIOUS,R.drawable.ic_previous,R.string.previous_action));
     int start=buttons.size();
     if(seek)buttons.add(action(app,SystemPlaybackControls.BACK,R.drawable.ic_transport_rewind_10,R.string.seek_back_10));
     buttons.add(action(app,TOGGLE,playing?R.drawable.ic_pause:R.drawable.ic_play,playing?R.string.pause_action:R.string.play_action));
     if(seek)buttons.add(action(app,SystemPlaybackControls.FORWARD,R.drawable.ic_transport_forward_10,R.string.seek_forward_10));
     if(next)buttons.add(action(app,SystemPlaybackControls.NEXT,R.drawable.ic_next,R.string.next_action));
     compact=seek?new int[]{start,start+1,start+2}:java.util.stream.IntStream.range(0,buttons.size()).toArray();
     return buttons;
    }
    @Override public int[] getCompactViewActionIndices(){return compact;}
   })
   .setStopLiveStreamDrawableResId(R.drawable.ic_pause)
   .build();
  return new CastOptions.Builder().setReceiverApplicationId(BuildConfig.CAST_RECEIVER_APP_ID)
   .setCastMediaOptions(new CastMediaOptions.Builder().setMediaSessionEnabled(true)
    .setMediaIntentReceiverClassName(ControlsReceiver.class.getName())
    .setNotificationOptions(notification).build()).build();
 }
 private static NotificationAction action(Context context,String action,int icon,int label){
  return new NotificationAction.Builder().setAction(action).setIconResId(icon)
   .setContentDescription(context.getString(label)).build();
 }
 private static boolean canSeek(RemoteMediaClient remote){
  return !remote.isLiveStream()&&remote.getStreamDuration()>0;
 }
 private static RadioStation stationTarget(Context context,int direction){
  RadioStation station=CastPlayback.radioStation(context);
  if(station==null)return null;
  try{return RadioFavoriteNavigation.adjacent(new LibraryStore(context).load(),station.id,direction);}
  catch(Exception unavailable){return null;}
 }
 private static boolean canNavigate(Context context,RemoteMediaClient remote,int direction){
  if(CastPlayback.radioStation(context)!=null)return stationTarget(context,direction)!=null;
  return direction<0?AudioPrevious.available(remote):PlaybackNavigation.canMove(remote,direction);
 }

 public static final class PlayerEntry extends android.app.Activity {
  @Override protected void onCreate(android.os.Bundle state){
   super.onCreate(state);
   startActivity(PlaybackNotices.playerIntent(this));
   finish();
  }
 }

 public static final class ControlsReceiver extends MediaIntentReceiver {
  private static final AudioPrevious previous=new AudioPrevious();
  @Override protected void onReceiveOtherAction(Context context,String action,Intent intent){
   CastSession session=CastPlayback.session(context);
   RemoteMediaClient remote=session==null?null:session.getRemoteMediaClient();
   if(remote==null)return;
   switch(action){
    case TOGGLE -> onReceiveActionTogglePlayback(session);
    case SystemPlaybackControls.BACK, SystemPlaybackControls.FORWARD -> {
     if(canSeek(remote)){
      long position=AudioSeek.target(remote.getApproximateStreamPosition(),remote.getStreamDuration(),
       SystemPlaybackControls.BACK.equals(action)?-1:1);
      remote.seek(new com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition(position).build());
     }
    }
    case SystemPlaybackControls.PREVIOUS, SystemPlaybackControls.NEXT -> {
     int direction=SystemPlaybackControls.PREVIOUS.equals(action)?-1:1;
     if(!CastPlayback.audio(context)||!canNavigate(context,remote,direction))return;
     if(CastPlayback.radioStation(context)!=null){
      RadioStation station=stationTarget(context,direction);
      if(station!=null)CastPlayback.playRadio(context,station);
     }else if(direction<0)previous.press(remote);
     else PlaybackNavigation.move(remote,direction);
    }
    default -> super.onReceiveOtherAction(context,action,intent);
   }
  }
  @Override protected void onReceiveActionTogglePlayback(Session session){
   if(!(session instanceof CastSession cast))return;
   RemoteMediaClient remote=cast.getRemoteMediaClient();
   if(remote==null)return;
   if(remote.isLiveStream())CastPlayback.toggleRadio(remote,remote.getMediaInfo());
   else if(remote.isPlaying()||remote.isBuffering())remote.pause();
   else remote.play();
  }
 }
 public List<SessionProvider> getAdditionalSessionProviders(Context context) { return null; }
}
