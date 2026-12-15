package dk.stream.android;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.view.View;
import android.widget.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class LocalFilesUiTest {
 private ActivityController<MainActivity> controller;private MainActivity activity;
 @Before public void setup() {
  Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("dk.stream.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
  controller=Robolectric.buildActivity(MainActivity.class).setup();activity=controller.get();
  ReflectionHelpers.setField(activity,"store",new LibraryPersistence(){public Library load(){return new Library();}public void save(Library library){}});
 }
 @After public void close() {controller.pause().stop().destroy();}
 @Test public void androidBackGoesUpAFolderBeforeReturningHome(){
  openDestinationForBack("Lokale filer",false);
  LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");
  ArrayDeque<LocalMedia> parents=ReflectionHelpers.getField(panel,"parents");
  LocalMedia root=new LocalMedia("content://test/root","Root","",true);
  parents.add(root);
  parents.add(new LocalMedia("content://test/child","Child","",true));
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertEquals(root,parents.peekLast());
  assertEquals("Lokale filer",ReflectionHelpers.getField(activity,"destination"));

  activity.getOnBackPressedDispatcher().onBackPressed();
  assertEquals("",ReflectionHelpers.getField(activity,"destination"));
 }

 @Test public void backDeliveredBeforeTheKeyboardNavigatesUpAndThenHome(){
  openDestinationForBack("Lokale filer",false);
  LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");
  LocalMedia root=new LocalMedia("content://test/root","Root","",true);
  LocalMedia child=new LocalMedia("content://test/root/child","Child","",true);
  panel.restoreFolderPath(List.of(root,child));
  MusicSearchField search=ReflectionHelpers.getField(activity,"destinationSearch");
  assertTrue(search.input.requestFocus());

  sendBackBeforeKeyboard(search);
  assertEquals(List.of(root),panel.folderPath());
  assertEquals("Lokale filer",ReflectionHelpers.getField(activity,"destination"));

  sendBackBeforeKeyboard(search);
  assertEquals("",ReflectionHelpers.getField(activity,"destination"));
  assertFalse(search.input.hasFocus());
 }

 @Test @Config(sdk=35) public void focusedSearchTakesPriorityOverKeyboardBackOnModernAndroid(){
  openDestinationForBack("Lokale filer",false);
  controller.windowFocusChanged(true);
  MusicSearchField search=ReflectionHelpers.getField(activity,"destinationSearch");
  assertTrue(search.input.requestFocus());
  assertTrue(search.input.hasWindowFocus());
  var dispatcher=search.input.findOnBackInvokedDispatcher();
  var keyboardBack=new java.util.concurrent.atomic.AtomicBoolean();
  android.window.OnBackInvokedCallback keyboard=()->keyboardBack.set(true);
  dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,keyboard);
  try{
   android.window.OnBackInvokedCallback top=ReflectionHelpers.callInstanceMethod(dispatcher,"getTopCallback");
   assertNotNull(top);
   assertNotSame(keyboard,top);
   top.onBackInvoked();
   assertFalse(keyboardBack.get());
   assertEquals("",ReflectionHelpers.getField(activity,"destination"));
   assertNull(ReflectionHelpers.getField(search.input,"unregisterBack"));
  }finally{
   dispatcher.unregisterOnBackInvokedCallback(keyboard);
  }
 }

 private void sendBackBeforeKeyboard(MusicSearchField search){
  var down=new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.KEYCODE_BACK);
  var up=new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP,android.view.KeyEvent.KEYCODE_BACK);
  assertTrue(search.input.onKeyPreIme(down.getKeyCode(),down));
  assertTrue(search.input.onKeyPreIme(up.getKeyCode(),up));
 }

 @Test public void localBreadcrumbSkipsTheLinkedRootAndNavigatesToChildren(){
  Library library=ReflectionHelpers.getField(activity,"library");
  LocalMedia root=new LocalMedia("content://test/root","Til Stream","",true);
  LocalMedia child=new LocalMedia("content://test/root/child","Koncerter","",true);
  LocalMedia grandchild=new LocalMedia("content://test/root/child/live","Live","",true);
  library.localFiles.clear();
  library.localFiles.add(root);
  openDestinationForBack("Lokale filer",false);
  LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");
  TextView path=ReflectionHelpers.getField(panel,"path");
  assertEquals(View.GONE,path.getVisibility());

  panel.restoreFolderPath(List.of(root,child,grandchild));
  assertEquals("/Koncerter/Live/",path.getText().toString());
  android.text.Spanned text=(android.text.Spanned)path.getText();
  var links=text.getSpans(0,text.length(),android.text.style.ClickableSpan.class);
  assertEquals(1,links.length);
  links[0].onClick(path);
  assertEquals(List.of(root,child),panel.folderPath());
  assertEquals("Koncerter",path.getText().toString());
  assertTrue(panel.back());
  assertEquals(List.of(root),panel.folderPath());
  assertEquals(View.GONE,path.getVisibility());
 }

 @Test public void androidBackReturnsToThePodcastListFromASavedFolder(){
  openDestinationForBack("Podcast",true);
  FavoriteHub hub=ReflectionHelpers.getField(activity,"favoriteHub");
  ArrayDeque<LocalMedia> folders=ReflectionHelpers.getField(hub,"folders");
  folders.add(new LocalMedia("content://test/podcast","Podcast folder","",true));
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertTrue(folders.isEmpty());
  assertEquals("Podcast",ReflectionHelpers.getField(activity,"destination"));
  assertFalse(hub.isHome());
 }

 @Test public void androidBackGoesUpACloudFolder(){
  openDestinationForBack("Cloud",false);
  PcloudPanel panel=ReflectionHelpers.getField(activity,"pcloudPanel");
  ArrayDeque<okhttp3.HttpUrl> parents=ReflectionHelpers.getField(panel,"parents");
  var root=okhttp3.HttpUrl.get("https://example.com/");
  parents.add(root);
  parents.add(root.resolve("child/"));
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertEquals(root,parents.peekLast());
  assertEquals("Cloud",ReflectionHelpers.getField(activity,"destination"));
 }

 @Test public void backingOutOfAVideoFolderRestoresTheSearchThatOpenedIt(){
  Library library=ReflectionHelpers.getField(activity,"library");
  LocalMedia folder=new LocalMedia("content://test/films","Films","",true);
  library.mediaSources.put("Film",List.of(folder));
  openDestinationForBack("Film",false);
  MusicSearchField field=ReflectionHelpers.getField(activity,"destinationSearch");
  field.input.setText("film");
  LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");
  ListView list=ReflectionHelpers.getField(panel,"list");
  assertEquals(folder,((FavoriteLists.Item)list.getAdapter().getItem(0)).file);

  list.performItemClick(list.getAdapter().getView(0,null,list),0,0);
  assertEquals("",field.input.getText().toString());
  assertEquals(List.of(folder),panel.folderPath());
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertTrue(panel.folderPath().isEmpty());
  assertEquals("film",field.input.getText().toString());
  assertEquals(folder,((FavoriteLists.Item)list.getAdapter().getItem(0)).file);
 }

 @Test public void radioShowsCountriesAndStreamingRecentsStayHiddenUntilHistoryIsCleared(){
  RecentPlayback.clear(activity);
  var radio=new RadioStation("recent-radio","Recently played","https://example.org/radio","");
  LastAudio.radio(activity,radio);
  openDestinationForBack("Radio",false);
  RadioPanel radioPanel=ReflectionHelpers.getField(activity,"radioPanel");
  ListView stations=ReflectionHelpers.getField(radioPanel,"list");
  assertEquals(3,stations.getCount());
  assertEquals("Danmark",stations.getItemAtPosition(0));
  assertEquals("England",stations.getItemAtPosition(1));
  assertEquals("USA",stations.getItemAtPosition(2));
  RadioStation english=new RadioStation("english","Recently live","https://example.org/gb","","",false,"GB");
  ReflectionHelpers.setField(radioPanel,"stations",List.of(radio,english));
  MusicSearchField radioSearch=ReflectionHelpers.getField(activity,"destinationSearch");
  radioSearch.input.setText("re");
  assertEquals(2,stations.getCount());
  radioSearch.input.setText("");
  stations.performItemClick(null,0,0);
  assertEquals(1,stations.getCount());
  assertEquals(radio,stations.getItemAtPosition(0));
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertEquals("Radio",ReflectionHelpers.getField(activity,"destination"));
  assertEquals(3,stations.getCount());

  LocalFilesPanel local=ReflectionHelpers.getField(activity,"localPanel");
  ListView results=ReflectionHelpers.getField(local,"list");
  for(Playlist.Kind kind:List.of(Playlist.Kind.TV,Playlist.Kind.FILM,Playlist.Kind.SERIES)){
   String page=kind==Playlist.Kind.TV?"TV":kind==Playlist.Kind.FILM?"Film":"Serier";
   var channel=new Playlist.Channel(page,"https://example.org/"+kind.name(),"",kind,null);
   RecentPlayback.rememberVideo(activity,kind,FavoriteLists.of(new Library.Entry("source",channel)));
   openDestinationForBack(page,false);
   assertEquals(0,results.getCount());
   assertEquals(channel.url,RecentPlayback.readVideo(activity,kind).get(0).stream.channel.url);
  }
  LocalMedia episode=new LocalMedia("content://test/recent","Episode.mp3","audio/mpeg",false).asPodcast();
  RecentPlayback.remember(activity,episode);
  PlaybackHistory.record(activity,episode.uri,3000,10000,false,true);
  LinearLayout settings=ReflectionHelpers.getField(activity,"settingsContent");
  Button reset=null;
  for(int i=0;i<settings.getChildCount();i++){
   if(settings.getChildAt(i) instanceof Button button&&activity.getString(R.string.reset_recents).contentEquals(button.getText()))reset=button;
  }
  assertNotNull(reset);
  reset.performClick();
  var dialog=(androidx.appcompat.app.AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
  assertEquals(1,RecentPlayback.readRadio(activity).size());
  dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE).performClick();
  assertEquals(1,RecentPlayback.read(activity,false).size());
  reset.performClick();
  dialog=(androidx.appcompat.app.AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
  dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick();
  Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  assertTrue(RecentPlayback.readRadio(activity).isEmpty());
  assertTrue(RecentPlayback.read(activity,false).isEmpty());
  for(Playlist.Kind kind:Playlist.Kind.values())assertTrue(RecentPlayback.readVideo(activity,kind).isEmpty());
  assertEquals(0,results.getCount());
  assertEquals(3000,PlaybackHistory.get(activity,episode.uri).resume());
 }

 @Test public void allTabsFocusTheSearchFieldOnEntry(){
  MusicSearchField field=ReflectionHelpers.getField(activity,"destinationSearch");
  for(String page:List.of("TV","Film","Serier","Radio","Cloud","Lokale filer")){
   openDestinationForBack(page,false);
   assertTrue(page,field.input.hasFocus());
   openDestinationForBack(page,true);
   assertFalse(page,field.input.hasFocus());
  }
 }

 @Test public void returningHomeClearsTheFocusedSearchField(){
  openDestinationForBack("Film",false);
  MusicSearchField field=ReflectionHelpers.getField(activity,"destinationSearch");
  assertTrue(field.input.requestFocus());
  assertTrue(field.input.hasFocus());
  activity.getOnBackPressedDispatcher().onBackPressed();
  assertFalse(field.input.hasFocus());
  assertEquals("",ReflectionHelpers.getField(activity,"destination"));
  View focus=activity.getCurrentFocus();
  assertTrue(focus==null||!focus.onCheckIsTextEditor());
 }

 @Test public void videoSearchShowsMatchesAsTheUserTypes(){
  Library library=ReflectionHelpers.getField(activity,"library");
  LocalMedia movie=new LocalMedia("content://test/movie","Movie.mp4","video/mp4",false);
  library.mediaSources.put("Film",List.of(movie));
  openDestinationForBack("Film",false);
  MusicSearchField field=ReflectionHelpers.getField(activity,"destinationSearch");
  LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");
  ListView list=ReflectionHelpers.getField(panel,"list");

  assertEquals(0,list.getAdapter().getCount());
  field.input.setText("m");
  assertEquals(0,list.getAdapter().getCount());
  field.input.setText("mo");
  assertEquals(1,list.getAdapter().getCount());
  assertEquals(movie,((FavoriteLists.Item)list.getAdapter().getItem(0)).file);
  field.input.setText("mova");
  assertEquals(0,list.getAdapter().getCount());
 }

 @Test public void searchSourceDistinguishesRemoteReferencesFromLocalDocuments(){
  assertEquals(SearchSourceIcon.INTERNET,SearchSourceIcon.forUri("https://example.org/media"));
  assertEquals(SearchSourceIcon.INTERNET,SearchSourceIcon.forUri("content://dk.stream.android.archiveaudio/episode/example"));
  assertEquals(SearchSourceIcon.CLOUD,SearchSourceIcon.forUri("content://dk.stream.android.pcloud/account"));
  assertEquals(SearchSourceIcon.LOCAL,SearchSourceIcon.forUri("content://local.test/tree/root"));
 }

 @Test public void seriesSearchShowsOnlyTitlesAndKeepsTheHeadingWhileBrowsing(){
  Library library=new Library();
  Playlist.Channel title=new Playlist.Channel("Example","https://example.org/series","",Playlist.Kind.SERIES,"series-id");
  Playlist.Channel episode=new Playlist.Channel("Example episode","https://example.org/episode.mp4","",Playlist.Kind.SERIES,null);
  Library.Entry titleEntry=new Library.Entry("source",title);
  LocalFilesPanel panel=new LocalFilesPanel(activity,new LocalFilesPanel.Actions(){
   public Library library(){return library;}
   public boolean save(Runnable action){action.run();return true;}
   public void pickFiles(){}
   public void pickFolder(){}
   public void play(LocalMedia entry){}
   public List<Library.Entry> searchSeries(String query,int limit){
    return SearchQuery.matches(title.name,query)?List.of(titleEntry):List.of();
   }
   public void openSeasons(Library.Entry series,java.util.function.Consumer<List<XtreamClient.Episode>> result){
    result.accept(List.of(new XtreamClient.Episode("1",episode.name,episode)));
   }
  });
  try{
   panel.open(false,"Serier");
   panel.setSearchQuery("Example");
   ListView list=ReflectionHelpers.getField(panel,"list");
   ListAdapter rows=list.getAdapter();
   assertEquals(1,rows.getCount());
   assertSame(titleEntry,((FavoriteLists.Item)rows.getItem(0)).stream);
   panel.setSearchQuery("episode");
   assertEquals(0,rows.getCount());
   panel.setSearchQuery("Example");

   TextView heading=ReflectionHelpers.getField(panel,"path");
   list.performItemClick(rows.getView(0,null,list),0,0);
   assertEquals(1,rows.getCount());
   assertEquals(title.name,heading.getText());
   list.performItemClick(rows.getView(0,null,list),0,0);
   assertEquals(title.name,heading.getText());
   assertEquals(episode.name,((FavoriteLists.Item)rows.getItem(0)).stream.channel.name);
   assertTrue(panel.back());
   assertTrue(panel.back());
   assertEquals(1,rows.getCount());
  }finally{panel.close();}
 }

 private void openDestinationForBack(String page,boolean favorites){
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",
      ReflectionHelpers.ClassParameter.from(String.class,page),
      ReflectionHelpers.ClassParameter.from(Boolean.class,favorites));
 }

 @Test public void favoriteDropdownSelectsTheLocalPanel(){
  Library library=ReflectionHelpers.getField(activity,"library");library.toggleLocalFavorite(new LocalMedia("content://test/audio","Audio.mp3","audio/mpeg",false));
  ReflectionHelpers.callInstanceMethod(activity,"showFavoriteTab",ReflectionHelpers.ClassParameter.from(int.class,2));
  Spinner choices=ReflectionHelpers.getField(activity,"favoriteCategories");assertEquals(View.VISIBLE,choices.getVisibility());assertEquals("Lokale filer",choices.getSelectedItem());assertEquals(View.VISIBLE,ReflectionHelpers.<LocalFilesPanel>getField(activity,"localPanel").getVisibility());assertEquals(View.GONE,ReflectionHelpers.<RadioPanel>getField(activity,"radioPanel").getVisibility());
 }
 @Test public void emptyFavoriteCategoriesAreHiddenAndLastRemovalFallsBack(){
  Library library=ReflectionHelpers.getField(activity,"library");library.favorites.clear();library.radioFavorites.clear();library.localFavorites.clear();library.imageFavorites.clear();
  LocalMedia image=new LocalMedia("content://test/photo","Photo.jpg","image/jpeg",false);library.toggleLocalFavorite(image);
  ReflectionHelpers.callInstanceMethod(activity,"showFavoriteTab",ReflectionHelpers.ClassParameter.from(int.class,0));
  Spinner choices=ReflectionHelpers.getField(activity,"favoriteCategories");assertEquals(1,choices.getCount());assertEquals("Lokale filer",choices.getSelectedItem());
  library.toggleLocalFavorite(image);ReflectionHelpers.callInstanceMethod(activity,"filter");assertEquals(View.GONE,choices.getVisibility());assertEquals(View.GONE,ReflectionHelpers.<LocalFilesPanel>getField(activity,"localPanel").getVisibility());
 }
 @Test public void pickersAskForReadOnlyPersistentLinksAndSupportMultipleFiles() {
  ReflectionHelpers.callInstanceMethod(activity,"pickLocal",ReflectionHelpers.ClassParameter.from(boolean.class,false));
  Intent files=Shadows.shadowOf(activity).getNextStartedActivityForResult().intent;
  assertEquals(Intent.ACTION_OPEN_DOCUMENT,files.getAction());assertTrue(files.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE,false));assertArrayEquals(new String[]{"audio/*","video/*","image/*"},files.getStringArrayExtra(Intent.EXTRA_MIME_TYPES));assertTrue((files.getFlags()&Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)!=0);assertEquals(0,files.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
  ReflectionHelpers.callInstanceMethod(activity,"pickLocal",ReflectionHelpers.ClassParameter.from(boolean.class,true));
  Intent folder=Shadows.shadowOf(activity).getNextStartedActivityForResult().intent;assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE,folder.getAction());assertTrue((folder.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);
 }
 public static class Documents extends ContentProvider {
  static Uri queried;static int streams;
  public boolean onCreate(){return true;}
  public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort) {
   queried=uri;MatrixCursor c=new MatrixCursor(new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE});
   c.addRow(new Object[]{"root/song","Song.mp3","audio/mpeg"});c.addRow(new Object[]{"root/folder","Folder",DocumentsContract.Document.MIME_TYPE_DIR});c.addRow(new Object[]{"root/video","Movie.mp4","video/mp4"});c.addRow(new Object[]{"root/text","Notes.txt","text/plain"});return c;
  }
  public String getType(Uri uri){return null;}public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}public int update(Uri uri,ContentValues values,String s,String[] a){throw new UnsupportedOperationException();}public int delete(Uri uri,String s,String[] a){throw new UnsupportedOperationException();}
  @Override public android.os.ParcelFileDescriptor openFile(Uri uri,String mode) {streams++;throw new UnsupportedOperationException("Browsing must not open or copy files");}
 }
 @Test public void folderBrowsingKeepsDocumentUrisAndDoesNotReadMediaBytes() {
  Documents.streams=0;Documents provider=Robolectric.buildContentProvider(Documents.class).create().get();org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("local.test",provider);
  LocalMedia root=new LocalMedia("content://local.test/tree/root/document/root","Root",DocumentsContract.Document.MIME_TYPE_DIR,true);
  List<LocalMedia> entries=LocalMedia.children(activity,root);assertEquals(3,entries.size());assertTrue(entries.get(0).folder);assertEquals("Folder",entries.get(0).name);assertTrue(entries.get(1).uri.startsWith("content://local.test/tree/root/document/"));assertTrue(Documents.queried.toString().endsWith("/children"));assertEquals(0,Documents.streams);
 }
 public static class NestedDocuments extends Documents {
  @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort) {
   MatrixCursor c=new MatrixCursor(new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE});
   String id=DocumentsContract.getDocumentId(uri);
   if(id.equals("root")) {c.addRow(new Object[]{"a","First",DocumentsContract.Document.MIME_TYPE_DIR});c.addRow(new Object[]{"root/direct","Direct.mp4","video/mp4"});}
   else if(id.equals("a")) {c.addRow(new Object[]{"b","Second",DocumentsContract.Document.MIME_TYPE_DIR});}
   else if(id.equals("b")) {c.addRow(new Object[]{"b/song","Deep.mp3","audio/mpeg"});c.addRow(new Object[]{"a","Cycle",DocumentsContract.Document.MIME_TYPE_DIR});}
   return c;
  }
 }
 @Test public void recursiveViewIncludesDeepFilesAndStopsProviderCycles() {
  NestedDocuments provider=Robolectric.buildContentProvider(NestedDocuments.class).create().get();org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("nested.test",provider);
  LocalMedia root=new LocalMedia("content://nested.test/tree/root/document/root","Root","",true);
  List<LocalMedia> all=LocalMedia.contents(activity,root);assertEquals(3,all.size());assertEquals("First / Second / Deep.mp3",all.get(2).name);assertEquals("content://nested.test/tree/root/document/b%2Fsong",all.get(2).uri);
 }
 @Test public void rowChildrenDoNotStealFolderOrPlaybackClicks() {
  Library library=new Library();LocalMedia root=new LocalMedia("content://local.test/tree/root/document/root","Root","",true),song=new LocalMedia("content://local.test/song","Song.mp3","audio/mpeg",false);library.setLocalSource(root);library.toggleLocalFavorite(root);library.toggleLocalFavorite(song);
  LocalMedia[] played={null},changed={null};
  LocalFilesPanel panel=new LocalFilesPanel(activity,new LocalFilesPanel.Actions() {
   public Library library(){return library;}public boolean save(Runnable action){action.run();return true;}public void pickFiles(){}public void pickFolder(){}public void play(LocalMedia entry){played[0]=entry;}public void changeFolder(LocalMedia entry){changed[0]=entry;}
  });
  try {
   panel.open(true);ListView list=ReflectionHelpers.getField(panel,"list");
   View row=list.getAdapter().getView(1,null,list);assertFalse(row.hasFocusable());list.performItemClick(row,1,1);assertEquals(song,played[0]);
   Documents provider=Robolectric.buildContentProvider(Documents.class).create().get();org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("local.test",provider);
   list.performItemClick(list.getAdapter().getView(0,null,list),0,0);assertEquals(root,ReflectionHelpers.<ArrayDeque<LocalMedia>>getField(panel,"parents").peekLast());
   panel.open(false);for(int i=0;i<panel.getChildCount();i++)assertFalse(panel.getChildAt(i) instanceof Button);assertFalse(panel.back());
  } finally {panel.close();}
 }

 @Test public void bothFileTypesStartTheSameQueueServiceWithoutPassingTheFolderThroughBinder() {
  for(LocalMedia file:Arrays.asList(new LocalMedia("content://local.test/song","Song.mp3","audio/mpeg",false),new LocalMedia("content://local.test/movie","Movie.mp4","video/mp4",false))) {
   ReflectionHelpers.callInstanceMethod(activity,"playLocal",ReflectionHelpers.ClassParameter.from(LocalMedia.class,file));
   Intent intent=Shadows.shadowOf(activity.getApplication()).getNextStartedService();assertEquals(LocalAudioService.PLAY,intent.getAction());assertEquals(file.uri,intent.getStringExtra("uri"));assertNotNull(intent.getStringExtra("queue"));assertEquals(5,intent.getExtras().size());
  }
 }
 @Test public void playbackServiceAdvancesThroughMixedQueueAndSurvivesScreenChanges() {
  LocalMedia first=new LocalMedia("content://local.test/first","First.mp4","video/mp4",false),second=new LocalMedia("content://local.test/second","Second.mp3","audio/mpeg",false),third=new LocalMedia("content://local.test/third","Third.mp4","video/mp4",false);
  org.robolectric.android.controller.ServiceController<LocalAudioService> serviceController=Robolectric.buildService(LocalAudioService.class).create();
  try {
   LocalAudioService service=serviceController.get();service.onStartCommand(LocalAudioService.playIntent(activity,first,Arrays.asList(first,second,third)),0,1);
   androidx.media3.exoplayer.ExoPlayer player=LocalAudioService.player();assertEquals(3,player.getMediaItemCount());assertEquals(first.uri,LocalAudioService.current().uri);assertEquals(androidx.media3.common.Player.REPEAT_MODE_OFF,player.getRepeatMode());assertFalse(player.getShuffleModeEnabled());
   ReflectionHelpers.callInstanceMethod(activity,"syncLocalPlayback");assertSame(player,ReflectionHelpers.getField(activity,"player"));
   PlaybackPanel viewport=ReflectionHelpers.getField(activity,"playbackPanel");ReflectionHelpers.callInstanceMethod(activity,"openPcloud");assertEquals(View.GONE,viewport.getVisibility());assertTrue(player.getPlayWhenReady());ReflectionHelpers.callInstanceMethod(activity,"syncLocalPlayback");assertEquals(View.GONE,viewport.getVisibility());
   ReflectionHelpers.callInstanceMethod(activity,"openNotificationPlayer");assertTrue(ReflectionHelpers.<Boolean>getField(activity,"fullscreen"));assertEquals(View.VISIBLE,viewport.getVisibility());ReflectionHelpers.<ImageButton>getField(viewport,"back").performClick();assertFalse(ReflectionHelpers.<Boolean>getField(activity,"fullscreen"));assertEquals(View.GONE,viewport.getVisibility());
   controller.pause().stop();assertSame(player,LocalAudioService.player());assertEquals(3,player.getMediaItemCount());assertTrue(player.getPlayWhenReady());
   controller.start().resume();assertSame(player,ReflectionHelpers.getField(activity,"player"));
   player.seekToNextMediaItem();assertEquals(second.uri,LocalAudioService.current().uri);assertTrue(LocalAudioService.playing(second.uri));
   service.onStartCommand(LocalAudioService.command(activity,LocalAudioService.TOGGLE),0,2);assertFalse(LocalAudioService.playing(second.uri));
   service.onStartCommand(LocalAudioService.command(activity,LocalAudioService.TOGGLE),0,3);assertTrue(LocalAudioService.playing(second.uri));
   player.seekToNextMediaItem();assertEquals(third.uri,LocalAudioService.current().uri);assertFalse(player.hasNextMediaItem());
  } finally {serviceController.destroy();}
 }

 @Test public void localFavoritesCanBeSearchedByVisibleName() {
  Library library=ReflectionHelpers.getField(activity,"library");library.toggleLocalFavorite(new LocalMedia("content://docs/a","Alpha.mp3","audio/mpeg",false));library.toggleLocalFavorite(new LocalMedia("content://docs/b","Beta.mp4","video/mp4",false));
  LocalFilesPanel panel=ReflectionHelpers.getField(activity,"localPanel");panel.open(true);EditText search=ReflectionHelpers.getField(panel,"search");search.setText("beta");ListView list=ReflectionHelpers.getField(panel,"list");assertEquals(1,list.getAdapter().getCount());assertEquals("Beta",((LocalMedia)list.getAdapter().getItem(0)).displayName());
 }

}
