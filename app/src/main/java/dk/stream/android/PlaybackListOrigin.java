package dk.stream.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@androidx.media3.common.util.UnstableApi
final class PlaybackListOrigin {
 static final String EXTRA="dk.stream.android.playbackList";
 interface Location {Class<? extends Activity> screen();}
 record MainList(String page,boolean favorites,String query,List<LocalMedia> localFolders,
  List<okhttp3.HttpUrl> cloudFolders,LocalFilesPanel.StreamingLocation streaming,int country,int tvList) implements Location {
  public Class<? extends Activity> screen(){return MainActivity.class;}
 }
 record PodcastList(boolean favorites,String query,List<LocalMedia> folders) implements Location {
  public Class<? extends Activity> screen(){return DrPodcastsActivity.class;}
 }
 private static final Map<String,Location> locations=new LinkedHashMap<>();
 static void remember(String key,Location location){
  if(key==null||key.isEmpty()||location==null)return;
  locations.remove(key);
  locations.put(key,location);
  if(locations.size()>512)locations.remove(locations.keySet().iterator().next());
 }
 static Location location(String key){return locations.get(key);}

 static boolean openParked(Context context,ParkedPlayback saved){
  if(saved.radio!=null){
   String key=saved.radio.url;
   if(location(key)==null)remember(key,new MainList("Radio",true,"",List.of(),List.of(),null,-1,0));
   return open(context,key);
  }
  return open(context,saved.file!=null?saved.file.uri:saved.video.url);
 }

 static String activeKey(Context context){
  if(CastPlayback.hasMedia(context)){
   RadioStation radio=CastPlayback.radioStation(context);
   return radio==null?CastPlayback.historyKey(context):radio.url;
  }
  LocalMedia file=LocalAudioService.current();
  if(file==null)file=RadioPlaybackService.selectedFile();
  if(file!=null)return file.uri;
  RadioStation radio=RadioPlaybackService.selectedStation();
  return radio==null?"":radio.url;
 }

 static boolean open(Context context,String key){
  if(key==null||key.isEmpty())return false;
  if(SaavnMusic.is(key)){
   context.startActivity(new Intent(context,MusicActivity.class).putExtra("albumSong",key));
   return true;
  }
  Location location=location(key);
  if(location==null&&OnlinePodcast.episode(key)){
   context.startActivity(new Intent(context,DrPodcastsActivity.class).putExtra(DrPodcastsActivity.OPEN_EPISODE,key));
   if(context instanceof AudioPlayerActivity activity)activity.finish();
   return true;
  }
  if(location==null){
   RadioStation radio=CastPlayback.hasMedia(context)?CastPlayback.radioStation(context):RadioPlaybackService.selectedStation();
   if(radio!=null&&radio.url.equals(key)){
    location=new MainList("Radio",true,"",List.of(),List.of(),null,-1,0);
    remember(key,location);
   }
  }
  if(location==null)return false;
  if(context instanceof MainActivity main&&location instanceof MainList page){main.showPlaybackList(page);return true;}
  context.startActivity(new Intent(context,location.screen()).putExtra(EXTRA,key)
   .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
  if(context instanceof AudioPlayerActivity activity)activity.finish();
  return true;
 }

 private PlaybackListOrigin(){}
}
