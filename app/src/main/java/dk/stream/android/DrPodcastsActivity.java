package dk.stream.android;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import okhttp3.OkHttpClient;

@androidx.media3.common.util.UnstableApi
public final class DrPodcastsActivity extends AppCompatActivity {
 static final String OPEN_EPISODE="openPodcastEpisode";
 private String openingEpisode;
 private final ExecutorService archiveWorker=Executors.newSingleThreadExecutor();
 private final OkHttpClient archiveHttp=ArchiveAudio.client();
 private ArchiveAudio archive;
 private final List<LocalMedia> archiveResults=new ArrayList<>();
 private LocalMedia archiveFolder;
 private String archiveQuery="";
 private int archiveRequest,archivePage;
 private boolean archiveLoading,archiveFailed,archiveHasMore;
 private Button archiveMore;
 private final ExecutorService worker = Executors.newSingleThreadExecutor();
 private final OkHttpClient http = DrLydCatalog.client();
 private DrLydCatalog catalog;
 private DrEpisodeIndex episodeIndex;
 private boolean indexing, episodeIndexStarted, episodeIndexIncomplete;
 private List<DrLydCatalog.Series> series = new ArrayList<>();
 private List<LocalMedia> episodes = new ArrayList<>();
 private enum ResultHeading {
  PODCAST(R.string.podcast), EPISODES(R.string.podcast_episodes);
  final int title;
  ResultHeading(int title){this.title=title;}
 }
 private ArrayAdapter<Object> results;
 private PlayingRowScroll playingRowScroll;
 private final ExecutorService durationWorker=Executors.newFixedThreadPool(2);
 private final android.util.LruCache<String,Long> episodeDurations=new android.util.LruCache<>(512);
 private final java.util.Set<String> loadingDurations=new java.util.HashSet<>();
 private final java.util.Map<PodcastRow,LocalMedia> waitingForDuration=new java.util.WeakHashMap<>();
 private final ExecutorService artworkWorker = Executors.newFixedThreadPool(2);
 private final android.util.LruCache<String,byte[]> embeddedArtwork = new android.util.LruCache<String,byte[]>(8*1024*1024) {
  @Override protected int sizeOf(String key,byte[] bytes) {return Math.max(1,bytes.length);}
 };
 private final java.util.Set<String> loadingArtwork = new java.util.HashSet<>();
 private final java.util.Map<PodcastRow,String> waitingForArtwork = new java.util.WeakHashMap<>();
 private final android.util.LruCache<String,java.util.Optional<Object>> folderCovers=new android.util.LruCache<>(128);
 private long coverGeneration=-1;
 private final java.util.Set<String> loadingFolderCovers=new java.util.HashSet<>();
 private MusicSearchField search;
 private FavoriteViewSwitch tabs;
 private LibraryStore store;
 private java.util.Map<String,String> favoriteTitles=java.util.Collections.emptyMap();
 private RecursiveMediaSearch favoriteSearch;
 private final List<LocalMedia> podcastSources=new ArrayList<>();
 private PcloudAccount favoriteCloud;
 private java.util.Set<String> favoriteExclusions=java.util.Collections.emptySet();
 private String favoriteCoverSuffix="";
 private List<LocalMedia> savedEpisodes = new ArrayList<>();
 private boolean favorites, catalogueLoaded;
 private final java.util.Deque<LocalMedia> folders = new java.util.ArrayDeque<>();
 private List<LocalMedia> folderItems = new ArrayList<>();
 private int folderRequest;
 private TextView title, status;
 private FolderBrowseHeading folderHeading;
 private android.widget.ImageButton sortEpisodes;
 private final java.util.Set<String> reverseEpisodeOrder=new java.util.HashSet<>();
 private final java.util.ArrayDeque<String> parentQueries=new java.util.ArrayDeque<>();
 private Button retry;
 private DrLydCatalog.Series current;
 private MainActivity main;
 private String seriesQuery = "";
 private boolean loading, failed;
 private int generation;

 @Override protected void onCreate(Bundle state) {
  super.onCreate(state);
  main = MusicActivity.videoHost();
  store = new LibraryStore(this);
  openingEpisode=getIntent().getStringExtra(OPEN_EPISODE);
  if(!OnlinePodcast.episode(openingEpisode))openingEpisode=null;
  Library settings=new Library();
  try{settings=store.load();}catch(Exception unavailable){}
  favoriteCloud=settings.pcloud;
  for(LocalMedia entry:settings.mediaSources.getOrDefault("Podcast",java.util.Collections.emptyList())){
   if(!PcloudDocument.is(entry.uri)||LocalMediaPage.cloudAvailable(favoriteCloud,entry))podcastSources.add(entry);
  }
  String address=settings.podcastApiUrl;
  archive=new ArchiveAudio(archiveHttp,settings.archiveApiUrl);
  catalog=new DrLydCatalog(http,address);
  episodeIndex=new DrEpisodeIndex(address,this::episodeIndexChanged);
  favoriteSearch = new RecursiveMediaSearch(this, this::filter);
  LinearLayout page = new LinearLayout(this);
  page.setOrientation(LinearLayout.VERTICAL);
  page.setBackgroundColor(0xFF101010);
  setContentView(page);
  ViewCompat.setOnApplyWindowInsetsListener(page, (view, insets) -> {
   androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
    | WindowInsetsCompat.Type.displayCutout());
   view.setPadding(bars.left + dp(16), bars.top + dp(8), bars.right + dp(16), bars.bottom + dp(8));
   return insets;
  });

