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
   .setTargetActivityClassName(AudioPlayerActivity.class.getName())
   .setNotificationActionsProvider(new NotificationActionsProvider(context){
    @Override public List<NotificationAction> getNotificationActions(){
     CastSession session=CastPlayback.session(getApplicationContext());
     RemoteMediaClient remote=session==null?null:session.getRemoteMediaClient();
     boolean playing=remote!=null&&(remote.isPlaying()||remote.isBuffering());
     return List.of(new NotificationAction.Builder().setAction(TOGGLE)
      .setIconResId(playing?R.drawable.ic_pause:R.drawable.ic_play)
      .setContentDescription(getApplicationContext().getString(playing?R.string.pause_action:R.string.play_action))
      .build());
    }
    @Override public int[] getCompactViewActionIndices(){return new int[]{0};}
   })
   .setStopLiveStreamDrawableResId(R.drawable.ic_pause)
   .build();
  return new CastOptions.Builder().setReceiverApplicationId(BuildConfig.CAST_RECEIVER_APP_ID)
   .setCastMediaOptions(new CastMediaOptions.Builder().setMediaSessionEnabled(true)
    .setMediaIntentReceiverClassName(ControlsReceiver.class.getName())
    .setNotificationOptions(notification).build()).build();
 }
 public static final class ControlsReceiver extends MediaIntentReceiver {
  @Override protected void onReceiveOtherAction(Context context,String action,Intent intent){
   if(TOGGLE.equals(action))onReceiveActionTogglePlayback(CastPlayback.session(context));
   else super.onReceiveOtherAction(context,action,intent);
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
