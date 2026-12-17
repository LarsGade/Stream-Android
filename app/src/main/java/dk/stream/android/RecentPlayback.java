package dk.stream.android;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;

final class RecentPlayback {
 private static final String STORE="recent_audio";
 private static final int LIMIT=3;

 private static final String HOME="home";
 static String homeSnapshot(Context context){
  return context.getSharedPreferences(STORE,0).getString(HOME,"[]");
 }

 static List<LocalMedia> readHome(String snapshot){
  List<LocalMedia> items=new ArrayList<>();
  try{
   JSONArray saved=new JSONArray(snapshot);
   for(int index=0;index<saved.length()&&items.size()<LIMIT;index++){
    var value=saved.getJSONObject(index);
    if(!value.has("file")||value.has("radio")||!value.optString("kind").isEmpty())continue;
    LocalMedia file=LocalMedia.from(value.getJSONObject("file"));
    if(!file.folder&&file.audio())items.add(file);
   }
  }catch(Exception invalid){}
  return items;
 }

 static List<LocalMedia> unfinishedHome(Context context,String snapshot){
  List<LocalMedia> items=readHome(snapshot);
  items.removeIf(file->!file.historyDisabled&&!PlaybackHistory.music(file)&&finished(context,file.uri));
  return items;
 }

 static boolean finished(Context context,String uri){
  PlaybackMark mark=PlaybackHistory.get(context,uri);
  return mark.duration>0&&mark.complete;
 }

 private static org.json.JSONObject homeFile(LocalMedia file)throws org.json.JSONException{
  return new org.json.JSONObject().put("file",file.playbackJson());
 }

 private static void rememberHome(Context context,LocalMedia file)throws org.json.JSONException{
  var updated=new JSONArray().put(homeFile(file));
  for(LocalMedia previous:unfinishedHome(context,homeSnapshot(context)))
   if(updated.length()<LIMIT&&!sameSong(file.uri,previous.uri))updated.put(homeFile(previous));
  context.getSharedPreferences(STORE,0).edit().putString(HOME,updated.toString()).apply();
 }
 static synchronized List<LocalMedia> read(Context context,boolean music){
  List<LocalMedia> entries=new ArrayList<>();
  if(music)SaavnMusic.load(context);
  try{
   JSONArray saved=new JSONArray(context.getSharedPreferences(STORE,0).getString(key(music),"[]"));
   for(int i=0;i<saved.length()&&entries.size()<LIMIT;i++){
    LocalMedia entry=LocalMedia.from(saved.getJSONObject(i));
    if((entry.historyDisabled||PlaybackHistory.music(entry)||!finished(context,entry.uri))&&(!music||entries.stream().noneMatch(previous->sameSong(previous.uri,entry.uri))))entries.add(entry);
   }
  }catch(Exception invalid){}
  return entries;
 }
 static synchronized void remember(Context context,LocalMedia file){
  boolean music=SaavnMusic.is(file.uri);
  try{
   if(!file.folder&&file.audio())rememberHome(context,file);
   if(!music&&!MediaFallback.podcast(file))return;
   JSONArray updated=new JSONArray().put(file.playbackJson());
   for(LocalMedia entry:read(context,music))
    if(updated.length()<LIMIT&&!(music?sameSong(entry.uri,file.uri):entry.uri.equals(file.uri)))updated.put(entry.playbackJson());
   context.getSharedPreferences(STORE,0).edit().putString(key(music),updated.toString()).apply();
   if(music)RadioPlaybackService.refreshCarMusicRecents();
  }catch(Exception invalid){}
 }
 private static boolean sameSong(String firstUri,String secondUri){
  if(firstUri.equals(secondUri))return true;
  if(!SaavnMusic.is(firstUri)||!SaavnMusic.is(secondUri))return false;
  try{
   SaavnSong first=SaavnMusic.peek(SaavnMusic.id(firstUri));
   SaavnSong second=SaavnMusic.peek(SaavnMusic.id(secondUri));
   return first!=null&&second!=null&&!first.artist.isBlank()&&!second.artist.isBlank()
    &&songText(first.artist).equals(songText(second.artist))
    &&songText(first.title).equals(songText(second.title));
  }catch(IllegalArgumentException invalid){return false;}
 }

