package dk.stream.android;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import androidx.appcompat.app.*;
import androidx.media3.common.*;
import java.util.*;
import java.util.concurrent.*;

/** Search-first music library with shared background playback and an album-art player. */
@androidx.media3.common.util.UnstableApi
public final class MusicActivity extends AppCompatActivity {
 private final List<OpenSpotSaavnApi.Entity> entities=new ArrayList<>();private OpenSpotSaavnApi.Entity selectedEntity;private boolean entityResults;private int searchType,lastType;
 private final List<SaavnSong> visibleTracks=new ArrayList<>();private MusicSearchField searchBox;
 private final List<SaavnSong> tracks=new ArrayList<>();
 private final ExecutorService worker=Executors.newFixedThreadPool(2);private final Handler handler=new Handler(Looper.getMainLooper());
 private RecursiveMediaSearch fileSearch;
 private List<LocalMedia> fileMatches=Collections.emptyList();
 private final List<Object> visibleFavorites=new ArrayList<>();
 private boolean loadingMusic;
 private LocalMedia pendingCastFile;private List<LocalMedia> pendingCastQueue;
 private OpenSpotSaavnApi api;private Library library;private EditText query;private TextView heading,status,recentHeading;private ListView results;private BaseAdapter adapter;private Button more;private FavoriteViewSwitch favoriteTab;private BrowseSnapshot beforeFavorites;private final Deque<BrowseSnapshot> collectionHistory=new ArrayDeque<>();private String lastQuery="",artistToOpen="";private int page;private volatile int generation;private boolean favorites;private volatile boolean closed;
 private static java.lang.ref.WeakReference<MainActivity> videoHost=new java.lang.ref.WeakReference<>(null);
 private MainActivity mainActivity;
 private RadioBar playbackBar;
 private SpacedRadioGroup searchChoices;
 static void openArtist(Context context,String uri,String name){
  context.startActivity(new Intent(context,MusicActivity.class)
   .putExtra("artistSong",uri).putExtra("artistName",name));
 }
 static MainActivity videoHost(){return videoHost.get();}
 static void setVideoHost(MainActivity activity){videoHost=new java.lang.ref.WeakReference<>(activity);}
 private final Runnable tick=new Runnable(){public void run(){refreshPlayer();handler.postDelayed(this,500);}};
 @Override public void onCreate(Bundle saved){super.onCreate(saved);searchType=saved==null?(getIntent().hasExtra("artistSong")?OpenSpotSaavnApi.ARTIST:0):Math.max(0,Math.min(2,saved.getInt("searchType",0)));try{library=new LibraryStore(this).load();}catch(Exception failure){library=new Library();}api=new OpenSpotSaavnApi(library.openSpotApiUrl,library.openSpotProxyUrl);SaavnMusic.load(this);setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xFF101010);root.setPadding(dp(16),dp(8),dp(16),dp(8));setContentView(root);androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{androidx.core.graphics.Insets bars=insets.getInsetsIgnoringVisibility(androidx.core.view.WindowInsetsCompat.Type.systemBars()|androidx.core.view.WindowInsetsCompat.Type.displayCutout());view.setPadding(bars.left+dp(16),bars.top+dp(8),bars.right+dp(16),bars.bottom+dp(8));return insets;});
  LinearLayout top=row();top.setMinimumHeight(getResources().getDimensionPixelSize(R.dimen.page_heading_height));heading=text(UiText.text("Musik"),28,Color.WHITE);heading.setTypeface(null,Typeface.BOLD);HomePageIcons.showInHeading(heading,"Musik");heading.setCompoundDrawablePadding(dp(8));top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));top.addView(new AndroidAutoOutputButton(this),new LinearLayout.LayoutParams(dp(40),dp(48)));top.addView(new BluetoothOutputButton(this),new LinearLayout.LayoutParams(dp(40),dp(48)));top.addView(new CastOutputButton(this),new LinearLayout.LayoutParams(dp(40),dp(48)));top.addView(HomeNavigationButton.create(this,this::navigateBack));root.addView(top);
  searchBox=new MusicSearchField(this,this::searchLive,350,this::searchTextChanged);query=searchBox.input;root.addView(searchBox,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
  root.setFocusableInTouchMode(true);
  favoriteTab=new FavoriteViewSwitch(this,selected->{
   playingRowScroll.enter();
   if(selected){
    showFavorites();
   }else{
    leaveFavorites();
    focusSearch();
   }
  });LinearLayout.LayoutParams favoriteSpace=new LinearLayout.LayoutParams(-1,dp(42));
  searchChoices=new SpacedRadioGroup(this,false);SpacedRadioGroup choices=searchChoices;int choicePadding=getResources().getDimensionPixelSize(R.dimen.search_choice_vertical_padding);choices.setPadding(0,choicePadding,0,choicePadding);String[] labels={"Sang","Kunstner","Album"};for(int i=0;i<labels.length;i++){RadioButton choice=new RadioButton(this);choice.setId(View.generateViewId());choice.setTag(i);choice.setText(UiText.text(labels[i]));choice.setTextColor(Color.WHITE);choice.setTextSize(14);choice.setButtonDrawable(R.drawable.music_choice_indicator);choice.setPaddingRelative(dp(6),0,0,0);choice.setButtonTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{0xFF3686FF,0xFFAAAAAA}));choices.addChoice(choice,dp(44));if(i==searchType)choices.check(choice.getId());}root.addView(choices);root.addView(favoriteTab,favoriteSpace);choices.setOnCheckedChangeListener((group,id)->{View selected=group.findViewById(id);if(selected==null)return;int type=(Integer)selected.getTag();if(searchType==type)return;searchType=type;if(status!=null){api.cancel();generation++;if(favorites)rememberFavoriteView(false);setFavoritesMode(false);favoriteTab.setFavorites(false);beforeFavorites=null;selectedEntity=null;entityResults=false;tracks.clear();entities.clear();adapter.notifyDataSetChanged();setLoadingMusic(false);more.setVisibility(View.GONE);setStatus("");if(!query.getText().toString().trim().isEmpty())searchLive();}});
  status=text("",14,0xFFAAAAAA);status.setVisibility(View.GONE);status.setPadding(dp(4),dp(8),dp(4),dp(8));
  root.addView(status,new LinearLayout.LayoutParams(-1,-2));
  folderHeading=new FolderBrowseHeading(this,()->backWithinMusic(),true);
  root.addView(folderHeading,new LinearLayout.LayoutParams(-1,-2));
  recentHeading=text(getString(R.string.recent_audio_heading),16,Color.WHITE);
  recentHeading.setTypeface(null,Typeface.BOLD);
  recentHeading.setPadding(dp(8),dp(8),dp(8),dp(6));
  androidx.core.view.ViewCompat.setAccessibilityHeading(recentHeading,true);
  recentHeading.setVisibility(View.GONE);
  root.addView(recentHeading,new LinearLayout.LayoutParams(-1,-2));
  fileSearch=new RecursiveMediaSearch(this,()->adapter.notifyDataSetChanged());
  results=new ListView(this);MediaListStyle.apply(results);adapter=new TrackAdapter();results.setAdapter(adapter);playingRowScroll=new PlayingRowScroll(results,adapter,this::isPlayingRow);root.addView(results,new LinearLayout.LayoutParams(-1,0,1));results.setOnItemClickListener((parent,view,index,id)->{Object item=adapter.getItem(index);
   if(item instanceof LocalMedia file)playSourceFile(file);
   else if(item instanceof OpenSpotSaavnApi.Entity entity)openCollection(entity,false);
   else play((SaavnSong)item);});results.setOnItemLongClickListener((parent,view,index,id)->{
   Object selected=adapter.getItem(index);
   if(selected instanceof LocalMedia file){
    PopupMenu menu=new StablePopupMenu(this,view);
    var item=FavoriteLists.of(file);
    addMusicFavoriteAction(menu,item);
    if(favorites){
     MediaDownloads.addFavorite(menu,this,item);
     addMusicFavoriteEditing(menu,item,favoriteFileTitle(file));
    }else MediaDownloads.add(menu,this,item);
    MediaDetails.add(menu,this,file);
    menu.show();
    return true;
   }
   if(selected instanceof OpenSpotSaavnApi.Entity entity){
    PopupMenu menu=new StablePopupMenu(this,view);
    if(entity.type==OpenSpotSaavnApi.ALBUM)addAlbumActions(menu,entity);
    MediaDetails.add(menu,this,entity);
    menu.show();
    return true;
   }
   PopupMenu menu=new StablePopupMenu(this,view);
   SaavnSong song=(SaavnSong)selected;
   addSongActions(menu,song);
   if(favorites)addMusicFavoriteEditing(menu,FavoriteLists.of(SaavnMusic.media(song)),favoriteTitle(song));
   if(recentHeading.getVisibility()==View.VISIBLE){
    RecentPlayback.addRemoveAction(menu,()->{
     RecentPlayback.removeAudio(this,true,SaavnMusic.media(song).uri);
     adapter.notifyDataSetChanged();
    });
   }
   MediaDetails.add(menu,this,song);
   menu.show();
   return true;
  });
  more=small(UiText.text("Vis flere"),()->{if(selectedEntity!=null)openCollection(selectedEntity,true);else search(true);});more.setVisibility(View.GONE);root.addView(more,new LinearLayout.LayoutParams(-1,dp(40)));
  getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){@Override public void handleOnBackPressed(){if(!backWithinMusic())navigateBack();}});
  mainActivity=videoHost.get();if(mainActivity!=null&&mainActivity.isDestroyed())mainActivity=null;playbackBar=new RadioBar(this,()->{},mainActivity==null?null:mainActivity.barVideoActions(this::openVideoPlayer));PlaybackDock.placeBelowContent(root,playbackBar);if(saved==null&&!getIntent().hasExtra("artistSong")&&(getIntent().hasExtra("startupFavorites")?getIntent().getBooleanExtra("startupFavorites",false):Boolean.TRUE.equals(library.pageFavorites.get("Musik"))))showFavorites();if(saved!=null){searchBox.setTextSilently(saved.getString("query",""));if(saved.getBoolean("favorites")){if(saved.containsKey("favoriteReturnCollectionId"))selectedEntity=new OpenSpotSaavnApi.Entity(saved.getInt("favoriteReturnCollectionType",1),saved.getString("favoriteReturnCollectionId"),saved.getString("favoriteReturnCollectionName",""),"",saved.getString("favoriteReturnCollectionImage",""));setLoadingMusic(true);showFavorites();}else if(saved.containsKey("collectionId"))openCollection(new OpenSpotSaavnApi.Entity(saved.getInt("collectionType",1),saved.getString("collectionId"),saved.getString("collectionName",""),"",saved.getString("collectionImage","")),false);else if(!query.getText().toString().trim().isEmpty())search(false);}refreshPlayer();if(saved==null&&getIntent().hasExtra("albumSong")){String uri=getIntent().getStringExtra("albumSong");if(SaavnMusic.is(uri)){SaavnSong albumSong=SaavnMusic.peek(SaavnMusic.id(uri));if(albumSong!=null)openAlbum(albumSong);}}
  if (saved == null && getIntent().hasExtra("artistSong")) openPlayingArtist(getIntent().getStringExtra("artistSong"),getIntent().getStringExtra("artistName"));
  else if (saved == null && !favorites && selectedEntity == null) focusSearch();
 }
 private void focusSearch() {
  if (!query.requestFocus()) return;
  searchBox.moveCursorToEnd();
  query.post(() -> {
   if (!isFinishing() && !isDestroyed() && !favorites && query.hasFocus()) {
    androidx.core.view.WindowCompat.getInsetsController(getWindow(), query)
     .show(androidx.core.view.WindowInsetsCompat.Type.ime());
   }
  });
 }
 private PlayingRowScroll playingRowScroll;
 private boolean isPlayingRow(Object row){
  if(!markedPlaying)return false;
  if(row instanceof LocalMedia file)return file.uri.equals(markedTrack);
  return row instanceof SaavnSong song&&SaavnMusic.media(song).uri.equals(markedTrack);
 }
 private String markedTrack="";private boolean markedPlaying;
 private List<SaavnSong> recentSongs(){
  SaavnMusic.load(this);
  List<SaavnSong> songs=new ArrayList<>();
  for(LocalMedia file:RecentPlayback.read(this,true)){
   if(!SaavnMusic.is(file.uri))continue;
   SaavnSong song=SaavnMusic.peek(SaavnMusic.id(file.uri));
   if(song==null)song=new SaavnSong(SaavnMusic.id(file.uri),file.displayFileName(),"","","","",0);
   songs.add(song);
  }
  return songs;
 }
 private void refreshPlayer(){
  LocalMedia file=LocalAudioService.current();
  if(file==null)file=RadioPlaybackService.selectedFile();
  String activeKey=CastPlayback.hasMedia(this)?CastPlayback.historyKey(this):file==null?"":file.uri;
  boolean active=!activeKey.isEmpty()&&(LocalAudioService.playing(activeKey)
   ||RadioPlaybackService.playingFile(activeKey)||CastPlayback.playingLocal(this,activeKey));
  if(!activeKey.equals(markedTrack)||active!=markedPlaying){
   markedTrack=activeKey;
   markedPlaying=active;
   if(adapter!=null)adapter.notifyDataSetChanged();
  }
 }
 private void setStatus(String value){status.setText(value);status.setVisibility(View.GONE);}
 private void showSearchStatus(String value){status.setText(UiText.text(value));status.setVisibility(View.VISIBLE);}
 private void openVideoPlayer(){
  startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("openFullPlayer",true));
  finish();
 }
 private FolderBrowseHeading folderHeading;
 private void updateFolderHeading(){
  List<String> trail=new ArrayList<>();
  if(!favorites&&selectedEntity!=null){
   for(BrowseSnapshot snapshot:collectionHistory)if(snapshot.collection!=null)trail.add(snapshot.collection.name);
   trail.add(selectedEntity.name);
  }
  folderHeading.show(trail,index->{
   for(int i=trail.size()-1;i>index;i--)if(!backWithinMusic())break;
  },selectedEntity==null?"":selectedEntity.image,collectionIcon(selectedEntity));
 }
 private static int collectionIcon(OpenSpotSaavnApi.Entity entity){
  if(entity==null)return R.drawable.ic_music_note;
  return entity.type==OpenSpotSaavnApi.ARTIST?R.drawable.ic_music_person:R.drawable.ic_music_album;
 }
 private void navigateBack(){HomeNavigationButton.openHome(this);}
 private boolean backWithinMusic(){
  if(selectedEntity==null)return false;
  searchBox.cancelPending();
  api.cancel();
  generation++;
  BrowseSnapshot parent=collectionHistory.pollLast();
  if(parent!=null){
   setFavoritesMode(parent.showingFavorites);
   favoriteTab.setFavorites(parent.showingFavorites);
   if(parent.showingFavorites)rememberFavoriteView(true);
   restoreBrowse(parent);
  }else{
   selectedEntity=null;
   search(false);
  }
  return true;
 }
 private void searchTextChanged(){if(status==null||closed)return;if(favorites){adapter.notifyDataSetChanged();return;}if(selectedEntity!=null&&query.getText().toString().trim().isEmpty())return;if(selectedEntity!=null){selectedEntity=null;collectionHistory.clear();}artistToOpen="";api.cancel();generation++;setLoadingMusic(false);more.setVisibility(View.GONE);tracks.clear();entities.clear();adapter.notifyDataSetChanged();setStatus("");}
 private void searchLive(){if(status==null||closed)return;if(favorites){adapter.notifyDataSetChanged();setStatus(adapter.getCount()+" favoritter");return;}if(selectedEntity!=null&&query.getText().toString().trim().isEmpty())return;search(false);}
 private void search(boolean append){
  searchBox.cancelPending();String text=query.getText().toString().trim();if(!SearchQuery.ready(text)){api.cancel();generation++;tracks.clear();entities.clear();entityResults=false;adapter.notifyDataSetChanged();setLoadingMusic(false);more.setVisibility(View.GONE);setStatus("");return;}
  int type=searchType,requestedPage=append&&text.equals(lastQuery)&&type==lastType&&selectedEntity==null?page+1:0;lastQuery=text;lastType=type;if(favorites)rememberFavoriteView(false);setFavoritesMode(false);favoriteTab.setFavorites(false);beforeFavorites=null;selectedEntity=null;entityResults=type!=OpenSpotSaavnApi.SONG;
  int request=++generation;api.cancel();OpenSpotSaavnApi connection=new OpenSpotSaavnApi(library.openSpotApiUrl,library.openSpotProxyUrl);api=connection;setLoadingMusic(true);setStatus("");more.setVisibility(View.GONE);
  if(type==OpenSpotSaavnApi.ARTIST)showSearchStatus("Søger efter kunstnere på internettet …");
  if(requestedPage==0){
   collectionHistory.clear();
   tracks.clear();
   entities.clear();
   if(type==OpenSpotSaavnApi.ARTIST){
    for(SaavnSong known:SaavnMusic.cached(this))
     if(known.creditsArtist(text))tracks.add(known);
    tracks.sort(Comparator.comparing(song->song.title,String.CASE_INSENSITIVE_ORDER));
   }
   adapter.notifyDataSetChanged();
  }
  worker.execute(()->{if(closed||request!=generation)return;try{
   if(type==OpenSpotSaavnApi.SONG){OpenSpotSaavnApi.Page response=connection.searchMusic(SearchQuery.term(text),requestedPage);SaavnMusic.remember(this,response.songs);handler.post(()->{if(closed||request!=generation)return;
   mergeSongs(response.songs,requestedPage);page=requestedPage;setLoadingMusic(false);setStatus(response.summary(tracks.size()));more.setVisibility(response.hasMore?View.VISIBLE:View.GONE);});}
   else{
    OpenSpotSaavnApi.EntityPage response=type==OpenSpotSaavnApi.ARTIST
     ?connection.searchArtists(text,requestedPage):connection.searchEntities(SearchQuery.term(text),requestedPage,type);
    SaavnMusic.remember(this,response.creditedSongs);
    handler.post(()->{
     if(closed||request!=generation)return;
     Set<String> seen=new HashSet<>();
     for(OpenSpotSaavnApi.Entity entity:entities)seen.add(entity.id);
     for(OpenSpotSaavnApi.Entity entity:response.items)
      if((type==OpenSpotSaavnApi.ARTIST||!SearchQuery.exact(text)||SearchQuery.matches(entity.name,text))
        &&seen.add(entity.id))entities.add(entity);
     if(type==OpenSpotSaavnApi.ARTIST){
      if(entities.stream().anyMatch(artist->SearchQuery.exactArtist(artist.name,text))){
       entities.removeIf(artist->!SearchQuery.exactArtist(artist.name,text));
      }
      Set<String> songIds=new HashSet<>();
      for(SaavnSong song:tracks)songIds.add(song.id);
      for(SaavnSong song:response.creditedSongs)if(songIds.add(song.id))tracks.add(song);
      entities.sort(SearchQuery.artistOrder(text));
     }
     page=type==OpenSpotSaavnApi.ARTIST?response.lastPage:requestedPage;
     setLoadingMusic(false);
     adapter.notifyDataSetChanged();
     if(type==OpenSpotSaavnApi.ARTIST&&entities.isEmpty()&&tracks.isEmpty()){
      showSearchStatus(response.hasMore?"Ingen match i de gennemgåede internetresultater."
       :"Ingen match fra internetkilden.");
     }else setStatus("");
     more.setVisibility(response.hasMore?View.VISIBLE:View.GONE);
     openExactArtist();
    });
   }
  }catch(Exception failure){
   if(type!=OpenSpotSaavnApi.ARTIST)showFailure(request,failure);
   else handler.post(()->{
    if(closed||request!=generation)return;
    setLoadingMusic(false);
    showSearchStatus("Internetkildens kunstnersøgning kunne ikke gennemføres.");
    if(requestedPage>0)more.setVisibility(View.VISIBLE);
   });
  }});
 }
 private void openCollection(OpenSpotSaavnApi.Entity entity,boolean append){
  searchBox.cancelPending();
  if(!append){
   playingRowScroll.enter();
   if(selectedEntity==null||!selectedEntity.id.equals(entity.id)||selectedEntity.type!=entity.type)collectionHistory.addLast(new BrowseSnapshot());
   searchBox.setTextSilently("");
   PlaybackKeyboard.hide(this);
  }
  int requestedPage=append&&selectedEntity!=null&&selectedEntity.id.equals(entity.id)&&selectedEntity.type==entity.type?page+1:0;selectedEntity=entity;updateFolderHeading();setFavoritesMode(false);favoriteTab.setFavorites(false);beforeFavorites=null;entityResults=false;
  int request=++generation;api.cancel();OpenSpotSaavnApi connection=new OpenSpotSaavnApi(library.openSpotApiUrl,library.openSpotProxyUrl);api=connection;setLoadingMusic(true);more.setVisibility(View.GONE);setStatus("Henter sange fra "+entity.name+" …");
  if(requestedPage==0){tracks.clear();adapter.notifyDataSetChanged();}
  worker.execute(()->{if(closed||request!=generation)return;try{OpenSpotSaavnApi.Page response=connection.collection(entity,requestedPage);SaavnMusic.remember(this,response.songs);handler.post(()->{if(closed||request!=generation)return;
   if(selectedEntity.image.isEmpty()&&!response.cover.isEmpty()){
    selectedEntity=new OpenSpotSaavnApi.Entity(entity.type,entity.id,entity.name,entity.detail,response.cover,entity.danishArtist);
   }
   mergeSongs(response.songs,requestedPage);page=requestedPage;setLoadingMusic(false);setStatus(entity.name+" · "+adapter.getCount()+" sange");more.setVisibility(response.hasMore?View.VISIBLE:View.GONE);});}catch(Exception failure){showFailure(request,failure);}});
 }
 private void mergeSongs(List<SaavnSong> songs,int requestedPage){if(requestedPage==0)tracks.clear();Set<String> seen=new HashSet<>();for(SaavnSong song:tracks)seen.add(song.id);for(SaavnSong song:songs)if(seen.add(song.id))tracks.add(song);if(selectedEntity==null)Collections.sort(tracks,(left,right)->Boolean.compare(right.danishArtist,left.danishArtist));adapter.notifyDataSetChanged();}
 private void showFailure(int request,Exception failure){handler.post(()->{if(closed||request!=generation)return;setLoadingMusic(false);setStatus(failure.getMessage()==null?"Musikken kunne ikke hentes. Prøv igen.":failure.getMessage());});}
 private void play(SaavnSong selected){
  PlaybackKeyboard.hide(this);
  boolean casting=CastPlayback.connected(this);
  int castRequest=casting?CastPlayback.beginSelection():0;
  searchBox.cancelPending();
  int request=++generation;
  api.cancel();
  setLoadingMusic(false);
  setStatus("Åbner "+selected.title+" …");
  boolean fromFavorites=favorites;
  boolean recent=!fromFavorites&&selectedEntity==null&&query.getText().toString().trim().isEmpty();
  OpenSpotSaavnApi connection=new OpenSpotSaavnApi(library.openSpotApiUrl,library.openSpotProxyUrl);
  api=connection;
  boolean fromArtist=!fromFavorites&&selectedEntity!=null&&selectedEntity.type==OpenSpotSaavnApi.ARTIST;
  List<LocalMedia> displayed=fromFavorites?visibleFavoriteQueue():new ArrayList<>();
  if(fromArtist)for(SaavnSong track:visibleTracks)displayed.add(SaavnMusic.media(track));
  worker.execute(()->{
   try{
    SaavnSong song=SaavnMusic.resolve(this,selected.id,false);
    if(closed||request!=generation||casting&&!CastPlayback.selectionCurrent(castRequest))return;
    List<SaavnSong> tracks=fromFavorites||fromArtist||recent?Collections.emptyList():albumTracks(connection,song,selected.albumId);
    handler.post(()->{
     if(closed||request!=generation||casting&&!CastPlayback.selectionCurrent(castRequest))return;
     setLoadingMusic(false);
     List<LocalMedia> queue=new ArrayList<>(displayed);
     for(SaavnSong track:tracks)queue.add(SaavnMusic.media(track.id.equals(song.id)?song:track));
     LocalMedia file=SaavnMusic.media(song);
     if(recent)queue=RecentPlayback.audioQueue(this,file,true);
     LocalQueue playback=new LocalQueue(queue,file);
     startPlayback(playback.entries.get(playback.start),playback.entries);
     setStatus("Afspiller · "+song.title);
    });
   }catch(Exception failure){
    handler.post(()->{
     if(closed||request!=generation||casting&&!CastPlayback.selectionCurrent(castRequest))return;
     setLoadingMusic(false);
     setStatus(failure.getMessage()==null?"Sangen kunne ikke afspilles.":failure.getMessage());
    });
   }
  });
 }
 private List<SaavnSong> albumTracks(OpenSpotSaavnApi connection,SaavnSong song,String searchAlbumId){
  String albumId=song.albumId.isEmpty()?searchAlbumId:song.albumId;
  if(!OpenSpotSaavnApi.owns(song.id)||!albumId.matches("[A-Za-z0-9_-]{1,100}"))return Collections.singletonList(song);
  try{
   var album=new OpenSpotSaavnApi.Entity(OpenSpotSaavnApi.ALBUM,albumId,song.album,"",song.image);
   List<SaavnSong> tracks=connection.collection(album,0).songs;
   if(tracks.stream().anyMatch(track->track.id.equals(song.id))){
    SaavnMusic.remember(this,tracks.stream().filter(track->!track.id.equals(song.id)).collect(java.util.stream.Collectors.toList()));
    return tracks;
   }
  }catch(java.io.IOException unavailable){/* The selected track can still play on its own. */}
  return Collections.singletonList(song);
 }
 private void openPlayingArtist(String uri,String displayedName){
  if(!SaavnMusic.is(uri))return;
  String id=SaavnMusic.id(uri);
  SaavnSong cached=SaavnMusic.peek(id);
  if(cached!=null&&!cached.artistId.isEmpty()){showArtist(cached);return;}
  int request=++generation;
  setLoadingMusic(true);
  worker.execute(()->{
   SaavnSong song=cached;
   try{song=SaavnMusic.resolve(this,id,true);}catch(Exception unavailable){}
   SaavnSong resolved=song;
   handler.post(()->{
    if(closed||request!=generation)return;
    setLoadingMusic(false);
    if(resolved!=null&&!resolved.artistForBrowse().isEmpty())showArtist(resolved);
    else if(displayedName!=null&&!displayedName.isEmpty())findArtist(displayedName);
    else setStatus(getString(R.string.music_artist_unavailable));
   });
  });
 }
 private void showArtist(SaavnSong song){
  String name=song.artistForBrowse();
  if(name.isEmpty()){setStatus(getString(R.string.music_artist_unavailable));return;}
  if(OpenSpotSaavnApi.owns(song.id)&&song.artistId.matches("[A-Za-z0-9_-]{1,100}")){
   openCollection(new OpenSpotSaavnApi.Entity(OpenSpotSaavnApi.ARTIST,song.artistId,name,"",""),false);
   return;
  }
  findArtist(name);
 }
 private void findArtist(String name){
  artistToOpen=name;
  searchBox.setTextSilently(name);
  search(false);
 }
 private void openExactArtist(){
  if(artistToOpen.isEmpty())return;
  String name=artistToOpen;
  artistToOpen="";
  OpenSpotSaavnApi.Entity match=null;
  int bestRank=2;
  boolean ambiguous=false;
  for(OpenSpotSaavnApi.Entity entity:entities){
   int rank=SearchQuery.artistRank(entity.name,name);
   if(rank>=2)continue;
   if(rank==bestRank)ambiguous=true;
   if(rank<bestRank){
    match=entity;
    bestRank=rank;
    ambiguous=false;
   }
  }
  if(match!=null&&!ambiguous)openCollection(match,false);
 }
 private void openAlbum(SaavnSong song){if(!song.albumId.isEmpty()){openCollection(new OpenSpotSaavnApi.Entity(OpenSpotSaavnApi.ALBUM,song.albumId,song.album,"",song.image),false);return;}if(!OpenSpotSaavnApi.owns(song.id))return;int request=++generation;worker.execute(()->{try{SaavnSong fresh=SaavnMusic.resolve(this,song.id,true);handler.post(()->{if(closed||request!=generation)return;if(!fresh.albumId.isEmpty())openAlbum(fresh);});}catch(Exception ignored){}});}
 private void playSourceFile(LocalMedia file){
  PlaybackKeyboard.hide(this);
  startPlayback(file,favorites?visibleFavoriteQueue():fileMatches);
 }
 private List<LocalMedia> visibleFavoriteQueue(){
  List<LocalMedia> queue=new ArrayList<>(visibleFavorites.size());
  for(Object item:visibleFavorites)queue.add(item instanceof LocalMedia file?file:SaavnMusic.media((SaavnSong)item));
  return queue;
 }
 private void setLoadingMusic(boolean pending){
  loadingMusic=pending;
 }
 private List<LocalMedia> searchSourceFiles(String text){
  if(favorites||selectedEntity!=null||!SearchQuery.ready(text))return Collections.emptyList();
  List<LocalMedia> roots=new ArrayList<>(library.mediaSources.getOrDefault("Musik",Collections.emptyList()));
  roots.removeIf(entry->PcloudDocument.is(entry.uri)&&!LocalMediaPage.cloudAvailable(library.pcloud,entry));
  boolean byArtist=searchType==OpenSpotSaavnApi.ARTIST;
  return fileSearch.search(byArtist?"":text,roots,library.pcloud,entry->!entry.folder&&entry.audio()
   &&(!byArtist||SearchQuery.fileArtistMatches(entry.displayFileName(),text)),
   Comparator.comparing((LocalMedia entry)->PcloudDocument.is(entry.uri)).thenComparing(NaturalNameOrder.MEDIA),
   Integer.MAX_VALUE);
 }
 private void startPlayback(LocalMedia file,List<LocalMedia> queue){boolean casting=CastPlayback.connected(this);if(casting){if(android.os.Build.VERSION.SDK_INT>=37&&checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK")!=android.content.pm.PackageManager.PERMISSION_GRANTED){pendingCastFile=file;pendingCastQueue=queue;requestPermissions(new String[]{"android.permission.ACCESS_LOCAL_NETWORK"},7450);return;}CastPlayback.playLocal(this,file,queue,0);}else{if(mainActivity!=null)mainActivity.stopVideoForMusic();androidx.core.content.ContextCompat.startForegroundService(this,LocalAudioService.playIntent(this,file,queue).putExtra("position",0L));}}
 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){super.onRequestPermissionsResult(request,permissions,grants);if(request==7450&&pendingCastFile!=null){LocalMedia file=pendingCastFile;List<LocalMedia> queue=pendingCastQueue;pendingCastFile=null;pendingCastQueue=null;if(grants.length>0&&grants[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)startPlayback(file,queue);else UiText.toast(this,"Adgang til lokalt netværk kræves for casting.",Toast.LENGTH_LONG).show();}}
 private void addSongActions(PopupMenu menu,SaavnSong song){
  MediaDownloads.add(menu,this,FavoriteLists.of(SaavnMusic.media(song)));
  addMusicFavoriteAction(menu,FavoriteLists.of(SaavnMusic.media(song)));
 }
 private void addAlbumActions(PopupMenu menu,OpenSpotSaavnApi.Entity album){menu.getMenu().add(0,0,MediaMenuOrder.FAVORITE,getString(R.string.add_album_to_named_list,UiText.text(FavoriteLists.displayName("Musik")))).setOnMenuItemClickListener(item->{favoriteAlbum(album);return true;});menu.getMenu().add(0,0,MediaMenuOrder.DOWNLOAD,UiText.text("Download album")).setOnMenuItemClickListener(item->{MediaDownloads.album(this,album.id,album.name);return true;});}
 private final Set<String> savingAlbums=new HashSet<>();
 private void favoriteAlbum(OpenSpotSaavnApi.Entity album){if(!savingAlbums.add(album.id))return;String address=library.openSpotApiUrl,proxy=library.openSpotProxyUrl;worker.execute(()->{try{List<SaavnSong> songs=new OpenSpotSaavnApi(address,proxy).collection(album,0).songs;if(songs.isEmpty())throw new java.io.IOException("Empty album");SaavnMusic.remember(this,songs);handler.post(()->{savingAlbums.remove(album.id);if(closed)return;try{Library fresh=new LibraryStore(this).load();List<LocalMedia> files=new ArrayList<>();for(SaavnSong song:songs)files.add(SaavnMusic.media(song));MusicAlbumFavorites.add(fresh,files);new LibraryStore(this).save(fresh);library=fresh;SaavnMusic.favoriteVersion++;if(favorites)showFavorites();else adapter.notifyDataSetChanged();UiText.toast(this,UiText.text("Albummet er tilføjet til favoritter."),Toast.LENGTH_SHORT).show();}catch(Exception failure){UiText.toast(this,R.string.storage_failed,Toast.LENGTH_LONG).show();}});}catch(Exception failure){handler.post(()->{savingAlbums.remove(album.id);if(!closed)UiText.toast(this,UiText.text("Albummet kunne ikke hentes. Prøv igen."),Toast.LENGTH_LONG).show();});}});}
 private void addMusicFavoriteAction(PopupMenu menu,FavoriteLists.Item item){
  boolean saved=FavoriteLists.isInList(library,item,"Musik");
  menu.getMenu().add(0,0,MediaMenuOrder.FAVORITE,FavoritePicker.actionLabel(this,saved,FavoriteLists.displayName("Musik")))
   .setOnMenuItemClickListener(choice->{
    changeMusicFavorite(fresh->{
     if(saved)FavoriteLists.remove(fresh,item,"Musik");
     else FavoriteLists.assignHome(fresh,item,"Musik");
    });
    return true;
   });
 }
 private void addMusicFavoriteEditing(PopupMenu menu,FavoriteLists.Item item,String title){
  var order=FavoriteLists.orderedItems(library,"Musik");
  FavoritePicker.addReorderActions(menu,order,item,direction->moveMusicFavorite(order,item,direction));
  FavoritePicker.addRename(menu,this,title,value->
   changeMusicFavorite(fresh->FavoriteLists.rename(fresh,"Musik",item,value)));
 }
 private String favoriteFileTitle(LocalMedia file){
  return favorites?FavoriteLists.name(library,"Musik",FavoriteLists.of(file),file.displayFileName()):file.displayFileName();
 }
 private String favoriteTitle(SaavnSong song){
  return favorites?FavoriteLists.name(library,"Musik",FavoriteLists.of(SaavnMusic.media(song)),song.title):song.title;
 }
 private void moveMusicFavorite(List<FavoriteLists.Item> order,FavoriteLists.Item item,int direction){
  changeMusicFavorite(fresh->FavoriteLists.move(fresh,"Musik",order,item,direction));
 }
 private void changeMusicFavorite(java.util.function.Consumer<Library> change){
  try{
   LibraryStore store=new LibraryStore(this);
   Library fresh=store.load();
   change.accept(fresh);
   store.save(fresh);
   library=fresh;
   SaavnMusic.favoriteVersion++;
   adapter.notifyDataSetChanged();
  }catch(Exception failure){UiText.toast(this,R.string.storage_failed,android.widget.Toast.LENGTH_LONG).show();}
 }
 private void setFavoritesMode(boolean selected){
  favorites=selected;
  if(selected)PlaybackKeyboard.focusPage((View)searchBox.getParent());
  searchChoices.setVisibility(selected?View.GONE:View.VISIBLE);
  LinearLayout.LayoutParams tabSpace=(LinearLayout.LayoutParams)favoriteTab.getLayoutParams();
  tabSpace.topMargin=selected?dp(8):0;
  favoriteTab.setLayoutParams(tabSpace);
 }
 private void showFavorites(){
  searchBox.cancelPending();
  if(!favorites)beforeFavorites=new BrowseSnapshot();
  favoriteTab.setFavorites(true);
  rememberFavoriteView(true);
  entityResults=false;
  selectedEntity=null;
  folderHeading.show(Collections.emptyList(),index->{},"",R.drawable.ic_volume);
  entities.clear();
  tracks.clear();
  api.cancel();
  int request=++generation;
  setFavoritesMode(true);
  setLoadingMusic(false);
  more.setVisibility(View.GONE);
  adapter.notifyDataSetChanged();
  setStatus(adapter.getCount()+" favoritter");
  List<FavoriteLists.Item> saved=FavoriteLists.items(library,"Musik");
  worker.execute(()->{
   for(FavoriteLists.Item item:saved){
    if(closed||request!=generation)return;
    if(item.file==null||!SaavnMusic.is(item.file.uri))continue;
    String id=SaavnMusic.id(item.file.uri);
    if(SaavnMusic.peek(id)==null)try{SaavnMusic.resolve(this,id,false);}catch(Exception unavailable){}
   }
   handler.post(()->{if(!closed&&request==generation)adapter.notifyDataSetChanged();});
  });
 }
 private final class BrowseSnapshot {
  final List<SaavnSong> songs=new ArrayList<>(tracks);final List<OpenSpotSaavnApi.Entity> found=new ArrayList<>(entities);
  final OpenSpotSaavnApi.Entity collection=selectedEntity;final boolean showingFavorites=favorites,showingEntities=entityResults,hasMore=more.getVisibility()==View.VISIBLE,waiting=loadingMusic;
  final int resultPage=page,requestType=lastType,first=results.getFirstVisiblePosition(),offset=results.getChildCount()==0?0:results.getChildAt(0).getTop();
  final String message=status.getText().toString(),requestQuery=lastQuery,searchText=query.getText().toString();
 }
 private void rememberFavoriteView(boolean selected){try{Library fresh=new LibraryStore(this).load();fresh.pageFavorites.put("Musik",selected);new LibraryStore(this).save(fresh);library=fresh;SaavnMusic.favoriteVersion++;}catch(Exception failure){UiText.toast(this,R.string.storage_failed,Toast.LENGTH_LONG).show();}}
 private void leaveFavorites(){rememberFavoriteView(false);
  api.cancel();generation++;if(favorites)rememberFavoriteView(false);setFavoritesMode(false);favoriteTab.setFavorites(false);setLoadingMusic(false);BrowseSnapshot saved=beforeFavorites;beforeFavorites=null;
  tracks.clear();entities.clear();selectedEntity=null;entityResults=false;
  String current=query.getText().toString();
  if(saved!=null&&current.equals(saved.searchText)){restoreBrowse(saved);return;}
  adapter.notifyDataSetChanged();more.setVisibility(View.GONE);setStatus("");if(!query.getText().toString().trim().isEmpty())search(false);
 }
 private void restoreBrowse(BrowseSnapshot saved){
  setLoadingMusic(false);
  searchBox.setTextSilently(saved.searchText);
  tracks.clear();tracks.addAll(saved.songs);
  entities.clear();entities.addAll(saved.found);
  selectedEntity=saved.collection;entityResults=saved.showingEntities;page=saved.resultPage;lastQuery=saved.requestQuery;lastType=saved.requestType;
  adapter.notifyDataSetChanged();setStatus(saved.message);
  more.setVisibility(saved.hasMore?View.VISIBLE:View.GONE);
  results.setSelectionFromTop(saved.first,saved.offset);
  if(saved.waiting){
   if(saved.showingFavorites)showFavorites();
   else if(saved.collection!=null)openCollection(saved.collection,false);
   else if(!saved.searchText.trim().isEmpty())search(false);
  }
 }
 private final class TrackAdapter extends BaseAdapter {
  @Override public void notifyDataSetChanged(){
   visibleTracks.clear();
   visibleFavorites.clear();
   updateFolderHeading();
   recentHeading.setVisibility(View.GONE);
   String text=query.getText().toString().trim().toLowerCase(Locale.ROOT);
   if(favorites){
    fileMatches=Collections.emptyList();
    if(!SearchQuery.partial(text))for(FavoriteLists.Item item:FavoriteLists.items(library,"Musik")){
     LocalMedia file=item.file;
     if(file==null||file.folder||!file.audio())continue;
     SaavnSong song=SaavnMusic.is(file.uri)?SaavnMusic.peek(SaavnMusic.id(file.uri)):null;
     String title=song==null?favoriteFileTitle(file):favoriteTitle(song);
     if(SearchQuery.matches(title,song==null?title:title+" "+song.artist+" "+song.album,text))
      visibleFavorites.add(song==null?file:song);
    }
   }else{
    fileMatches=searchSourceFiles(text);
    if(selectedEntity==null&&text.isEmpty()){
     visibleTracks.addAll(recentSongs());
     if(!entityResults&&!visibleTracks.isEmpty())recentHeading.setVisibility(View.VISIBLE);
    }else if(!SearchQuery.partial(text)){
     for(SaavnSong song:tracks)
      if(entityResults||(SearchQuery.exact(text)?SearchQuery.matches(song.title,text):selectedEntity==null
       ||SearchQuery.matches(song.title,song.title+" "+song.artist+" "+song.album,text)))visibleTracks.add(song);
    }
   }
   super.notifyDataSetChanged();
  }
  public int getCount(){return favorites?visibleFavorites.size():fileMatches.size()+onlineCount();}
  private int onlineCount(){return (entityResults?entities.size():0)+visibleTracks.size();}
  public Object getItem(int position){
   if(favorites)return visibleFavorites.get(position);
   int paired=Math.min(fileMatches.size(),onlineCount());
   if(position<2*paired){
    int index=position/2;
    return position%2==0?fileMatches.get(index):onlineItem(index);
   }
   if(fileMatches.size()>paired)return fileMatches.get(position-paired);
   return onlineItem(position-paired);
  }
  private Object onlineItem(int position){
   if(!entityResults)return visibleTracks.get(position);
   return position<entities.size()?entities.get(position):visibleTracks.get(position-entities.size());
  }
  public long getItemId(int position){return position;}
  public View getView(int position,View recycled,ViewGroup parent){
   Object item=getItem(position);
   if(item instanceof LocalMedia file)return sourceFileRow(file);
   SaavnSong song=item instanceof SaavnSong track?track:null;OpenSpotSaavnApi.Entity entity=item instanceof OpenSpotSaavnApi.Entity collection?collection:null;String title=entity==null?favoriteTitle(song):entity.name,imageUrl=entity==null?song.image:entity.image;
   if(song!=null&&imageUrl.isEmpty()&&selectedEntity!=null&&selectedEntity.type==OpenSpotSaavnApi.ALBUM)imageUrl=selectedEntity.image;
   LinearLayout row=row();MediaListStyle.playableRow(row);ImageView image=new ImageView(MusicActivity.this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setContentDescription(UiText.text("Cover til "+title));row.addView(image,new LinearLayout.LayoutParams(dp(48),dp(48)));int fallback=collectionIcon(entity);com.bumptech.glide.Glide.with(MusicActivity.this).load(imageUrl.isEmpty()?null:imageUrl).dontAnimate().placeholder(fallback).error(fallback).override(dp(72),dp(72)).fitCenter().into(image);
   if(song!=null){image.setContentDescription(UiText.text("Åbn album for "+title));image.setOnClickListener(view->openAlbum(song));}
   LinearLayout labels=new LinearLayout(MusicActivity.this);labels.setOrientation(LinearLayout.VERTICAL);labels.setPadding(MediaListStyle.iconGap(labels),0,dp(6),0);TextView name=text(title,16,Color.WHITE);name.setSingleLine();name.setEllipsize(android.text.TextUtils.TruncateAt.END);boolean playing=song!=null&&SaavnMusic.media(song).uri.equals(markedTrack)&&markedPlaying;name.setTypeface(null,playing?Typeface.BOLD:Typeface.NORMAL);
   String description=entity==null?(song.artist.isEmpty()?song.album:song.artist):entity.detail;TextView detail=text(description,13,0xFFAAAAAA);detail.setMaxLines(1);detail.setEllipsize(android.text.TextUtils.TruncateAt.END);labels.addView(name);labels.addView(detail);if(song!=null)AudioFileDuration.bind(detail,description,SaavnMusic.media(song));row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
   if(entity==null)NowPlayingIndicator.show(NowPlayingIndicator.addTo(row),playing);
   if(entity!=null){TextView arrow=text("›",28,0xFFAAAAAA);arrow.setPadding(dp(12),0,dp(12),0);row.addView(arrow);}

   if(!favorites&&SearchQuery.ready(query.getText()))SearchSourceIcon.INTERNET.appendTo(row);
   return row;
  }
 }
 private View sourceFileRow(LocalMedia file){
  LinearLayout row=row();
  MediaListStyle.playableRow(row);
  ImageView icon=new ImageView(this);
  icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
  com.bumptech.glide.Glide.with(this).load(PlaybackArtwork.audioFileModel(file))
   .override(dp(72),dp(72)).fitCenter().dontAnimate()
   .placeholder(R.drawable.ic_music_note).error(R.drawable.ic_music_note).into(icon);
  row.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));
  TextView name=text(favoriteFileTitle(file),16,Color.WHITE);
  name.setPaddingRelative(MediaListStyle.iconGap(row),0,0,0);
  name.setSingleLine();
  name.setEllipsize(android.text.TextUtils.TruncateAt.END);
  AudioFileDuration.addTitle(row,name,file);
  boolean playing=file.uri.equals(markedTrack)&&markedPlaying;
  name.setTypeface(null,playing?Typeface.BOLD:Typeface.NORMAL);
  NowPlayingIndicator.show(NowPlayingIndicator.addTo(row),playing);
  SearchSourceIcon.forUri(file.uri).appendTo(row);
  return row;
 }
 private LinearLayout row(){LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);return row;}
 private TextView text(String label,int size,int color){TextView text=new TextView(this);text.setText(label);text.setTextSize(size);text.setTextColor(color);return text;}
 private Button small(String label,Runnable action){Button button=new Button(this);button.setText(label);button.setAllCaps(false);button.setTextColor(Color.WHITE);button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF253850));button.setOnClickListener(view->action.run());return button;}
 private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
 @Override protected void onStart(){super.onStart();playingRowScroll.enter();adapter.notifyDataSetChanged();handler.post(tick);String text=query.getText().toString().trim();if(!favorites&&!text.isEmpty()&&(selectedEntity!=null||!text.equals(lastQuery)))searchLive();}
 @Override protected void onStop(){searchBox.cancelPending();handler.removeCallbacks(tick);super.onStop();}
 @Override protected void onSaveInstanceState(Bundle state){state.putString("query",query.getText().toString());state.putBoolean("favorites",favorites);state.putInt("searchType",searchType);if(favorites&&beforeFavorites!=null&&beforeFavorites.collection!=null){state.putString("favoriteReturnCollectionId",beforeFavorites.collection.id);state.putString("favoriteReturnCollectionName",beforeFavorites.collection.name);state.putInt("favoriteReturnCollectionType",beforeFavorites.collection.type);state.putString("favoriteReturnCollectionImage",beforeFavorites.collection.image);}if(selectedEntity!=null){state.putString("collectionId",selectedEntity.id);state.putString("collectionName",selectedEntity.name);state.putInt("collectionType",selectedEntity.type);state.putString("collectionImage",selectedEntity.image);}super.onSaveInstanceState(state);}
 @Override protected void onDestroy(){searchBox.cancelPending();closed=true;generation++;api.cancel();fileSearch.close();worker.shutdownNow();handler.removeCallbacksAndMessages(null);super.onDestroy();}
}
