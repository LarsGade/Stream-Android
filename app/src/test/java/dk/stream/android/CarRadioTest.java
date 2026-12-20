package dk.stream.android;

import android.content.*;
import androidx.media3.common.*;
import androidx.media3.session.*;
import androidx.media3.session.MediaLibraryService.*;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.mockwebserver.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
public class CarRadioTest {
 private Context context;private Library library;private MockWebServer server;private CarRadioCatalog catalog;private CarRadioCallback callback;
 @Before public void setup() throws Exception {
  context=RuntimeEnvironment.getApplication();library=new Library();server=new MockWebServer();server.start();
  library.addRadio(new RadioStation("p1","Station one",server.url("/p1.mp3").toString(),"","DR P1"));library.addRadio(new RadioStation("nova","Nova",server.url("/nova.mp3").toString(),""));
  library.addSource(Library.Source.xtream("Secret TV","https://example.com","user","private_password"));
  catalog=new CarRadioCatalog(context,new LibraryPersistence(){public Library load(){return library;}public void save(Library value){}},new RadioBrowser(Arrays.asList(server.url("/"))));callback=new CarRadioCallback(catalog);
 }
 @After public void close() throws Exception {callback.close();server.shutdown();}
 @Test public void hidingListRecentsKeepsMusicFavoritesInAndroidAuto()throws Exception{
  LocalMedia favorite=new LocalMedia("content://test/song","Favorite.mp3","audio/mpeg",false);
  FavoriteLists.assignHome(library,FavoriteLists.of(favorite),"Musik");
  library.showListRecents=false;
  String recent=AndroidAutoPages.MUSIC+"-all";
  assertTrue(catalog.children(recent,0,20).isEmpty());
  var visible=catalog.children(AndroidAutoPages.MUSIC_MENU,0,20);
  assertEquals(1,visible.size());
  assertEquals("Favorite",visible.get(0).mediaMetadata.title.toString());

  library.showListRecents=true;
  library.setAndroidAutoPageFavorites(AndroidAutoPages.MUSIC,true);
  assertEquals(recent,catalog.children(AndroidAutoPages.MUSIC_MENU,0,20).get(0).mediaId);
 }
 @Test public void pageRowsRequestListLayoutWithoutPlaybackLabels()throws Exception{
  for(MediaItem item:catalog.children(AndroidAutoPages.ROOT,0,20)){
   MediaMetadata page=item.mediaMetadata;
   assertNotNull(page.title);
   assertNull(page.subtitle);
   assertNull(page.artist);
   assertNotNull(page.artworkUri);
   assertNotNull(page.artworkData);
   var icon=android.graphics.BitmapFactory.decodeByteArray(page.artworkData,0,page.artworkData.length);
   assertEquals(0,android.graphics.Color.alpha(icon.getPixel(32,256)));
   boolean visible=false;
   for(int y=64;y<448&&!visible;y+=8)
    for(int x=64;x<448&&!visible;x+=8)visible=android.graphics.Color.alpha(icon.getPixel(x,y))>0;
   assertTrue("Page icon must contain a visible symbol",visible);
   icon.recycle();
   assertEquals(3,page.extras.getInt("android.media.browse.CONTENT_STYLE_SINGLE_ITEM_HINT"));
   assertEquals(1,page.extras.getInt("android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"));
  }
 }
 @Test public void hiddenTabsSurviveReloadAndAreOmittedFromTheCarHome()throws Exception{
  library.androidAutoStartPage=AndroidAutoPages.MUSIC;
  library.setAndroidAutoTabVisible(AndroidAutoPages.MUSIC,false);
  library.setAndroidAutoTabVisible(AndroidAutoPages.TV,false);
  Library restored=SettingsBackup.decode(new java.io.ByteArrayInputStream(SettingsBackup.encode(library)));
  assertEquals(AndroidAutoPages.ROOT,restored.androidAutoStartPage);
  assertFalse(restored.androidAutoTabVisible(AndroidAutoPages.TV));
  assertTrue(restored.androidAutoTabVisible(AndroidAutoPages.PODCAST));
  var start=catalog.children(AndroidAutoPages.START,0,20);
  assertEquals(List.of(AndroidAutoPages.RADIO_MENU,AndroidAutoPages.PODCAST_MENU),
   start.stream().map(item->item.mediaId).collect(java.util.stream.Collectors.toList()));
  assertTrue(catalog.children(AndroidAutoPages.MUSIC_MENU,0,20).isEmpty());
  library.setAndroidAutoTabVisible(AndroidAutoPages.TV,true);
  assertEquals(AndroidAutoPages.TV,catalog.children(AndroidAutoPages.ROOT,0,20).get(2).mediaId);
 }