 private static String songText(String value){
  return java.text.Normalizer.normalize(value,java.text.Normalizer.Form.NFC)
   .trim().replaceAll("(?U)\\s+"," ").toLowerCase(java.util.Locale.ROOT);
 }

 static synchronized List<RadioStation> readRadio(Context context){
  List<RadioStation> stations=new ArrayList<>();
  try{
   JSONArray saved=new JSONArray(context.getSharedPreferences(STORE,0).getString("radio","[]"));
   for(int i=0;i<saved.length()&&stations.size()<LIMIT;i++)
    stations.add(RadioStation.fromJson(saved.getJSONObject(i)));
  }catch(Exception invalid){}
  return stations;
 }
 static synchronized void remember(Context context,RadioStation station){
  try{
   JSONArray updated=new JSONArray().put(station.toJson());
   for(RadioStation previous:readRadio(context))
    if(updated.length()<LIMIT&&!previous.id.equals(station.id))updated.put(previous.toJson());
   context.getSharedPreferences(STORE,0).edit().putString("radio",updated.toString()).apply();
  }catch(Exception invalid){}
 }
 static synchronized List<FavoriteLists.Item> readVideo(Context context,Playlist.Kind kind){
  List<FavoriteLists.Item> videos=new ArrayList<>();
  try{
   JSONArray saved=new JSONArray(context.getSharedPreferences(STORE,0).getString(videoKey(kind),"[]"));
   for(int i=0;i<saved.length()&&videos.size()<LIMIT;i++){
    FavoriteLists.Item item=videoItem(saved.getJSONObject(i),kind);
    if(!finished(context,videoUri(item)))videos.add(item);
   }
  }catch(Exception invalid){}
  return videos;
 }
 private static FavoriteLists.Item videoItem(org.json.JSONObject item,Playlist.Kind kind)throws org.json.JSONException{
  if(item.has("file"))return FavoriteLists.of(LocalMedia.from(item.getJSONObject("file")));
  var channel=new Playlist.Channel(item.getString("name"),item.getString("url"),item.optString("group"),
   kind,null,item.optString("logo"),item.optString("epgId"),item.optString("epgName"));
  return FavoriteLists.of(new Library.Entry(item.optString("source"),channel));
 }
 static synchronized void rememberVideo(Context context,Playlist.Kind kind,FavoriteLists.Item item){
  try{
   if(kind==null)return;
   JSONArray updated=new JSONArray().put(videoJson(item));
   for(FavoriteLists.Item previous:readVideo(context,kind))
    if(updated.length()<LIMIT&&!videoUri(previous).equals(videoUri(item)))updated.put(videoJson(previous));
   context.getSharedPreferences(STORE,0).edit().putString(videoKey(kind),updated.toString()).apply();
  }catch(Exception invalid){}
 }
 private static org.json.JSONObject videoJson(FavoriteLists.Item item)throws org.json.JSONException{
  var value=new org.json.JSONObject();
  if(item.file!=null)return value.put("file",item.file.playbackJson());
  Playlist.Channel channel=item.stream.channel;
  return value.put("source",item.stream.sourceId).put("name",channel.name).put("url",channel.url)
   .put("group",channel.group).put("logo",channel.logoUrl).put("epgId",channel.epgId).put("epgName",channel.epgName);
 }
 private static String videoUri(FavoriteLists.Item item){return item.file!=null?item.file.uri:item.stream.channel.url;}
 private static String videoKey(Playlist.Kind kind){return "video_"+kind.name();}
 static synchronized void rememberFileQueue(Context context,LocalMedia selected,List<LocalMedia> queue){
  if(selected.image())return;
  try{
   String scope=fileScope(selected);
   JSONArray saved=new JSONArray();
   for(LocalMedia file:queue)
    if(!file.folder&&!file.image()&&(scope.equals("files")||file.audio()))saved.put(file.playbackJson());
   rememberQueue(context,scope,selected.uri,saved);
  }catch(Exception ignored){}
 }

