package dk.stream.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import androidx.media3.common.Player;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** A selection left in the app's playback bar when its task was closed. */
@androidx.media3.common.util.UnstableApi
final class ParkedPlayback {
 private static final String KEY="selection";
 private static String cachedValue;
 private static ParkedPlayback cachedSelection;
 final RadioStation radio;
 final LocalMedia file;
 final Playlist.Channel video;
 final long position,duration;

 private ParkedPlayback(RadioStation radio,LocalMedia file,Playlist.Channel video,long position,long duration){
  this.radio=radio;this.file=file;this.video=video;
  this.position=PlaybackHistory.music(file)||file!=null&&file.historyDisabled?0:Math.max(0,position);
  this.duration=Math.max(0,duration);
 }

 static void capture(Context context,Playlist.Channel video,Player videoPlayer){
  ParkedPlayback saved=null;
  if(CastPlayback.hasMedia(context)&&!CastPlayback.image(context)){
   var remote=CastPlayback.remote(context);
   RadioStation station=CastPlayback.radioStation(context);
   FavoriteLists.Item item=CastPlayback.downloadItem(context);
   Playlist.Channel channel=CastPlayback.playingChannel();
   if(station!=null)saved=new ParkedPlayback(station,null,null,0,0);
   else if(item!=null&&item.file!=null)saved=new ParkedPlayback(null,item.file,null,remote.getApproximateStreamPosition(),remote.getStreamDuration());
   else if(channel!=null)saved=new ParkedPlayback(null,null,channel,remote.isLiveStream()?0:remote.getApproximateStreamPosition(),remote.isLiveStream()?0:remote.getStreamDuration());
  }
  if(saved==null&&LocalAudioService.current()!=null)saved=file(LocalAudioService.current(),LocalAudioService.player());
  if(saved==null&&RadioPlaybackService.selectedFile()!=null)saved=file(RadioPlaybackService.selectedFile(),RadioPlaybackService.audioPlayer());
  if(saved==null&&RadioPlaybackService.selectedStation()!=null)saved=new ParkedPlayback(RadioPlaybackService.selectedStation(),null,null,0,0);
  if(saved==null&&video!=null&&resumable(videoPlayer)){
   saved=new ParkedPlayback(null,null,video,video.kind==Playlist.Kind.TV?0:videoPlayer.getCurrentPosition(),video.kind==Playlist.Kind.TV?0:videoPlayer.getDuration());
  }
  if(saved!=null)saved.store(context,true);
 }

 private void store(Context context,boolean closing){
  try{
   String data=json(false).toString();
   SharedPreferences prefs=preferences(context);
   if(!closing&&data.equals(prefs.getString(KEY,null)))return;
   var edit=prefs.edit().putString(KEY,data);
   if(closing)edit.commit();else edit.apply();
  }catch(Exception failure){
   android.util.Log.w("StreamPlayback","Cannot save playback card",failure);
  }
 }

 static void selectRadio(Context context,RadioStation station){
  new ParkedPlayback(station,null,null,0,0).store(context,false);
 }

 static void selectFile(Context context,LocalMedia file,long position){
  if(!file.image()&&!file.folder)new ParkedPlayback(null,file,null,position,0).store(context,false);
 }

 static void selectVideo(Context context,Playlist.Channel channel,long position){
  new ParkedPlayback(null,null,channel,channel.kind==Playlist.Kind.TV?0:position,0).store(context,false);
 }

 static boolean matchesFile(Context context,String uri){
  ParkedPlayback saved=read(context);
  return saved!=null&&saved.file!=null&&saved.file.uri.equals(uri);
 }

 private static ParkedPlayback file(LocalMedia file,Player player){
  return resumable(player)?new ParkedPlayback(null,file,null,player.isCurrentMediaItemLive()?0:player.getCurrentPosition(),player.getDuration()):null;
 }

 private static boolean resumable(Player player){
  return player!=null&&player.getCurrentMediaItem()!=null&&player.getPlaybackState()!=Player.STATE_ENDED;
 }

