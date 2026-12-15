package dk.stream.android;

import android.content.Context;
import android.net.Uri;
import android.util.AtomicFile;
import androidx.media3.common.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.json.*;

/** Audio-only catalog for car controllers. Only audio playback is exposed to car controllers. */
@androidx.media3.common.util.UnstableApi
public final class CarRadioCatalog {
 public static final String ROOT="radio-root",FAVORITES="radio-favorites",DANISH="radio-danish",PREFIX="radio:",ENGLAND="radio-england",USA="radio-usa";
 private final Context context;private final CarAudioCatalog audio;
 final CarTvCatalog tv;
 private final LibraryPersistence store;
 private final RadioBrowser browser;
 private final Map<String,RadioStation> known=new ConcurrentHashMap<>();
 public CarRadioCatalog(Context context) {this(context,new LibraryStore(context),new RadioBrowser());}
 CarRadioCatalog(Context context,LibraryPersistence store,RadioBrowser browser) {this.context=context.getApplicationContext();this.store=store;this.browser=browser;this.audio=new CarAudioCatalog(context,store);this.tv=new CarTvCatalog(this.context,store);}
 static synchronized void writeCache(Context context,List<RadioStation> stations) {
  AtomicFile file=new AtomicFile(new File(context.getFilesDir(),"car_radio.json"));FileOutputStream out=null;
  try {JSONArray data=new JSONArray();for(RadioStation station:stations) data.put(station.toJson());out=file.startWrite();out.write(data.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));file.finishWrite(out);} catch(Exception e) {if(out!=null) file.failWrite(out);}
 }
 static long cacheAge(Context context){
  return System.currentTimeMillis()-new File(context.getFilesDir(),"car_radio.json").lastModified();
 }
 static synchronized List<RadioStation> readCache(Context context){
  File path=new File(context.getFilesDir(),"car_radio.json");if(!path.exists())path=new File(context.getCacheDir(),"car_radio.json");List<RadioStation> cached=new ArrayList<>();
  try(InputStream in=new AtomicFile(path).openRead();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)bytes.write(buffer,0,n);JSONArray values=new JSONArray(bytes.toString("UTF-8"));for(int i=0;i<values.length();i++)cached.add(RadioStation.fromJson(values.getJSONObject(i)));}catch(Exception ignored){}
  return cached;
 }
 private List<RadioStation> danish() throws Exception {return remember(readCache(context));}
 private List<RadioStation> remember(List<RadioStation> stations) {for(RadioStation station:stations) known.put(PREFIX+station.id,station);return stations;}
 Context context(){return context;}
 boolean musicShowsFavorites()throws Exception{return store.load().androidAutoShowsFavorites(AndroidAutoPages.MUSIC);}
 MediaItem resumeRadio(RadioStation station){remember(Collections.singletonList(station));return item(station,true);}
 List<MediaItem> radioQueue(MediaItem selected) throws Exception {
  List<RadioStation> stations=favorites();
  if(stations.stream().noneMatch(station->selected.mediaId.equals(PREFIX+station.id)))
   return Collections.singletonList(selected);
  List<MediaItem> queue=new ArrayList<>();
  for(RadioStation station:stations)
   queue.add(selected.mediaId.equals(PREFIX+station.id)?selected:item(station,true));
  return queue;
 }
 List<MediaItem> audioQueue(String id){return audio.queue(id);}
 List<MediaItem> resumeAudioQueue(LocalMedia file){return audio.resumeQueue(file);}
 MediaItem audioBrowseItem(String id)throws Exception{return audio.browseItem(id);}
 public List<RadioStation> favorites() throws Exception {List<RadioStation> radios=new ArrayList<>();for(FavoriteLists.Item item:FavoriteLists.items(store.load(),"Radio"))if(item.radio!=null)radios.add(item.radio);return remember(radios);}
 public RadioStation known(String id) {return known.get(id);}
 public RadioStation resolve(String id) throws Exception {
  if(!id.startsWith(PREFIX)) throw new IllegalArgumentException("Unknown radio id");
  for(RadioStation station:favorites()) if((PREFIX+station.id).equals(id)) return station;
  RadioStation cached=known.get(id);if(cached!=null) return cached;
  for(RadioStation station:danish()) if((PREFIX+station.id).equals(id)) return station;
  throw new IllegalArgumentException("Station unavailable");
 }
 public List<MediaItem> children(String parent,int page,int pageSize) throws Exception {
  List<MediaItem> items=new ArrayList<>();
  if(page<0||pageSize<1)throw new IllegalArgumentException("Invalid page");
  Library library=store.load();
  if(!library.androidAutoTabVisible(AndroidAutoPages.tabForBranch(parent)))return items;
  if(AndroidAutoPages.START.equals(parent)||ROOT.equals(parent)){
   List<String> tabs=new ArrayList<>(AndroidAutoPages.TABS);
   String preferred=library.visibleAndroidAutoStartPage();
   if(tabs.remove(preferred))tabs.add(0,preferred);
   for(String id:tabs)
    if(library.androidAutoTabVisible(id))items.add(folder(AndroidAutoPages.menu(id),AndroidAutoPages.label(id)));
  }
  else if(AndroidAutoPages.TV.equals(parent))items.addAll(tv.list(false));
  else if(AndroidAutoPages.RADIO_MENU.equals(parent))items.addAll(children(FAVORITES,0,Integer.MAX_VALUE));
  else if(AndroidAutoPages.PODCAST_MENU.equals(parent))items.addAll(children(AndroidAutoPages.PODCAST,0,Integer.MAX_VALUE));
  else if(AndroidAutoPages.MUSIC_MENU.equals(parent)){
   boolean favorites=library.androidAutoShowsFavorites(AndroidAutoPages.MUSIC);
   String current=AndroidAutoPages.view(AndroidAutoPages.MUSIC,favorites);
   String alternate=AndroidAutoPages.view(AndroidAutoPages.MUSIC,!favorites);
   items.add(folder(alternate,AndroidAutoPages.browseLabel(alternate)));
   items.addAll(children(current,0,Integer.MAX_VALUE));
  }
  else if(AndroidAutoPages.PODCAST.equals(parent)||AndroidAutoPages.MUSIC.equals(parent)||(AndroidAutoPages.MUSIC+"-all").equals(parent)||(AndroidAutoPages.PODCAST+"-all").equals(parent)||parent.startsWith(CarAudioCatalog.FOLDER))items.addAll(audio.children(parent));
  else if(AndroidAutoPages.COUNTRIES.equals(parent)){items.add(folder(DANISH,"Danmark"));items.add(folder(ENGLAND,"England"));items.add(folder(USA,"USA"));}
  else if(FAVORITES.equals(parent)||DANISH.equals(parent)||ENGLAND.equals(parent)||USA.equals(parent)) for(RadioStation station:FAVORITES.equals(parent)?favorites():danish()) {String country=ENGLAND.equals(parent)?"GB":USA.equals(parent)?"US":"DK";if(FAVORITES.equals(parent)||country.equals(station.country))items.add(item(station,false));}
  else throw new IllegalArgumentException("Unknown radio folder");
  if(FAVORITES.equals(parent))items.addAll(audio.children(parent));
  long start=(long)page*pageSize;
  if(start>=items.size()) return Collections.emptyList();return new ArrayList<>(items.subList((int)start,(int)Math.min(items.size(),start+pageSize)));
 }
 public List<MediaItem> search(String query) throws Exception {
  if(!SearchQuery.ready(query))return Collections.emptyList();
  String text=query.trim();
  String key=LocalChannelLogos.key(SearchQuery.term(text));
  if(key.isEmpty())return Collections.emptyList();
  Library settings=store.load();
  Map<String,MediaItem> results=new LinkedHashMap<>();
  for(MediaItem channel:tv.list(false))
   if(SearchQuery.matches(String.valueOf(channel.mediaMetadata.title),text))results.put(channel.mediaId,channel);
  if(AndroidAutoPages.PODCAST.equals(settings.visibleAndroidAutoStartPage())&&!settings.androidAutoShowsFavorites(AndroidAutoPages.PODCAST)){
   for(MediaItem match:audio.searchPodcasts(settings,text))results.put(match.mediaId,match);
  }else if(!AndroidAutoPages.MUSIC.equals(settings.visibleAndroidAutoStartPage())){
   for(RadioStation station:favorites())
    if(matchesRadio(station,text,key))results.put(PREFIX+station.id,item(station,false));
  }
  for(MediaItem match:audio.search(text))results.putIfAbsent(match.mediaId,match);
  try{
   for(MediaItem match:audio.searchMusic(settings,text))results.putIfAbsent(match.mediaId,match);
  }catch(java.io.IOException unavailable){
   // Other sources and cached songs can still provide results.
  }
  if(!AndroidAutoPages.MUSIC.equals(settings.visibleAndroidAutoStartPage())
     &&!(AndroidAutoPages.PODCAST.equals(settings.visibleAndroidAutoStartPage())&&!settings.androidAutoShowsFavorites(AndroidAutoPages.PODCAST))){
   try{
    for(RadioStation station:danish())
     if(matchesRadio(station,text,key))results.putIfAbsent(PREFIX+station.id,item(station,false));
   }catch(Exception unavailable){
    // Radio Browser availability must not hide music or podcast results.
   }
  }
  return new ArrayList<>(results.values());
 }
 private static boolean matchesRadio(RadioStation station,String query,String key){
  return SearchQuery.exact(query)?SearchQuery.matches(station.displayName(),query)
      :LocalChannelLogos.key(station.displayName()).contains(key);
 }
 public static MediaItem folder(String id,String title){
  android.os.Bundle extras=new android.os.Bundle();
  MediaMetadata.Builder metadata=AndroidAutoPages.folderMetadata(UiText.text(title),extras)
   .setArtworkUri(CarArtworkProvider.page(id));
  if(AndroidAutoPages.pageButton(id)){
   extras.putInt("android.media.browse.CONTENT_STYLE_SINGLE_ITEM_HINT",3);
   metadata.setExtras(extras).setArtworkData(CarPageArtwork.pageIcon(id),MediaMetadata.PICTURE_TYPE_FRONT_COVER);
  }
  return new MediaItem.Builder().setMediaId(id).setMediaMetadata(metadata.build()).build();
 }
 static android.os.Bundle liveExtras(){android.os.Bundle extras=new android.os.Bundle();extras.putBoolean("history_live",true);return extras;}
 static byte[] artworkData(Context context,RadioStation station){String name=PlaybackArtwork.logoName(context,station);return PlaybackArtwork.bundled(context,name)?PlaybackArtwork.local(context,name):CarPageArtwork.png("radio-placeholder");}
 public MediaItem item(RadioStation station,boolean playable) {
  Uri artwork=CarArtworkProvider.station(context,station.id);
  String programme=DrRadioGuide.title(station);
  if(programme.isEmpty())programme=IcyRadioGuide.title(station);
  programme=RadioProgramme.subtitle(programme,station.displayName());
  MediaMetadata.Builder metadata=PlaybackText.radioMetadata(MediaMetadata.EMPTY,station.displayName(),programme)
   .buildUpon().setExtras(liveExtras()).setIsBrowsable(false).setIsPlayable(true)
   .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION).setArtworkUri(artwork);
  MediaItem.Builder item=new MediaItem.Builder().setMediaId(PREFIX+station.id);
  if(playable) {item.setUri(Playlist.httpUrl(station.url).toString()).setMimeType(station.hls?MimeTypes.APPLICATION_M3U8:null);metadata.setArtworkData(artworkData(context,station),MediaMetadata.PICTURE_TYPE_FRONT_COVER);}
  return item.setMediaMetadata(metadata.build()).build();
 }
}