 @Test public void podcastFolderUsesSharedCoverProvider()throws Exception{
  LocalMedia folder=new LocalMedia("content://test/podcast","Podcast","",true);
  FavoriteLists.assignHome(library,FavoriteLists.of(folder),"Podcast");
  MediaItem item=catalog.children(AndroidAutoPages.PODCAST,0,20).get(0);
  assertEquals("podcast-folder",item.mediaMetadata.artworkUri.getPathSegments().get(0));
  assertTrue(item.mediaMetadata.isBrowsable);
 }
 @Test public void radioIgnoresOldCarPositionAndResumesLive()throws Exception{
  MediaItem item=new MediaItem.Builder().setMediaId("radio:nova").build();
  var result=callback.onSetMediaItems(null,null,List.of(item),0,123456).get(5,TimeUnit.SECONDS);
  assertEquals(C.TIME_UNSET,result.startPositionMs);
  LastAudio.radio(context,new RadioStation("nova","Nova",server.url("/nova.mp3").toString(),""));
  var resumed=callback.onPlaybackResumption(null,null).get(5,TimeUnit.SECONDS);
  assertEquals(C.TIME_UNSET,resumed.startPositionMs);
  assertEquals("radio:nova",resumed.mediaItems.get(resumed.startIndex).mediaId);
 }
 @Test public void playingARadioFavoriteExposesTheOtherFavoritesInTheQueue() throws Exception {
  MediaItem selected=new MediaItem.Builder().setMediaId("radio:nova").build();
  var result=callback.onSetMediaItems(null,null,List.of(selected),0,0).get(5,TimeUnit.SECONDS);
  assertEquals(2,result.mediaItems.size());
  assertEquals("radio:p1",result.mediaItems.get(0).mediaId);
  assertEquals("radio:nova",result.mediaItems.get(result.startIndex).mediaId);
  assertEquals(0,server.getRequestCount());
 }
 @Test public void tvFavoritesAreBrowsableAndPlayInTheirOriginalOrder()throws Exception{
  var first=new Library.Entry(library.sources.get(0).id,
   new Playlist.Channel("TV First",server.url("/first.m3u8").toString(),"",Playlist.Kind.TV,null));
  var second=new Library.Entry(library.sources.get(0).id,
   new Playlist.Channel("TV Second",server.url("/second.ts").toString(),"",Playlist.Kind.TV,null));
  TvFavorites.add(library,first,0);
  TvFavorites.add(library,second,0);
  var backup=new Library.Entry(library.sources.get(0).id,
   new Playlist.Channel("TV Backup",server.url("/backup.ts").toString(),"",Playlist.Kind.TV,null));
  TvFavorites.add(library,backup,1);
  var channels=catalog.children(AndroidAutoPages.TV,0,10);
  assertEquals(List.of("TV First","TV Second"),channels.stream().map(item->item.mediaMetadata.title.toString()).collect(java.util.stream.Collectors.toList()));
  assertNull(channels.get(1).localConfiguration);
  assertNotNull(channels.get(1).mediaMetadata.artworkUri);
  assertFalse(channels.get(1).mediaId.contains("second.ts"));
  var result=callback.onSetMediaItems(null,null,List.of(channels.get(1)),0,0).get(5,TimeUnit.SECONDS);
  assertEquals(2,result.mediaItems.size());
  assertEquals(1,result.startIndex);
  assertEquals(server.url("/second.ts").toString(),result.mediaItems.get(1).localConfiguration.uri.toString());
 }