 private JSONObject json(boolean portable)throws Exception{
  JSONObject result=new JSONObject().put("position",position).put("duration",duration);
  if(radio!=null)result.put("radio",radio.toJson());
  else if(file!=null)result.put("file",file.playbackJson());
  else{
   JSONObject channel=new JSONObject().put("name",video.name).put("url",video.url)
    .put("kind",video.kind.name()).put("logo",video.logoUrl).put("epgId",video.epgId).put("epgName",video.epgName);
   if(portable)result.put("video",channel);
   else{
    byte[] encrypted=LibraryCrypto.encrypt(channel.toString().getBytes(StandardCharsets.UTF_8),LibraryStore.key());
    result.put("video",Base64.encodeToString(encrypted,Base64.NO_WRAP));
   }
  }
  return result;
 }

 static synchronized ParkedPlayback read(Context context){
  String value=preferences(context).getString(KEY,null);
  if(!java.util.Objects.equals(cachedValue,value)){
   cachedValue=value;
   cachedSelection=value==null?null:decode(value);
  }
  return cachedSelection;
 }

 ParkedPlayback withSavedTimeline(Context context){
  if(duration>0||radio!=null||video!=null&&video.kind==Playlist.Kind.TV)return this;
  String key=file==null?video.url:file.uri;
  PlaybackMark mark=file!=null&&(file.historyDisabled||PlaybackHistory.music(file))?null:PlaybackHistory.get(context,key);
  long savedDuration=mark!=null&&mark.duration>0?mark.duration:file==null?0:file.durationMs;
  if(savedDuration<=0)return this;
  long savedPosition=position>0?position:mark==null?0:mark.resume();
  return new ParkedPlayback(radio,file,video,Math.min(savedPosition,savedDuration),savedDuration);
 }

 static String portable(Context context)throws Exception{
  ParkedPlayback saved=read(context);
  return saved==null?null:saved.json(true).toString();
 }

 static ParkedPlayback fromPortable(String value)throws Exception{return decode(new JSONObject(value),true);}
 String forDevice()throws Exception{return json(false).toString();}

 private static ParkedPlayback decode(String value){
  try{return decode(new JSONObject(value),false);}
  catch(Exception invalid){return null;}
 }

 private static ParkedPlayback decode(JSONObject data,boolean portable)throws Exception{
  long position=data.optLong("position"),duration=data.optLong("duration");
  if(data.has("radio"))return new ParkedPlayback(RadioStation.fromJson(data.getJSONObject("radio")),null,null,0,0);
  if(data.has("file")){
   LocalMedia file=LocalMedia.from(data.getJSONObject("file"));
   return LocalMedia.retiredReference(file.uri)?null:new ParkedPlayback(null,file,null,position,duration);
  }
  JSONObject video;
  if(portable)video=data.getJSONObject("video");
  else{
   byte[] encrypted=Base64.decode(data.getString("video"),Base64.NO_WRAP);
   video=new JSONObject(new String(LibraryCrypto.decrypt(encrypted,LibraryStore.key()),StandardCharsets.UTF_8));
  }
  Playlist.Channel channel=new Playlist.Channel(video.getString("name"),video.getString("url"),"",
   Playlist.Kind.valueOf(video.getString("kind")),null,video.optString("logo"),video.optString("epgId"),video.optString("epgName"));
  return new ParkedPlayback(null,null,channel,position,duration);
 }

 static void clearIfSelected(Context context,String key){
  ParkedPlayback saved=read(context);
  if(saved==null)return;
  String selected=saved.file!=null?saved.file.uri:saved.radio!=null?saved.radio.id:saved.video.url;
  if(selected.equals(key))clear(context);
 }

 static void clear(Context context){
  SharedPreferences prefs=preferences(context);
  if(prefs.contains(KEY))prefs.edit().remove(KEY).apply();
 }

 private static SharedPreferences preferences(Context context){return context.getSharedPreferences("parked_playback",0);}
}
