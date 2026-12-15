package dk.stream.android;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.google.android.gms.cast.*;
import com.google.android.gms.cast.framework.CastSession;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;
import java.io.ByteArrayInputStream;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.*;
import java.util.concurrent.Executors;

@androidx.media3.common.util.UnstableApi
final class CastSubtitles {
 private static final long TRACK_ID=699840801L;
 private static final Handler MAIN=new Handler(Looper.getMainLooper());
 private static final java.util.concurrent.Executor WORKER=Executors.newSingleThreadExecutor(task->{
  Thread thread=new Thread(task,"cast-subtitles");thread.setDaemon(true);return thread;
 });
 private static int generation;
 private static LocalCastHttpServer active,pending;

 private CastSubtitles(){}

 static void clear(){
  generation++;
  if(active!=null){active.close();active=null;}
  if(pending!=null){pending.close();pending=null;}
 }

 static void apply(Context context,SrtSubtitles subtitle,int offset){
  Context app=context.getApplicationContext();
  CastSession session=CastPlayback.session(app);
  RemoteMediaClient client=session==null?null:session.getRemoteMediaClient();
  if(client==null||session.getCastDevice()==null||client.getMediaInfo()==null)return;
  String content=client.getMediaInfo().getContentId();
  if(subtitle==null){reload(app,client,null,null,++generation);return;}
  InetAddress receiver=session.getCastDevice().getInetAddress();
  int request=++generation;
  WORKER.execute(()->{
   LocalCastHttpServer server=null;
   try(DatagramSocket route=new DatagramSocket()){
    route.connect(receiver,9);
    server=new LocalCastHttpServer(route.getLocalAddress());
    byte[] vtt=subtitle.webVtt(offset);
    String url=server.addNamed(UUID.randomUUID().toString(),"subtitles.vtt",
     ()->new ByteArrayInputStream(vtt),vtt.length,"text/vtt");
    LocalCastHttpServer prepared=server;
    MAIN.post(()->{
     if(request!=generation||CastPlayback.remote(app)!=client||client.getMediaInfo()==null
       ||!Objects.equals(content,client.getMediaInfo().getContentId())){prepared.close();return;}
     reload(app,client,prepared,url,request);
    });
   }catch(Exception error){
    if(server!=null)server.close();
    MAIN.post(()->{if(request==generation)failure(app);});
   }
  });
 }

 private static void reload(Context context,RemoteMediaClient client,LocalCastHttpServer server,String url,int request){
  MediaInfo current=client.getMediaInfo();
  if(current==null){if(server!=null)server.close();return;}
  List<MediaTrack> tracks=new ArrayList<>();
  if(current.getMediaTracks()!=null)for(MediaTrack track:current.getMediaTracks())
   if(track.getId()!=TRACK_ID)tracks.add(track);
  if(url==null&&current.getMediaTracks()==null)return;
  if(url!=null)tracks.add(new MediaTrack.Builder(TRACK_ID,MediaTrack.TYPE_TEXT)
   .setSubtype(MediaTrack.SUBTYPE_SUBTITLES).setContentType("text/vtt").setContentId(url)
   .setName(context.getString(R.string.subtitle_srt)).build());
  MediaInfo.Builder info=new MediaInfo.Builder(current.getContentId())
   .setContentType(current.getContentType()).setContentUrl(current.getContentUrl())
   .setStreamType(current.getStreamType()).setStreamDuration(current.getStreamDuration())
   .setMetadata(current.getMetadata()).setMediaTracks(tracks).setCustomData(current.getCustomData())
   .setTextTrackStyle(current.getTextTrackStyle());
  if(current.getHlsSegmentFormat()!=null)info.setHlsSegmentFormat(current.getHlsSegmentFormat());
  if(current.getHlsVideoSegmentFormat()!=null)info.setHlsVideoSegmentFormat(current.getHlsVideoSegmentFormat());
  MediaInfo replacement=info.build();
  MediaStatus status=client.getMediaStatus();
  Set<Long> enabled=new LinkedHashSet<>();
  if(status!=null&&status.getActiveTrackIds()!=null)
   for(long id:status.getActiveTrackIds())if(id!=TRACK_ID)enabled.add(id);
  if(url!=null){
   for(MediaTrack track:tracks)if(track.getType()==MediaTrack.TYPE_TEXT)enabled.remove(track.getId());
   enabled.add(TRACK_ID);
  }
  long[] activeTracks=new long[enabled.size()];
  int trackIndex=0;
  for(long id:enabled)activeTracks[trackIndex++]=id;
  long position=Math.max(0,client.getApproximateStreamPosition());
  boolean playing=client.isPlaying()||client.isBuffering();
  MediaLoadRequestData.Builder load=new MediaLoadRequestData.Builder().setMediaInfo(replacement)
   .setAutoplay(playing).setActiveTrackIds(activeTracks);
  if(!client.isLiveStream())load.setCurrentTime(position);
  if(status!=null&&status.getQueueItemCount()>1){
   List<MediaQueueItem> items=new ArrayList<>();
   int start=-1;
   for(MediaQueueItem item:status.getQueueItems()){
    if(item.getMedia()==null)continue;
    if(item.getItemId()==status.getCurrentItemId()){
     start=items.size();
     items.add(new MediaQueueItem.Builder(replacement).setActiveTrackIds(activeTracks).setAutoplay(playing).build());
    }else items.add(new MediaQueueItem.Builder(item).clearItemId().build());
   }
   if(start>=0)load.setQueueData(new MediaQueueData.Builder().setItems(items).setStartIndex(start)
    .setStartTime(position).setRepeatMode(status.getQueueRepeatMode()).build());
  }
  if(pending!=null)pending.close();
  pending=server;
  client.load(load.build()).setResultCallback(result->{
   if(request!=generation){
    if(server!=null&&server!=active&&server!=pending)server.close();
    return;
   }
   pending=null;
   if(result.getStatus().isSuccess()){
    if(active!=null)active.close();
    active=server;
    if(url!=null)client.setActiveMediaTracks(activeTracks);
   }else{
    if(server!=null)server.close();
    failure(context);
   }
  });
 }

 private static void failure(Context context){
  UiText.toast(context,R.string.subtitle_cast_failed,android.widget.Toast.LENGTH_LONG).show();
 }
}