 @Test public void rootAndFavoritesExposeOnlyAudioWithAliasesOrderAndPagination() throws Exception {
  List<MediaItem> folders=catalog.children(CarRadioCatalog.ROOT,0,10);assertEquals(4,folders.size());assertEquals(AndroidAutoPages.RADIO_MENU,folders.get(0).mediaId);assertFalse(folders.get(0).mediaMetadata.isPlayable);
  List<MediaItem> items=catalog.children(CarRadioCatalog.FAVORITES,0,1);assertEquals(1,items.size());assertEquals("DR P1",items.get(0).mediaMetadata.title);assertEquals("",items.get(0).mediaMetadata.artist);assertEquals("",items.get(0).mediaMetadata.subtitle);assertTrue(items.get(0).mediaMetadata.isPlayable);assertFalse(items.get(0).mediaMetadata.isBrowsable);assertNull(items.get(0).localConfiguration);assertNull(items.get(0).mediaMetadata.artworkData);assertEquals("content",items.get(0).mediaMetadata.artworkUri.getScheme());
  assertEquals("radio:nova",catalog.children(CarRadioCatalog.FAVORITES,1,1).get(0).mediaId);assertTrue(catalog.children(CarRadioCatalog.FAVORITES,Integer.MAX_VALUE,100).isEmpty());assertEquals(0,server.getRequestCount());
  assertEquals(2,callback.onGetChildren(null,null,CarRadioCatalog.FAVORITES,0,10,null).get(5,TimeUnit.SECONDS).value.size());
 }
 @Test public void podcastPageBrowsesSeriesAndResolvesAnEpisode()throws Exception{
  library.androidAutoStartPage=AndroidAutoPages.PODCAST;
  library.androidAutoFavorites=false;
  library.podcastApiUrl=server.url("/").toString();
  FavoriteLists.assignHome(library,FavoriteLists.of(DrLydCatalog.seriesReference(new DrLydCatalog.Series("1","Programme","",""))),"Podcast");
  server.enqueue(new MockResponse().setBody("[{\"items\":[{\"productionNumber\":\"2\",\"title\":\"Episode\",\"audioAssets\":[{\"url\":\"https://example.org/episode.mp3\",\"format\":\"mp3\"}]}],\"next\":null}]"));
  List<MediaItem> pages=catalog.children(CarRadioCatalog.ROOT,0,20);
  assertEquals(AndroidAutoPages.PODCAST_MENU,pages.get(0).mediaId);
  assertEquals(AndroidAutoPages.PODCAST_MENU,catalog.children(AndroidAutoPages.START,0,20).get(0).mediaId);
  var start=catalog.children(AndroidAutoPages.PODCAST_MENU,0,20);
  assertEquals(1,start.size());
  MediaItem programme=start.get(0);
  assertEquals("Programme",programme.mediaMetadata.title);
  assertTrue(programme.mediaMetadata.isBrowsable);
  MediaItem episode=catalog.children(programme.mediaId,0,20).get(0);
  assertEquals("Episode",episode.mediaMetadata.title);
  assertEquals("Programme",episode.mediaMetadata.subtitle);
  var result=callback.onSetMediaItems(null,null,List.of(episode),0,0).get(5,TimeUnit.SECONDS);
  assertEquals("audio/mpeg",result.mediaItems.get(0).localConfiguration.mimeType);
 }
 @Test public void longPodcastFolderExposesEveryEpisodeAndKeepsTheFullQueue()throws Exception{
  library.podcastApiUrl=server.url("/").toString();
  var series=DrLydCatalog.seriesReference(new DrLydCatalog.Series("long","Long podcast","",""));
  FavoriteLists.assignHome(library,FavoriteLists.of(series),"Podcast");
  var episodes=new org.json.JSONArray();
  for(int n=1;n<=95;n++){
   var assets=new org.json.JSONArray().put(new org.json.JSONObject()
    .put("url","https://example.org/episode-"+n+".mp3").put("format","mp3"));
   episodes.put(new org.json.JSONObject().put("productionNumber",Integer.toString(n))
    .put("title","Episode "+n).put("audioAssets",assets));
  }
  String body=new org.json.JSONArray().put(new org.json.JSONObject().put("items",episodes)).toString();
  for(int i=0;i<4;i++)server.enqueue(new MockResponse().setBody(body));
  String folder=catalog.children(AndroidAutoPages.PODCAST,0,20).get(0).mediaId;
  var ranges=catalog.children(folder,0,40);
  assertEquals(List.of("1–40","41–80","81–95"),ranges.stream()
   .map(item->item.mediaMetadata.title.toString()).collect(java.util.stream.Collectors.toList()));
  var visible=new ArrayList<MediaItem>();
  for(MediaItem range:ranges)visible.addAll(catalog.children(range.mediaId,0,40));
  assertEquals(95,visible.size());
  for(int i=0;i<visible.size();i++)assertEquals("Episode "+(i+1),visible.get(i).mediaMetadata.title);
  var playback=callback.onSetMediaItems(null,null,List.of(visible.get(40)),0,0).get(5,TimeUnit.SECONDS);
  assertEquals(40,playback.startIndex);
  assertEquals(95,playback.mediaItems.size());
 }

