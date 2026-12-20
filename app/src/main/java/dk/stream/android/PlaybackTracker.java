package dk.stream.android;
import android.content.Context;
import android.os.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.*;

@androidx.media3.common.util.UnstableApi
final class PlaybackTracker implements Player.Listener {
 private static final Map<ExoPlayer,PlaybackTracker> trackers=new HashMap<>();
 private final Context context;private final ExoPlayer player;private final Handler handler=new Handler(Looper.getMainLooper());
 private final PlaybackProgress progress=new PlaybackProgress();
 private String lastKey="";private long lastDuration,ignoreOldUntil;private boolean closed;
 private final Runnable tick=new Runnable(){public void run(){if(!closed){capture(false);handler.postDelayed(this,1000);}}};
 private PlaybackTracker(Context context,ExoPlayer player){this.context=context.getApplicationContext();this.player=player;player.addListener(this);handler.post(tick);}
 static void attach(Context context,ExoPlayer player){if(!trackers.containsKey(player))trackers.put(player,new PlaybackTracker(context,player));}
 static void detach(ExoPlayer player){PlaybackTracker tracker=trackers.remove(player);if(tracker!=null){tracker.capture(true);tracker.closed=true;tracker.handler.removeCallbacksAndMessages(null);player.removeListener(tracker);}}
 static String key(MediaItem item){if(item==null)return "";return item.localConfiguration==null?item.mediaId:item.localConfiguration.uri.toString();}
 private boolean live(){MediaItem item=player.getCurrentMediaItem();return player.isCurrentMediaItemLive()||item!=null&&item.mediaMetadata.extras!=null&&item.mediaMetadata.extras.getBoolean("history_live",false);}
 private static String progressKey(MediaItem item){
  String uri=key(item);
  if(uri.isEmpty())return "";
  return Objects.equals(item.mediaMetadata.mediaType,MediaMetadata.MEDIA_TYPE_MUSIC)?"music:"+uri:uri;
 }
 private static boolean historyDisabled(MediaItem item){
  return item!=null&&(item.mediaId.startsWith(CarRadioCatalog.PREFIX)
   ||Objects.equals(item.mediaMetadata.mediaType,MediaMetadata.MEDIA_TYPE_RADIO_STATION)
   ||item.mediaMetadata.extras!=null&&item.mediaMetadata.extras.getBoolean("history_disabled"));
 }
 private void capture(boolean force){
  if(closed)return;
  boolean ended=player.getPlaybackState()==Player.STATE_ENDED;
  boolean playing=player.getPlayWhenReady()&&!ended&&player.getPlaybackState()!=Player.STATE_IDLE;
  if(!progress.capture(playing)||live()||historyDisabled(player.getCurrentMediaItem()))return;
  String key=progressKey(player.getCurrentMediaItem());
  if(key.isEmpty())return;
  long duration=player.getDuration();
  if(duration<=0&&key.equals(lastKey)&&player.getCurrentPosition()>0)duration=lastDuration;
  if(duration<=0){
   if(ended||!playing&&player.getCurrentPosition()>0)PlaybackHistory.checkpoint(context,key,ended?0:player.getCurrentPosition());
   return;
  }
  lastKey=key;
  lastDuration=duration;
  PlaybackHistory.record(context,key,player.getCurrentPosition(),duration,ended,force||!playing);
 }
 @Override public void onEvents(Player source,Player.Events events){capture(!source.getPlayWhenReady()||source.getPlaybackState()==Player.STATE_ENDED);}
 @Override public void onPositionDiscontinuity(Player.PositionInfo old,Player.PositionInfo next,int reason){
  if(SystemClock.elapsedRealtime()<ignoreOldUntil)return;
  String previous=progressKey(old.mediaItem);
  if(reason==Player.DISCONTINUITY_REASON_SEEK&&previous.equals(progressKey(next.mediaItem))){
   if(!live()&&!historyDisabled(next.mediaItem)){
    long duration=player.getDuration();
    if(duration>0)PlaybackHistory.record(context,previous,next.positionMs,duration,false,true);
    else PlaybackHistory.checkpoint(context,previous,next.positionMs);
    progress.seekRequested();
   }
   return;
  }
  if(reason==Player.DISCONTINUITY_REASON_SEEK&&next.positionMs>0&&!live()&&!historyDisabled(next.mediaItem))
   PlaybackHistory.checkpoint(context,progressKey(next.mediaItem),next.positionMs);
  if(!progress.canSavePrevious()||previous.isEmpty()||historyDisabled(old.mediaItem))return;
  if(old.mediaItem.mediaMetadata.extras!=null&&old.mediaItem.mediaMetadata.extras.getBoolean("history_live",false))return;
  long duration=previous.equals(lastKey)?lastDuration:PlaybackHistory.get(context,previous).duration;
  boolean ended=reason==Player.DISCONTINUITY_REASON_AUTO_TRANSITION;
  if(duration>0)PlaybackHistory.record(context,previous,old.positionMs,duration,ended,true);
  else if(ended||old.positionMs>0)PlaybackHistory.checkpoint(context,previous,ended?0:old.positionMs);
 }
 @Override public void onMediaItemTransition(MediaItem item,int reason){
  lastKey="";
  lastDuration=0;
  if(item==null||historyDisabled(item)||live()||player.getCurrentPosition()!=0)return;
  if(reason!=Player.MEDIA_ITEM_TRANSITION_REASON_SEEK&&reason!=Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)return;
  boolean song=Objects.equals(item.mediaMetadata.mediaType,MediaMetadata.MEDIA_TYPE_MUSIC);
  if(song&&!AndroidAutoConnection.projected())return;
  long saved=PlaybackHistory.get(context,progressKey(item)).resume();
  if(saved>0)player.seekTo(saved);
 }
 static void flushAll(){for(PlaybackTracker tracker:new ArrayList<>(trackers.values()))tracker.capture(true);}
 static void detachAll(){for(ExoPlayer player:new ArrayList<>(trackers.keySet()))detach(player);}
 static void resetPlayers(){for(PlaybackTracker tracker:new ArrayList<>(trackers.values())){tracker.handler.removeCallbacksAndMessages(null);tracker.handler.post(tracker.tick);tracker.lastKey="";tracker.lastDuration=0;tracker.ignoreOldUntil=SystemClock.elapsedRealtime()+2000;if(!tracker.live()&&tracker.player.getCurrentMediaItem()!=null)tracker.player.seekTo(0);}}
 private PlaybackTracker(){throw new AssertionError();}
}
