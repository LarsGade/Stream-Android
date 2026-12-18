package dk.stream.android;

import android.content.Context;
import android.net.Uri;
import android.util.AtomicFile;
import androidx.media3.common.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.json.*;

/** Audio documents and folders, shared by the car browser and artwork provider. */
@androidx.media3.common.util.UnstableApi
final class CarAudioCatalog {
 static final String PODCAST="car-podcast",MUSIC="car-music",FILE="car-audio:",FOLDER="car-folder:";
 private static final int CAR_FOLDER_ROWS=40;
 private static final String PODCAST_FAVORITE_FOLDER="car-folder:podcast-favorites:";
 private static final String MUSIC_ARTISTS="car-folder:music-artists:",MUSIC_ALBUMS="car-folder:music-albums:";
 private static final Map<String,LocalMedia> known=new ConcurrentHashMap<>();private static boolean loaded;private static final Map<String,List<LocalMedia>> queues=new ConcurrentHashMap<>();
 private final Context context;private final LibraryPersistence store;
 CarAudioCatalog(Context context,LibraryPersistence store){this.context=context.getApplicationContext();this.store=store;}
 static String id(LocalMedia file){return (file.folder?FOLDER:FILE)+UUID.nameUUIDFromBytes(file.uri.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
 static LocalMedia child(LocalMedia folder,LocalMedia file){return new LocalMedia(file.uri,folder.name+" / "+file.name,file.mime,file.folder,file.artwork,file.podcast,file.publicationDate,file.durationMs);}
 static boolean hasFavorites(Library library,String list){for(FavoriteLists.Item item:FavoriteLists.items(library,list))if(item.radio!=null||item.file!=null&&accepts(item.file))return true;return false;}
 static boolean accepts(LocalMedia file){return file.folder||file.audio();}
 private static synchronized void load(Context context){if(loaded)return;try(InputStream input=new AtomicFile(new File(context.getFilesDir(),"car_audio_index.json")).openRead();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){byte[] buffer=new byte[8192];int count;while((count=input.read(buffer))!=-1){if(bytes.size()+count>32*1024*1024)throw new IOException();bytes.write(buffer,0,count);}JSONArray array=new JSONArray(bytes.toString("UTF-8"));for(int i=0;i<array.length();i++){LocalMedia file=LocalMedia.from(array.getJSONObject(i));if(accepts(file))known.put(id(file),file);}}catch(Exception ignored){}loaded=true;}
 private static synchronized void save(Context context){AtomicFile index=new AtomicFile(new File(context.getFilesDir(),"car_audio_index.json"));FileOutputStream output=null;try{JSONArray array=new JSONArray();for(LocalMedia file:known.values())array.put(file.json());byte[] bytes=array.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);if(bytes.length>32*1024*1024)return;output=index.startWrite();output.write(bytes);index.finishWrite(output);}catch(Exception failure){if(output!=null)index.failWrite(output);}}
 static void register(Context context,LocalMedia file){if(!accepts(file)||file.folder)throw new IllegalArgumentException("Not audio");load(context);known.put(id(file),file);save(context);}
 static LocalMedia resolve(Context context,String id){load(context);LocalMedia file=known.get(id.startsWith(PODCAST_FAVORITE_FOLDER)?FOLDER+id.substring(PODCAST_FAVORITE_FOLDER.length()):baseId(id));if(file==null)throw new IllegalArgumentException("Lydfilen findes ikke længere. Åbn dens mappe igen.");return file;}
 List<MediaItem> children(String parent)throws Exception{
  FolderRange range=FolderRange.parse(parent);
  if(range!=null)parent=range.parent;
  load(context);
  Library library=store.load();
  List<LocalMedia> files=new ArrayList<>();
  boolean podcastFolder=false;
  boolean podcastFavorites=PODCAST.equals(parent)||parent.startsWith(PODCAST_FAVORITE_FOLDER);
  if(parent.startsWith(MUSIC_ARTISTS)||parent.startsWith(MUSIC_ALBUMS))return musicFolder(parent,library);
  if((PODCAST+"-all").equals(parent))files.addAll(podcastSources(library));
  else if((MUSIC+"-all").equals(parent))return library.showListRecents?recentMusic():Collections.emptyList();
  else if(PODCAST.equals(parent)||MUSIC.equals(parent)||AndroidAutoPages.FAVORITES.equals(parent)){
   for(FavoriteLists.Item item:FavoriteLists.items(library,AndroidAutoPages.FAVORITES.equals(parent)?"Radio":MUSIC.equals(parent)?"Musik":"Podcast"))
    if(item.file!=null&&accepts(item.file))files.add(item.file);
  }else{
   LocalMedia folder=resolve(context,parent);
   podcastFolder=folder.podcast||OnlinePodcast.collection(folder.uri);
   if(!folder.folder)throw new IllegalArgumentException("Not a folder");
   if(RssPodcasts.collection(folder.uri))files.addAll(RssPodcasts.load(RssPodcasts.feedUrl(folder.uri)).episodes());
   else if(DrLydCatalog.isSeries(folder.uri))files.addAll(new DrLydCatalog(DrLydCatalog.client(),library.podcastApiUrl).episodes(folder));
   else if(ArchiveAudio.isCollection(folder.uri))files.addAll(new ArchiveAudio(ArchiveAudio.client(),library.archiveApiUrl).episodes(folder));
   else if(PcloudDocument.is(folder.uri)){
    if(library.pcloud==null)throw new IOException("Log på Pcloud igen.");
    WebDavClient cloud=new WebDavClient(library.pcloud);
    try{
     for(WebDavClient.Entry entry:cloud.listAll(PcloudDocument.url(library.pcloud,folder.uri)))if(accepts(entry.media(library.pcloud)))files.add(child(folder,entry.media(library.pcloud)));
    }finally{cloud.cancel();}
   }else for(LocalMedia file:LocalMedia.children(context,folder))if(accepts(file))files.add(child(folder,file));
   if(!OnlinePodcast.collection(folder.uri))files.sort(NaturalNameOrder.MEDIA);
  }
  if(podcastFavorites||(PODCAST+"-all").equals(parent)||podcastFolder){
   for(int i=0;i<files.size();i++)files.set(i,files.get(i).asPodcast());
  }
  if(podcastFavorites)files.removeIf(file->library.podcastFavoriteExclusions.contains(file.uri));
  List<MediaItem> items=index(files,podcastFavorites,parent.startsWith(FOLDER)||podcastFavorites?parent:null);
  if(!parent.startsWith(FOLDER))return items;
  if(range==null)range=new FolderRange(parent,0,items.size());
  int end=Math.min(range.end,items.size());
  if(range.start>=end)return Collections.emptyList();
  if(end-range.start<=CAR_FOLDER_ROWS)return items.subList(range.start,end);
  long span=CAR_FOLDER_ROWS;
  while(span*CAR_FOLDER_ROWS<end-range.start)span*=CAR_FOLDER_ROWS;
  List<MediaItem> ranges=new ArrayList<>();
  for(long start=range.start;start<end;start+=span)
   ranges.add(new FolderRange(parent,(int)start,(int)Math.min(start+span,end)).item());
  return ranges;
 }

 private record FolderRange(String parent,int start,int end){
  static FolderRange parse(String id){
   int separator=id.indexOf('~');
   if(!id.startsWith(FOLDER)||separator<0)return null;
   String[] fields=id.substring(separator+1).split("~",-1);
   if(fields.length!=2)throw new IllegalArgumentException("Invalid folder range");
   int start=Integer.parseInt(fields[0]),end=Integer.parseInt(fields[1]);
   if(start<0||end<=start)throw new IllegalArgumentException("Invalid folder range");
   return new FolderRange(id.substring(0,separator),start,end);
  }

  MediaItem item(){
   String id=parent+"~"+start+"~"+end;
   return CarRadioCatalog.folder(id,(start+1)+"–"+end);
  }
 }

 private List<MediaItem> recentMusic(){
  List<LocalMedia> recent=RecentPlayback.read(context,true);
  List<MediaItem> items=index(recent,false,"recent-music");
  for(int i=0;i<items.size();i++){
   LocalMedia file=recent.get(i);
   queues.put(items.get(i).mediaId,RecentPlayback.audioQueue(context,file,true));
  }
  return items;
 }

 private List<SaavnSong> musicSongs(Library library,boolean favorites){
  List<SaavnSong> songs=new ArrayList<>(SaavnMusic.cached(context));
  if(favorites)songs.removeIf(song->!FavoriteLists.isInList(library,FavoriteLists.of(SaavnMusic.media(song)),"Musik"));
  return songs;
 }

 MediaItem browseItem(String id)throws Exception{
  FolderRange range=FolderRange.parse(id);
  if(range!=null)return range.item();
  if(id.startsWith(MUSIC_ARTISTS)||id.startsWith(MUSIC_ALBUMS)){
   int separator=id.lastIndexOf(':');
   String root=id.substring(0,separator);
   if(root.startsWith(MUSIC_ARTISTS)||root.startsWith(MUSIC_ALBUMS)){
    for(MediaItem item:musicFolder(root,store.load()))if(item.mediaId.equals(id))return item;
    throw new IllegalArgumentException("Unknown music folder");
   }
   return CarRadioCatalog.folder(id,id.startsWith(MUSIC_ARTISTS)?"Kunstnere":"Album");
  }
  return item(context,resolve(context,id),false).buildUpon().setMediaId(id).build();
 }

 private List<MediaItem> musicFolder(String parent,Library library){
  boolean artists=parent.startsWith(MUSIC_ARTISTS);
  String prefix=artists?MUSIC_ARTISTS:MUSIC_ALBUMS;
  String scope=parent.substring(prefix.length());
  int separator=scope.indexOf(':');
  boolean favorites=(separator<0?scope:scope.substring(0,separator)).equals("favorites");
  List<SaavnSong> songs=musicSongs(library,favorites);
  Map<String,List<LocalMedia>> groups=new LinkedHashMap<>();
  Map<String,String> titles=new HashMap<>();
  for(SaavnSong song:songs){
   String title=artists?song.artist:song.album;
   if(title.isBlank())continue;
   String catalogId=artists?song.artistId:song.albumId;
   String identity=catalogId.isEmpty()?(artists?title:song.artist+"\n"+title):catalogId;
   groups.computeIfAbsent(identity,key->new ArrayList<>()).add(SaavnMusic.media(song));
   titles.putIfAbsent(identity,title);
  }
  List<MediaItem> folders=new ArrayList<>();
  String root=prefix+(favorites?"favorites":"all");
  for(var group:groups.entrySet()){
   String key=root+":"+UUID.nameUUIDFromBytes(group.getKey().getBytes(java.nio.charset.StandardCharsets.UTF_8));
   if(parent.equals(key))return index(group.getValue(),false,parent);
   folders.add(CarRadioCatalog.folder(key,titles.get(group.getKey())));
  }
  folders.sort((first,second)->NaturalNameOrder.compare(first.mediaMetadata.title.toString(),second.mediaMetadata.title.toString()));
  return parent.equals(root)?folders:Collections.emptyList();
 }

 private List<MediaItem> index(List<LocalMedia> files){return index(files,false,null);}
 private List<MediaItem> index(List<LocalMedia> files,boolean podcastFavorites,String scope){
  List<LocalMedia> queue=new ArrayList<>();
  for(LocalMedia file:files)if(!file.folder)queue.add(file);
  String suffix=scope==null?"":"@"+UUID.nameUUIDFromBytes(scope.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  for(LocalMedia file:queue)queues.put(id(file)+suffix,queue);
  List<MediaItem> result=new ArrayList<>();
  for(LocalMedia file:files){
   known.put(id(file),file);
   MediaItem media=item(context,file,false);
   if(!file.folder&&!suffix.isEmpty())media=media.buildUpon().setMediaId(id(file)+suffix).build();
   if(file.folder&&podcastFavorites)media=media.buildUpon().setMediaId(PODCAST_FAVORITE_FOLDER+id(file).substring(FOLDER.length())).build();
   result.add(media);
  }
  save(context);
  return result;
 }
 private List<LocalMedia> podcastSources(Library library){
  Map<String,LocalMedia> files=new LinkedHashMap<>();
  try{
   var catalog=new DrLydCatalog(DrLydCatalog.client(),library.podcastApiUrl);
   for(DrLydCatalog.Series series:catalog.currentSeries(ignored->{})){
    LocalMedia file=DrLydCatalog.seriesReference(series);
    files.put(file.uri,file);
   }
  }catch(Exception unavailable){}
  for(LocalMedia file:library.mediaSources.getOrDefault("Podcast",Collections.emptyList()))
   if(accepts(file)&&(!PcloudDocument.is(file.uri)||LocalMediaPage.cloudAvailable(library.pcloud,file)))files.putIfAbsent(file.uri,file);
  for(FavoriteLists.Item favorite:FavoriteLists.items(library,"Podcast"))
   if(favorite.file!=null&&accepts(favorite.file))files.putIfAbsent(favorite.file.uri,favorite.file);
  List<LocalMedia> result=new ArrayList<>(files.values());
  result.sort(NaturalNameOrder.MEDIA);
  return result;
 }

 List<MediaItem> searchMusic(Library library,String query)throws IOException{
  load(context);
  var api=new OpenSpotSaavnApi(library.openSpotApiUrl,library.openSpotProxyUrl);
  var page=api.searchMusic(SearchQuery.term(query),0);
  SaavnMusic.remember(context,page.songs);
  List<LocalMedia> matches=new ArrayList<>();
  for(SaavnSong song:page.songs)
   if(!SearchQuery.exact(query)||SearchQuery.matches(song.title,query))matches.add(SaavnMusic.media(song));
  return index(matches);
 }
 List<MediaItem> searchPodcasts(Library library,String query){
  load(context);
  List<LocalMedia> matches=new ArrayList<>(podcastSources(library));
  try{
   matches.addAll(new ArchiveAudio(ArchiveAudio.client(),library.archiveApiUrl).search(query,1).collections);
  }catch(Exception unavailable){}
  Map<String,LocalMedia> unique=new LinkedHashMap<>();
  for(LocalMedia file:matches)
   if(SearchQuery.matches(file.displayName(),query))unique.putIfAbsent(file.uri,file.folder?file.asPodcast():file);
  return index(new ArrayList<>(unique.values()));
 }
 List<MediaItem> search(String query)throws Exception{load(context);Library library=store.load();for(String list:new String[]{"Radio","Podcast","Musik"})for(FavoriteLists.Item favorite:FavoriteLists.items(library,list))if(favorite.file!=null&&accepts(favorite.file))known.put(id(favorite.file),favorite.file);String key=LocalChannelLogos.key(query.trim());List<LocalMedia> matches=new ArrayList<>();for(LocalMedia file:known.values())if(!file.folder&&(SearchQuery.exact(query.trim())?SearchQuery.matches(file.displayName(),query.trim()):LocalChannelLogos.key(file.displayName()).contains(key)))matches.add(file);Collections.sort(matches,NaturalNameOrder.MEDIA);List<MediaItem> result=new ArrayList<>();for(LocalMedia file:matches)result.add(item(context,file,false));save(context);return result;}
 private static String baseId(String id){
  int suffix=id.indexOf('@');
  return suffix<0?id:id.substring(0,suffix);
 }
 static MediaItem playable(Context context,String id){
  return item(context,resolve(context,id),true).buildUpon().setMediaId(id).build();
 }
 List<MediaItem> resumeQueue(LocalMedia selected){
  List<LocalMedia> files=RecentPlayback.fileQueue(context,selected);
  LocalQueue queue=new LocalQueue(files.stream().filter(file->file.audio()&&!file.folder).collect(java.util.stream.Collectors.toList()),selected);
  List<MediaItem> items=index(queue.entries,false,"resume:"+selected.uri);
  return queue(items.get(queue.start).mediaId);
 }

 List<MediaItem> queue(String id){
  List<LocalMedia> files=queues.get(id);
  if(files==null)return Collections.singletonList(playable(context,id));
  List<MediaItem> result=new ArrayList<>();
  String suffix=id.substring(baseId(id).length());
  for(LocalMedia file:files)result.add(item(context,file,true).buildUpon().setMediaId(id(file)+suffix).build());
  return result;
 }
 static MediaItem item(Context context,LocalMedia file,boolean playable){if(!accepts(file)||playable&&file.folder)throw new IllegalArgumentException("Not an audio file");android.os.Bundle extras=new android.os.Bundle();try{extras.putString("car_file",file.playbackJson().toString());}catch(JSONException impossible){throw new IllegalArgumentException(impossible);}extras.putBoolean("history_live",false);extras.putBoolean("history_disabled",file.historyDisabled);
  String title=file.displayFileName();
  boolean podcast=MediaFallback.podcast(file);
  MediaMetadata.Builder metadata=file.folder?AndroidAutoPages.folderMetadata(title,extras)
   :PlaybackText.metadata(title).setIsBrowsable(false).setIsPlayable(true)
    .setMediaType(podcast?MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE:MediaMetadata.MEDIA_TYPE_MUSIC).setExtras(extras);
  metadata.setArtworkUri(CarArtworkProvider.audio(id(file)));
  if(!file.folder){
   String secondary=podcast?PodcastTitles.series(file):null;
   if(SaavnMusic.is(file.uri)){
    SaavnMusic.load(context);
    SaavnSong song=SaavnMusic.peek(SaavnMusic.id(file.uri));
    if(song!=null){
     title=song.title;
     secondary=song.artist;
    }
   }
   PlaybackText.audioMetadata(metadata,title,secondary);
  }
  String cover=ArchiveAudio.knownCover(file);
  if(file.folder&&(file.podcast||OnlinePodcast.collection(file.uri)))
   metadata.setArtworkUri(CarArtworkProvider.podcastFolder(id(file),PodcastFolderCovers.generation(context)));
  else if(!cover.isEmpty())metadata.setArtworkUri(android.net.Uri.parse(cover));
  if(playable)metadata.setArtworkData(PlaybackArtwork.audioPlaceholder(file),MediaMetadata.PICTURE_TYPE_FRONT_COVER);
  MediaItem.Builder result=new MediaItem.Builder().setMediaId(id(file)).setMediaMetadata(metadata.build());if(playable)result.setUri(file.uri).setMimeType(CastPlayback.mime(file));return result.build();
 }
 static LocalMedia file(MediaItem item){try{return item!=null&&item.mediaMetadata.extras!=null&&item.mediaMetadata.extras.containsKey("car_file")?LocalMedia.from(new JSONObject(item.mediaMetadata.extras.getString("car_file"))):null;}catch(Exception error){return null;}}
}