 @Test public void androidAutoUsesLastMusicCheckpointAndHonorsExplicitSeek()throws Exception{
  var file=new LocalMedia("content://test/song-with-car-history","Song.mp3","audio/mpeg",false);
  CarAudioCatalog.register(context,file);
  PlaybackHistory.record(context,file.uri,25_000,100_000,false,true);
  MediaItem item=CarAudioCatalog.item(context,file,true);
  assertEquals(0,callback.onSetMediaItems(null,null,List.of(item),0,0).get(5,TimeUnit.SECONDS).startPositionMs);
  PlaybackHistory.checkpoint(context,"music:"+file.uri,12_345);
  assertEquals(12_345,callback.onSetMediaItems(null,null,List.of(item),0,0).get(5,TimeUnit.SECONDS).startPositionMs);
  assertEquals(25_000,callback.onSetMediaItems(null,null,List.of(item),0,25_000).get(5,TimeUnit.SECONDS).startPositionMs);
 }

 @Test public void musicListsShowTracksWithoutArtistOrAlbumShortcuts()throws Exception{
  var song=new SaavnSong("test-track","Track","Artist","Album","","",60,"album-id");
  SaavnMusic.remember(context,List.of(song));
  RecentPlayback.remember(context,SaavnMusic.media(song));
  FavoriteLists.assignHome(library,FavoriteLists.of(SaavnMusic.media(song)),"Musik");

  for(String page:List.of(AndroidAutoPages.MUSIC,AndroidAutoPages.MUSIC+"-all")){
   List<MediaItem> music=catalog.children(page,0,20);
   assertTrue(music.stream().anyMatch(item->"Track".equals(item.mediaMetadata.title)&&"Artist".equals(item.mediaMetadata.subtitle)&&Boolean.TRUE.equals(item.mediaMetadata.isPlayable)));
   assertFalse(music.stream().anyMatch(item->item.mediaId.startsWith("car-folder:music-artists:")
    ||item.mediaId.startsWith("car-folder:music-albums:")));
  }
 }

