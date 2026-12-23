package dk.stream.android;

import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.AppCompatCheckBox;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.mockwebserver.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class MainActivityTest {
 private ActivityController<MainActivity> controller;
 private MainActivity activity;
 private MemoryStore storage;
 private MockWebServer server;
 private static final class MemoryStore implements LibraryPersistence {
  Library saved=new Library();
  public Library load() {return saved;}
  public void save(Library value) throws Exception {saved=Library.fromJson(value.toJson());}
 }
 @Before public void start() throws Exception {
  Shadows.shadowOf((android.app.Application)org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions("dk.stream.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
  server=new MockWebServer();server.start();
  controller=Robolectric.buildActivity(MainActivity.class).setup();activity=controller.get();
  storage=new MemoryStore();ReflectionHelpers.setField(activity,"store",storage);
 }
 @After public void stop() throws Exception {controller.pause().stop().destroy();server.shutdown();}
 private <T extends View> List<T> views(View root,Class<T> type) {
  List<T> found=new ArrayList<>();if(type.isInstance(root)) found.add(type.cast(root));
  if(root instanceof ViewGroup) for(int i=0;i<((ViewGroup)root).getChildCount();i++) found.addAll(views(((ViewGroup)root).getChildAt(i),type));return found;
 }
 private void clickText(View root,int resource) {
  for(TextView view:views(root,TextView.class)) if(view.getText().toString().equals(activity.getString(resource))) {view.performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();return;}
  fail("Missing control "+resource);
 }
 private AlertDialog dialog() {Shadows.shadowOf(Looper.getMainLooper()).idle();return (AlertDialog)ShadowDialog.getLatestDialog();}
 private void chooseDrawerPage(int label,int action){
  androidx.drawerlayout.widget.DrawerLayout drawer=ReflectionHelpers.getField(activity,"drawer");
  clickText(drawer.getChildAt(drawer.getChildCount()-1),label);
  clickText(dialog().getWindow().getDecorView(),action==0?R.string.drawer_view_page:R.string.drawer_page_sources);
 }
 private void chooseTvSource(int index){
  chooseDrawerPage(R.string.tv,1);
  clickText(dialog().getWindow().getDecorView(),index==0?R.string.source_m3u:R.string.tv_guide_sources);
 }
 private void sourceDialog(boolean xtream) {
  chooseDrawerPage(R.string.tv,1);
  clickText(dialog().getWindow().getDecorView(),xtream?R.string.source_xtream:R.string.source_m3u);
  clickText(dialog().getWindow().getDecorView(),xtream?R.string.xtream_login:R.string.add_m3u);
  Shadows.shadowOf(Looper.getMainLooper()).idle();
 }
 private void awaitLoadAndRender() throws Exception {
  ExecutorService worker=ReflectionHelpers.getField(activity,"worker");worker.submit(()->{}).get(30,TimeUnit.SECONDS);
  Shadows.shadowOf(Looper.getMainLooper()).idle();
  View decor=activity.getWindow().getDecorView();decor.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY));decor.layout(0,0,1080,1920);
  Shadows.shadowOf(Looper.getMainLooper()).idle();
 }
 private void loadM3u() throws Exception {
  server.enqueue(new MockResponse().setBody("#EXTM3U\n#EXTINF:-1 group-title=\"DK\" tvg-logo=\"/logo.png\",DR 1\nhttps://example.com/live/1.m3u8\n"));
  server.enqueue(new MockResponse().setResponseCode(404));
  sourceDialog(false);List<EditText> fields=views(dialog().getWindow().getDecorView(),EditText.class);
  fields.get(0).setText("Testkilde");fields.get(1).setText(server.url("/list.m3u").toString());dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();awaitLoadAndRender();
 }
 @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
 @Test public void mediaDetailsFieldLabelsAreBoldAndValuesAreRegular(){
  var fields=new android.widget.LinearLayout(activity);
  var details=new java.util.LinkedHashMap<String,String>();
  details.put("Titel","Episode");
  details.put("Kilde","Cloud");
  MediaDetails.renderFields(fields,details);
  assertEquals(4,fields.getChildCount());
  for(int i=0;i<fields.getChildCount();i++){
   var field=(TextView)fields.getChildAt(i);
   assertEquals(i%2==0,field.getTypeface().isBold()||field.getPaint().isFakeBoldText());
  }
 }

 @Test public void mediaDetailsShowsTheFileFormatInsteadOfTheMimeType(){
  assertEquals("MP3",MediaDetails.fileType("Sky.mp3","application/octet-stream"));
  assertEquals("MP4",MediaDetails.fileType("Film.MP4","video/mp4"));
  assertEquals("M4A",MediaDetails.fileType("Lyd.m4a","audio/mp4"));
  assertEquals("MP3",MediaDetails.fileType("Episode uden endelse","audio/mpeg"));
  assertEquals("M3U8",MediaDetails.fileType("Live","application/vnd.apple.mpegurl"));
  assertEquals("",MediaDetails.fileType("Ukendt","application/octet-stream"));
 }

 @Test public void startupVideoCardOpensTheRegularFullscreenVideoPlayer()throws Exception{
  var file=new LocalMedia("content://test/parked-video","Video.mp4","video/mp4",false);
  String saved=new org.json.JSONObject().put("file",file.playbackJson())
   .put("position",30000).put("duration",120000).toString();
  activity.getSharedPreferences("parked_playback",0).edit().putString("selection",saved).commit();
  try{
   RadioBar card=ReflectionHelpers.getField(activity,"miniBar");
   card.refresh();
   card.performClick();
   PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
   FrameLayout host=ReflectionHelpers.getField(activity,"fullscreenHost");
   assertSame(host,panel.getParent());
   assertNull(ReflectionHelpers.getField(activity,"fullscreenAudio"));
   SeekBar timeline=ReflectionHelpers.getField(panel,"timeline");
   assertEquals(250,timeline.getProgress());
   var application=Shadows.shadowOf(activity.getApplication());
   assertNull(application.getNextStartedService());

   View play=ReflectionHelpers.getField(panel,"play");
   play.performClick();
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   var service=application.getNextStartedService();
   assertNotNull(service);
   assertEquals(30000L,service.getLongExtra("position",-1));
   assertSame(host,panel.getParent());
  }finally{ParkedPlayback.clear(activity);}
 }

 @Test public void startupCardUsesSavedProgressAndPreparesTheEpisodePaused()throws Exception{
  var episode=new LocalMedia("content://test/parked-episode","Episode.mp3","audio/mpeg",false).asPodcast();
  PlaybackHistory.record(activity,episode.uri,30000,120000,false,true);
  String saved=new org.json.JSONObject().put("file",episode.playbackJson()).toString();
  activity.getSharedPreferences("parked_playback",0).edit().putString("selection",saved).commit();
  try{
   RadioBar card=ReflectionHelpers.getField(activity,"miniBar");
   card.refresh();
   SeekBar timeline=ReflectionHelpers.getField(card,"timeline");
   assertEquals(View.VISIBLE,timeline.getVisibility());
   assertEquals(250,timeline.getProgress());

   ReflectionHelpers.setField(activity,"parkedPreparationAttempted",false);
   ReflectionHelpers.callInstanceMethod(activity,"prepareParkedAudio");
   var intent=Shadows.shadowOf(activity.getApplication()).getNextStartedService();
   assertNotNull(intent);
   assertTrue(intent.getBooleanExtra("prepareParked",false));
   assertEquals(30000,intent.getLongExtra("position",-1));
  }finally{ParkedPlayback.clear(activity);}
 }

 @Test public void latestCardSurvivesServiceLossWithoutActivityClose(){
  var service=Robolectric.buildService(LocalAudioService.class).create();
  var first=new LocalMedia("content://test/first","First.mp3","audio/mpeg",false).asPodcast();
  var second=new LocalMedia("content://test/second","Second.mp3","audio/mpeg",false).asPodcast();
  try{
   LocalAudioService.player().setMediaItems(List.of(LocalAudioService.item(first),LocalAudioService.item(second)));
   assertTrue(ParkedPlayback.matchesFile(activity,first.uri));
   LocalAudioService.player().seekToNextMediaItem();
   assertTrue(ParkedPlayback.matchesFile(activity,second.uri));
  }finally{service.destroy();}
  try{
   RadioBar card=ReflectionHelpers.getField(activity,"miniBar");
   card.refresh();
   assertEquals(View.VISIBLE,card.getVisibility());
   assertEquals("Second",ReflectionHelpers.<android.widget.TextView>getField(card,"name").getText().toString());
  }finally{ParkedPlayback.clear(activity);}
 }

 @Test public void stalePreparationCannotReplaceNewRadioSelection(){
  var episode=new LocalMedia("content://test/previous","Previous.mp3","audio/mpeg",false).asPodcast();
  LastAudio.file(activity,episode);
  var prepare=LocalAudioService.prepareParkedIntent(activity,ParkedPlayback.read(activity),List.of(episode));
  var radio=new RadioStation("new","New","https://example.org/new","");
  LastAudio.radio(activity,radio);
  var service=Robolectric.buildService(LocalAudioService.class).create();
  try{
   service.get().onStartCommand(prepare,0,1);
   assertNull(LocalAudioService.current());
   assertEquals(radio.id,ParkedPlayback.read(activity).radio.id);
   ParkedPlayback.clear(activity);
   assertNull(ParkedPlayback.read(activity));
  }finally{service.destroy();ParkedPlayback.clear(activity);}
 }

 @Test public void closingWhileAudioPlaysKeepsTheCardSelectionAndPosition(){
  ParkedPlayback.clear(activity);
  var service=Robolectric.buildService(LocalAudioService.class).create();
  try{
   LocalMedia episode=new LocalMedia("content://test/episode","Episode.mp3","audio/mpeg",false).asPodcast();
   LocalAudioService.player().setMediaItem(LocalAudioService.item(episode),42000);
   activity.onPause();
   assertEquals(episode.uri,ParkedPlayback.read(activity).file.uri);
   assertEquals(42000,ParkedPlayback.read(activity).position);
   service.get().onTaskRemoved(new android.content.Intent());
   assertEquals(episode.uri,ParkedPlayback.read(activity).file.uri);
   RadioBar card=ReflectionHelpers.getField(activity,"miniBar");
   card.refresh();
   assertEquals(View.VISIBLE,card.getVisibility());
  }finally{
   ParkedPlayback.clear(activity);
   service.destroy();
  }
 }

 @Test public void backFromHomeDoesNotFinishThePlaybackActivity(){
  Library library=ReflectionHelpers.getField(activity,"library");
  library.miniPlayer=false;
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",
   ReflectionHelpers.ClassParameter.from(String.class,"Radio"));
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertEquals("",ReflectionHelpers.getField(activity,"destination"));
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertFalse(activity.isFinishing());
  assertTrue(Shadows.shadowOf(activity).isTaskMovedToBack());
 }

 @Test public void playbackCoverLocationRestoresTheOriginalTabAndSearch(){
  String key="https://example.org/playing.mp4";
  PlaybackListOrigin.remember(key,new PlaybackListOrigin.MainList("Film",true,"Min film",
   List.of(),List.of(),null,-1,-1));
  assertTrue(PlaybackListOrigin.open(activity,key));
  assertEquals("Film",ReflectionHelpers.getField(activity,"destination"));
  FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"destinationFavorites");
  MusicSearchField search=ReflectionHelpers.getField(activity,"destinationSearch");
  assertTrue(tabs.favoritesSelected());
  assertEquals("Min film",search.input.getText().toString());
  assertFalse(search.input.hasFocus());
 }

 @Test public void returningToFilmRestoresThePlayerAndSearchUntilStop(){
  var film=ReflectionHelpers.ClassParameter.from(String.class,"Film");
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",film);
  MusicSearchField field=ReflectionHelpers.getField(activity,"destinationSearch");
  field.input.setText("Testfilm");
  field.input.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  ReflectionHelpers.callInstanceMethod(activity,"beginVideoPage");
  ReflectionHelpers.setField(activity,"selected",new Playlist.Channel(
   "Testfilm","https://example.com/film.mp4","",Playlist.Kind.FILM,null));
  ReflectionHelpers.callInstanceMethod(activity,"showFavoritesHome");
  View player=ReflectionHelpers.getField(activity,"playbackPanel");
  assertEquals(View.GONE,player.getVisibility());
  View card=ReflectionHelpers.getField(activity,"miniBar");
  assertEquals(View.VISIBLE,card.getVisibility());
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",film);
  assertEquals("Testfilm",field.input.getText().toString());
  assertEquals(View.VISIBLE,player.getVisibility());
  assertEquals(View.GONE,card.getVisibility());
  ReflectionHelpers.callInstanceMethod(activity,"stopPlaybackState");
  assertEquals("",field.input.getText().toString());
  assertEquals(View.GONE,player.getVisibility());
 }
 @Test public void switchingFilmTabsKeepsTheSearchText(){
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"Film"));
  MusicSearchField search=ReflectionHelpers.getField(activity,"destinationSearch");
  FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"destinationFavorites");
  search.input.setText("Min film");
  tabs.getChildAt(2).performClick();
  assertTrue(tabs.favoritesSelected());
  assertEquals("Min film",search.input.getText().toString());
  search.input.setText("Ny film");
  tabs.getChildAt(0).performClick();
  assertEquals("Ny film",search.input.getText().toString());
 }
 @Test public void switchingToRadioFavoritesKeepsSearchAndFiltersSavedStations(){
  Library library=ReflectionHelpers.getField(activity,"library");
  library.radioFavorites.clear();
  library.addRadio(new RadioStation("p1","DR P1","https://example.org/p1",""));
  library.addRadio(new RadioStation("p2","DR P2","https://example.org/p2",""));
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"Radio"));
  MusicSearchField search=ReflectionHelpers.getField(activity,"destinationSearch");
  FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"destinationFavorites");
  RadioPanel panel=ReflectionHelpers.getField(activity,"radioPanel");
  search.input.setText("DR P1");

  tabs.getChildAt(2).performClick();
  assertTrue(tabs.favoritesSelected());
  assertFalse(search.input.hasFocus());
  assertEquals(View.VISIBLE,search.getVisibility());
  assertEquals("DR P1",search.input.getText().toString());
  List<RadioStation> visible=ReflectionHelpers.getField(panel,"visible");
  assertEquals(List.of("p1"),visible.stream().map(station->station.id).toList());

  search.input.setText("DR P2");
  visible=ReflectionHelpers.getField(panel,"visible");
  assertEquals(List.of("p2"),visible.stream().map(station->station.id).toList());
  search.input.setText("");
  visible=ReflectionHelpers.getField(panel,"visible");
  assertEquals(2,visible.size());

  search.input.setText("DR P2");
  tabs.getChildAt(0).performClick();
  assertEquals(View.VISIBLE,search.getVisibility());
  assertEquals("DR P2",search.input.getText().toString());
 }

 @Test public void tvSearchCanBrowseGroupsAndReturnToTheGroupResults(){
  Library library=ReflectionHelpers.getField(activity,"library");
  Library.Source source=library.addSource(Library.Source.m3u("Source","https://example.org/list"));
  var inGroup=new Playlist.Channel("DR 1","https://example.org/dr","Danmark",Playlist.Kind.TV,null);
  var outsideGroup=new Playlist.Channel("Other channel","https://example.org/other","England",Playlist.Kind.TV,null);
  var combined=new CombinedCatalog(List.of(source),Map.of(source.id,new Catalog(List.of(inGroup,outsideGroup))));
  ReflectionHelpers.setField(activity,"combinedCatalog",combined);
  ReflectionHelpers.setField(activity,"catalog",combined.catalog);
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"TV"));
  LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");
  ListView list=ReflectionHelpers.getField(panel,"list");
  MusicSearchField field=ReflectionHelpers.getField(activity,"destinationSearch");
  RadioButton all=ReflectionHelpers.getField(activity,"streamingAll");
  RadioButton groups=ReflectionHelpers.getField(activity,"streamingGroups");
  assertEquals("Alle TV-kanaler",all.getText().toString());
  groups.performClick();
  field.input.setText("da");
  assertEquals(1,list.getCount());
  View groupRow=list.getAdapter().getView(0,null,list);
  assertTrue(list.getOnItemLongClickListener().onItemLongClick(list,groupRow,0,0));
  PopupMenu menu=org.robolectric.shadows.ShadowPopupMenu.getLatestPopupMenu();
  assertEquals(5,menu.getMenu().size());
  assertEquals("Detaljer",menu.getMenu().getItem(4).getTitle().toString());
  assertTrue(menu.getMenu().performIdentifierAction(menu.getMenu().getItem(2).getItemId(),0));
  Library.Entry entry=new Library.Entry(source.id,inGroup);
  assertEquals(List.of(inGroup),TvFavorites.list(library,2).stream().map(saved->saved.channel).toList());
  assertTrue(TvFavorites.list(library,0).isEmpty());
  assertTrue(menu.getMenu().performIdentifierAction(menu.getMenu().getItem(0).getItemId(),0));
  assertEquals(5,TvFavorites.mask(library,entry));
  assertEquals(List.of(inGroup),TvFavorites.list(library,2).stream().map(saved->saved.channel).toList());
  list.performItemClick(null,0,0);
  assertEquals(inGroup,((FavoriteLists.Item)list.getItemAtPosition(0)).stream.channel);
  assertEquals(1,list.getCount());
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertEquals("da",field.input.getText().toString());
  assertEquals(1,list.getCount());
  FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"destinationFavorites");
  tabs.getChildAt(2).performClick();
  assertEquals(View.GONE,((View)ReflectionHelpers.getField(activity,"streamingSearchChoices")).getVisibility());
 }
 @Test public void groupSearchChoiceOnlyAppearsOnTheTvAllTab(){
  View choices=ReflectionHelpers.getField(activity,"streamingSearchChoices");
  RadioButton groups=ReflectionHelpers.getField(activity,"streamingGroups");
  RadioButton all=ReflectionHelpers.getField(activity,"streamingAll");
  for(String page:List.of("TV","Film","Serier","TV")){
   ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,page));
   assertEquals(page.equals("TV")?View.VISIBLE:View.GONE,choices.getVisibility());
   assertTrue(all.isChecked());
   if(page.equals("TV"))groups.performClick();
  }
  FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"destinationFavorites");
  tabs.getChildAt(2).performClick();
  assertEquals(View.GONE,choices.getVisibility());
 }

 @Test public void filmSearchShowsLocalThenCloudThenStreaming(){
  Library library=ReflectionHelpers.getField(activity,"library");
  library.pcloud=new PcloudAccount(PcloudAccount.EU,"user@example.org","password");
  String cloudUri=PcloudDocument.uri(library.pcloud,okhttp3.HttpUrl.get(PcloudAccount.EU+"Film.mp4"),20);
  library.mediaSources.put("Film",List.of(
   new LocalMedia("content://example/film","Film Lokal.mp4","video/mp4",false),
   new LocalMedia(cloudUri,"Film Cloud.mp4","video/mp4",false)));
  Library.Source source=library.addSource(Library.Source.m3u("Strong","https://example.org/list"));
  var channel=new Playlist.Channel("Film Strong","https://example.org/film.mp4","Gruppe",Playlist.Kind.FILM,null);
  ReflectionHelpers.setField(activity,"combinedCatalog",new CombinedCatalog(
   List.of(source),Map.of(source.id,new Catalog(List.of(channel)))));
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"Film"));
  LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");
  ListView filmList=ReflectionHelpers.getField(panel,"list");
  View groups=ReflectionHelpers.getField(activity,"groupControls");
  assertEquals(View.GONE,groups.getVisibility());
  assertEquals(0,filmList.getAdapter().getCount());
  MusicSearchField field=ReflectionHelpers.getField(activity,"destinationSearch");
  field.input.setText("F");
  assertEquals(0,filmList.getAdapter().getCount());
  field.input.setText("Film");
  var adapter=filmList.getAdapter();
  assertEquals(3,adapter.getCount());
  assertEquals("content://example/film",((FavoriteLists.Item)adapter.getItem(0)).file.uri);
  assertEquals(cloudUri,((FavoriteLists.Item)adapter.getItem(1)).file.uri);
  assertSame(channel,((FavoriteLists.Item)adapter.getItem(2)).stream.channel);
 }
 @Test public void restoringTheCatalogKeepsTheSeriesPageAndItsSearch(){
  Library library=ReflectionHelpers.getField(activity,"library");
  Library.Source source=library.addSource(Library.Source.m3u("Cache","https://example.org/catalog"));
  var episode=new Playlist.Channel("Nordlys S01E02","https://example.org/episode.mp4","",Playlist.Kind.SERIES,null);
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"Serier"));
  MusicSearchField field=ReflectionHelpers.getField(activity,"destinationSearch");
  field.input.setText("Nord");
  int generation=ReflectionHelpers.getField(activity,"catalogRestoreGeneration");
  ReflectionHelpers.callInstanceMethod(activity,"applyRestoredCatalogs",
   ReflectionHelpers.ClassParameter.from(int.class,generation),
   ReflectionHelpers.ClassParameter.from(Map.class,Map.of(source,new Catalog(List.of(episode)))));


  assertEquals("Serier",ReflectionHelpers.getField(activity,"destination"));
  View header=ReflectionHelpers.getField(activity,"destinationHeader");
  assertEquals(View.VISIBLE,header.getVisibility());
  assertEquals("Nord",field.input.getText().toString());
  LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");
  View legacyTitle=ReflectionHelpers.getField(panel,"title");
  View legacySearch=ReflectionHelpers.getField(panel,"search");
  assertEquals(View.GONE,legacyTitle.getVisibility());
  assertEquals(View.GONE,legacySearch.getVisibility());
  ListView results=ReflectionHelpers.getField(panel,"list");
  assertEquals(4,results.getCount());
 }

 @Test public void seriesSearchPrioritizesMatchingXtreamEpisodesBeforeTheRestOfTheCatalog() throws Exception {
  var releaseBackground=new java.util.concurrent.CountDownLatch(1);
  server.setDispatcher(new okhttp3.mockwebserver.Dispatcher(){
   @Override public MockResponse dispatch(RecordedRequest request)throws InterruptedException{
    String id=request.getRequestUrl().queryParameter("series_id");
    if("1".equals(id))releaseBackground.await(8,TimeUnit.SECONDS);
    return new MockResponse().setBody("{\"episodes\":{\"1\":[{\"id\":101,\"title\":\"Hjemkomst\"}]}}");
   }
  });
  try{
   Library library=ReflectionHelpers.getField(activity,"library");
   Library.Source source=library.addSource(Library.Source.xtream("Test",server.url("/").toString(),"user","pass"));
   var unrelated=new Playlist.Channel("Anden serie","","",Playlist.Kind.SERIES,"1");
   var match=new Playlist.Channel("Nordlys","","",Playlist.Kind.SERIES,"2");
   var catalog=new CombinedCatalog(List.of(source),Map.of(source.id,new Catalog(List.of(unrelated,match))));
   SeriesIndex index=ReflectionHelpers.getField(activity,"seriesIndex");
   index.configure(catalog,library.sources);
   ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"Serier"));
   assertEquals("1",server.takeRequest(3,TimeUnit.SECONDS).getRequestUrl().queryParameter("series_id"));
   MusicSearchField field=ReflectionHelpers.getField(activity,"destinationSearch");
   field.input.setText("Nord");
   assertEquals("2",server.takeRequest(3,TimeUnit.SECONDS).getRequestUrl().queryParameter("series_id"));
   LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");
   ListView results=ReflectionHelpers.getField(panel,"list");
   long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
   while(results.getCount()<4&&System.nanoTime()<deadline){
    Thread.sleep(10);
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50));
   }
   assertEquals(4,results.getCount());
   assertTrue(((FavoriteLists.Item)results.getItemAtPosition(3)).name().contains("Hjemkomst"));
   index.configure(catalog,library.sources);
   assertEquals(1,index.searchEpisodes("Nord",20).size());
  }finally{
   releaseBackground.countDown();
  }
 }

 @Test public void seriesSearchShowsTitlesAboveEpisodesAndBrowsesSeasons(){
  Library library=ReflectionHelpers.getField(activity,"library");
  Library.Source source=library.addSource(Library.Source.m3u("M3U","https://example.org/list"));
  var episode=new Playlist.Channel("Nordlys S02E03 – Hjemkomst","https://example.org/series/03.mp4","",Playlist.Kind.SERIES,null);
  var catalog=new CombinedCatalog(List.of(source),Map.of(source.id,new Catalog(List.of(episode))));
  ReflectionHelpers.setField(activity,"combinedCatalog",catalog);
  SeriesIndex index=ReflectionHelpers.getField(activity,"seriesIndex");
  index.configure(catalog,library.sources);
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"Serier"));
  LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");
  ListView results=ReflectionHelpers.getField(panel,"list");
  assertEquals(0,results.getAdapter().getCount());
  MusicSearchField field=ReflectionHelpers.getField(activity,"destinationSearch");
  field.input.setText("Nord");
  var adapter=results.getAdapter();
  assertEquals(4,adapter.getCount());
  assertEquals("Serier",((TextView)adapter.getView(0,null,results)).getText().toString());
  assertFalse(adapter.isEnabled(0));
  assertEquals("Nordlys",((FavoriteLists.Item)adapter.getItem(1)).stream.channel.name);
  assertEquals("Episoder",((TextView)adapter.getView(2,null,results)).getText().toString());
  assertFalse(adapter.isEnabled(2));
  assertSame(episode,((FavoriteLists.Item)adapter.getItem(3)).stream.channel);
  results.performItemClick(null,1,1);
  assertEquals(1,adapter.getCount());
  assertEquals("Sæson 2",((TextView)adapter.getView(0,null,results)).getText().toString());
  results.performItemClick(null,0,0);
  assertSame(episode,((FavoriteLists.Item)adapter.getItem(0)).stream.channel);
  assertTrue(panel.back());
  assertEquals("Sæson 2",((TextView)adapter.getView(0,null,results)).getText().toString());
  assertTrue(panel.back());
  assertEquals(4,adapter.getCount());
  field.input.setText("\"Hjemkomst\"");
  assertEquals(2,adapter.getCount());
  assertEquals("Episoder",((TextView)adapter.getView(0,null,results)).getText().toString());
  assertSame(episode,((FavoriteLists.Item)adapter.getItem(1)).stream.channel);
 }
 @Test public void addingM3uSourceRendersChannelAndLogoWithoutCrashing() throws Exception {
  loadM3u();ListView list=ReflectionHelpers.getField(activity,"list");
  assertEquals(1,list.getAdapter().getCount());View row=list.getAdapter().getView(0,null,list);
  assertEquals(1,storage.saved.sources.size());assertTrue(views(row,TextView.class).stream().anyMatch(view->view.getText().toString().equals("DR 1")));
 }
 @Test public void addingXtreamToTvUsesTheSelectedAdditionalSections() throws Exception {
  for(String body:new String[]{"{\"user_info\":{\"auth\":1}}","[]","[{\"stream_id\":1,\"name\":\"TV\"}]","[]","[{\"stream_id\":2,\"name\":\"Film\"}]","[]","[{\"series_id\":3,\"name\":\"Serie\"}]"})
   server.enqueue(new MockResponse().setBody(body));
  sourceDialog(true);
  View form=dialog().getWindow().getDecorView();
  List<EditText> fields=views(form,EditText.class);
  fields.get(0).setText("Xtream");fields.get(1).setText(server.url("/").toString());fields.get(2).setText("user");fields.get(3).setText("password");
  clickText(form,R.string.source_also_series);
  dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  awaitLoadAndRender();
  Library.Source source=storage.saved.sources.get(0);
  assertTrue(source.xtream);
  assertTrue(source.includes(Playlist.Kind.TV));
  assertFalse(source.includes(Playlist.Kind.FILM));
  assertTrue(source.includes(Playlist.Kind.SERIES));
 }
 @Test public void loadedChannelCanBeFavoritedAndSelectedAsStartupList() throws Exception {
  loadM3u();ListView list=ReflectionHelpers.getField(activity,"list");View row=list.getAdapter().getView(0,null,list);
  views(row,ImageButton.class).get(0).performClick();assertEquals(1,storage.saved.favorites.size());
  views(activity.getWindow().getDecorView(),AppCompatCheckBox.class).get(0).setChecked(true);assertTrue(storage.saved.favoritesOnStart);
 }
 @Test public void favoritesHideFiltersAndCountAndShowEveryContentType() throws Exception {
  loadM3u();Library library=ReflectionHelpers.getField(activity,"library");String sourceId=library.sources.get(0).id;
  library.toggleFavorite(new Library.Entry(sourceId,new Playlist.Channel("TV","https://example.com/live","DK")));
  library.toggleFavorite(new Library.Entry(sourceId,new Playlist.Channel("Film","https://example.com/movie.mp4","Film",Playlist.Kind.FILM,null)));
  library.toggleFavorite(new Library.Entry(sourceId,new Playlist.Channel("Serie","https://example.com/episode.mp4","Serier",Playlist.Kind.SERIES,null)));
  clickText(activity.getWindow().getDecorView(),R.string.favorites);
  ListView list=ReflectionHelpers.getField(activity,"list");assertEquals(3,list.getAdapter().getCount());
  for(String name:new String[]{"search","groups","sections","status"}) {
   View control=ReflectionHelpers.getField(activity,name);assertEquals(name,View.GONE,control.getVisibility());
  }
  TextView status=ReflectionHelpers.getField(activity,"status");assertEquals("",status.getText().toString());
  View row=list.getAdapter().getView(0,null,list);
  List<TextView> labels=views(row,TextView.class);assertEquals("TV",labels.get(0).getText().toString());
  assertEquals(View.GONE,labels.get(1).getVisibility());
  clickText(activity.getWindow().getDecorView(),R.string.library);
  for(String name:new String[]{"search","groups","sections"}) {View control=ReflectionHelpers.getField(activity,name);assertEquals(name,View.VISIBLE,control.getVisibility());}
 }
 @Test public void onlyTheActivelyPlayingVideoRowHasAWhiteDot() {
  FavoriteListView list=sampleFavorites();java.util.List<Library.Entry> items=ReflectionHelpers.getField(activity,"visible");
  java.util.concurrent.atomic.AtomicBoolean audible=new java.util.concurrent.atomic.AtomicBoolean(true);
  androidx.media3.exoplayer.ExoPlayer fake=(androidx.media3.exoplayer.ExoPlayer)java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{androidx.media3.exoplayer.ExoPlayer.class},(proxy,method,args)->method.getName().equals("isPlaying")?audible.get():null);
  ReflectionHelpers.setField(activity,"selected",items.get(0).channel);ReflectionHelpers.setField(activity,"player",fake);
  try {
   View first=list.getAdapter().getView(0,null,list),other=list.getAdapter().getView(1,null,list);
   assertEquals(View.VISIBLE,first.findViewWithTag("now_playing_dot").getVisibility());assertEquals(View.INVISIBLE,other.findViewWithTag("now_playing_dot").getVisibility());
   audible.set(false);first=list.getAdapter().getView(0,first,list);assertEquals(View.INVISIBLE,first.findViewWithTag("now_playing_dot").getVisibility());
  } finally {ReflectionHelpers.setField(activity,"player",null);ReflectionHelpers.setField(activity,"selected",null);}
 }
 @Test public void backgroundVideoExposesMediaSessionAndNotificationControls() throws Exception {
  startTestPlayback();androidx.media3.exoplayer.ExoPlayer player=ReflectionHelpers.getField(activity,"player");
  activity.onPause();android.app.NotificationManager manager=(android.app.NotificationManager)activity.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
  android.app.Notification notification=Shadows.shadowOf(manager).getNotification(2002);assertNotNull(notification);assertNotNull(notification.extras.getParcelable(android.app.Notification.EXTRA_MEDIA_SESSION));assertEquals(2,notification.actions.length);
  androidx.media3.session.MediaSession session=ReflectionHelpers.getField(activity,"videoSession");assertSame(player,session.getPlayer());assertNotNull(player.getMediaMetadata().artworkData);
  notification.actions[0].actionIntent.send();Shadows.shadowOf(Looper.getMainLooper()).idle();assertFalse(player.getPlayWhenReady());
  notification=Shadows.shadowOf(manager).getNotification(2002);notification.actions[0].actionIntent.send();Shadows.shadowOf(Looper.getMainLooper()).idle();assertTrue(player.getPlayWhenReady());
  notification.actions[1].actionIntent.send();Shadows.shadowOf(Looper.getMainLooper()).idle();assertEquals(View.GONE,ReflectionHelpers.<PlaybackPanel>getField(activity,"playbackPanel").getVisibility());assertNull(Shadows.shadowOf(manager).getNotification(2002));
 }
 @Test public void radioNotificationOpensRadioFavoritesAndExitsFullscreen() {
  startTestPlayback();ReflectionHelpers.callInstanceMethod(activity,"enterFullscreen");assertTrue(ReflectionHelpers.<Boolean>getField(activity,"fullscreen"));
  activity.onNewIntent(new android.content.Intent(activity,MainActivity.class).putExtra("openRadio",true));
  assertFalse(ReflectionHelpers.<Boolean>getField(activity,"fullscreen"));assertTrue(ReflectionHelpers.<Boolean>getField(activity,"radioMode"));
  RadioPanel radio=ReflectionHelpers.getField(activity,"radioPanel");assertEquals(View.VISIBLE,radio.getVisibility());assertTrue(ReflectionHelpers.<Boolean>getField(radio,"favorites"));
 }
 @Test public void streamingServiceCombinesAllSourcesWithoutPicker() throws Exception {
  Library library=ReflectionHelpers.getField(activity,"library");Library.Source first=library.addSource(Library.Source.m3u("First",server.url("/first.m3u").toString()));Library.Source second=library.addSource(Library.Source.m3u("Second",server.url("/second.m3u").toString()));
  server.setDispatcher(new Dispatcher(){@Override public MockResponse dispatch(RecordedRequest request){String name=request.getPath().startsWith("/first")?"First channel":"Second channel";return new MockResponse().setBody("#EXTM3U\n#EXTINF:-1,"+name+"\nhttps://example.com/"+name.replace(' ','_')+".ts\n");}});
  clickText(activity.getWindow().getDecorView(),R.string.favorites);clickText(activity.getWindow().getDecorView(),R.string.library);awaitLoadAndRender();assertEquals(2,server.getRequestCount());
  List<Library.Entry> entries=ReflectionHelpers.getField(activity,"visible");assertEquals(2,entries.size());assertEquals(first.id,entries.get(0).sourceId);assertEquals(second.id,entries.get(1).sourceId);assertFalse(ReflectionHelpers.<Boolean>getField(activity,"favoritesMode"));assertEquals("Streaming",ReflectionHelpers.<TextView>getField(activity,"pageTitle").getText().toString());
  clickText(activity.getWindow().getDecorView(),R.string.library);assertEquals(2,server.getRequestCount());
 }
 @Test public void streamingServiceOpensSingleSourceWithoutPicker() throws Exception {
  Library library=ReflectionHelpers.getField(activity,"library");library.addSource(Library.Source.m3u("Only",server.url("/only.m3u").toString()));
  server.enqueue(new MockResponse().setBody("#EXTM3U\n#EXTINF:-1,Only channel\nhttps://example.com/live.ts\n"));
  clickText(activity.getWindow().getDecorView(),R.string.favorites);
  clickText(activity.getWindow().getDecorView(),R.string.library);awaitLoadAndRender();
  RecordedRequest request=server.takeRequest(5,TimeUnit.SECONDS);assertNotNull(request);assertEquals("/only.m3u",request.getPath());assertEquals(1,ReflectionHelpers.<List<Library.Entry>>getField(activity,"visible").size());assertEquals(library.sources.get(0).id,ReflectionHelpers.<List<Library.Entry>>getField(activity,"visible").get(0).sourceId);
 }
 private void startTestPlayback() {
  server.enqueue(new MockResponse().setResponseCode(404));
  Playlist.Channel channel=new Playlist.Channel("Test",server.url("/live.ts").toString(),"DK");
  ReflectionHelpers.callInstanceMethod(activity,"play",ReflectionHelpers.ClassParameter.from(Playlist.Channel.class,channel));
 }
 private View control(View root,int description) {
  String label=activity.getString(description);
  for(View view:views(root,View.class)) if(label.contentEquals(view.getContentDescription()==null?"":view.getContentDescription())) return view;
  throw new AssertionError("Missing control "+label);
 }
 @Test public void lastVideoOnlyStartsWhenAutoPlayIsEnabledAndResumesPosition() {
  Library library=ReflectionHelpers.getField(activity,"library");
  library.lastPlayed=new Playlist.Channel("Film",server.url("/movie.mp4").toString(),"",Playlist.Kind.FILM,null);library.lastPlayedPosition=42000;
  ReflectionHelpers.callInstanceMethod(activity,"restoreLastPlayback");assertNull(ReflectionHelpers.getField(activity,"player"));
  library.autoPlayLast=true;server.enqueue(new MockResponse().setResponseCode(404));
  ReflectionHelpers.callInstanceMethod(activity,"restoreLastPlayback");
  androidx.media3.exoplayer.ExoPlayer player=ReflectionHelpers.getField(activity,"player");assertNotNull(player);assertTrue(player.getPlayWhenReady());assertEquals(42000,player.getCurrentPosition());
  assertEquals(library.lastPlayed.url,storage.saved.lastPlayed.url);assertEquals(42000,storage.saved.lastPlayedPosition);
 }
 @Test public void switchingVideosResetsTheSavedPosition() {
  startTestPlayback();androidx.media3.exoplayer.ExoPlayer player=ReflectionHelpers.getField(activity,"player");player.seekTo(90000);
  Playlist.Channel next=new Playlist.Channel("New film",server.url("/next.mp4").toString(),"",Playlist.Kind.FILM,null);
  server.enqueue(new MockResponse().setResponseCode(404));ReflectionHelpers.callInstanceMethod(activity,"play",ReflectionHelpers.ClassParameter.from(Playlist.Channel.class,next));
  assertEquals(0,storage.saved.lastPlayedPosition);assertEquals(next.url,storage.saved.lastPlayed.url);
 }
 private void confirmVideoSwitch(int question){
  AlertDialog confirmation=dialog();
  assertTrue(views(confirmation.getWindow().getDecorView(),TextView.class).stream()
   .anyMatch(label->activity.getString(question).contentEquals(label.getText())));
  confirmation.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  Shadows.shadowOf(Looper.getMainLooper()).idle();
 }
 @Test public void audioOnlyModeKeepsThePlayerAndRestoresVideo(){
  startTestPlayback();
  androidx.media3.exoplayer.ExoPlayer player=ReflectionHelpers.getField(activity,"player");
  PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  long position=player.getCurrentPosition();
  View audio=ReflectionHelpers.getField(panel,"audioMode");
  audio.performClick();
  dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
  Shadows.shadowOf(Looper.getMainLooper()).idle();
  assertFalse(player.getTrackSelectionParameters().disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_VIDEO));
  audio.performClick();
  confirmVideoSwitch(R.string.confirm_video_audio_only);
  assertTrue(player.getTrackSelectionParameters().disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_VIDEO));
  assertEquals(View.GONE,panel.getVisibility());
  assertSame(player,ReflectionHelpers.getField(activity,"player"));
  assertEquals(position,player.getCurrentPosition());
  RadioBar card=ReflectionHelpers.getField(activity,"miniBar");
  card.refresh();
  View controls=ReflectionHelpers.getField(card,"videoControls");
  View video=control(controls,R.string.video_show_picture);
  assertEquals(View.VISIBLE,video.getVisibility());
  video.performClick();
  confirmVideoSwitch(R.string.confirm_video_and_audio);
  assertFalse(player.getTrackSelectionParameters().disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_VIDEO));
  assertEquals(View.VISIBLE,panel.getVisibility());
  assertSame(player,ReflectionHelpers.getField(activity,"player"));
 }

 @Test public void cloudAllOpensWithoutFocusingTheSearchField(){
  for(String page:List.of("TV","Cloud")){
   ReflectionHelpers.callInstanceMethod(activity,"openDestination",
    ReflectionHelpers.ClassParameter.from(String.class,page),
    ReflectionHelpers.ClassParameter.from(Boolean.class,false));
   MusicSearchField search=ReflectionHelpers.getField(activity,"destinationSearch");
   assertEquals(page.equals("TV"),search.input.hasFocus());
  }
 }

 @Test public void pcloudLoginDialogAllowsTheSoftKeyboard(){
  ReflectionHelpers.callInstanceMethod(activity,"pickCloudMedia",
   ReflectionHelpers.ClassParameter.from(String.class,"Podcast"),
   ReflectionHelpers.ClassParameter.from(boolean.class,true));
  var dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
  assertNotNull(dialog);
  assertEquals(1,views(dialog.getWindow().getDecorView(),android.webkit.WebView.class).size());
  var attributes=dialog.getWindow().getAttributes();
  assertEquals(0,attributes.flags&android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
  assertEquals(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
   attributes.softInputMode&android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST);
  dialog.dismiss();
 }

 @Test public void streamedVideosAdvanceInTheSameOrderFromTheListAndRecents(){
  var kind=Playlist.Kind.FILM;
  var first=FavoriteLists.of(new Library.Entry("source",
   new Playlist.Channel("First",server.url("/first.mp4").toString(),"",kind,null)));
  var second=FavoriteLists.of(new Library.Entry("source",
   new Playlist.Channel("Second",server.url("/second.mp4").toString(),"",kind,null)));
  for(boolean recent:new boolean[]{false,true}){
   server.enqueue(new MockResponse().setResponseCode(404));
   server.enqueue(new MockResponse().setResponseCode(404));
   ReflectionHelpers.callInstanceMethod(activity,"playListedVideo",
    ReflectionHelpers.ClassParameter.from(Playlist.Kind.class,kind),
    ReflectionHelpers.ClassParameter.from(FavoriteLists.Item.class,first),
    ReflectionHelpers.ClassParameter.from(List.class,recent?List.of(first):List.of(first,second)),
    ReflectionHelpers.ClassParameter.from(boolean.class,recent));
   assertEquals(first.stream.channel,ReflectionHelpers.getField(activity,"selected"));
   PlaybackHistory.record(activity,second.stream.channel.url,45000,120000,false,true);
   ReflectionHelpers.callInstanceMethod(activity,"advanceVideoQueue",
    ReflectionHelpers.ClassParameter.from(String.class,first.stream.channel.url));
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   Playlist.Channel playing=ReflectionHelpers.getField(activity,"selected");
   assertEquals(second.stream.channel.url,playing.url);
   assertEquals(0,storage.saved.lastPlayedPosition);
  }
 }

 @Test public void browsingMusicKeepsTheVideoPlayingThroughTheActivityChange(){
  startTestPlayback();
  androidx.media3.exoplayer.ExoPlayer player=ReflectionHelpers.getField(activity,"player");
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",
   ReflectionHelpers.ClassParameter.from(String.class,"Musik"));
  activity.onPause();
  activity.onStop();
  assertTrue(player.getPlayWhenReady());
  assertSame(player,ReflectionHelpers.getField(activity,"player"));
 }

 @Test public void miniPlayerIsAvailableAwayFromTheVideosOriginalPage(){
  startTestPlayback();
  Library library=ReflectionHelpers.getField(activity,"library");
  library.miniPlayer=true;
  Shadows.shadowOf(activity.getPackageManager()).setSystemFeature(
   android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE,true);
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",
   ReflectionHelpers.ClassParameter.from(String.class,"Radio"));
  assertFalse(ReflectionHelpers.<Boolean>callInstanceMethod(activity,"onVideoPage"));
  assertSame(ReflectionHelpers.getField(activity,"player"),activity.miniPlayerSource());
 }
 @Test public void switchingAppsPausesVideoAndKeepsTheSelection(){
  startTestPlayback();
  androidx.media3.exoplayer.ExoPlayer player=ReflectionHelpers.getField(activity,"player");
  assertTrue(player.getPlayWhenReady());
  Object selected=ReflectionHelpers.getField(activity,"selected");
  activity.onPause();
  assertFalse(player.getPlayWhenReady());
  assertSame(selected,ReflectionHelpers.getField(activity,"selected"));
  assertSame(player,ReflectionHelpers.getField(activity,"player"));
 }

 @Test public void switchingAppsKeepsVideoInAudioOnlyModePlaying(){
  startTestPlayback();
  PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  ((View)ReflectionHelpers.getField(panel,"audioMode")).performClick();
  confirmVideoSwitch(R.string.confirm_video_audio_only);
  androidx.media3.exoplayer.ExoPlayer player=ReflectionHelpers.getField(activity,"player");
  activity.onPause();
  assertTrue(player.getPlayWhenReady());
 }

 @Test public void selectingAPodcastWithProgressAsksWhereToStart(){
  var file=new LocalMedia("content://test/saved-episode","Episode.mp3","audio/mpeg",false).asPodcast();
  PlaybackHistory.record(activity,file.uri,32000,120000,false,true);
  var application=Shadows.shadowOf(activity.getApplication());
  for(boolean resume:new boolean[]{true,false}){
   ReflectionHelpers.callInstanceMethod(activity,"chooseLocalPlayback",
    ReflectionHelpers.ClassParameter.from(LocalMedia.class,file),
    ReflectionHelpers.ClassParameter.from(List.class,List.of(file)));
   assertNull(application.getNextStartedService());
   AlertDialog choice=dialog();
   assertEquals(activity.getString(R.string.playback_continue),choice.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
   assertEquals(activity.getString(R.string.playback_restart),choice.getButton(AlertDialog.BUTTON_NEGATIVE).getText().toString());
   choice.getButton(resume?AlertDialog.BUTTON_POSITIVE:AlertDialog.BUTTON_NEGATIVE).performClick();
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   var service=application.getNextStartedService();
   assertNotNull(service);
   assertEquals(LocalAudioService.class.getName(),service.getComponent().getClassName());
   assertEquals(resume?32000L:0L,service.getLongExtra("position",-1));
  }
 }

 @Test public void selectingAnAudioFileStartsPlaybackWithoutOpeningFullscreen(){
  var file=new LocalMedia("content://test/song","Song.mp3","audio/mpeg",false);
  ReflectionHelpers.callInstanceMethod(activity,"playLocal",
   ReflectionHelpers.ClassParameter.from(LocalMedia.class,file),
   ReflectionHelpers.ClassParameter.from(long.class,0L),
   ReflectionHelpers.ClassParameter.from(List.class,List.of(file)));
  var application=Shadows.shadowOf(activity.getApplication());
  var service=application.getNextStartedService();
  assertNotNull(service);
  assertEquals(LocalAudioService.class.getName(),service.getComponent().getClassName());
  assertNull(application.getNextStartedActivity());
 }

 @Test public void videoAudioCardOpensFullscreenAudioAndCanReturnToPicture(){
  startTestPlayback();
  PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  ImageButton audioMode=ReflectionHelpers.getField(panel,"audioMode");
  assertEquals(R.drawable.ic_video_audio_only,Shadows.shadowOf(audioMode.getDrawable()).getCreatedFromResId());
  audioMode.performClick();
  confirmVideoSwitch(R.string.confirm_video_audio_only);
  RadioBar card=ReflectionHelpers.getField(activity,"miniBar");
  card.performClick();
  RadioBar fullAudio=ReflectionHelpers.getField(activity,"fullscreenAudio");
  FrameLayout host=ReflectionHelpers.getField(activity,"fullscreenHost");
  assertNotNull(fullAudio);
  assertSame(host,fullAudio.getParent());
  View logo=ReflectionHelpers.getField(fullAudio,"artwork");
  assertEquals(1f,((android.widget.LinearLayout.LayoutParams)logo.getLayoutParams()).weight,0f);
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertNull(ReflectionHelpers.getField(activity,"fullscreenAudio"));
  assertEquals(View.GONE,panel.getVisibility());
  card.performClick();
  fullAudio=ReflectionHelpers.getField(activity,"fullscreenAudio");
  fullAudio.refresh();
  ImageButton pictureButton=ReflectionHelpers.getField(fullAudio,"showVideo");
  assertEquals(R.drawable.ic_transport_video,Shadows.shadowOf(pictureButton.getDrawable()).getCreatedFromResId());
  assertEquals(View.VISIBLE,pictureButton.getVisibility());
  assertSame(ReflectionHelpers.getField(fullAudio,"audioControls"),pictureButton.getParent());
  pictureButton.performClick();
  confirmVideoSwitch(R.string.confirm_video_and_audio);
  assertNull(ReflectionHelpers.getField(activity,"fullscreenAudio"));
  assertSame(host,panel.getParent());
  assertFalse(ReflectionHelpers.<Boolean>getField(activity,"videoAudioOnly"));
 }

 @Test public void fullscreenVideoShowsSeparateTimesBelowTimelineAndAboveButtons(){
  PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  LinearLayout controls=ReflectionHelpers.getField(panel,"controls");
  LinearLayout progress=ReflectionHelpers.getField(panel,"progress");
  View buttons=ReflectionHelpers.getField(panel,"buttons");
  SeekBar timeline=ReflectionHelpers.getField(panel,"timeline");
  PlaybackTimes times=ReflectionHelpers.getField(panel,"times");
  panel.fullscreenLayout(true);
  assertEquals(LinearLayout.VERTICAL,progress.getOrientation());
  assertTrue(progress.indexOfChild(timeline)<progress.indexOfChild(times));
  assertTrue(controls.indexOfChild(progress)<controls.indexOfChild(buttons));
  times.update(2_920_000,3_876_000);
  assertEquals(2,times.getChildCount());
  assertEquals("48:40",((TextView)times.getChildAt(0)).getText().toString());
  assertEquals("64:36",((TextView)times.getChildAt(1)).getText().toString());
  panel.fullscreenLayout(false);
  assertEquals(View.GONE,times.getVisibility());
  assertTrue(controls.indexOfChild(buttons)<controls.indexOfChild(progress));
 }
 @Test public void videoControlsHaveEvenSpacingAndSpreadOutInFullscreen(){
  startTestPlayback();
  PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  panel.setVisibility(View.VISIBLE);
  android.widget.LinearLayout row=ReflectionHelpers.getField(panel,"buttons");
  int inlineSpacing=videoControlSpacing(panel,row,480);
  panel.fullscreenLayout(true);
  assertTrue(videoControlSpacing(panel,row,960)>inlineSpacing);
 }

 private int videoControlSpacing(PlaybackPanel panel,android.widget.LinearLayout row,int width){
  panel.showControls();
  panel.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
   View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY));
  panel.layout(0,0,width,360);
  return Math.round(assertEvenIconGaps(row,ReflectionHelpers.getField(panel,"play")));
 }

 @Test public void exitingFullscreenOnRadioReturnsVideoToCard(){
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"TV"));
  startTestPlayback();
  PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  assertEquals(View.VISIBLE,panel.getVisibility());
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"Radio"));
  RadioBar card=ReflectionHelpers.getField(activity,"miniBar");
  card.performClick();
  assertSame(ReflectionHelpers.getField(activity,"fullscreenHost"),panel.getParent());
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertEquals("Radio",ReflectionHelpers.getField(activity,"destination"));
  assertEquals(View.GONE,panel.getVisibility());
  assertEquals(View.VISIBLE,card.getVisibility());
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"TV"));
  assertEquals(View.VISIBLE,panel.getVisibility());
 }

 @Test public void miniPlayerShowsOnlyVideoAndRestoresInlineLayout() {
  startTestPlayback();PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");Object player=ReflectionHelpers.getField(activity,"player");
  activity.onPictureInPictureModeChanged(true,activity.getResources().getConfiguration());
  FrameLayout host=ReflectionHelpers.getField(activity,"fullscreenHost");assertSame(host,panel.getParent());assertFalse(panel.controlsVisible());
  assertEquals(View.GONE,((View)ReflectionHelpers.getField(activity,"drawer")).getVisibility());
  activity.onPause();assertSame(player,ReflectionHelpers.getField(activity,"player"));
  activity.onPictureInPictureModeChanged(false,activity.getResources().getConfiguration());
  assertSame(ReflectionHelpers.getField(activity,"content"),panel.getParent());assertSame(player,ReflectionHelpers.getField(activity,"player"));
 }
 @Test public void miniPlayerDismissalClosesAndroidVideoSession(){
  startTestPlayback();
  var config=activity.getResources().getConfiguration();
  activity.onPictureInPictureModeChanged(true,config);
  activity.onPause();
  activity.onPictureInPictureModeChanged(false,config);
  activity.onStop();
  assertNull(ReflectionHelpers.getField(activity,"videoSession"));
  assertNull(ReflectionHelpers.getField(activity,"selected"));
  var notifications=activity.getSystemService(android.app.NotificationManager.class);
  assertNull(Shadows.shadowOf(notifications).getNotification(2002));
 }
 @Test public void playbackTogglesSaveAndMiniPlayerRequiresDeviceSupport() {
  Shadows.shadowOf(activity.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE,true);
  assertTrue(ReflectionHelpers.<Boolean>callInstanceMethod(activity,"supportsMiniPlayer"));
  List<AppCompatCheckBox> toggles=views(activity.getWindow().getDecorView(),AppCompatCheckBox.class);
  AppCompatCheckBox auto=toggles.stream().filter(v->v.getText().toString().equals(activity.getString(R.string.auto_play_last))).reduce((a,b)->b).get();
  AppCompatCheckBox mini=toggles.stream().filter(v->v.getText().toString().equals(activity.getString(R.string.mini_player))).reduce((a,b)->b).get();
  auto.setChecked(true);mini.setChecked(true);assertTrue(storage.saved.autoPlayLast);assertTrue(storage.saved.miniPlayer);
  auto.setChecked(false);mini.setChecked(false);assertFalse(storage.saved.autoPlayLast);assertFalse(storage.saved.miniPlayer);
  assertFalse(ReflectionHelpers.<Boolean>callInstanceMethod(activity,"enterMiniPlayer"));
 }
 @Test public void homeDoesNotCountAsAnInlineVideoSource(){
  ReflectionHelpers.setField(activity,"videoPage","");
  ReflectionHelpers.setField(activity,"destination","");
  assertFalse(ReflectionHelpers.<Boolean>callInstanceMethod(activity,"onVideoPage"));
  ReflectionHelpers.setField(activity,"videoPage","Film");
  assertFalse(ReflectionHelpers.<Boolean>callInstanceMethod(activity,"onVideoPage"));
  ReflectionHelpers.setField(activity,"destination","Film");
  var favorites=(FavoriteViewSwitch)ReflectionHelpers.getField(activity,"destinationFavorites");
  ReflectionHelpers.setField(activity,"videoPageFavorites",favorites.favoritesSelected());
  assertTrue(ReflectionHelpers.<Boolean>callInstanceMethod(activity,"onVideoPage"));
 }
 @Test public void videoCardUsesTheSameButtonsInSmallerSlots(){
  PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  panel.fullscreenLayout(true);
  LinearLayout fullscreenButtons=ReflectionHelpers.getField(panel,"buttons");
  var card=panel.new CardControls(activity,()->{},()->{});
  card.sync(false);
  card.measure(View.MeasureSpec.makeMeasureSpec(280,View.MeasureSpec.EXACTLY),
   View.MeasureSpec.makeMeasureSpec(100,View.MeasureSpec.AT_MOST));
  assertEquals(fullscreenButtons.getChildCount(),card.getChildCount());
  for(int i=0;i<card.getChildCount();i++){
   View original=fullscreenButtons.getChildAt(i),compact=card.getChildAt(i);
   assertEquals(original.getContentDescription(),compact.getContentDescription());
   assertEquals(original.getVisibility(),compact.getVisibility());
   assertEquals(original.isEnabled(),compact.isEnabled());
   if(compact.getVisibility()==View.VISIBLE)assertEquals(control(card,R.string.play_action).getMeasuredWidth(),compact.getMeasuredWidth());
  }
  assertTrue(control(card,R.string.play_action).getMeasuredWidth()<=44*activity.getResources().getDisplayMetrics().density);
  card.layout(0,0,card.getMeasuredWidth(),card.getMeasuredHeight());
  View play=control(card,R.string.play_action);
  assertTrue(Math.abs(card.getWidth()-play.getLeft()-play.getRight())<=1);
  int left=0,right=0;
  for(int i=0;i<card.getChildCount();i++){
   View button=card.getChildAt(i);
   if(button==play||button.getVisibility()!=View.VISIBLE)continue;
   int iconSize=Math.round(30*activity.getResources().getDisplayMetrics().density);
   assertEquals(Math.min(iconSize,button.getWidth()),
    button.getWidth()-button.getPaddingLeft()-button.getPaddingRight());
   assertEquals(Math.min(iconSize,button.getHeight()),
    button.getHeight()-button.getPaddingTop()-button.getPaddingBottom());
   if(button.getLeft()<play.getLeft())left++;else right++;
  }
  assertTrue(Math.abs(left-right)<=1);
  assertEvenIconGaps(card,play);
 }
 private static float assertEvenIconGaps(LinearLayout row,View play){
  assertEquals(row.getWidth()/2f,(play.getLeft()+play.getRight())/2f,0.5f);
  Float previousRight=null,expectedGap=null;
  for(int i=0;i<row.getChildCount();i++){
   View button=row.getChildAt(i);
   if(button.getVisibility()!=View.VISIBLE)continue;
   float center=(button.getLeft()+button.getRight())/2f;
   float halfWidth=button.getWidth()*button.getScaleX()/2f;
   float left=center+(button instanceof PlaybackControlIcon icon?icon.inkEdge(false):-halfWidth);
   if(previousRight!=null){
    float gap=left-previousRight;
    if(expectedGap==null)expectedGap=gap;
    else assertEquals(expectedGap,gap,1.1f);
   }
   previousRight=center+(button instanceof PlaybackControlIcon icon?icon.inkEdge(true):halfWidth);
  }
  assertNotNull(expectedGap);
  assertTrue(expectedGap>0);
  return expectedGap;
 }
 @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
 @Test public void playStaysCenteredWithEqualVisibleGapsAndAnExtraButtonOnOneSide(){
  var row=new PlaybackControlRow(activity);
  View play=new View(activity);
  var previous=new PlaybackControlIcon(activity);
  previous.setImageResource(R.drawable.ic_transport_previous);
  var forward=new PlaybackControlIcon(activity);
  forward.setImageResource(R.drawable.ic_transport_forward_10);
  var next=new PlaybackControlIcon(activity);
  next.setImageResource(R.drawable.ic_transport_next);
  for(View button:List.of(previous,play,forward,next)){
   row.addView(button,new LinearLayout.LayoutParams(button==play?56:0,56,button==play?0:1));
  }
  row.setPrimary(play);
  row.measure(View.MeasureSpec.makeMeasureSpec(240,View.MeasureSpec.EXACTLY),
   View.MeasureSpec.makeMeasureSpec(56,View.MeasureSpec.EXACTLY));
  row.layout(0,0,240,56);
  assertTrue(forward.inkEdge(true)-forward.inkEdge(false)<next.inkEdge(true)-next.inkEdge(false));
  assertEvenIconGaps(row,play);
  for(int i=0;i<row.getChildCount();i++){
   View button=row.getChildAt(i);
   if(button!=play)assertEquals(30,button.getWidth()-button.getPaddingLeft()-button.getPaddingRight());
  }
 }
 @Test public void tappingFullscreenCoverOpensThePlayingListWithOneTap(){
  String key="https://example.org/cast-movie.mp4";
  PlaybackListOrigin.remember(key,new PlaybackListOrigin.MainList("Film",true,"Min film",
   List.of(),List.of(),null,-1,-1));
  PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  panel.fullscreenLayout(true);
  panel.expectCastMedia(key);
  View cover=ReflectionHelpers.getField(panel,"fullscreenCover");
  assertTrue(cover.performClick());
  assertEquals("Film",ReflectionHelpers.getField(activity,"destination"));
  MusicSearchField search=ReflectionHelpers.getField(activity,"destinationSearch");
  assertEquals("Min film",search.input.getText().toString());
 }

 @Test public void tappingFullscreenCastCoverShowsPlaybackControls(){
  PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  panel.fullscreenLayout(true);
  View cover=ReflectionHelpers.getField(panel,"fullscreenCover");
  View controls=ReflectionHelpers.getField(panel,"controls");
  assertEquals(View.GONE,controls.getVisibility());
  cover.performClick();
  assertEquals(View.VISIBLE,controls.getVisibility());
  cover.performClick();
  assertEquals(View.GONE,controls.getVisibility());
 }
 @Test public void videoPlayerShowsPlayAndPauseWithoutAStopButton() {
  boolean[] playing={true};
  PlaybackPanel panel=new PlaybackPanel(activity,new PlaybackPanel.Actions(){
   public void togglePlayback(){playing[0]=!playing[0];}
   public void toggleFullscreen(){}
   public void volumeFailed(){}
   public boolean playing(){return playing[0];}
   public boolean liveChannel(){return true;}
   public boolean fullscreen(){return false;}
   public com.google.android.gms.cast.framework.CastSession castSession(){return null;}
  });
  panel.showControls();
  assertTrue(views(panel,View.class).stream().noneMatch(view->activity.getString(R.string.stop_action).equals(view.getContentDescription())));
  View transport=control(panel,R.string.pause_action);
  panel.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
   View.MeasureSpec.makeMeasureSpec(210,View.MeasureSpec.EXACTLY));
  panel.layout(0,0,panel.getMeasuredWidth(),panel.getMeasuredHeight());
  View row=(View)transport.getParent();
  assertTrue(Math.abs(row.getWidth()-transport.getLeft()-transport.getRight())<=1);
  assertEquals(transport.getWidth(),transport.getHeight());
  assertTrue(transport.getBackground().isStateful());
  transport.performClick();
  assertFalse(playing[0]);
  panel.refresh();
  assertEquals(activity.getString(R.string.play_action),transport.getContentDescription());
  transport.performClick();
  assertTrue(playing[0]);
 }
 @Test public void tappingAndroidPlayerOpensTheSameVideoFullscreenAfterPictureInPicture(){
  startTestPlayback();
  Object player=ReflectionHelpers.getField(activity,"player");
  android.content.res.Configuration config=activity.getResources().getConfiguration();
  activity.onPictureInPictureModeChanged(true,config);

  android.content.Intent tap=new android.content.Intent(activity,MainActivity.class).putExtra("openFullPlayer",true);
  activity.onNewIntent(tap);
  ReflectionHelpers.callInstanceMethod(activity,"openNotificationPlayer");
  assertFalse(ReflectionHelpers.<Boolean>getField(activity,"fullscreen"));
  assertTrue(ReflectionHelpers.<Boolean>getField(activity,"notificationPlayerRequested"));

  activity.onPictureInPictureModeChanged(false,config);
  ReflectionHelpers.callInstanceMethod(activity,"openNotificationPlayer");
  assertTrue(ReflectionHelpers.<Boolean>getField(activity,"fullscreen"));
  assertFalse(tap.hasExtra("openFullPlayer"));
  assertSame(player,ReflectionHelpers.getField(activity,"player"));
  PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  assertSame(ReflectionHelpers.getField(activity,"fullscreenHost"),panel.getParent());
 }
 @Test public void fullscreenAndBackKeepTheSamePlayer() {
  startTestPlayback();PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");Object player=ReflectionHelpers.getField(activity,"player");
  if(!panel.controlsVisible()) panel.video.performClick();control(panel,R.string.fullscreen_action).performClick();
  assertTrue(ReflectionHelpers.<Boolean>getField(activity,"fullscreen"));
  FrameLayout host=ReflectionHelpers.getField(activity,"fullscreenHost");assertSame(host,panel.getParent());
  assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,activity.getRequestedOrientation());
  control(panel,R.string.video_orientation_landscape).performClick();
  assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,activity.getRequestedOrientation());
  assertSame(player,ReflectionHelpers.getField(activity,"player"));
  control(panel,R.string.video_orientation_portrait).performClick();
  assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,activity.getRequestedOrientation());
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertFalse(ReflectionHelpers.<Boolean>getField(activity,"fullscreen"));assertSame(player,ReflectionHelpers.getField(activity,"player"));
  assertSame(ReflectionHelpers.getField(activity,"content"),panel.getParent());
 }
 @Test public void videoControlsUseDeviceMusicStreamWithoutMuteOrVolumeSlider() {
  startTestPlayback();PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  android.media.AudioManager audio=(android.media.AudioManager)activity.getSystemService(android.content.Context.AUDIO_SERVICE);
  panel.video.performClick();audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,3,0);panel.refresh();
  assertEquals(android.media.AudioManager.STREAM_MUSIC,activity.getVolumeControlStream());
  assertEquals(1,views(panel,SeekBar.class).size()); // Only the playback timeline remains.
  for(android.widget.ImageButton button:views(panel,android.widget.ImageButton.class)){
   assertNotEquals(activity.getString(R.string.mute_action),button.getContentDescription());
   assertNotEquals(activity.getString(R.string.unmute_action),button.getContentDescription());
  }
 }
 @Test public void fullscreenVideoUsesWholeViewportAndHidesControlsAutomatically() {
  startTestPlayback();PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  if(!panel.controlsVisible()) panel.video.performClick();control(panel,R.string.fullscreen_action).performClick();
  FrameLayout host=ReflectionHelpers.getField(activity,"fullscreenHost");
  host.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));host.layout(0,0,1920,1080);
  assertEquals(1920,panel.video.getWidth());assertEquals(1080,panel.video.getHeight());
  assertEquals(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,panel.video.getResizeMode());
  LinearLayout overlay=ReflectionHelpers.getField(panel,"controls");assertEquals(View.GONE,overlay.getVisibility());
  assertFalse(panel.video.isControllerFullyVisible());
  panel.video.performClick();assertEquals(View.VISIBLE,overlay.getVisibility());
  Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(3000));
  assertEquals(View.GONE,overlay.getVisibility());assertFalse(panel.video.isControllerFullyVisible());
  assertTrue((activity.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)!=0);
  int ui=activity.getWindow().getDecorView().getSystemUiVisibility();
  assertTrue((ui & View.SYSTEM_UI_FLAG_FULLSCREEN)!=0);assertTrue((ui & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION)!=0);
  activity.onWindowFocusChanged(true);assertTrue((activity.getWindow().getDecorView().getSystemUiVisibility() & View.SYSTEM_UI_FLAG_FULLSCREEN)!=0);
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertEquals(View.GONE,overlay.getVisibility());assertEquals(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,panel.video.getResizeMode());
  assertTrue((activity.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)!=0);
  ReflectionHelpers.callInstanceMethod(activity,"stopPlaybackState");assertEquals(0,activity.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
 }
 @Test public void inlinePlayerStartsCleanAndTapControlsAutoHideWithoutChangingViewport() {
  startTestPlayback();PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");
  assertFalse(panel.controlsVisible());assertFalse(panel.video.getUseController());
  TextView status=ReflectionHelpers.getField(activity,"status");assertEquals(View.GONE,status.getVisibility());
  panel.measure(View.MeasureSpec.makeMeasureSpec(900,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1500,View.MeasureSpec.AT_MOST));panel.layout(0,0,panel.getMeasuredWidth(),panel.getMeasuredHeight());
  assertEquals(panel.getWidth(),panel.video.getWidth());assertEquals(panel.getHeight(),panel.video.getHeight());
  long now=android.os.SystemClock.uptimeMillis();
  android.view.MotionEvent down=android.view.MotionEvent.obtain(now,now,android.view.MotionEvent.ACTION_DOWN,10,10,0);
  android.view.MotionEvent up=android.view.MotionEvent.obtain(now,now+20,android.view.MotionEvent.ACTION_UP,10,10,0);
  panel.video.dispatchTouchEvent(down);panel.video.dispatchTouchEvent(up);down.recycle();up.recycle();
  assertTrue(panel.controlsVisible());
  int height=panel.video.getHeight();
  Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(3000));
  assertFalse(panel.controlsVisible());assertEquals(height,panel.video.getHeight());
  panel.video.performClick();assertTrue(panel.controlsVisible());panel.video.performClick();assertFalse(panel.controlsVisible());
 }
 @Test public void playbackSettingsRemainAvailableInTapOverlay() {
  startTestPlayback();PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");panel.video.performClick();
  control(panel,R.string.player_settings).performClick();
  PopupMenu menu=org.robolectric.shadows.ShadowPopupMenu.getLatestPopupMenu();assertNotNull(menu);
  menu.getMenu().performIdentifierAction(1,0);
  AlertDialog speed=dialog();ListView choices=speed.getListView();choices.performItemClick(null,5,choices.getAdapter().getItemId(5));
  androidx.media3.exoplayer.ExoPlayer player=ReflectionHelpers.getField(activity,"player");assertEquals(2f,player.getPlaybackParameters().speed,0.01f);
 }
 @Test public void fullscreenKeepsEntireVideoAndAddsSideBordersWhenNeeded() {
  startTestPlayback();PlaybackPanel panel=ReflectionHelpers.getField(activity,"playbackPanel");panel.video.performClick();control(panel,R.string.fullscreen_action).performClick();
  androidx.media3.ui.AspectRatioFrameLayout image=panel.video.findViewById(androidx.media3.ui.R.id.exo_content_frame);image.setAspectRatio(16f/9f);
  FrameLayout host=ReflectionHelpers.getField(activity,"fullscreenHost");host.measure(View.MeasureSpec.makeMeasureSpec(2400,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));host.layout(0,0,2400,1080);
  assertEquals(2400,panel.video.getWidth());assertEquals(1080,panel.video.getHeight());
  assertEquals(1920,image.getWidth());assertEquals(1080,image.getHeight());assertEquals(240,image.getLeft());
  assertFalse(panel.controlsVisible());
 }
 private String currentXml() {
  java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("yyyyMMddHHmmss",java.util.Locale.ROOT);format.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));long now=System.currentTimeMillis();
  return "<tv><channel id='dr1.dk'><display-name>DR 1</display-name></channel><programme channel='dr1.dk' start='"+format.format(new java.util.Date(now-3600000))+" +0000' stop='"+format.format(new java.util.Date(now+3600000))+" +0000'><title>Nyheder lige nu</title></programme></tv>";
 }
 private void useGuideDispatcher() {
  server.setDispatcher(new Dispatcher() {@Override public MockResponse dispatch(RecordedRequest request) {
   String path=request.getPath();if(path.contains("bad")) return new MockResponse().setResponseCode(503);
   if(path.contains("epg")) return new MockResponse().setBody(currentXml());
   return new MockResponse().setBody("#EXTM3U\n#EXTINF:-1 tvg-id=\"dr1.dk\",DR 1\nhttps://example.com/live/1.m3u8\n");
  }});
 }
 private void awaitGuides() throws Exception {
  ExecutorService executor=ReflectionHelpers.getField(activity,"epgWorker");executor.submit(()->{}).get(30,TimeUnit.SECONDS);Shadows.shadowOf(Looper.getMainLooper()).idle();
 }
 @Test public void namedGuideCanBeAssignedAndCurrentProgrammeAppearsInGrayOnFavorite() throws Exception {
  useGuideDispatcher();chooseTvSource(1);
  dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();List<EditText> guideFields=views(dialog().getWindow().getDecorView(),EditText.class);guideFields.get(0).setText("Dansk guide");guideFields.get(1).setText(server.url("/epg.xml").toString());dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();awaitGuides();
  assertEquals("Dansk guide",storage.saved.guides.get(0).name);
  sourceDialog(false);List<EditText> fields=views(dialog().getWindow().getDecorView(),EditText.class);fields.get(0).setText("Dansk TV");fields.get(1).setText(server.url("/list.m3u").toString());views(dialog().getWindow().getDecorView(),Spinner.class).get(0).setSelection(1);dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();awaitLoadAndRender();awaitGuides();
  Library library=ReflectionHelpers.getField(activity,"library");assertEquals(library.guides.get(0).id,library.sources.get(0).epgId);
  ListView list=ReflectionHelpers.getField(activity,"list");View row=list.getAdapter().getView(0,null,list);views(row,ImageButton.class).get(0).performClick();clickText(activity.getWindow().getDecorView(),R.string.favorites);
  View favorite=list.getAdapter().getView(0,null,list);List<TextView> labels=views(favorite,TextView.class);assertEquals("Nyheder lige nu",labels.get(1).getText().toString());assertEquals(View.VISIBLE,labels.get(1).getVisibility());assertEquals(android.graphics.Color.rgb(170,170,170),labels.get(1).getCurrentTextColor());
 }
 @Test public void updateAllCoversEachDistinctLinkedSource() throws Exception {
  Library settings=new Library();
  String cloud=PcloudDocument.uri(new PcloudAccount(PcloudAccount.EU,"user@example.org","password"),
   okhttp3.HttpUrl.get(PcloudAccount.EU+"Film/"),-1);
  var cloudFolder=new LocalMedia(cloud,"Cloudfilm","",true);
  var localFolder=new LocalMedia("content://docs/tree/local/document/local","Lokalfilm","",true);
  settings.localFiles.add(localFolder);
  settings.mediaSources.put("Film",List.of(localFolder,cloudFolder));
  settings.mediaSources.put("Serier",List.of(cloudFolder));
  var radio=java.util.concurrent.CompletableFuture.completedFuture(true);
  var checks=activity.sourceChecks(settings,radio);
  assertEquals(6,checks.size());
  assertEquals(1,checks.stream().filter(check->check.name().endsWith("Lokalfilm")).count());
  var inaccessible=checks.stream().filter(check->check.name().endsWith("Cloudfilm")).findFirst().orElseThrow();
  try{inaccessible.refresh().call();fail("Disconnected Cloud source must be reported");}
  catch(java.io.IOException expected){}
 }
 @Test public void updateSummaryColorsSuccessAndOnlyTheFailures(){
  var good=new MainActivity.SourceUpdate("God kilde",true);
  var bad=new MainActivity.SourceUpdate("Fejlet kilde",false);
  var success=(android.text.Spanned)activity.updateSummary(List.of(good),true);
  assertEquals("Alt er opdateret!",success.toString());
  var successColors=success.getSpans(0,success.length(),android.text.style.ForegroundColorSpan.class);
  assertEquals(1,successColors.length);
  assertEquals(0xFF81C784,successColors[0].getForegroundColor());
  var partial=(android.text.Spanned)activity.updateSummary(List.of(good,bad),true);
  var failureColors=partial.getSpans(0,partial.length(),android.text.style.ForegroundColorSpan.class);
  assertEquals(1,failureColors.length);
  assertEquals(0xFFEF7777,failureColors[0].getForegroundColor());
  assertEquals("Fejlet kilde · Opdatering mislykkedes",
   partial.subSequence(partial.getSpanStart(failureColors[0]),partial.getSpanEnd(failureColors[0])).toString());
  assertTrue(activity.updateSummary(List.of(good),false).toString().contains(activity.getString(R.string.storage_failed)));
 }
 @Test public void updateAllRefreshesEverySourceAndEveryGuideAndContinuesAfterFailures() throws Exception {
  useGuideDispatcher();Library library=ReflectionHelpers.getField(activity,"library");
  library.addSource(Library.Source.m3u("Good source",server.url("/list.m3u").toString()));library.addSource(Library.Source.m3u("Bad source",server.url("/bad-source").toString()));
  Library.Guide good=Library.Guide.create("Good guide",server.url("/epg.xml").toString());library.putGuide(good);library.putGuide(Library.Guide.create("Bad guide",server.url("/bad-epg").toString()));
  clickText(activity.getWindow().getDecorView(),R.string.update_all);
  assertEquals(0,server.getRequestCount());
  dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
  assertEquals(0,server.getRequestCount());
  clickText(activity.getWindow().getDecorView(),R.string.update_all);
  try(MockWebServer otherSources=new MockWebServer()){
   otherSources.setDispatcher(new Dispatcher(){
    @Override public MockResponse dispatch(RecordedRequest request){return new MockResponse().setResponseCode(404);}
   });
   String address=otherSources.url("/").toString();
   library.radioApiUrl=address;
   library.podcastApiUrl=address;
   library.archiveApiUrl=address;
   library.openSpotApiUrl=address;
   library.openSpotProxyUrl=address;
   dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
   while(ReflectionHelpers.<Boolean>getField(activity,"updatingAll")&&System.nanoTime()<deadline){
    Thread.sleep(10);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
   }
   assertFalse(ReflectionHelpers.<Boolean>getField(activity,"updatingAll"));
  }
  assertEquals(4,server.getRequestCount());Map<String,EpgData> schedules=ReflectionHelpers.getField(activity,"epgData");assertNotNull(schedules.get(good.id));
  TextView result=dialog().findViewById(android.R.id.message);assertTrue(result.getText().toString().contains("Bad source"));assertTrue(result.getText().toString().contains("Bad guide"));assertEquals(2,storage.saved.sources.size());
 }
 @Test public void resetRequiresYesAndNoLeavesDataUntouched() {
  android.app.ActivityManager manager=(android.app.ActivityManager)activity.getSystemService(android.content.Context.ACTIVITY_SERVICE);
  org.robolectric.shadows.ShadowActivityManager shadow=Shadows.shadowOf(manager);
  clickText(activity.getWindow().getDecorView(),R.string.reset_app);assertFalse(shadow.isApplicationUserDataCleared());
  assertEquals(activity.getString(R.string.no),dialog().getButton(AlertDialog.BUTTON_NEGATIVE).getText().toString());dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();assertFalse(shadow.isApplicationUserDataCleared());
  clickText(activity.getWindow().getDecorView(),R.string.reset_app);dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();assertTrue(shadow.isApplicationUserDataCleared());
 }
 @Test public void sourceCanBeEditedAndDeletedFromSourceMenu() throws Exception {
  useGuideDispatcher();Library library=ReflectionHelpers.getField(activity,"library");Library.Source source=library.addSource(Library.Source.m3u("Old name",server.url("/list.m3u").toString()));
  chooseTvSource(0);
  ListView list=dialog().getListView();list.getOnItemLongClickListener().onItemLongClick(list,null,0,0);dialog().getListView().performItemClick(null,0,0);
  List<EditText> fields=views(dialog().getWindow().getDecorView(),EditText.class);fields.get(0).setText("Updated name");dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();awaitLoadAndRender();assertEquals("Updated name",storage.saved.findSource(source.id).name);assertEquals(1,storage.saved.sources.size());
  chooseTvSource(0);list=dialog().getListView();list.getOnItemLongClickListener().onItemLongClick(list,null,0,0);dialog().getListView().performItemClick(null,1,1);dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();assertTrue(storage.saved.sources.isEmpty());
 }
 @Test public void guideCanBeRenamedAndDeletedWithoutDeletingItsSource() throws Exception {
  useGuideDispatcher();Library library=ReflectionHelpers.getField(activity,"library");Library.Guide guide=Library.Guide.create("Old guide",server.url("/epg.xml").toString());library.putGuide(guide);Library.Source source=library.addSource(Library.Source.m3u("TV",server.url("/list.m3u").toString()).withEpg(guide.id));
  chooseTvSource(1);dialog().getListView().performItemClick(null,0,0);
  views(dialog().getWindow().getDecorView(),EditText.class).get(0).setText("New guide");dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();awaitGuides();assertEquals("New guide",storage.saved.findGuide(guide.id).name);
  chooseTvSource(1);dialog().getListView().performItemClick(null,0,0);dialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick();dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();assertNull(storage.saved.findGuide(guide.id));assertNotNull(storage.saved.findSource(source.id));assertEquals("",storage.saved.findSource(source.id).epgId);
 }
 @Test public void addingASourceShowsLoadingDialogWithoutOpeningTheCatalogScreen()throws Exception{
  server.enqueue(new MockResponse().setBody("#EXTM3U\n#EXTINF:-1,Example\nhttps://example.org/live.m3u8\n"));
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",ReflectionHelpers.ClassParameter.from(String.class,"Film"));
  var source=Library.Source.m3u("New source",server.url("/list.m3u").toString())
   .withSections(Library.Source.section(Playlist.Kind.FILM));
  ReflectionHelpers.callInstanceMethod(activity,"loadSource",ReflectionHelpers.ClassParameter.from(Library.Source.class,source));

  AlertDialog loading=ReflectionHelpers.getField(activity,"sourceLoadingDialog");
  assertTrue(loading.isShowing());
  assertEquals("Indlæser kilde...",((TextView)loading.findViewById(android.R.id.message)).getText().toString());
  assertEquals("Film",ReflectionHelpers.getField(activity,"destination"));

  awaitLoadAndRender();
  assertFalse(loading.isShowing());
  assertEquals("Film",ReflectionHelpers.getField(activity,"destination"));
  assertNotNull(storage.saved.findSource(source.id));
 }
 @Test public void drawerOffersViewAndSourcesAndNestsTheTvGuide(){
  androidx.drawerlayout.widget.DrawerLayout drawer=ReflectionHelpers.getField(activity,"drawer");
  View menu=drawer.getChildAt(drawer.getChildCount()-1);
  assertFalse(views(menu,Button.class).stream().anyMatch(button->
   button.getText().toString().equals(activity.getString(R.string.drawer_page_sources))));
  clickText(menu,R.string.tv);
  View choices=dialog().getWindow().getDecorView();
  for(int label:new int[]{R.string.drawer_view_page,R.string.drawer_page_sources,android.R.string.cancel})
   assertTrue(views(choices,Button.class).stream().anyMatch(button->
    button.getText().toString().equals(activity.getString(label))&&button.getBackground()!=null));
  clickText(choices,R.string.drawer_page_sources);
  View sources=dialog().getWindow().getDecorView();
  for(int label:new int[]{R.string.source_xtream,R.string.source_m3u,R.string.pcloud,R.string.local_files,R.string.tv_guide_sources})
   assertTrue(views(sources,Button.class).stream().anyMatch(button->button.getText().toString().equals(activity.getString(label))));
  clickText(sources,R.string.tv_guide_sources);
  assertEquals(View.VISIBLE,dialog().getButton(AlertDialog.BUTTON_POSITIVE).getVisibility());
  assertEquals(activity.getString(R.string.add_epg),dialog().getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
  dialog().dismiss();
  chooseDrawerPage(R.string.films,0);
  assertEquals("Film",ReflectionHelpers.getField(activity,"destination"));
 }
 @Test public void drawerContainsAllFormerSettingsAndSourceCancelIsBelowXtream() {
  View root=activity.getWindow().getDecorView();
  for(int label:new int[]{R.string.tv,R.string.update_all,R.string.reset_app}) assertTrue(views(root,Button.class).stream().anyMatch(button->button.getText().toString().equals(activity.getString(label))));
  assertTrue(views(root,AppCompatCheckBox.class).get(0).getText().toString().equals(activity.getString(R.string.start_favorites)));
  chooseTvSource(0);View dialogRoot=dialog().getWindow().getDecorView();
  List<Button> actions=new ArrayList<>();for(Button button:views(dialogRoot,Button.class)) if(button.getVisibility()==View.VISIBLE && !button.getText().toString().isEmpty()) actions.add(button);
  assertEquals(3,actions.size());assertEquals(activity.getString(R.string.add_m3u),actions.get(0).getText().toString());assertEquals(activity.getString(R.string.xtream_login),actions.get(1).getText().toString());assertEquals(activity.getString(android.R.string.cancel),actions.get(2).getText().toString());
  assertSame(actions.get(1).getParent(),actions.get(2).getParent());assertEquals(LinearLayout.VERTICAL,((LinearLayout)actions.get(2).getParent()).getOrientation());
  actions.get(2).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();assertFalse(dialog().isShowing());
 }
 @Test public void headingsHaveNoGuideTextAndCreditIsAtBottom() {
  TextView status=ReflectionHelpers.getField(activity,"status");assertEquals(View.GONE,status.getVisibility());assertEquals("",status.getText().toString());
  LinearLayout content=ReflectionHelpers.getField(activity,"content");TextView footer=(TextView)content.getChildAt(content.getChildCount()-1);
  assertEquals("Udviklet af Lars Gade",footer.getText().toString());assertEquals(android.view.Gravity.CENTER,footer.getGravity());
  clickText(activity.getWindow().getDecorView(),R.string.favorites);assertEquals(View.GONE,status.getVisibility());
 }
 private FavoriteListView sampleFavorites() {
  Library library=ReflectionHelpers.getField(activity,"library");var source=library.addSource(Library.Source.m3u("TV","https://example.com/list"));
  for(String name:new String[]{"One","Two","Three"}) library.toggleFavorite(new Library.Entry(source.id,new Playlist.Channel(name,"https://example.com/"+name,"DK")));
  clickText(activity.getWindow().getDecorView(),R.string.favorites);
  FavoriteListView list=ReflectionHelpers.getField(activity,"list");list.measure(View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(900,View.MeasureSpec.EXACTLY));list.layout(0,0,600,900);return list;
 }
 private void listTouch(FavoriteListView list,int action,float y) {
  long now=android.os.SystemClock.uptimeMillis();android.view.MotionEvent event=android.view.MotionEvent.obtain(now,now,action,40,y,0);list.onTouchEvent(event);event.recycle();
 }
 @Test public void favoritesHaveNoStarOrHeadingAndLongPressOffersRemoval() {
  FavoriteListView list=sampleFavorites();TextView title=ReflectionHelpers.getField(activity,"pageTitle");assertEquals(View.GONE,title.getVisibility());assertEquals("",title.getText().toString());
  View row=list.getAdapter().getView(0,null,list);assertEquals(View.GONE,views(row,ImageButton.class).get(0).getVisibility());
  list.getOnItemLongClickListener().onItemLongClick(list,list.getChildAt(0),0,0);
  PopupMenu menu=org.robolectric.shadows.ShadowPopupMenu.getLatestPopupMenu();assertNotNull(menu);assertEquals("Fjern fra favoritter",menu.getMenu().getItem(0).getTitle().toString());menu.getMenu().performIdentifierAction(menu.getMenu().getItem(0).getItemId(),0);
  assertEquals(2,storage.saved.favorites.size());assertEquals("Two",storage.saved.favorites.get(0).channel.name);
 }
 @Test public void favoriteMenuMoveDownPersistsOrder() throws Exception {
  FavoriteListView list=sampleFavorites();
  list.getOnItemLongClickListener().onItemLongClick(list,list.getChildAt(0),0,0);
  PopupMenu menu=org.robolectric.shadows.ShadowPopupMenu.getLatestPopupMenu();assertNotNull(menu);
  assertTrue(menu.getMenu().performIdentifierAction(8102,0));
  assertEquals("Two",storage.saved.favorites.get(0).channel.name);assertEquals("One",storage.saved.favorites.get(1).channel.name);
  assertEquals("One",Library.fromJson(storage.saved.toJson()).favorites.get(1).channel.name);assertNull(ReflectionHelpers.getField(activity,"player"));
 }
 @Test public void cancelledDragKeepsOriginalFavoriteOrder() {
  FavoriteListView list=sampleFavorites();float first=list.getChildAt(0).getHeight()/2f,last=list.getChildAt(2).getTop()+list.getChildAt(2).getHeight()/2f;
  listTouch(list,android.view.MotionEvent.ACTION_DOWN,first);list.getOnItemLongClickListener().onItemLongClick(list,list.getChildAt(0),0,0);listTouch(list,android.view.MotionEvent.ACTION_MOVE,last);listTouch(list,android.view.MotionEvent.ACTION_CANCEL,last);
  Library library=ReflectionHelpers.getField(activity,"library");assertEquals("One",library.favorites.get(0).channel.name);
  java.util.List<Library.Entry> visible=ReflectionHelpers.getField(activity,"visible");assertEquals("One",visible.get(0).channel.name);
 }
 @Test public void stationaryHoldOpensActionsBeforeReleaseWithoutStartingPlayback() {
  FavoriteListView list=sampleFavorites();float y=list.getChildAt(0).getTop()+list.getChildAt(0).getHeight()/2f;
  listTouch(list,android.view.MotionEvent.ACTION_DOWN,y);list.getOnItemLongClickListener().onItemLongClick(list,list.getChildAt(0),0,0);
  PopupMenu menu=org.robolectric.shadows.ShadowPopupMenu.getLatestPopupMenu();assertNotNull(menu);assertEquals("Fjern fra favoritter",menu.getMenu().getItem(0).getTitle().toString());assertNull(ReflectionHelpers.getField(activity,"player"));
 }
}