 static List<LocalMedia> audioQueue(Context context,LocalMedia selected,boolean music){
  return fileQueue(context,selected,key(music));
 }

 static List<LocalMedia> fileQueue(Context context,LocalMedia selected){
  return fileQueue(context,selected,fileScope(selected));
 }

 private static String fileScope(LocalMedia file){
  if(SaavnMusic.is(file.uri))return key(true);
  if(file.audio()&&MediaFallback.podcast(file))return key(false);
  return "files";
 }

 private static synchronized List<LocalMedia> fileQueue(Context context,LocalMedia selected,String scope){
  List<LocalMedia> queue=new ArrayList<>();
  JSONArray saved=findQueue(context,scope,selected.uri);
  if(saved!=null)try{
   for(int i=0;i<saved.length();i++)queue.add(LocalMedia.from(saved.getJSONObject(i)));
  }catch(Exception invalid){queue.clear();}
  return queue.stream().anyMatch(file->file.uri.equals(selected.uri))?queue:java.util.Collections.singletonList(selected);
 }

 static synchronized void rememberVideoQueue(Context context,Playlist.Kind kind,FavoriteLists.Item selected,List<FavoriteLists.Item> queue){
  try{
   JSONArray saved=new JSONArray();
   for(FavoriteLists.Item item:queue)saved.put(videoJson(item));
   rememberQueue(context,videoKey(kind),videoUri(selected),saved);
  }catch(Exception ignored){}
 }

 static synchronized List<FavoriteLists.Item> videoQueue(Context context,Playlist.Kind kind,FavoriteLists.Item selected){
  List<FavoriteLists.Item> queue=new ArrayList<>();
  JSONArray saved=findQueue(context,videoKey(kind),videoUri(selected));
  if(saved!=null)try{
   for(int i=0;i<saved.length();i++)queue.add(videoItem(saved.getJSONObject(i),kind));
  }catch(Exception invalid){queue.clear();}
  return queue.stream().anyMatch(item->videoUri(item).equals(videoUri(selected)))?queue:java.util.Collections.singletonList(selected);
 }

 private static void rememberQueue(Context context,String scope,String selected,JSONArray queue)throws Exception{
  if(queue.length()==0)return;
  var preferences=context.getSharedPreferences(STORE,0);
  String key="queue_"+scope;
  JSONArray previous=new JSONArray(preferences.getString(key,"[]"));
  JSONArray updated=new JSONArray().put(new org.json.JSONObject().put("selected",selected).put("items",queue));
  for(int i=0;i<previous.length()&&updated.length()<LIMIT;i++){
   var record=previous.getJSONObject(i);
   if(!selected.equals(record.getString("selected")))updated.put(record);
  }
  preferences.edit().putString(key,updated.toString()).apply();
 }

 private static JSONArray findQueue(Context context,String scope,String selected){
  try{
   JSONArray saved=new JSONArray(context.getSharedPreferences(STORE,0).getString("queue_"+scope,"[]"));
   for(int i=0;i<saved.length();i++){
    var record=saved.getJSONObject(i);
    if(selected.equals(record.getString("selected")))return record.getJSONArray("items");
   }
  }catch(Exception ignored){}
  return null;
 }

 static synchronized void removeAudio(Context context,boolean music,String uri){
  if(music)SaavnMusic.load(context);
  remove(context,key(music),uri,false);
  if(music)RadioPlaybackService.refreshCarMusicRecents();
 }