  LinearLayout heading = new LinearLayout(this);
  heading.setGravity(Gravity.CENTER_VERTICAL);
  heading.setMinimumHeight(getResources().getDimensionPixelSize(R.dimen.page_heading_height));
  title = label(28);
  title.setText(R.string.podcast);
  HomePageIcons.showInHeading(title, "Podcast");
  title.setCompoundDrawablePadding(dp(8));
  title.setTypeface(null, android.graphics.Typeface.BOLD);
  heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
  heading.addView(new AndroidAutoOutputButton(this),new LinearLayout.LayoutParams(dp(40),dp(48)));
  heading.addView(new BluetoothOutputButton(this), new LinearLayout.LayoutParams(dp(40), dp(48)));
  heading.addView(new CastOutputButton(this), new LinearLayout.LayoutParams(dp(40), dp(48)));
  heading.addView(HomeNavigationButton.create(this,()->HomeNavigationButton.openHome(this)));
  page.addView(heading, new LinearLayout.LayoutParams(-1, -2));

  page.setFocusableInTouchMode(true);
  search = new MusicSearchField(this, this::searchChanged, 250, this::filter);
  page.addView(search);
  tabs = new FavoriteViewSwitch(this, this::selectFavoriteTab);
  LinearLayout.LayoutParams tabSpace = new LinearLayout.LayoutParams(-1, dp(42));
  tabSpace.topMargin = dp(8);
  tabSpace.bottomMargin = dp(8);
  page.addView(tabs, tabSpace);
  folderHeading=new FolderBrowseHeading(this,()->getOnBackPressedDispatcher().onBackPressed(),true);
  page.addView(folderHeading,new LinearLayout.LayoutParams(-1,-2));
  status = label(14);
  status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  page.addView(status);
  retry = new Button(this);
  retry.setText(R.string.dr_retry);
  retry.setOnClickListener(view -> {
   PodcastFolderCovers.invalidate(this);
   if(favorites||activeFolder()!=null)loadFolder();
   else if(current==null&&openingEpisode==null){
    if(archiveFailed)searchArchive(archivePage>0,true);
    if(!catalogueLoaded&&failed)load();
    else if(episodeIndexIncomplete&&!indexing)startEpisodeIndex();
   }
   else load();
  });
  page.addView(retry);