 @Test public void musicTabOpensAllByDefaultAndGlobalSearchFindsNewTracks()throws Exception{
  MediaItem music=catalog.children(AndroidAutoPages.ROOT,0,20).stream()
   .filter(item->item.mediaId.equals(AndroidAutoPages.MUSIC_MENU)).findFirst().orElseThrow();
  var songInAll=new SaavnSong("default-track","Default track","Artist","Album","","",60);
  var older=new SaavnSong("older-track","Older track","Artist","Album","","",60);
  var middle=new SaavnSong("middle-track","Middle track","Artist","Album","","",60);
  var first=new SaavnSong("first-track","First track","Artist","Album","","",60);
  var cached=new SaavnSong("cached-track","Cached only","Artist","Album","","",60);
  SaavnMusic.remember(context,List.of(older,middle,first,songInAll,cached));
  for(var song:List.of(older,middle,first,songInAll))RecentPlayback.remember(context,SaavnMusic.media(song));
  List<MediaItem> sections=catalog.children(music.mediaId,0,20);
  assertEquals("Favoritter",sections.get(0).mediaMetadata.title);
  assertEquals(List.of("Favoritter","Default track","First track","Middle track"),
   sections.stream().map(item->item.mediaMetadata.title.toString()).collect(java.util.stream.Collectors.toList()));

  library.openSpotApiUrl=server.url("/api.php").toString();
  library.openSpotProxyUrl=server.url("/proxy").toString();
  var song=new org.json.JSONObject().put("id","car-search-song").put("title","New track");
  var payload=new org.json.JSONObject().put("results",new org.json.JSONArray().put(song));
  server.enqueue(new MockResponse().setBody(new org.json.JSONObject().put("status",200).put("body",payload.toString()).toString()));
  assertEquals(0,callback.onSearch(null,null,"New track",null).get(5,TimeUnit.SECONDS).resultCode);
  var hits=callback.onGetSearchResult(null,null,"New track",0,20,null).get(5,TimeUnit.SECONDS).value;
  assertEquals(1,hits.size());
  assertEquals("New track",hits.get(0).mediaMetadata.title);
  assertTrue(hits.get(0).mediaMetadata.isPlayable);
  assertEquals(1,server.getRequestCount());
 }
 @Test public void radioTabShowsOnlyFavoritesEvenWithTheOldAllSetting()throws Exception{
  library.setAndroidAutoPageFavorites(AndroidAutoPages.FAVORITES,false);
  List<MediaItem> radio=catalog.children(AndroidAutoPages.RADIO_MENU,0,20);
  assertEquals(List.of("radio:p1","radio:nova"),
   radio.stream().map(item->item.mediaId).collect(java.util.stream.Collectors.toList()));
 }
 @Test public void selectedStartPageHasArtworkAndAllPagesNavigation()throws Exception{
  library.androidAutoStartPage=CarRadioCatalog.FAVORITES;
  List<MediaItem> start=catalog.children(AndroidAutoPages.START,0,10);
  assertEquals(List.of(AndroidAutoPages.RADIO_MENU,AndroidAutoPages.MUSIC_MENU,AndroidAutoPages.PODCAST_MENU,AndroidAutoPages.TV),
   start.stream().map(item->item.mediaId).collect(java.util.stream.Collectors.toList()));
  assertEquals(AndroidAutoPages.TV,catalog.children(AndroidAutoPages.START,3,1).get(0).mediaId);
  library.androidAutoStartPage=CarRadioCatalog.ENGLAND;CarRadioCatalog.writeCache(context,Arrays.asList(new RadioStation("uk","UK radio","https://example.com/uk","","",false,"GB"),new RadioStation("us","US radio","https://example.com/us","","",false,"US")));List<MediaItem> english=catalog.children(CarRadioCatalog.ENGLAND,0,10);assertEquals(1,english.size());assertEquals("radio:uk",english.get(0).mediaId);assertTrue(callback.onSubscribe(null,null,CarRadioCatalog.ENGLAND,null).get().resultCode==0);assertEquals("England",callback.onGetItem(null,null,CarRadioCatalog.ENGLAND).get().value.mediaMetadata.title);
 }
 @Test public void browseCacheSurvivesNetworkFailureAndVoiceQueryResolvesKnownStation() throws Exception {
  CarRadioCatalog.writeCache(context,Arrays.asList(new RadioStation("cached","DR P3","https://example.com/p3","")));
  assertEquals("radio:cached",catalog.children(CarRadioCatalog.DANISH,0,20).get(0).mediaId);
  library.openSpotApiUrl=server.url("/api.php").toString();
  library.openSpotProxyUrl=server.url("/proxy").toString();
  server.enqueue(new MockResponse().setResponseCode(503));
  assertEquals("radio:p1",catalog.search("DR P1").get(0).mediaId);
  MediaItem request=new MediaItem.Builder().setRequestMetadata(new MediaItem.RequestMetadata.Builder().setSearchQuery("DR P1").build()).build();
  List<MediaItem> resolved=callback.onAddMediaItems(null,null,Arrays.asList(request)).get(5,TimeUnit.SECONDS);assertEquals(server.url("/p1.mp3").toString(),resolved.get(0).localConfiguration.uri.toString());assertNotNull(resolved.get(0).mediaMetadata.artworkData);
  try {callback.onAddMediaItems(null,null,Arrays.asList(MediaItem.fromUri("https://example.com/arbitrary-video.mp4"))).get(5,TimeUnit.SECONDS);fail();} catch(ExecutionException expected) { }
 }
 @Test public void favoritesAreReadFreshAndKeepRenamesAndReordering() throws Exception {
  library.renameRadio("p1","P1 renamed");library.reorderRadio(Arrays.asList(library.findRadio("nova"),library.findRadio("p1")));
  List<MediaItem> items=catalog.children(CarRadioCatalog.FAVORITES,0,20);assertEquals("Nova",items.get(0).mediaMetadata.title);assertEquals("P1 renamed",items.get(1).mediaMetadata.title);
  library.removeRadio("nova");assertEquals(1,catalog.children(CarRadioCatalog.FAVORITES,0,20).stream().filter(item->Boolean.TRUE.equals(item.mediaMetadata.isPlayable)).count());
 }
 @Test public void artworkProviderExposesOnlyReadOnlyPackagedLogoBytes() throws Exception {
  CarArtworkProvider provider=Robolectric.buildContentProvider(CarArtworkProvider.class).create().get();android.net.Uri uri=CarArtworkProvider.uri(context,"DR P1");
  try(android.os.ParcelFileDescriptor fd=provider.openFile(uri,"r");java.io.InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(fd)) {assertArrayEquals(PlaybackArtwork.local(context,"DR P1"),in.readAllBytes());}
  try {provider.openFile(uri,"w");fail();} catch(java.io.FileNotFoundException expected) { }
  try {provider.openFile(android.net.Uri.parse("content://dk.stream.android.carart/../../stream_library.xml"),"r");fail();} catch(java.io.FileNotFoundException expected) { }
 }
 private <T> T await(com.google.common.util.concurrent.ListenableFuture<T> future) throws Exception {
  long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(!future.isDone() && System.nanoTime()<deadline) {Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();Thread.sleep(10);}return future.get(1,TimeUnit.SECONDS);
 }
 @Test public void aRealMediaBrowserCanConnectAndBrowseTheAudioOnlyLibrary() throws Exception {
  org.robolectric.android.controller.ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();MediaBrowser browser=null;
  try {
   CarRadioCatalog serviceCatalog=org.robolectric.util.ReflectionHelpers.getField(service,"carCatalog");org.robolectric.util.ReflectionHelpers.setField(serviceCatalog,"store",new LibraryPersistence(){public Library load(){return library;}public void save(Library value){} });
   browser=await(new MediaBrowser.Builder(context,service.onGetSession(null).getToken()).buildAsync());
   assertEquals(AndroidAutoPages.START,await(browser.getLibraryRoot(null)).value.mediaId);
   assertEquals(4,await(browser.getChildren(CarRadioCatalog.ROOT,0,20,null)).value.size());
   assertEquals("DR P1",await(browser.getChildren(CarRadioCatalog.FAVORITES,0,20,null)).value.get(0).mediaMetadata.title);
  } finally {if(browser!=null) browser.release();controller.destroy();}
 }
 @Test public void phoneAndCarPublishNewArtworkWhenSwitchingFromPodcastToMusic(){
  var song=new LocalMedia("content://test/song-without-cover","Song.mp3","audio/mpeg",false);
  var episode=new LocalMedia("content://test/episode-without-cover","Episode.mp3","audio/mpeg",false).asPodcast();
  byte[] phoneSong=LocalAudioService.item(song).mediaMetadata.artworkData;
  byte[] phoneEpisode=LocalAudioService.item(episode).mediaMetadata.artworkData;
  assertNotNull(phoneSong);
  assertNotNull(phoneEpisode);
  assertFalse(Arrays.equals(phoneSong,phoneEpisode));
  assertArrayEquals(phoneSong,CarAudioCatalog.item(context,song,true).mediaMetadata.artworkData);
  assertArrayEquals(phoneEpisode,CarAudioCatalog.item(context,episode,true).mediaMetadata.artworkData);
 }