 static synchronized void removeVideo(Context context,Playlist.Kind kind,FavoriteLists.Item item){
  remove(context,videoKey(kind),videoUri(item),true);
 }

 private static void remove(Context context,String scope,String uri,boolean video){
  var preferences=context.getSharedPreferences(STORE,0);
  String queueKey="queue_"+scope;
  try{
   JSONArray saved=new JSONArray(preferences.getString(scope,"[]"));
   JSONArray remaining=new JSONArray();
   java.util.Set<String> removed=new java.util.HashSet<>();
   for(int i=0;i<saved.length();i++){
    var entry=saved.getJSONObject(i);
    String entryUri=video?(entry.has("file")?entry.getJSONObject("file").getString("uri"):entry.getString("url")):entry.getString("uri");
    if(scope.equals(key(true))?sameSong(uri,entryUri):uri.equals(entryUri))removed.add(entryUri);
    else remaining.put(entry);
   }
   if(remaining.length()==saved.length())return;
   var editor=preferences.edit().putString(scope,remaining.toString());
   JSONArray queues=new JSONArray(preferences.getString(queueKey,"[]"));
   JSONArray remainingQueues=new JSONArray();
   for(int i=0;i<queues.length();i++){
    var record=queues.getJSONObject(i);
    if(!removed.contains(record.getString("selected")))remainingQueues.put(record);
   }
   editor.putString(queueKey,remainingQueues.toString()).apply();
  }catch(org.json.JSONException invalid){}
 }

 static void addRemoveAction(android.widget.PopupMenu menu,Runnable remove){
  menu.getMenu().add(0,0,MediaMenuOrder.REMOVE_RECENT,R.string.remove_from_recents).setOnMenuItemClickListener(item->{
   remove.run();
   return true;
  });
 }

 static void validateBackup(String key,String json)throws Exception{
  if(HOME.equals(key)){
   var values=new JSONArray(json);
   if(values.length()>LIMIT)throw new org.json.JSONException("Too many recent entries");
   for(int i=0;i<values.length();i++){
    var value=values.getJSONObject(i);
    String kind=value.optString("kind");
    if(value.has("radio"))RadioStation.fromJson(value.getJSONObject("radio"));
    else if(value.has("file")){
     LocalMedia.from(value.getJSONObject("file"));
     if(!kind.isEmpty())Playlist.Kind.valueOf(kind);
    }else videoItem(value,Playlist.Kind.valueOf(kind));
   }
   return;
  }
  boolean queued=key.startsWith("queue_");
  String scope=queued?key.substring(6):key;
  Playlist.Kind kind=null;
  if(scope.startsWith("video_"))kind=Playlist.Kind.valueOf(scope.substring(6));
  else if(!(queued&&scope.equals("files"))&&!scope.equals("music")&&!scope.equals("podcast")&&(!scope.equals("radio")||queued))
   throw new org.json.JSONException("Unknown recent playback list");
  JSONArray values=new JSONArray(json);
  if(values.length()>LIMIT)throw new org.json.JSONException("Too many recent entries");
  for(int i=0;i<values.length();i++){
   var value=values.getJSONObject(i);
   JSONArray items=queued?value.getJSONArray("items"):new JSONArray().put(value);
   if(queued&&value.getString("selected").isEmpty())throw new org.json.JSONException("Missing queue selection");
   for(int j=0;j<items.length();j++){
    var item=items.getJSONObject(j);
    if(scope.equals("radio"))RadioStation.fromJson(item);
    else if(kind!=null)videoItem(item,kind);
    else LocalMedia.from(item);
   }
  }
 }
 static synchronized void clear(Context context){
  context.getSharedPreferences(STORE,0).edit().clear().apply();
  RadioPlaybackService.refreshCarMusicRecents();
 }
 private static String key(boolean music){return music?"music":"podcast";}
 private RecentPlayback(){}
}