  ListView list = new ListView(this);
  sortEpisodes=folderHeading.addSortButton(()->{
   LocalMedia folder=headingFolder();
   if(folder==null)return;
   if(!reverseEpisodeOrder.add(folder.uri))reverseEpisodeOrder.remove(folder.uri);
   filter();
   list.setSelection(0);
  });
  MediaListStyle.apply(list);
  results = new ArrayAdapter<Object>(this, android.R.layout.simple_list_item_1) {
   @Override public boolean areAllItemsEnabled(){return false;}
   @Override public boolean isEnabled(int position){return !(getItem(position) instanceof ResultHeading);}
   @Override public int getViewTypeCount(){return 2;}
   @Override public int getItemViewType(int position){return getItem(position) instanceof ResultHeading?1:0;}

   @Override public View getView(int position,View recycled,android.view.ViewGroup parent) {
    Object item=getItem(position);
    if(item instanceof ResultHeading){
     TextView heading=recycled instanceof TextView?(TextView)recycled:label(16);
     heading.setText(((ResultHeading)item).title);
     heading.setTypeface(null,android.graphics.Typeface.BOLD);
     heading.setPadding(dp(8),dp(8),dp(8),dp(8));
     androidx.core.view.ViewCompat.setAccessibilityHeading(heading,true);
     return heading;
    }
    PodcastRow row=recycled!=null&&recycled.getTag() instanceof PodcastRow?(PodcastRow)recycled.getTag():null;
    if(row==null){
     row=new PodcastRow();
     row.setTag(row);
     recycled=ProgressRows.wrap(row,"",false);
    }
    row.bind(recycled,item);
    return recycled;
   }
  };
  list.setAdapter(results);
  playingRowScroll=new PlayingRowScroll(list,results,row->row instanceof LocalMedia file&&!file.folder&&
   (LocalAudioService.playing(file.uri)||RadioPlaybackService.playingFile(file.uri)||CastPlayback.playingLocal(this,file.uri)));
  list.setOnItemClickListener((parent, view, position, id) -> {
   Object item = results.getItem(position);
   if (item instanceof DrLydCatalog.Series) {
    seriesQuery = search.input.getText().toString();
    current = (DrLydCatalog.Series) item;
    search.setTextSilently("");
    PlaybackKeyboard.hide(this);
    load();
   } else if (item instanceof LocalMedia) {
    LocalMedia entry = (LocalMedia) item;
    if (entry.folder) {
     if(!favorites&&ArchiveAudio.isCollection(entry.uri)){
      seriesQuery=search.input.getText().toString();
      archiveFolder=entry;
     }else{
      if(!favorites&&folders.isEmpty())seriesQuery=search.input.getText().toString();
      parentQueries.addLast(search.input.getText().toString());
      folders.addLast(entry);
     }
     search.setTextSilently("");
     PlaybackKeyboard.hide(this);
     loadFolder();
    } else play(entry);
   }
  });
  list.setOnItemLongClickListener((parent, anchor, position, id) -> {
   Object selected = results.getItem(position);
   LocalMedia entry;
   if (selected instanceof DrLydCatalog.Series) entry = DrLydCatalog.seriesReference((DrLydCatalog.Series) selected);
   else if (selected instanceof LocalMedia) entry = (LocalMedia) selected;
   else return false;
   FavoriteLists.Item item = FavoriteLists.of(entry);
   android.widget.PopupMenu menu = new StablePopupMenu(this, anchor);
   try {
    Library library = store.load();
    boolean saved = FavoriteLists.isInList(library, item, "Podcast");
    if(favorites)MediaDownloads.addFavorite(menu,this,item);else MediaDownloads.add(menu,this,item);
    boolean remove=saved||favorites;
    menu.getMenu().add(0,0,MediaMenuOrder.FAVORITE,FavoritePicker.actionLabel(this,remove,FavoriteLists.displayName("Podcast")))
     .setOnMenuItemClickListener(choice->{changeFavorite(item,remove);return true;});
    if(favorites&&saved){
     List<FavoriteLists.Item> order=FavoriteLists.orderedItems(library,"Podcast");
     FavoritePicker.addReorderActions(menu,order,item,direction->
      updateFavorites(fresh->FavoriteLists.move(fresh,"Podcast",order,item,direction)));
     FavoritePicker.addRename(menu,this,FavoriteLists.name(library,"Podcast",item,item.name()),name->
      updateFavorites(fresh->FavoriteLists.rename(fresh,"Podcast",item,name)));
    }
   } catch (Exception unavailable) {
    UiText.toast(this, R.string.storage_failed, android.widget.Toast.LENGTH_LONG).show();
   }
   MediaDetails.add(menu,this,item);
   menu.show();
   return true;
  });
  page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
  archiveMore=new Button(this);
  archiveMore.setText(R.string.podcast_more);
  archiveMore.setOnClickListener(view->searchArchive(true,false));
  page.addView(archiveMore,new LinearLayout.LayoutParams(-1,-2));
  RadioBar bar = new RadioBar(this, () -> {}, main == null ? null : main.barVideoActions(()->{
   startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("openFullPlayer",true));
   finish();
  }));
  PlaybackDock.placeBelowContent(page,bar);
  getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
   @Override public void handleOnBackPressed() {
    if(!folders.isEmpty()){
     folders.removeLast();
     restoreFolderQuery();
     loadFolder();
     if(!favorites&&folders.isEmpty())searchChanged();
     return;
    }
    if(favorites){HomeNavigationButton.openHome(DrPodcastsActivity.this);return;}
    if(openingEpisode!=null){finish();return;}
    if(archiveFolder!=null){
     archiveFolder=null;
     folderRequest++;
     folderLoading=false;
     folderFailed=false;
     search.setTextSilently(seriesQuery);
     searchChanged();
     return;
    }
    if (current == null) { HomeNavigationButton.openHome(DrPodcastsActivity.this); return; }
    generation++;
    http.dispatcher().cancelAll();
    current = null;
    loading = false;
    failed = false;
    search.setTextSilently(seriesQuery);
    filter();
   }
  });
  if(openPlaybackListIntent(getIntent()))return;
  if (state != null) search.setTextSilently(state.getString("query", ""));
  if (openingEpisode!=null && (state==null||!state.getBoolean("favorites"))) loadOpeningEpisode();
  else if (state != null ? state.getBoolean("favorites") : getIntent().getBooleanExtra("startupFavorites", Boolean.TRUE.equals(settings.pageFavorites.get("Podcast")))) {
   showFavorites(true);
  } else {
   searchChanged();
   if (state == null) focusSearch();
  }
 }

 @Override protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);
  setIntent(intent);
  openPlaybackListIntent(intent);
 }

 private boolean openPlaybackListIntent(Intent intent){
  String key=intent.getStringExtra(PlaybackListOrigin.EXTRA);
  intent.removeExtra(PlaybackListOrigin.EXTRA);
  if(!(PlaybackListOrigin.location(key) instanceof PlaybackListOrigin.PodcastList origin))return false;
  openingEpisode=null;
  archiveFolder=null;
  current=null;
  showFavorites(origin.favorites());
  folders.clear();
  folders.addAll(origin.folders());
  parentQueries.clear();
  search.setTextSilently(origin.query());
  PlaybackKeyboard.hide(this);
  if(folders.isEmpty())searchChanged();else loadFolder();
  return true;
 }

 private void loadOpeningEpisode(){
  if(RssPodcasts.episode(openingEpisode)){
   String feed=RssPodcasts.feedUrl(openingEpisode);
   for(LocalMedia source:podcastSources){
    if(RssPodcasts.collection(source.uri)&&java.util.Objects.equals(feed,RssPodcasts.feedUrl(source.uri))){
     folders.addLast(source);
     loadFolder();
     return;
    }
   }
   finish();
  }else if(ArchiveAudio.isEpisode(openingEpisode)){
   try{archiveFolder=ArchiveAudio.collectionForEpisode(openingEpisode);loadFolder();}
   catch(java.io.IOException invalid){finish();}
  }else load();
 }

 private void searchArchive(boolean append,boolean retry){
  if(!rootSearch())return;
  String text=search.input.getText().toString().trim();
  if(!SearchQuery.ready(text))return;
  boolean same=text.equals(archiveQuery);
  if(same&&!append&&!retry)return;
  if(append&&(!same||archiveLoading||!archiveHasMore&&!retry))return;
  if(!same||!append){archiveQuery=text;archiveResults.clear();archivePage=0;archiveHasMore=false;}
  int page=archivePage+1;
  int request=++archiveRequest;
  archiveHttp.dispatcher().cancelAll();
  archiveLoading=true;
  archiveFailed=false;
  filter();
  archiveWorker.execute(()->{
   if(isDestroyed()||isFinishing()||Thread.currentThread().isInterrupted())return;
   ArchiveAudio.Page found=null;
   try{found=archive.search(text,page);}catch(Exception unavailable){}
   ArchiveAudio.Page response=found;
   runOnUiThread(()->{
    if(isDestroyed()||isFinishing()||request!=archiveRequest)return;
    archiveLoading=false;
    archiveFailed=response==null;
    if(response!=null){
     for(LocalMedia entry:response.collections)if(!SearchQuery.exact(text)||SearchQuery.matches(entry.displayName(),text))archiveResults.add(entry);
     archiveHasMore=response.more;
     archivePage=page;
    }
    filter();
   });
  });
 }

 private boolean rootSearch(){return !favorites&&current==null&&activeFolder()==null&&openingEpisode==null;}

 private void searchChanged() {
  if(!SearchQuery.ready(search.input.getText())){
   if(archiveLoading){
    archiveRequest++;
    archiveHttp.dispatcher().cancelAll();
    archiveLoading=false;
    archiveQuery="";
    archiveResults.clear();
   }
   filter();
   return;
  }
  if(rootSearch())searchArchive(false,false);
  if(!rootSearch()){filter();return;}
  if (!favorites && current == null && !catalogueLoaded && !loading && !failed
      && !search.input.getText().toString().trim().isEmpty()) load();
  else {
   if(!favorites&&current==null&&catalogueLoaded&&!episodeIndexStarted
       &&!search.input.getText().toString().trim().isEmpty())startEpisodeIndex();
   else filter();
  }
 }

 private void startEpisodeIndex(){
  episodeIndexStarted=true;
  indexing=true;
  episodeIndexIncomplete=false;
  episodeIndex.start(series,search.input.getText().toString());
  filter();
 }

 private void episodeIndexChanged(boolean running,boolean incomplete){
  if(isDestroyed()||isFinishing())return;
  indexing=running;
  episodeIndexIncomplete=incomplete;
  if(!favorites&&current==null&&!search.input.getText().toString().trim().isEmpty())filter();
 }

 private void focusSearch() {
  if (!search.input.requestFocus()) return;
  search.moveCursorToEnd();
  search.input.post(() -> {
   if (!isFinishing() && !favorites && search.input.hasFocus()) WindowCompat.getInsetsController(getWindow(), search.input)
    .show(WindowInsetsCompat.Type.ime());
  });
 }

 private void selectFavoriteTab(boolean show){
  try{
   Library settings=store.load();
   settings.pageFavorites.put("Podcast",show);
   store.save(settings);
   SaavnMusic.favoriteVersion++;
  }catch(Exception unavailable){
   UiText.toast(this,R.string.storage_failed,android.widget.Toast.LENGTH_LONG).show();
  }
  showFavorites(show);
 }

 private void showFavorites(boolean show) {
  playingRowScroll.enter();
  favorites = show;
  tabs.setFavorites(show);
  if (show) {
   folders.clear();
   parentQueries.clear();
   folderRequest++;folderLoading=false;folderFailed=false;
   PlaybackKeyboard.focusPage((View)search.getParent());
   try { readFavorites(store.load()); }
   catch (Exception unavailable) {
    UiText.toast(this, R.string.storage_failed, android.widget.Toast.LENGTH_LONG).show();
   }
  } else {
   folders.clear();
   parentQueries.clear();
   folderRequest++;
   folderLoading = false;
   folderFailed = false;
   if(archiveFolder!=null){loadFolder();return;}
   if(openingEpisode!=null&&current==null){loadOpeningEpisode();return;}
   focusSearch();
  }
  searchChanged();
 }

 private String favoriteTitle(LocalMedia entry){
  return favorites?favoriteTitles.getOrDefault(FavoriteLists.of(entry).key(),entry.displayName()):entry.displayName();
 }

 private void readFavorites(Library library) {
  favoriteCloud = library.pcloud;
  favoriteTitles=library.favoriteNames.getOrDefault("Podcast",java.util.Collections.emptyMap());
  favoriteExclusions=new java.util.HashSet<>(library.podcastFavoriteExclusions);
  favoriteCoverSuffix=PodcastFolderCovers.favoriteSuffix(favoriteExclusions);
  savedEpisodes.clear();
  for (FavoriteLists.Item item : FavoriteLists.items(library, "Podcast")) {
   if (item.file != null) savedEpisodes.add(item.file);
  }
 }

 private void changeFavorite(FavoriteLists.Item item,boolean remove) {
  updateFavorites(library->{
   if(remove)FavoriteLists.removePodcastFavorite(library,item);
   else FavoriteLists.assign(library,item,"Podcast");
  });
 }
 private void updateFavorites(java.util.function.Consumer<Library> change){
  try{
   Library library=store.load();
   change.accept(library);
   store.save(library);
   SaavnMusic.favoriteVersion++;
   readFavorites(library);
   filter();
  } catch (Exception unavailable) {
   UiText.toast(this, R.string.storage_failed, android.widget.Toast.LENGTH_LONG).show();
  }
 }

 private void loadFolder() {
  playingRowScroll.enter();
  LocalMedia folder = activeFolder();
  int request = ++folderRequest;
  folderItems = new ArrayList<>();
  folderFailed = false;
  folderLoading = folder != null;
  filter();
  if (folder == null) return;
  worker.execute(() -> {
   try {
    List<LocalMedia> children=folderChildren(folder);
    runOnUiThread(() -> finishFolder(request, children));
   } catch (Exception unavailable) {
    runOnUiThread(() -> finishFolder(request, null));
   }
  });
 }

 private List<LocalMedia> folderChildren(LocalMedia folder)throws Exception{
  PcloudAccount account=PcloudDocument.is(folder.uri)?store.load().pcloud:null;
  return PodcastFolderCovers.children(this,folder,account,archive,catalog);
 }

 private java.util.Optional<Object> cachedFolderCover(String uri){
  if(coverGeneration!=PodcastFolderCovers.generation(this)){
   coverGeneration=PodcastFolderCovers.generation(this);
   folderCovers.evictAll();
   loadingFolderCovers.clear();
  }
  var cached=folderCovers.get(uri);
  if(cached!=null)return cached;
  cached=PodcastFolderCovers.lookup(this,uri,coverGeneration);
  if(cached!=null)folderCovers.put(uri,cached);
  return cached;
 }

 private String folderCoverKey(LocalMedia folder){
  return favorites?folder.uri+favoriteCoverSuffix:folder.uri;
 }

 private void loadFolderCover(LocalMedia folder,List<LocalMedia> knownChildren){
  String uri=folderCoverKey(folder);
  var exclusions=favorites?favoriteExclusions:java.util.Collections.<String>emptySet();
  if(cachedFolderCover(uri)!=null||!loadingFolderCovers.add(uri))return;
  long requestedGeneration=coverGeneration;
  artworkWorker.execute(()->{
   Object cover=null;
   try{
    List<LocalMedia> children=knownChildren==null?folderChildren(folder):knownChildren;
    cover=PodcastFolderCovers.firstFileCover(children,exclusions,archive,catalog);
    try{
     cover=PodcastFolderCovers.store(getApplicationContext(),uri,requestedGeneration,cover);
    }catch(Exception cacheMiss){/* The current activity can still show the original model. */}
   }catch(Exception unavailable){/* Keep the folder icon. */}
   Object model=cover;
   runOnUiThread(()->{
    if(isDestroyed()||isFinishing()||requestedGeneration!=PodcastFolderCovers.generation(this))return;
    loadingFolderCovers.remove(uri);
    folderCovers.put(uri,java.util.Optional.ofNullable(model));
    updateArtworkRows(uri,model);
    LocalMedia active=headingFolder();
    if(active!=null&&uri.equals(folderCoverKey(active)))folderHeading.setArtwork(model,R.drawable.ic_folder);
   });
  });
 }

 private boolean folderLoading, folderFailed;

 private void finishFolder(int request,List<LocalMedia> children) {
  if (isDestroyed() || isFinishing() || request != folderRequest) return;
  folderLoading = false;
  folderFailed = children == null;
  if(children!=null){
   folderItems=children;
   LocalMedia folder=activeFolder();
   if(folder!=null)loadFolderCover(folder,children);
  }
  filter();
 }

 private void load() {
  playingRowScroll.enter();
  DrLydCatalog.Series selected = current;
  int request = ++generation;
  loading = true;
  failed = false;
  if (selected != null) episodes = new ArrayList<>();
  filter();
  worker.execute(() -> {
   try {
    if (selected == null && openingEpisode != null) {
     DrLydCatalog.Series parent=catalog.seriesForEpisode(openingEpisode);
     List<LocalMedia> loaded=catalog.episodes(parent);
     runOnUiThread(()->complete(request,()->{current=parent;episodes=loaded;},false));
    } else if (selected == null) {
     List<DrLydCatalog.Series> loaded = catalog.currentSeries(batch->runOnUiThread(()->{
      if(isDestroyed()||isFinishing()||request!=generation)return;
      series=batch;
      filter();
     }));
     runOnUiThread(() -> complete(request, () -> { series = loaded; catalogueLoaded = true; }, false));
    } else {
     List<LocalMedia> loaded = catalog.episodes(selected);
     runOnUiThread(() -> complete(request, () -> episodes = loaded, false));
    }
   } catch (Exception unavailable) {
    runOnUiThread(() -> complete(request, () -> {}, true));
   }
  });
 }

 private void complete(int request, Runnable update, boolean error) {
  if (isFinishing() || isDestroyed() || request != generation) return;
  update.run();
  loading = false;
  failed = error;
  searchChanged();
 }

 private void restoreFolderQuery(){
  String previous=parentQueries.pollLast();
  search.setTextSilently(previous==null?"":previous);
 }

 private LocalMedia activeFolder(){return !folders.isEmpty()?folders.peekLast():favorites?null:archiveFolder;}

 private LocalMedia headingFolder(){
  LocalMedia folder=activeFolder();
  return folder!=null?folder:!favorites&&current!=null?DrLydCatalog.seriesReference(current):null;
 }

 private void filter() {
  String query = search.input.getText().toString().trim().toLowerCase(Locale.ROOT);
  String[] terms = query.split("\\s+");
  LocalMedia folder = activeFolder();
  List<String> trail=BrowsePath.names(folders);
  if(trail.isEmpty()){
   if(folder!=null)trail.add(folder.displayName());
   else if(!favorites&&current!=null)trail.add(current.title);
  }
  LocalMedia heading=headingFolder();
  var cover=heading==null?null:cachedFolderCover(folderCoverKey(heading));
  if(heading!=null&&folder==null&&!loading&&!failed)loadFolderCover(heading,episodes);
  folderHeading.show(trail,index->{
   while(folders.size()>index+1){folders.removeLast();restoreFolderQuery();}
   loadFolder();
  },cover==null?null:cover.orElse(null),R.drawable.ic_folder);
  boolean partial=SearchQuery.partial(query);
  boolean waitingForSearch = partial || rootSearch() && !SearchQuery.ready(query);
  results.setNotifyOnChange(false);
  results.clear();
  if(partial)favoriteSearch.clear();
  else if (favorites) {
   List<LocalMedia> entries = folder == null ? savedEpisodes : folderItems;
   if (folder == null && !query.isEmpty()) entries = favoriteSearch.search(query, entries, favoriteCloud,favoriteExclusions);
   else favoriteSearch.clear();
   for(LocalMedia entry:entries)if(!favoriteExclusions.contains(entry.uri)&&DrEpisodeIndex.matches(favoriteTitle(entry),query,terms))results.add(entry);
  } else if (folder!=null){
   for(LocalMedia entry:folderItems)if(DrEpisodeIndex.matches(favoriteTitle(entry),query,terms))results.add(entry);
  } else if (current == null) {
   if (!waitingForSearch) {
    List<LocalMedia> sourceMatches=podcastSources.isEmpty()?java.util.Collections.emptyList()
     :favoriteSearch.search(query,podcastSources,favoriteCloud);
    sourceMatches=new ArrayList<>(sourceMatches);
    sourceMatches.removeIf(entry->!LocalMediaPage.includes("Podcast",entry));
    sourceMatches.sort(java.util.Comparator.comparing((LocalMedia entry)->PcloudDocument.is(entry.uri))
     .thenComparing(NaturalNameOrder.MEDIA));

    List<Object> matchingPodcasts=new ArrayList<>();
    List<LocalMedia> matchingEpisodes=new ArrayList<>();
    for(LocalMedia entry:sourceMatches){
     if(entry.folder)matchingPodcasts.add(entry);
     else matchingEpisodes.add(entry);
    }
    for(LocalMedia source:podcastSources){
     if(RssPodcasts.collection(source.uri)&&DrEpisodeIndex.matches(source.displayName(),query,terms)
       &&matchingPodcasts.stream().noneMatch(item->item instanceof LocalMedia file&&file.uri.equals(source.uri)))matchingPodcasts.add(source);
    }
    for(DrLydCatalog.Series entry:series){
     if(DrEpisodeIndex.matches(entry.title,query,terms))matchingPodcasts.add(entry);
    }
    if(archiveQuery.equalsIgnoreCase(query))matchingPodcasts.addAll(archiveResults);
    matchingEpisodes.addAll(episodeIndex.search(query,terms));

    if(!matchingPodcasts.isEmpty()){
     results.add(ResultHeading.PODCAST);
     results.addAll(matchingPodcasts);
    }
    if(!matchingEpisodes.isEmpty()){
     results.add(ResultHeading.EPISODES);
     results.addAll(matchingEpisodes);
    }
   }else{
    favoriteSearch.clear();
    if(query.isEmpty()){
     List<LocalMedia> feeds=podcastSources.stream().filter(source->RssPodcasts.collection(source.uri))
      .collect(java.util.stream.Collectors.toList());
     if(!feeds.isEmpty()){
      results.add(ResultHeading.PODCAST);
      results.addAll(feeds);
     }
    }
   }
  } else {
   for (LocalMedia entry : episodes) if (DrEpisodeIndex.matches(entry.name, query, terms)) results.add(entry);
  }
  boolean reversed=heading!=null&&reverseEpisodeOrder.contains(heading.uri);
  sortEpisodes.setSelected(reversed);
  if(reversed){
   List<Object> rows=new ArrayList<>(results.getCount());
   for(int index=results.getCount()-1;index>=0;index--)rows.add(results.getItem(index));
   results.clear();
   results.addAll(rows);
  }
  results.notifyDataSetChanged();
  boolean archiveMatches=rootSearch()&&SearchQuery.ready(query)&&archiveQuery.equalsIgnoreCase(query);
  archiveMore.setVisibility(archiveMatches&&archiveHasMore&&!archiveLoading&&!archiveFailed?View.VISIBLE:View.GONE);
  boolean incomplete=rootSearch()&&(!indexing&&episodeIndexIncomplete||archiveMatches&&archiveFailed);
  boolean failedToLoad=favorites||folder!=null?folderFailed:failed;
  boolean busy=(favorites||folder!=null?folderLoading:loading||rootSearch()&&(indexing||archiveLoading))
   ||favoriteSearch.scanning();
  retry.setVisibility(!waitingForSearch && !busy && (failedToLoad || incomplete) ? View.VISIBLE : View.GONE);
  if (waitingForSearch || busy) status.setText("");
  else if (failedToLoad&&results.isEmpty()) status.setText(R.string.dr_load_failed);
  else if (incomplete||failedToLoad) status.setText(R.string.podcast_search_incomplete);
  else status.setText("");
  status.setVisibility(status.length() == 0 ? View.GONE : View.VISIBLE);
 }

 private void play(LocalMedia entry) {
  LocalMedia episode=entry.asPodcast();
  PlaybackStartChoice.show(this,episode.displayName(),PlaybackHistory.resume(this,episode),
   position->play(episode,position));
 }

 private void play(LocalMedia entry,long position) {
  PlaybackKeyboard.hide(this);
  List<LocalMedia> queue = new ArrayList<>();
  for (int i = 0; i < results.getCount(); i++) {
   Object item = results.getItem(i);
   if (item instanceof LocalMedia) {
    LocalMedia file = (LocalMedia) item;
    if (!file.folder && file.audio() == entry.audio() && file.image() == entry.image()) queue.add(file.asPodcast());
   }
  }
  LocalMedia coverFolder=favorites?activeFolder():null;
  if(coverFolder!=null){
   String key=folderCoverKey(coverFolder);
   loadFolderCover(coverFolder,folderItems);
   entry=entry.withPodcastCover(key);
   queue.replaceAll(file->file.withPodcastCover(key));
  }
  if (entry.image()) {
   startActivity(ImageViewerActivity.intent(this, entry, queue));
   return;
  }
  List<LocalMedia> originFolders=new ArrayList<>(folders);
  if(originFolders.isEmpty()){
   if(archiveFolder!=null)originFolders.add(archiveFolder);
   else if(current!=null)originFolders.add(DrLydCatalog.seriesReference(current));
  }
  var origin=new PlaybackListOrigin.PodcastList(favorites,search.input.getText().toString(),originFolders);
  for(LocalMedia file:queue)PlaybackListOrigin.remember(file.uri,origin);
  PlaybackListOrigin.remember(entry.uri,origin);
  if (!entry.audio() && main != null && !main.isDestroyed()) {
   main.playPodcastVideo(entry, queue,position);
   finish();
   return;
  }
  boolean cast = CastPlayback.connected(this);
  if (cast && android.os.Build.VERSION.SDK_INT >= 37
      && checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
   pending = entry;
   pendingPosition=position;
   requestPermissions(new String[]{"android.permission.ACCESS_LOCAL_NETWORK"}, 7451);
   return;
  }
  if (cast) CastPlayback.playLocal(this, entry, queue, position);
  else {
   if (main != null && !main.isDestroyed()) main.stopVideoForMusic();
   ContextCompat.startForegroundService(this, LocalAudioService.playIntent(this, entry, queue).putExtra("position",position));
  }
 }

 private LocalMedia pending;
 private long pendingPosition;

 @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
  super.onRequestPermissionsResult(request, permissions, grants);
  if (request != 7451) return;
  LocalMedia entry = pending;
  pending = null;
  if (entry != null && grants.length > 0 && grants[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) play(entry,pendingPosition);
 }

 @Override protected void onResume(){
  super.onResume();
  playingRowScroll.enter();
  if(results!=null)filter();
 }

 @Override protected void onSaveInstanceState(Bundle state) {
  state.putString("query", current == null || favorites ? search.input.getText().toString() : seriesQuery);
  state.putBoolean("favorites", favorites);
  super.onSaveInstanceState(state);
 }

 @Override protected void onDestroy() {
  episodeIndex.close();
  archiveWorker.shutdownNow();
  archiveHttp.dispatcher().cancelAll();
  favoriteSearch.close();
  artworkWorker.shutdownNow();
  durationWorker.shutdownNow();
  worker.shutdownNow();
  http.dispatcher().cancelAll();
  super.onDestroy();
 }

 private void loadDuration(LocalMedia file){
  if(!loadingDurations.add(file.uri))return;
  durationWorker.execute(()->{
   long duration=PodcastDuration.read(getApplicationContext(),file);
   runOnUiThread(()->{
    if(isDestroyed()||isFinishing())return;
    loadingDurations.remove(file.uri);
    episodeDurations.put(file.uri,duration);
    var rows=waitingForDuration.entrySet().iterator();
    while(rows.hasNext()){
     var row=rows.next();
     if(!file.uri.equals(row.getValue().uri))continue;
     row.getKey().showDetails(row.getValue(),duration);
     rows.remove();
    }
   });
  });
 }

 private final class PodcastRow extends LinearLayout {
  private final android.widget.ImageView image,sourceIcon;
  private final TextView name,details;
  private final View indicator;
  private boolean bold;
  private String artworkKey;
  private int artworkFallback;
  PodcastRow(){
   super(DrPodcastsActivity.this);
   setGravity(Gravity.CENTER_VERTICAL);
   MediaListStyle.playableRow(this);
   image=new android.widget.ImageView(DrPodcastsActivity.this);
   image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
   image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   addView(image,new LinearLayout.LayoutParams(dp(48),dp(48)));
   name=label(16);
   LinearLayout.LayoutParams text=new LinearLayout.LayoutParams(0,-2,1);
   text.setMarginStart(MediaListStyle.iconGap(name));
   name.setSingleLine();
   name.setEllipsize(android.text.TextUtils.TruncateAt.END);
   details=label(13);
   details.setTextColor(0xFFAAAAAA);
   details.setSingleLine();
   details.setEllipsize(android.text.TextUtils.TruncateAt.END);
   LinearLayout labels=new LinearLayout(DrPodcastsActivity.this);
   labels.setOrientation(LinearLayout.VERTICAL);
   labels.addView(name);
   labels.addView(details);
   addView(labels,text);
   indicator=NowPlayingIndicator.addTo(this);
   sourceIcon=SearchSourceIcon.addTo(this);
  }

  void bind(View frame,Object item){
   LocalMedia file=item instanceof LocalMedia?(LocalMedia)item:null;
   SearchSourceIcon source=file==null?SearchSourceIcon.INTERNET:SearchSourceIcon.forUri(file.uri);
   SearchSourceIcon.bind(sourceIcon,!favorites&&SearchQuery.ready(search.input.getText())?source:null);
   String title=file==null?item.toString():favoriteTitle(file);
   name.setText(title);
   bindDetails(file);
   boolean playable=file!=null&&!file.folder&&!file.image();
   NowPlayingIndicator.show(indicator,false);
   setPlaying(false);
   ProgressRows.bind(frame,playable?file.uri:"",playable,playable?()->{
    boolean playing=LocalAudioService.playing(file.uri)||RadioPlaybackService.playingFile(file.uri)
     ||CastPlayback.playingLocal(DrPodcastsActivity.this,file.uri);
    setPlaying(playing);
    return playing;
   }:null);
   bindArtwork(item instanceof DrLydCatalog.Series series?DrLydCatalog.seriesReference(series):file);
  }

  private void bindDetails(LocalMedia file){
   waitingForDuration.remove(this);
   if(file==null||file.folder||file.image()){showDetails(null,0);return;}
   long duration=file.durationMs;
   if(duration<=0)duration=PlaybackHistory.get(DrPodcastsActivity.this,file.uri).duration;
   if(duration<=0&&file.audio()){
    Long cached=episodeDurations.get(file.uri);
    if(cached!=null)duration=cached;
    else{
     waitingForDuration.put(this,file);
     loadDuration(file);
    }
   }
   showDetails(file,duration);
  }

  private void showDetails(LocalMedia file,long duration){
   String date=file==null?"":file.publicationDate;
   String length=duration<=0?"":android.text.format.DateUtils.formatElapsedTime(duration/1000);
   String subtitle=date.isEmpty()?length:length.isEmpty()?date:date+" · "+length;
   details.setText(subtitle);
   details.setVisibility(subtitle.isEmpty()?GONE:VISIBLE);
  }

  private void bindArtwork(LocalMedia file){
   boolean folderRow=file==null||file.folder;
   LocalMedia coverFolder=file==null?null:file.folder?file:favorites?activeFolder():null;
   String folderKey=coverFolder==null?null:folderCoverKey(coverFolder);
   String key=folderKey!=null?"shared\n"+folderKey+"\n"+folderRow+"\n"+PodcastFolderCovers.generation(DrPodcastsActivity.this):
    file==null?"folder":file.uri+"\n"+file.artwork+"\n"+file.podcast;
   if(key.equals(artworkKey))return;
   artworkKey=key;
   waitingForArtwork.remove(this);
   artworkFallback=folderRow?R.drawable.ic_folder:R.drawable.ic_podcast_white;
   if(file==null){showArtwork(null);return;}
   if(file.folder&&RssPodcasts.collection(file.uri)&&!favorites){
    showArtwork(file.artwork.isEmpty()?null:file.artwork);
    return;
   }
   if(coverFolder!=null){
    var cached=cachedFolderCover(folderKey);
    showArtwork(cached==null?null:cached.orElse(null));
    if(cached==null){
     waitingForArtwork.put(this,folderKey);
     loadFolderCover(coverFolder,coverFolder==activeFolder()?folderItems:null);
    }
    return;
   }
   String artwork=ArchiveAudio.knownCover(file);
   if(!artwork.isEmpty()){
    showArtwork(artwork);
    return;
   }
   boolean legacyDr=!file.podcast&&DrLydCatalog.isEpisode(file.uri);
   boolean archiveArtwork=ArchiveAudio.isEpisode(file.uri)&&!file.artwork.isEmpty();
   if(archiveArtwork||legacyDr){
    byte[] cached=embeddedArtwork.get(file.uri);
    showArtwork(cached!=null&&cached.length>0?cached:null);
    if(cached==null){
     waitingForArtwork.put(this,file.uri);
     if(loadingArtwork.add(file.uri))artworkWorker.execute(()->{
      byte[] extracted=readRowArtwork(file,archiveArtwork);
      runOnUiThread(()->deliverArtwork(file.uri,extracted));
     });
    }
   }else if(file.image())showArtwork(android.net.Uri.parse(file.uri));
   else showArtwork(OnlinePodcast.episode(file.uri)?null:file);
  }

  private void showArtwork(Object model){
   com.bumptech.glide.Glide.with(DrPodcastsActivity.this).load(model)
    .dontAnimate().placeholder(artworkFallback).fallback(artworkFallback).error(artworkFallback).fitCenter().into(image);
  }

  private void setPlaying(boolean playing){
   if(bold==playing)return;
   bold=playing;
   name.setTypeface(null,playing?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);
  }
 }

 private void deliverArtwork(String uri,byte[] extracted){
  if(isDestroyed()||isFinishing())return;
  loadingArtwork.remove(uri);
  embeddedArtwork.put(uri,extracted==null?new byte[0]:extracted);
  updateArtworkRows(uri,extracted);
 }

 private void updateArtworkRows(String uri,Object cover){
  var rows=waitingForArtwork.entrySet().iterator();
  while(rows.hasNext()){
   var row=rows.next();
   if(!uri.equals(row.getValue()))continue;
   if(cover!=null)row.getKey().showArtwork(cover);
   rows.remove();
  }
 }

 private byte[] readRowArtwork(LocalMedia file,boolean archiveArtwork){
  try{
   String url=archiveArtwork?archive.resolveCover(file):catalog.resolveArtwork(file);
   return PlaybackArtwork.remote(getApplicationContext(),url);
  }catch(Exception unavailable){return null;}
 }

 private TextView label(int size) {
  TextView text = new TextView(this);
  text.setTextColor(Color.WHITE);
  text.setTextSize(size);
  return text;
 }

 private int dp(int value) {
  return Math.round(value * getResources().getDisplayMetrics().density);
 }
}