 @Test public void carResumesPhoneSelectionWithItsOriginalQueue()throws Exception{
  LocalMedia first=new LocalMedia("content://test/first","First.mp3","audio/mpeg",false).asPodcast();
  LocalMedia selected=new LocalMedia("content://test/selected","Selected.mp3","audio/mpeg",false).asPodcast();
  LocalMedia next=new LocalMedia("content://test/next","Next.mp3","audio/mpeg",false).asPodcast();
  RecentPlayback.rememberFileQueue(context,selected,List.of(first,selected,next));
  LastAudio.file(context,selected);
  PlaybackHistory.record(context,selected.uri,4200,30000,false,true);

  var resumed=callback.onPlaybackResumption(null,null).get(5,TimeUnit.SECONDS);
  assertEquals(List.of(first.uri,selected.uri,next.uri),resumed.mediaItems.stream()
   .map(item->CarAudioCatalog.file(item).uri).collect(java.util.stream.Collectors.toList()));
  assertEquals(1,resumed.startIndex);
  assertEquals(4200,resumed.startPositionMs);
 }

 @Test public void carSessionDisplaysAndControlsTheRunningPhoneAudioPlayer(){
  var carController=Robolectric.buildService(RadioPlaybackService.class).create();
  var phoneController=Robolectric.buildService(LocalAudioService.class).create();
  try{
   RadioPlaybackService car=carController.get();
   var session=car.onGetSession(null);
   var carPlayer=session.getPlayer();
   var phone=LocalAudioService.player();
   var track=new LocalMedia("content://test/song","Phone song","audio/mpeg",false);
   phone.setMediaItem(LocalAudioService.item(track),4200);
   phone.play();

   car.syncPhonePlayback(true);
   assertSame(phone,session.getPlayer());
   assertEquals(track.uri,session.getPlayer().getCurrentMediaItem().mediaId);
   assertEquals(4200,session.getPlayer().getCurrentPosition());
   assertTrue(session.getPlayer().getPlayWhenReady());
   CarRadioCallback bridge=org.robolectric.util.ReflectionHelpers.getField(car,"carCallback");
   Set<MediaSession.ControllerInfo> connections=org.robolectric.util.ReflectionHelpers.getField(bridge,"carConnections");
   connections.add(null);
   bridge.onDisconnected(session,null);
   assertFalse(phone.getPlayWhenReady());
   assertSame(carPlayer,session.getPlayer());
   assertEquals(track.uri,phone.getCurrentMediaItem().mediaId);
   car.syncPhonePlayback(true);
   phone.clearMediaItems();
   car.syncPhonePlayback(true);
   assertSame(carPlayer,session.getPlayer());
  }finally{
   phoneController.destroy();
   carController.destroy();
  }
 }
 @Test public void projectedCarSessionTracksPhonePlaybackBeforeAndAfterItOpens(){
  var phoneController=Robolectric.buildService(LocalAudioService.class).create();
  var phone=LocalAudioService.player();
  var song=new LocalMedia("content://test/song","Phone song","audio/mpeg",false);
  var episode=new LocalMedia("content://test/episode","Phone podcast","audio/mpeg",false).asPodcast();
  phone.setMediaItem(LocalAudioService.item(song),4200);
  phone.play();
  AndroidAutoConnection.updateProjection(2);
  var carController=Robolectric.buildService(RadioPlaybackService.class).create();
  try{
   var session=carController.get().onGetSession(null);
   assertSame(phone,session.getPlayer());
   assertEquals(song.uri,session.getPlayer().getCurrentMediaItem().mediaId);

   phone.setMediaItem(LocalAudioService.item(episode),7500);
   assertEquals(episode.uri,session.getPlayer().getCurrentMediaItem().mediaId);
   assertEquals(Integer.valueOf(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE),session.getPlayer().getMediaMetadata().mediaType);
   assertEquals(7500,session.getPlayer().getCurrentPosition());

   AndroidAutoConnection.setStreamDetached(true);
   assertTrue(AndroidAutoConnection.available());
   assertFalse(phone.getPlayWhenReady());
   assertNotSame(phone,session.getPlayer());
   AndroidAutoConnection.setStreamDetached(false);
   assertSame(phone,session.getPlayer());
   assertFalse(phone.getPlayWhenReady());

   AndroidAutoConnection.updateProjection(0);
   assertFalse(phone.getPlayWhenReady());
   assertNotSame(phone,session.getPlayer());
  }finally{
   AndroidAutoConnection.updateProjection(0);
   phoneController.destroy();
   carController.destroy();
  }
 }
 @Test public void radioStartedOnPhoneIsPublishedAsTheActiveCarStation(){
  var controller=Robolectric.buildService(RadioPlaybackService.class).create();
  try{
   var service=controller.get();
   var station=new RadioStation("phone-radio","Phone radio",server.url("/phone.mp3").toString(),"");
   service.onStartCommand(RadioPlaybackService.playIntent(context,station),0,1);
   var player=service.onGetSession(null).getPlayer();
   assertEquals("radio:phone-radio",player.getCurrentMediaItem().mediaId);
   assertEquals("Phone radio",player.getMediaMetadata().title);
   assertEquals(Integer.valueOf(MediaMetadata.MEDIA_TYPE_RADIO_STATION),player.getMediaMetadata().mediaType);
   assertTrue(player.getPlayWhenReady());
  }finally{controller.destroy();}
 }
 @Test public void libraryRootAdvertisesSearchWithoutOpeningNetwork() throws Exception {
  LibraryResult<MediaItem> root=callback.onGetLibraryRoot(null,null,null).get();assertTrue(root.value.mediaMetadata.isBrowsable);assertTrue(root.params.extras.getBoolean("android.media.browse.SEARCH_SUPPORTED"));assertEquals(0,server.getRequestCount());
 }
}
