package dk.stream.android;

import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatCheckBox;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.mediarouter.app.MediaRouteButton;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import com.bumptech.glide.Glide;
import com.google.android.gms.cast.*;
import com.google.android.gms.cast.framework.*;
import java.util.*;
import java.util.concurrent.*;

@androidx.media3.common.util.UnstableApi
public final class MainActivity extends AppCompatActivity {
 @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){return CastPlayback.volumeKey(this,event)||super.dispatchKeyEvent(event);}
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final ExecutorService catalogReader=Executors.newSingleThreadExecutor();
 private java.util.concurrent.Future<?> catalogRestoreTask;private int catalogRestoreGeneration;
 private final ExecutorService epgWorker=Executors.newSingleThreadExecutor();
 private EpgRepository epgRepository;
 private final Map<String,EpgData> epgData=new HashMap<>();
 private final Set<String> epgPending=new HashSet<>();
 private final GuideRecovery guideRecovery=new GuideRecovery();
 private final Map<String,Long> epgAttempted=new HashMap<>();
 private boolean updatingAll,radioMode,favoritesPage,choosingFavoriteTab;
 private LinearLayout headerOutputs;private FrameLayout headerBrandSlot;private MediaRouteButton headerCast;
 private RadioBar miniBar;
 private FrameLayout headerFrame;private LinearLayout destinationRow;private String destination="";private LinearLayout pageRoot,destinationHeader;private MusicSearchField destinationSearch;private TextView destinationTitle;private FavoriteViewSwitch destinationFavorites;
 private FavoriteHub favoriteHub;private boolean favoriteHubMode;
 private Spinner startupViewChoice;private boolean refreshingStartup;private Spinner startupPageChoice;private java.util.List<String> startupPageNames=new java.util.ArrayList<>();
 private Spinner favoriteCategories;
 private final List<Integer> favoriteCategoryIds=new ArrayList<>();
 private int currentFavoriteTab;
 private LocalFilesPanel localPanel;
 private boolean localMode,pcloudMode;
 private PcloudPanel pcloudPanel;
 private boolean localPlayerAttached,activityStarted,acceptLocalPlayback=true;
 private String pendingLocalVideo;
 private String replacingLocalFolder,pickingMediaPage;
 private MediaRouteButton castRouteButton;
 private LocalMedia waitingCloudCastVideo;private int waitingCloudCastSelection;
 private LocalMedia pendingCastFile;private boolean pendingCastResumeParked;private long pendingCastPosition;private List<LocalMedia> pendingCastQueue;
 private final ExecutorService localWorker=Executors.newSingleThreadExecutor();
 private RadioPanel radioPanel;
 private final Runnable epgTick=new Runnable() {
  public void run() {if(isDestroyed()) return;if(adapter!=null) adapter.notifyDataSetChanged();if(favoriteHub!=null)favoriteHub.programmeChanged();if(playbackPanel!=null)playbackPanel.refresh();loadAssignedGuides(false);if(radioPanel!=null)radioPanel.refreshIfStale();refreshStaleCatalogs();list.postDelayed(this,60000);}
 };
 private Library library=new Library();
 private LibraryPersistence store;
 private boolean storageReadable=true,loading,favoritesMode;
 private boolean settingsTransferBusy,applyingSettings;
 private final ExecutorService settingsWorker=Executors.newSingleThreadExecutor();
 private Catalog catalog=new Catalog();
 private final Map<String,Catalog> sourceCatalogs=new LinkedHashMap<>();
 private final Map<String,Library.Source> cachedSourceConfigs=new HashMap<>();
 private CombinedCatalog combinedCatalog=new CombinedCatalog(java.util.Collections.emptyList(),java.util.Collections.emptyMap());
 private final SeriesIndex seriesIndex=new SeriesIndex(()->{
  if(localMode&&destination.equals("Serier"))localPanel.refreshStreamingResults();
 });
 private final ExecutorService streamingWorker=Executors.newFixedThreadPool(3);
 private Library.Source activeSource;
 private List<Library.Entry> visible=new ArrayList<>();
 private Playlist.Kind currentKind=Playlist.Kind.TV;
 private final RadioButton[] kindButtons=new RadioButton[3];
 private Spinner groups;
 private SpacedRadioGroup sections;
 private EditText search;
 private TextView status,pageTitle;
 private FavoriteListView list;
 private ChannelAdapter adapter;
 private DrawerLayout drawer;
 private int musicFavoriteVersion;
 private Button settingsToggle;private LinearLayout settingsContent;
 private boolean videoMinimized,videoAudioOnly;
 private boolean notificationPlayerRequested;
 private String videoPage="";
 private boolean videoPageFavorites;
 private String videoPageQuery="",videoPageGroup="";
 private List<LocalMedia> videoLocalFolders=java.util.Collections.emptyList();
 private List<okhttp3.HttpUrl> videoCloudFolders=java.util.Collections.emptyList();

 private void rememberVideoPage(){
  if(videoPage.isEmpty()||!videoPage.equals(destination)||videoPageFavorites!=destinationFavorites.favoritesSelected())return;
  videoPageQuery=localMode?localPanel.searchQuery():destinationSearch.input.getText().toString();
  videoPageGroup=!localMode&&!pcloudMode&&!favoriteHubMode&&groups.getSelectedItemPosition()>0
   ?String.valueOf(groups.getSelectedItem()):"";
  videoLocalFolders=localMode?localPanel.folderPath():java.util.Collections.emptyList();
  videoCloudFolders=pcloudMode?pcloudPanel.folderPath():java.util.Collections.emptyList();
 }
 private void beginVideoPage(){
  videoPage=destination;
  videoPageFavorites=!destination.isEmpty()&&destinationFavorites.favoritesSelected();
  rememberVideoPage();
 }
 private void closeVideoPage(){
  boolean clearSearch=!pcloudMode&&!videoPage.isEmpty()&&videoPage.equals(destination);
  videoPage="";
  videoPageQuery="";
  videoPageGroup="";
  videoLocalFolders=java.util.Collections.emptyList();
  videoCloudFolders=java.util.Collections.emptyList();
  if(clearSearch){
   destinationSearch.setTextSilently("");
   searchDestination();
  }
 }

 private ExoPlayer player;
 private final PlaybackLoudness loudness=new PlaybackLoudness();
 private PlayerView video;
 private PlaybackPanel playbackPanel;
 private LinearLayout content;
 private FrameLayout fullscreenHost;
 private RadioBar fullscreenAudio;
 private boolean fullscreen;
 private int panelIndex,previousOrientation,previousCutoutMode;
 private boolean fullscreenLandscape;
 private ParkedPlayback fullscreenParkedVideo;
 private boolean startingFullscreenParkedVideo;
 private androidx.media3.session.MediaSession videoSession;
 private boolean backgroundPlayback;
 private int videoArtworkGeneration;
 private Playlist.Channel pendingCastVideo;
 private long pendingCastVideoPosition;
 private final ExecutorService castStreamWorker=Executors.newSingleThreadExecutor();private int castLoadGeneration;
 private final ExecutorService videoArtworkWorker=Executors.newSingleThreadExecutor();
 private static final String VIDEO_TOGGLE="dk.stream.android.VIDEO_TOGGLE",VIDEO_STOP="dk.stream.android.VIDEO_STOP";
 private final androidx.activity.result.ActivityResultLauncher<String> notificationPermission=registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),granted->{});
 private final android.content.BroadcastReceiver videoTransport=new android.content.BroadcastReceiver() {
  @Override public void onReceive(android.content.Context context,android.content.Intent intent) {if(DailyGuideJob.CHANGED.equals(intent.getAction())){epgAttempted.clear();loadAssignedGuides(false);}else if(LocalAudioService.CHANGED.equals(intent.getAction())) {if(activityStarted) syncLocalPlayback();
   ExoPlayer shared=LocalAudioService.player();
   LocalMedia current=LocalAudioService.current();
   if(shared!=null&&current!=null&&shared.getPlaybackState()==Player.STATE_ENDED)advanceVideoQueue(current.uri);}else if(VIDEO_STOP.equals(intent.getAction())) stopPlaybackState();else if(VIDEO_TOGGLE.equals(intent.getAction())) togglePlaybackState();else if(SystemPlaybackControls.LIVE.equals(intent.getAction())&&playbackPanel.liveChannel())goToLive();else if(player!=null&&!playbackPanel.liveChannel()&&!TvRecordingService.active())SystemPlaybackControls.seek(player,intent.getAction());}
 };
 private long resumePosition;
 private boolean pipLayout,pipWasFullscreen,pipWasActive;
 private String pipPlaybackKey;
 private LocalChannelLogos localLogos;
 private com.google.android.gms.cast.framework.media.RemoteMediaClient watchedRemote;
 private final com.google.android.gms.cast.framework.media.RemoteMediaClient.Callback remoteUpdates=new com.google.android.gms.cast.framework.media.RemoteMediaClient.Callback() {
  @Override public void onStatusUpdated() {
   if(watchedRemote!=null&&watchedRemote.getPlayerState()==com.google.android.gms.cast.MediaStatus.PLAYER_STATE_IDLE
    &&watchedRemote.getMediaStatus()!=null&&watchedRemote.getMediaStatus().getIdleReason()==com.google.android.gms.cast.MediaStatus.IDLE_REASON_FINISHED)
   {
    String ended=CastPlayback.historyKey(MainActivity.this);
    if(!PcloudDocument.is(ended))advanceVideoQueue(ended);
    else if(videoContinuation!=null){
     int selection=CastPlayback.selection();
     playbackPanel.post(()->{if(CastPlayback.finishedCloudFile(selection,ended))advanceVideoQueue(ended);});
    }
   }
   syncCloudCastVideo();
   if(notificationPlayerRequested&&notificationCastPlayer)openNotificationPlayer();
   if(playbackPanel!=null) playbackPanel.refresh();if(localMode&&LocalMediaPage.streamingKind(destination)!=null)localPanel.playbackChanged();if(adapter!=null) adapter.notifyDataSetChanged();}
  @Override public void onMetadataUpdated() {syncCloudCastVideo();if(playbackPanel!=null) playbackPanel.refresh();}
 };
 private CastContext cast;
 private Playlist.Channel selected;private Library.Entry tvAnchor;private int tvBackupIndex;private String tvActiveUrl;
 private LinearLayout groupControls;
 private final SessionManagerListener<CastSession> sessions=new SessionManagerListener<CastSession>() {
  public void onSessionStarted(CastSession s,String id) {
   resetVideoAudioMode();
   if(!fullscreen)showVideoPanel(false);
   watchRemote();
   updateMiniPlayerParams();
   if(ImageSession.viewing())return;
   LocalMedia current=LocalAudioService.current();
   if(current!=null){
    if(!current.audio()){
     playbackPanel.expectCastMedia(current.uri);
     showCastFile(current,true);
     if(activityStarted)openCastVideo(current.displayName());
    }else if(activityStarted)startActivity(AudioPlayerActivity.openingFile(MainActivity.this,current,true));
    return;
   }
   LocalMedia radioFile=RadioPlaybackService.selectedFile();
   RadioStation radio=RadioPlaybackService.selectedStation();
   if(radioFile!=null||radio!=null){
    if(activityStarted)startActivity(radioFile!=null
     ?AudioPlayerActivity.openingFile(MainActivity.this,radioFile,true)
     :AudioPlayerActivity.openingRadio(MainActivity.this,radio,true));
    return;
   }
   if(selected!=null&&player!=null&&player.getCurrentMediaItem()!=null&&!localPlayerAttached
     &&!selected.url.startsWith("content:")){
    play(selected,player.getCurrentPosition());
    return;
   }
   ParkedPlayback parked=ParkedPlayback.read(MainActivity.this);
   if(parked==null)return;
   if(parked.radio!=null){
    CastPlayback.playRadio(MainActivity.this,parked.radio);
    if(activityStarted)startActivity(AudioPlayerActivity.openingRadio(MainActivity.this,parked.radio,true));
   }
   else if(parked.file!=null)resumeParkedFile(parked);
   else play(parked.video,parked.position);
  }
  public void onSessionResumed(CastSession s,boolean suspended) {
   watchRemote();
   updateMiniPlayerParams();
   if(activityStarted&&CastPlayback.hasMedia(MainActivity.this)&&!CastPlayback.audio(MainActivity.this)
     &&!CastPlayback.image(MainActivity.this))openCastVideo(CastPlayback.title(MainActivity.this));
   else if(!fullscreen)showVideoPanel(false);
   playbackPanel.refresh();
   if(notificationPlayerRequested&&notificationCastPlayer)openNotificationPlayer();
  }
  public void onSessionEnded(CastSession s,int error) {watchRemote();if(playbackPanel!=null) playbackPanel.refresh();if(adapter!=null) adapter.notifyDataSetChanged(); }
  public void onSessionStarting(CastSession s) { }
  public void onSessionStartFailed(CastSession s,int error) { status.setText(R.string.cast_failed); }
  public void onSessionEnding(CastSession s) { }
  public void onSessionResuming(CastSession s,String id) { }
  public void onSessionResumeFailed(CastSession s,int error) { }
  public void onSessionSuspended(CastSession s,int reason) {if(adapter!=null) adapter.notifyDataSetChanged();}
 };

 @Override public void onCreate(Bundle state) {
  androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES);
  super.onCreate(state);PlaybackNotices.rename(this);CastPlayback.init(this);videoMinimized=state!=null?state.getBoolean("videoMinimized",false):LocalAudioService.current()!=null;if(state!=null){replacingLocalFolder=state.getString("replacingLocalFolder");pickingMediaPage=state.getString("pickingMediaPage");pickingSubtitleFor=state.getString("pickingSubtitleFor","");}androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
  android.content.IntentFilter transport=new android.content.IntentFilter(VIDEO_TOGGLE);transport.addAction(VIDEO_STOP);transport.addAction(SystemPlaybackControls.LIVE);transport.addAction(SystemPlaybackControls.BACK);transport.addAction(SystemPlaybackControls.FORWARD);transport.addAction(LocalAudioService.CHANGED);transport.addAction(DailyGuideJob.CHANGED);androidx.core.content.ContextCompat.registerReceiver(this,videoTransport,transport,androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
  epgRepository=new EpgRepository(this);store=new LibraryStore(this);localLogos=LocalChannelLogos.load(this);setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
  try {
   library=store.load();
   String legacy=getPreferences(0).getString("playlist","");
   if(!legacy.isEmpty()) {
    if(library.sources.isEmpty()) { Library.Source migrated=library.addSource(Library.Source.m3u("",legacy));library.lastSourceId=migrated.id;store.save(library); }
    getPreferences(0).edit().remove("playlist").apply();
   }
  } catch(Exception e) { storageReadable=false; }
  if(storageReadable)DailyGuideJob.sync(this,library);
  favoritesPage=false;favoritesMode=false;
  drawer=new DrawerLayout(this);drawer.setBackgroundColor(Color.rgb(16,16,16));
  LinearLayout root=column();pageRoot=root;root.setBackgroundColor(Color.rgb(16,16,16));
  content=root;drawer.addView(root,new DrawerLayout.LayoutParams(-1,-1));
  FrameLayout screen=new FrameLayout(this);screen.addView(drawer,new FrameLayout.LayoutParams(-1,-1));
  fullscreenHost=new FrameLayout(this);fullscreenHost.setBackgroundColor(Color.BLACK);fullscreenHost.setVisibility(View.GONE);screen.addView(fullscreenHost,new FrameLayout.LayoutParams(-1,-1));setContentView(screen);
  getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){
   @Override public void handleOnBackPressed(){
    if(recordingBlocked())return;
    if(fullscreenAudio!=null){closeFullscreenAudio();return;}
    if(fullscreen){exitFullscreen();return;}
    if(backWithinPage())return;
    if(!atFavoritesHome()){showFavoritesHome();return;}
    if(!miniPlaybackReady()||!enterMiniPlayer())moveTaskToBack(true);
   }
  });
  androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{
   androidx.core.graphics.Insets bars=insets.getInsetsIgnoringVisibility(androidx.core.view.WindowInsetsCompat.Type.systemBars()|androidx.core.view.WindowInsetsCompat.Type.displayCutout());
   MediaListStyle.applyPagePadding(view, bars);return insets;
  });
  FrameLayout header=new FrameLayout(this);headerFrame=header;root.addView(header,new LinearLayout.LayoutParams(-1,dp(64)));
  FrameLayout brandSlot=new FrameLayout(this);headerBrandSlot=brandSlot;FrameLayout.LayoutParams brandPosition=new FrameLayout.LayoutParams(-1,dp(64),Gravity.CENTER);brandPosition.leftMargin=dp(80);brandPosition.rightMargin=dp(80);header.addView(brandSlot,brandPosition);
  ImageView brand=new ImageView(this);brand.setImageResource(R.drawable.brand_banner);brand.setScaleX(1.215f);brand.setScaleY(1.215f);brand.setScaleType(ImageView.ScaleType.FIT_CENTER);brand.setAdjustViewBounds(true);brand.setContentDescription(getString(R.string.app_name));brand.setPadding(dp(8),dp(4),dp(8),dp(4));brandSlot.addView(brand,new FrameLayout.LayoutParams(-1,dp(64),Gravity.CENTER));
  brand.setContentDescription(getString(R.string.open_menu));
  brand.setOnClickListener(view->drawer.openDrawer(androidx.core.view.GravityCompat.START));
  headerOutputs=new LinearLayout(this);headerOutputs.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);headerOutputs.addView(new AndroidAutoOutputButton(this),new LinearLayout.LayoutParams(dp(40),dp(48)));headerOutputs.addView(new BluetoothOutputButton(this),new LinearLayout.LayoutParams(dp(40),dp(48)));
  headerCast=new CastOutputButton(this){@Override public boolean performClick(){if(!CastPlayback.connected(MainActivity.this)&&(LocalAudioService.current()!=null||ImageSession.viewing())&&android.os.Build.VERSION.SDK_INT>=37&&checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK")!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{"android.permission.ACCESS_LOCAL_NETWORK"},7303);return true;}return super.performClick();}};headerOutputs.addView(headerCast,new LinearLayout.LayoutParams(dp(40),dp(48)));header.addView(headerOutputs,new FrameLayout.LayoutParams(-2,dp(48),Gravity.RIGHT|Gravity.CENTER_VERTICAL));

  createDrawer();
  androidx.activity.OnBackPressedCallback closeDrawer=new androidx.activity.OnBackPressedCallback(false) {
   @Override public void handleOnBackPressed() {drawer.closeDrawer(androidx.core.view.GravityCompat.START);}
  };
  getOnBackPressedDispatcher().addCallback(this,closeDrawer);
  drawer.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
   @Override public void onDrawerOpened(View view) {closeDrawer.setEnabled(true);}
   @Override public void onDrawerClosed(View view) {closeDrawer.setEnabled(false);collapseSettings();}
  });
  destinationHeader=column();destinationHeader.setPadding(0,0,0,dp(8));destinationHeader.setVisibility(View.GONE);destinationRow=new LinearLayout(this);destinationRow.setGravity(Gravity.CENTER_VERTICAL);destinationRow.setMinimumHeight(getResources().getDimensionPixelSize(R.dimen.page_heading_height));destinationTitle=text("",28,Color.WHITE);destinationTitle.setTypeface(null,android.graphics.Typeface.BOLD);destinationRow.addView(destinationTitle,new LinearLayout.LayoutParams(0,-2,1));destinationRow.addView(HomeNavigationButton.create(this,this::showFavoritesHome));destinationHeader.addView(destinationRow);destinationSearch=new MusicSearchField(this,this::searchDestination);destinationSearch.onSubmit(()->{
   searchDestination();
  });destinationSearch.input.setOnTouchListener((view,event)->{
   if(event.getAction()==android.view.MotionEvent.ACTION_DOWN)destinationSearch.input.setCursorVisible(true);
   return false;
  });destinationHeader.addView(destinationSearch,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));addStreamingSearchChoices();destinationFavorites=new FavoriteViewSwitch(this,selected->{String page=destination;if(page.isEmpty())return;String query=selected&&destinationFavorites.favoritesSelected()?"":destinationSearch.input.getText().toString();
   if(changeLibrary(()->library.pageFavorites.put(page,selected))){
    openDestination(page,selected,!selected);
    restoreDestinationSearch(query);
   }});LinearLayout.LayoutParams favoriteSpace=new LinearLayout.LayoutParams(-1,dp(42));favoriteSpace.topMargin=dp(8);destinationHeader.addView(destinationFavorites,favoriteSpace);root.addView(destinationHeader);
  pageTitle=text("",20,Color.WHITE);pageTitle.setTypeface(null,android.graphics.Typeface.BOLD);pageTitle.setPadding(dp(4),dp(12),0,dp(8));root.addView(pageTitle);
  status=text("",13,Color.LTGRAY);status.setVisibility(View.GONE);status.setPadding(dp(4),0,0,dp(8));root.addView(status);
  playbackPanel=new PlaybackPanel(this,new PlaybackPanel.Actions() {
   @Override public Player player(){return MainActivity.this.player;}
   @Override public ParkedPlayback parkedVideo(){return fullscreenParkedVideo;}
   @Override public boolean landscape(){return fullscreenLandscape;}
   @Override public void rotateFullscreen(){MainActivity.this.rotateFullscreen();}
   @Override public void pickSubtitle(){pickSubtitleFile();}
   @Override public String programme(){return currentTvProgramme(null);}
   @Override public boolean audioModeAvailable(){return selected!=null&&player!=null&&connectedCast()==null&&!TvRecordingService.active();}
   @Override public boolean audioOnly(){return videoAudioOnly;}
   @Override public void toggleVideoPicture(){confirmVideoPictureSwitch();}
   @Override public void openPlayingList(){MainActivity.this.openPlayingList();}
   @Override public boolean openCoverList(String expectedKey){
    if(fullscreenParkedVideo!=null)return PlaybackListOrigin.openParked(MainActivity.this,fullscreenParkedVideo);
    if(expectedKey!=null)return PlaybackListOrigin.open(MainActivity.this,expectedKey);
    return MainActivity.this.openPlayingList();
   }
   public FavoriteLists.Item downloadItem(){FavoriteLists.Item item=MediaDownloads.current(MainActivity.this);return item!=null?item:selected!=null&&selected.kind!=Playlist.Kind.TV?FavoriteLists.of(new Library.Entry("",selected)):null;}
   public boolean recordingAvailable(){return selected!=null&&selected.kind==Playlist.Kind.TV&&!selected.url.startsWith("content:");}
   public boolean recording(){return TvRecordingService.active();}
   public void toggleRecording(){confirmTvRecording();}
   public boolean backupAvailable(){return tvAnchor!=null&&selected!=null&&selected.kind==Playlist.Kind.TV;}
   public void switchBackup(){switchTvBackup();}
   public boolean liveChannel(){return selected!=null&&selected.kind==Playlist.Kind.TV&&!selected.url.startsWith("content:");}
   public void goLive(){goToLive();}
   public void chooseCast(){castRouteButton.performClick();}
   public void togglePlayback() {togglePlaybackState();}
   public void toggleFullscreen() {if(fullscreen) exitFullscreen();else enterFullscreen();}
   public Object castCover(){
    if(selected==null)return null;
    String bundled=selected.kind==Playlist.Kind.TV?localLogos.find(selected.name):null;
    if(bundled!=null)return bundled;
    return selected.logoUrl.isEmpty()?null:LogoRequests.model(selected.logoUrl,selected.url);
   }
   public boolean pictureInPicture(){return android.os.Build.VERSION.SDK_INT>=26&&isInPictureInPictureMode();}
   public void volumeFailed() {UiText.toast(MainActivity.this,R.string.volume_failed,Toast.LENGTH_SHORT).show();}
   public boolean playing() {CastSession session=connectedCast();return session!=null && session.getRemoteMediaClient()!=null?(session.getRemoteMediaClient().isPlaying()||session.getRemoteMediaClient().isBuffering()):player!=null && player.getPlayWhenReady() && player.getPlaybackState()!=Player.STATE_IDLE && player.getPlaybackState()!=Player.STATE_ENDED && player.getPlayerError()==null;}
   public boolean fullscreen() {return fullscreen;}
   public CastSession castSession() {return connectedCast();}
  });
  castRouteButton=playbackPanel.castButton();
  video=playbackPanel.video;video.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateMiniPlayerParams());root.addView(playbackPanel,new LinearLayout.LayoutParams(-1,-2));panelIndex=root.indexOfChild(playbackPanel);
  sections=new SpacedRadioGroup(this);root.addView(sections);
  int[] labels={R.string.tv,R.string.films,R.string.series};
  for(int i=0;i<labels.length;i++) {
   RadioButton button=new RadioButton(this);button.setId(View.generateViewId());button.setText(labels[i]);kindButtons[i]=button;sections.addChoice(button,ViewGroup.LayoutParams.WRAP_CONTENT);
  }
  kindButtons[0].setChecked(true);
  favoriteCategories=dropdown();favoriteCategories.setContentDescription(UiText.text("Vælg favoritkategori"));root.addView(favoriteCategories,new LinearLayout.LayoutParams(-1,dp(48)));
  groups=new androidx.appcompat.widget.AppCompatSpinner(this,Spinner.MODE_DROPDOWN){@Override public boolean performClick(){if(getAdapter()==null)return false;androidx.appcompat.widget.ListPopupWindow popup=new androidx.appcompat.widget.ListPopupWindow(MainActivity.this);popup.setAnchorView(this);popup.setWidth(getWidth());popup.setModal(true);popup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF505050));popup.setAdapter((ListAdapter)getAdapter());popup.setOnItemClickListener((parent,row,position,id)->{setSelection(position);popup.dismiss();});popup.show();popup.getListView().setOnItemLongClickListener((parent,row,position,id)->{if(position==0)return false;String name=String.valueOf(getAdapter().getItem(position));showGroupFavoriteMenu(row,name);return true;});return true;}};
  groups.setContentDescription(getString(R.string.select_group));groups.setOnLongClickListener(view->{if(groups.getSelectedItemPosition()<=0)return false;showGroupFavoriteMenu(groups,String.valueOf(groups.getSelectedItem()));return true;});groupControls=new LinearLayout(this);groupControls.setGravity(Gravity.CENTER_VERTICAL);root.addView(groupControls,new LinearLayout.LayoutParams(-1,dp(48)));groupControls.addView(groups,new LinearLayout.LayoutParams(-1,-1));
  search=new ClearableSearchEditText(this);search.setSingleLine();search.setHint(R.string.search_hint);root.addView(search,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
  list=new FavoriteListView(this);MediaListStyle.apply(list);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  radioPanel=new RadioPanel(this,()->library,this::changeLibrary,()->{requestNotificationPermission();if(selected!=null) stopPlaybackState();});radioPanel.onClearPageQuery(()->destinationSearch.setTextSilently(""));radioPanel.setVisibility(View.GONE);root.addView(radioPanel,new LinearLayout.LayoutParams(-1,0,1));
  localPanel=new LocalFilesPanel(this,new LocalFilesPanel.Actions() {
   public void folderSearchChanged(String query){destinationSearch.setTextSilently(query);}
   public Library library() {return library;}
   public boolean save(Runnable change) {return changeLibrary(change);}
   public void pickFiles() {pickLocal(false);}
   public void pickFolder() {replacingLocalFolder=null;pickLocal(true);}
   public void changeFolder(LocalMedia entry) {replacingLocalFolder=entry.uri;pickLocal(true);}
   public void play(LocalMedia entry) {List<LocalMedia> queue=localPanel.playbackEntries();rememberFileList(entry,queue);chooseLocalPlayback(entry.withHistoryDisabled(!localPanel.remembersProgress()),queue);localPanel.refreshStreamingResults();}
   public boolean playing(LocalMedia entry){return isFilePlaying(entry);}
   public List<Library.Entry> searchStreams(Playlist.Kind kind,String query,int limit){return combinedCatalog.search(kind,query,limit);}
   public List<Library.Entry> searchSeries(String query,int limit){return seriesIndex.searchSeries(query,limit);}
   public List<Library.Entry> searchEpisodes(String query,int limit){return seriesIndex.searchEpisodes(query,limit);}
   public boolean showStreamingGroupActions(View anchor,Playlist.Kind kind,String group){
    return MainActivity.this.showStreamingGroupActions(anchor,kind,group);
   }
   public List<String> streamingGroups(Playlist.Kind kind){return new ArrayList<>(catalog.groups(kind));}
   public List<Library.Entry> searchInGroup(Playlist.Kind kind,String group,String query,int limit){
    return kind==Playlist.Kind.SERIES?seriesIndex.searchSeries(group,query,limit):combinedCatalog.search(kind,group,query,limit);
   }
   public void openSeasons(Library.Entry entry,java.util.function.Consumer<List<XtreamClient.Episode>> result){seriesIndex.open(entry,result);}
   public void playStream(Library.Entry entry){open(entry);}
   public void playListedVideo(Playlist.Kind kind,FavoriteLists.Item item,List<FavoriteLists.Item> queue,boolean recent){
    MainActivity.this.playListedVideo(kind,item,queue,recent);
   }
   public boolean playingStream(Library.Entry entry){return isChannelPlaying(entry.channel);}
   public String programme(Library.Entry entry){return programmeTitle(entry,System.currentTimeMillis());}
  });localPanel.setVisibility(View.GONE);root.addView(localPanel,new LinearLayout.LayoutParams(-1,0,1));
  pcloudPanel=new PcloudPanel(this,new PcloudPanel.Actions(){
   public void folderSearchChanged(String query){destinationSearch.setTextSilently(query);}
   public void signIn(){showPcloudLogin(()->openDestination("Cloud",false));}
   public Library library(){return library;}public boolean save(Runnable mutation){return changeLibrary(mutation);}public void play(LocalMedia entry,List<LocalMedia> queue){rememberFileList(entry,queue);chooseLocalPlayback(entry.withHistoryDisabled(true),queue);}public boolean playing(LocalMedia entry){return isFilePlaying(entry);}public void navigationChanged(boolean inside){}
  });pcloudPanel.setVisibility(View.GONE);root.addView(pcloudPanel,new LinearLayout.LayoutParams(-1,0,1));
  favoriteHub=new FavoriteHub(this,new FavoriteHub.Actions(){
   public void folderSearchChanged(String query){destinationSearch.setTextSilently(query);}
   public Library library(){return library;}public boolean save(Runnable change){return changeLibrary(change);}
   public void navigation(boolean back){if(favoriteHubMode)updateHeaderOutputs();}
   public void openMenu(){drawer.openDrawer(androidx.core.view.GravityCompat.START);}
   public void openMusic(){MainActivity.this.openMusic();}
   public void playRecent(LocalMedia file){
    if(recordingBlocked())return;
    chooseLocalPlayback(file,RecentPlayback.fileQueue(MainActivity.this,file));
   }
   public void home(){showFavoritesHome();}
   public void openPage(String name){openDestination(name);}
   public String programme(Library.Entry entry){return programmeTitle(entry,System.currentTimeMillis());}
   public void play(FavoriteLists.Item item,List<LocalMedia> queue){
    if(recordingBlocked())return;
    if(item.stream!=null&&item.stream.channel.seriesId!=null){open(item.stream);return;}
    Playlist.Kind kind=item.stream!=null?item.stream.channel.kind:LocalMediaPage.streamingKind(destination);
    if(kind!=null&&item.radio==null&&(item.file==null||!item.file.audio()&&!item.file.image())){
     playListedVideo(kind,item,favoriteHub.videoQueue(),false);
    }else if(item.radio!=null)radioPanel.play(item.radio);
    else{rememberFileList(item.file,queue);chooseLocalPlayback(item.file,queue);}
   }
   public boolean playing(FavoriteLists.Item item){return item.stream!=null?isChannelPlaying(item.stream.channel):item.radio!=null?RadioPlaybackService.playing(item.radio.id)||CastPlayback.hasMedia(MainActivity.this)&&CastPlayback.title(MainActivity.this).equals(item.radio.displayName()):isFilePlaying(item.file);}
  });favoriteHub.setVisibility(View.GONE);root.addView(favoriteHub,new LinearLayout.LayoutParams(-1,0,1));
  miniBar=new RadioBar(this,()->{requestNotificationPermission();if(selected!=null) stopPlaybackState();},barVideoActions(()->{if(LocalAudioService.current()!=null)syncLocalPlayback();enterFullscreen();},true));
  PlaybackDock.placeBelowContent(root,miniBar);
  adapter=new ChannelAdapter();list.setAdapter(adapter);
  list.setFavoriteListener(new FavoriteListView.Listener() {
   public boolean enabled() {return !loading&&!updatingAll&&list.isEnabled();}
   public boolean canReorder(){return favoritesMode&&(favoritesPage||search.getText().toString().trim().isEmpty());}
   public void showActions(int position,View anchor) {
    if(position<0||position>=visible.size()) return;
    Library.Entry entry=visible.get(position);
    PopupMenu menu=new StablePopupMenu(MainActivity.this,anchor);
    FavoriteLists.Item favoriteItem=FavoriteLists.of(entry);
    if(favoritesMode)MediaDownloads.addFavorite(menu,MainActivity.this,favoriteItem);
    else MediaDownloads.add(menu,MainActivity.this,favoriteItem);
    boolean favorite=entry.channel.kind==Playlist.Kind.TV?(TvFavorites.mask(library,entry)&1)!=0:library.isFavorite(entry);
    menu.getMenu().add(0,0,MediaMenuOrder.FAVORITE,FavoritePicker.actionLabel(MainActivity.this,favorite,FavoriteLists.displayName(new String[]{"TV","Film","Serier"}[entry.channel.kind.ordinal()]))).setOnMenuItemClickListener(item->{if(favorite){if(changeLibrary(()->{if(entry.channel.kind==Playlist.Kind.TV)TvFavorites.remove(library,entry,0);else FavoriteLists.remove(library,FavoriteLists.of(entry));}))filter();}else FavoritePicker.show(MainActivity.this,library,MainActivity.this::changeLibrary,FavoriteLists.of(entry),MainActivity.this::filter);return true;});if(library.isFavorite(entry)&&entry.channel.kind==Playlist.Kind.TV)menu.getMenu().add(0,0,MediaMenuOrder.CHOOSE_LIST,UiText.text("Vælg TV-favoritlister")).setOnMenuItemClickListener(choice->{FavoritePicker.show(MainActivity.this,library,MainActivity.this::changeLibrary,FavoriteLists.of(entry),MainActivity.this::filter);return true;});
    if(favoritesMode&&favorite){
     String name=entry.channel.kind==Playlist.Kind.TV?"TV 1":entry.channel.kind==Playlist.Kind.FILM?"Film":"Serier";
     List<FavoriteLists.Item> order=FavoriteLists.orderedItems(library,name);
     FavoritePicker.addReorderActions(menu,order,favoriteItem,direction->{
      if(changeLibrary(()->FavoriteLists.move(library,name,order,favoriteItem,direction)))filter();
     });
     FavoritePicker.addRename(menu,MainActivity.this,library,name,favoriteItem,MainActivity.this::changeLibrary,MainActivity.this::filter);
    }
    MediaDetails.add(menu,MainActivity.this,favoriteItem);
    menu.show();
   }
   public void move(int from,int to) {if(from>=0&&from<visible.size()&&to>=0&&to<visible.size()) {Library.Entry entry=visible.remove(from);visible.add(to,entry);adapter.notifyDataSetChanged();}}
   public void commit() {List<Library.Entry> ordered=new ArrayList<>(visible);changeLibrary(()->library.reorderVisibleFavorites(ordered));filter();}
   public void cancel() {filter();}
  });
  list.setOnItemClickListener((parent,view,position,id)->{
   Library.Entry entry=visible.get(position);
   if(entry.channel.seriesId!=null){open(entry);return;}
   List<FavoriteLists.Item> queue=new ArrayList<>();
   for(Library.Entry row:visible)if(row.channel.seriesId==null)queue.add(FavoriteLists.of(row));
   playListedVideo(entry.channel.kind,FavoriteLists.of(entry),queue,false);
  });
  sections.setOnCheckedChangeListener((group,id)->{
   // Catalog restoration also updates this selector while a destination is open.
   if(destination.isEmpty()&&!favoriteHubMode&&sections.isShown())minimizeVideo();
   for(int i=0;i<kindButtons.length;i++)if(kindButtons[i].getId()==id)currentKind=Playlist.Kind.values()[i];
   rebuildGroups();
  });
  groups.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
   public void onItemSelected(AdapterView<?> parent,View view,int position,long id) { filter(); }
   public void onNothingSelected(AdapterView<?> parent) { }
  });
  search.addTextChangedListener(new TextWatcher() {
   public void beforeTextChanged(CharSequence s,int a,int count,int after) { }
   public void onTextChanged(CharSequence s,int start,int before,int count) { filter(); }
   public void afterTextChanged(Editable value) { }
  });
  favoriteCategories.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> parent){}public void onItemSelected(AdapterView<?> parent,View view,int position,long id){if(choosingFavoriteTab||!favoritesPage)return;int selected=favoriteCategories.getSelectedItemPosition();if(selected<0||selected>=favoriteCategoryIds.size())return;int tab=favoriteCategoryIds.get(selected);if(tab==currentFavoriteTab)return;if(changeLibrary(()->library.favoritesCurrentTab=tab))showFavoriteTab(tab);else updateFavoriteTabVisibility();}});
  chooseFirstKind();rebuildGroups();loadAssignedGuides(false);openStartupPage();
  try { cast=CastContext.getSharedInstance(this);CastButtonFactory.setUpMediaRouteButton(this,castRouteButton);cast.getSessionManager().addSessionManagerListener(sessions,CastSession.class); }
  catch(Exception e) { castRouteButton.setVisibility(View.INVISIBLE); }
  if(!storageReadable) {status.setVisibility(View.VISIBLE);status.setText(R.string.storage_failed);}
  restoreCatalogs();openPlaybackListIntent(getIntent());getWindow().getDecorView().post(this::firstRunSetup);
  if(getIntent().getBooleanExtra("resumeCastFile",false))resumeCastFileOnPhone(getIntent());else if(getIntent().hasExtra("resumeCastUrl"))resumeCastOnPhone(getIntent());if(getIntent().getBooleanExtra("openRadio",false)) openRadio(true);requestNotificationPlayer(getIntent());if(getIntent().getBooleanExtra("openDrawer",false)){getIntent().removeExtra("openDrawer");drawer.post(()->drawer.openDrawer(androidx.core.view.GravityCompat.START));}
 }
 @Override protected void onNewIntent(android.content.Intent intent) {super.onNewIntent(intent);setIntent(intent);if(openPlaybackListIntent(intent))return;requestNotificationPlayer(intent);if(TvRecordingService.active())return;if(intent.getBooleanExtra("resumeCastFile",false))resumeCastFileOnPhone(intent);if(intent.hasExtra("resumeCastUrl"))resumeCastOnPhone(intent);if(intent.getBooleanExtra("favoritesHome",false)){intent.removeExtra("favoritesHome");showFavoritesHome();}if(intent.getBooleanExtra("openRadio",false)) openRadio(true);if(intent.getBooleanExtra("openDrawer",false)){intent.removeExtra("openDrawer");showFavoritesHome();drawer.openDrawer(androidx.core.view.GravityCompat.START);}String page=intent.getStringExtra(PageShortcut.EXTRA);intent.removeExtra(PageShortcut.EXTRA);if(PageShortcut.valid(page))openDestination(page);}
 private void resumeCastFileOnPhone(android.content.Intent intent){intent.removeExtra("resumeCastFile");LocalQueue queue=CastPlayback.takePhoneQueue();if(queue!=null){
  long position=Math.max(0,intent.getLongExtra("resumeCastPosition",0));
  LocalMedia entry=queue.entries.get(queue.start);
  exitFullscreen();
  playLocal(entry,position,queue.entries);
  ExoPlayer shared=LocalAudioService.player();
  LocalMedia current=LocalAudioService.current();
  if(shared!=null&&current!=null&&current.uri.equals(entry.uri)){shared.seekTo(position);shared.play();}
 }}
 private void resumeCastOnPhone(android.content.Intent intent){String url=intent.getStringExtra("resumeCastUrl");if(url==null)return;intent.removeExtra("resumeCastUrl");Playlist.Kind kind;try{kind=Playlist.Kind.valueOf(intent.getStringExtra("resumeCastKind"));}catch(Exception invalid){kind=Playlist.Kind.FILM;}long position=Math.max(0,intent.getLongExtra("resumeCastPosition",0));Playlist.Channel channel=new Playlist.Channel(intent.getStringExtra("resumeCastName"),url,"",kind,null,intent.getStringExtra("resumeCastLogo"));exitFullscreen();selected=null;play(channel,position);}
 private boolean notificationCastPlayer;
 private void requestNotificationPlayer(android.content.Intent intent){
  if(!intent.getBooleanExtra("openFullPlayer",false))return;
  intent.removeExtra("openFullPlayer");
  notificationCastPlayer=intent.getBooleanExtra("openCastPlayer",false);
  intent.removeExtra("openCastPlayer");
  notificationPlayerRequested=true;
  getWindow().getDecorView().post(this::openNotificationPlayer);
 }
 private void openNotificationPlayer(){
  if(!notificationPlayerRequested||!activityStarted||isDestroyed()||isFinishing()
    ||videoInPictureInPicture())return;
  boolean castMedia=CastPlayback.hasMedia(this);
  if(notificationCastPlayer&&CastPlayback.connected(this)&&!castMedia)return;
  notificationPlayerRequested=false;
  notificationCastPlayer=false;
  if(castMedia){
   if(CastPlayback.image(this))startActivity(ImageViewerActivity.reopenIntent(this));
   else if(CastPlayback.audio(this))startActivity(new android.content.Intent(this,AudioPlayerActivity.class).putExtra("cast",true));
   else{enterFullscreen();playbackPanel.showControls();}
   return;
  }
  if(selected!=null&&player!=null){
   enterFullscreen();
   return;
  }
  LocalMedia file=LocalAudioService.current();
  if(file!=null){
   if(file.audio())startActivity(new android.content.Intent(this,AudioPlayerActivity.class).putExtra("local",true));
   else{syncLocalPlayback();enterFullscreen();}
  }else if(RadioPlaybackService.selectedFile()!=null||RadioPlaybackService.selectedStation()!=null){
   startActivity(new android.content.Intent(this,AudioPlayerActivity.class).putExtra("local",false));
  }else if(ParkedPlayback.read(this)!=null){
   openParkedPlayback();
  }
 }
 private void collapseSettings(){if(settingsContent==null||settingsToggle==null)return;settingsContent.setVisibility(View.GONE);settingsToggle.setSelected(false);setDrawerButtonIcons(settingsToggle,R.drawable.ic_settings,R.drawable.ic_expand_more);settingsToggle.setContentDescription(UiText.text("Indstillinger, fold ud"));}
 private void attachUpperVideo(){
  if(playbackPanel.getVisibility()==View.VISIBLE&&connectedCast()==null&&selected!=null)
   video.setPlayer(player);
 }
 private boolean onVideoPage(){
  return !videoPage.isEmpty()&&videoPage.equals(destination)&&videoPageFavorites==destinationFavorites.favoritesSelected();
 }
 private void showVideoPanel(boolean visible){
  visible=visible&&!videoAudioOnly&&(fullscreen||pipLayout||onVideoPage()&&connectedCast()==null);
  playbackPanel.setVisibility(visible?View.VISIBLE:View.GONE);
  if(visible){
   if(miniBar!=null)miniBar.refresh();
   attachUpperVideo();
  }else{
   video.setPlayer(null);
   if(miniBar!=null)miniBar.refresh();
  }
 }
 private void minimizeVideo(){closeFullscreenAudio();rememberVideoPage();moveDestinationFilters(false);destination="";if(destinationHeader!=null)destinationHeader.setVisibility(View.GONE);if(localPanel!=null)localPanel.setHeadingManaged(false);if(pcloudPanel!=null)pcloudPanel.setHeadingManaged(false);if(radioPanel!=null)radioPanel.setHeadingManaged(false);if(favoriteHub!=null)favoriteHub.setHeadingManaged(false);favoriteHubMode=false;updateHeaderOutputs();if(favoriteHub!=null)favoriteHub.setVisibility(View.GONE);videoMinimized=true;exitFullscreen();if(playbackPanel!=null){playbackPanel.hideControls();showVideoPanel(false);}if(video!=null)video.setKeepScreenOn(false);hideFullscreenSystemBars();}
 private int dp(int value) {return Math.round(value*getResources().getDisplayMetrics().density);}
 private LinearLayout column() {LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);return layout;}
 private ArrayAdapter<String> boldDropdown(String[] labels){return new UiArrayAdapter<String>(this,android.R.layout.simple_spinner_item,labels){
  private View bold(View view){((TextView)view).setTypeface(null,android.graphics.Typeface.BOLD);return view;}
  @Override public View getView(int position,View recycled,ViewGroup parent){return bold(super.getView(position,recycled,parent));}
  @Override public View getDropDownView(int position,View recycled,ViewGroup parent){return bold(super.getDropDownView(position,recycled,parent));}
 };}
 private Spinner dropdown(){Spinner spinner=new Spinner(this,Spinner.MODE_DROPDOWN);spinner.setPopupBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF505050));return spinner;}
 private TextView text(String value,int size,int color) {TextView view=new TextView(this);view.setText(value);view.setTextSize(size);view.setTextColor(color);return view;}
 private ImageButton iconButton(int icon,String description) {
  ImageButton button=new ImageButton(this);button.setImageResource(icon);button.setContentDescription(UiText.text(description));button.setBackgroundColor(Color.TRANSPARENT);button.setPadding(dp(12),dp(12),dp(12),dp(12));return button;
 }
 private Button button(int label,LinearLayout parent,Runnable action) {Button button=new Button(this);button.setText(label);parent.addView(button);button.setOnClickListener(v->action.run());return button;}
 private void setDrawerButtonIcons(Button button,int startIcon,int endIcon){
  android.graphics.drawable.Drawable start=startIcon==0?null:getDrawable(startIcon);
  android.graphics.drawable.Drawable end=endIcon==0?null:getDrawable(endIcon);
  android.graphics.drawable.Drawable icon=start==null?end:start;
  android.graphics.drawable.ColorDrawable spacer=new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT);
  spacer.setBounds(0,0,icon.getIntrinsicWidth(),icon.getIntrinsicHeight());
  if(start!=null)start.setBounds(0,0,start.getIntrinsicWidth(),start.getIntrinsicHeight());
  if(end!=null)end.setBounds(0,0,end.getIntrinsicWidth(),end.getIntrinsicHeight());
  button.setCompoundDrawablesRelative(start==null?spacer:start,null,end==null?spacer:end,null);
  button.setGravity(Gravity.CENTER);
 }
 private void alignDrawerPageLabel(Button button){
  button.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  button.setPaddingRelative(dp(20),button.getPaddingTop(),dp(16),button.getPaddingBottom());
  button.setCompoundDrawablePadding(dp(10));
 }
 private void drawerPage(LinearLayout navigation,int label,String page,Runnable sources){
  Button item=button(label,navigation,()->showDrawerChoices(label,
   R.string.drawer_view_page,()->{
    drawer.closeDrawer(androidx.core.view.GravityCompat.START);
    openDestination(page);
   },
   R.string.drawer_page_sources,()->{
    drawer.closeDrawer(androidx.core.view.GravityCompat.START);
    sources.run();
   }));
  item.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
   androidx.core.content.ContextCompat.getColor(this,R.color.drawer_dark_blue)));
  item.setTextColor(Color.WHITE);
  HomePageIcons.showInHeading(item,page);
  item.getCompoundDrawablesRelative()[0].setColorFilter(
   new android.graphics.PorterDuffColorFilter(Color.WHITE,android.graphics.PorterDuff.Mode.SRC_IN));
  alignDrawerPageLabel(item);
 }
 private void showStreamingSources(String page){
  Playlist.Kind kind=LocalMediaPage.streamingKind(page);
  FolderSourceView view=new FolderSourceView(this);
  int title=kind==Playlist.Kind.TV?R.string.tv_sources:kind==Playlist.Kind.FILM?R.string.film_sources:R.string.series_sources;
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(view)
   .setNegativeButton(android.R.string.cancel,null).create();
  view.sourceButton(R.string.source_xtream,SearchSourceIcon.INTERNET,()->{dialog.dismiss();showSources(kind,true);});
  view.sourceButton(R.string.source_m3u,SearchSourceIcon.INTERNET,()->{dialog.dismiss();showSources(kind,false);});
  if("Podcast".equals(page))view.sourceButton(R.string.podcast_rss_sources,SearchSourceIcon.INTERNET,()->{dialog.dismiss();showPodcastRssSources();});
  view.sourceButton(R.string.pcloud,SearchSourceIcon.CLOUD,()->{dialog.dismiss();showMediaSources(page,true);});
  view.sourceButton(R.string.local_files,SearchSourceIcon.LOCAL,()->{dialog.dismiss();showMediaSources(page,false);});
  if(kind==Playlist.Kind.TV)view.button(view.content,R.string.tv_guide_sources,()->{dialog.dismiss();showGuides();});
  dialog.show();
 }
 private void showDrawerChoices(int title,int firstLabel,Runnable first,int secondLabel,Runnable second){
  FolderSourceView view=new FolderSourceView(this);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(view).setNegativeButton(android.R.string.cancel,null).create();
  view.button(view.content,firstLabel,()->{dialog.dismiss();first.run();});
  view.button(view.content,secondLabel,()->{dialog.dismiss();second.run();});
  dialog.show();
 }
 private void showMusicSources(){
  showAudioSourceChoices(R.string.music_source_label,"Musik",this::showMusicInternetSource);
 }
 private void showAudioSourceChoices(int title,String page,Runnable internet){
  FolderSourceView view=new FolderSourceView(this);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(view)
   .setNegativeButton(android.R.string.cancel,null).create();
  view.sourceButton(R.string.internet_source,SearchSourceIcon.INTERNET,()->{dialog.dismiss();internet.run();});
  view.sourceButton(R.string.pcloud,SearchSourceIcon.CLOUD,()->{dialog.dismiss();showMediaSources(page,true);});
  view.sourceButton(R.string.local_files,SearchSourceIcon.LOCAL,()->{dialog.dismiss();showMediaSources(page,false);});
  dialog.show();
 }
 private void showMusicInternetSource(){
  MusicSourceSettings.show(this,library,(address,proxy)->{
   boolean saved=changeLibrary(()->{library.openSpotApiUrl=address;library.openSpotProxyUrl=proxy;});
   if(saved)SaavnMusic.favoriteVersion++;
   return saved;
  });
 }
 private void createDrawer() {
  LinearLayout navigation=column();navigation.setBackgroundColor(Color.rgb(30,30,30));navigation.setPadding(dp(20),dp(56),dp(20),dp(20));
  ImageView drawerLogo=new ImageView(this);
  drawerLogo.setImageResource(R.drawable.brand_banner);
  drawerLogo.setContentDescription(getString(R.string.app_name));
  drawerLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
  LinearLayout.LayoutParams logoPosition=new LinearLayout.LayoutParams(dp(160),dp(48));
  logoPosition.gravity=Gravity.CENTER_HORIZONTAL;
  logoPosition.bottomMargin=dp(8);
  navigation.addView(drawerLogo,logoPosition);
  Button favoritesButton=button(R.string.home,navigation,()->navigate(true));favoritesButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF3686FF));favoritesButton.setTextColor(Color.WHITE);favoritesButton.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,favoritesButton.getTextSize()*1.25f);favoritesButton.setTypeface(favoritesButton.getTypeface(),android.graphics.Typeface.BOLD);
  android.graphics.drawable.Drawable homeIcon=new android.graphics.drawable.InsetDrawable(
   getDrawable(R.drawable.ic_home),dp(4),0,dp(4),0);
  homeIcon.setBounds(0,0,dp(31),dp(31));
  favoritesButton.setCompoundDrawablesRelative(homeIcon,null,null,null);
  alignDrawerPageLabel(favoritesButton);
  drawerPage(navigation,R.string.tv,"TV",()->showStreamingSources("TV"));
  drawerPage(navigation,R.string.films,"Film",()->showStreamingSources("Film"));
  drawerPage(navigation,R.string.series,"Serier",()->showStreamingSources("Serier"));
  drawerPage(navigation,R.string.radio,"Radio",this::showRadioSource);
  drawerPage(navigation,R.string.music_library,"Musik",this::showMusicSources);
  drawerPage(navigation,R.string.podcast,"Podcast",this::showPodcastSource);
  drawerPage(navigation,R.string.pcloud,"Cloud",this::showPcloudAccount);
  drawerPage(navigation,R.string.local_files,"Lokale filer",this::showLocalSourceOptions);
  settingsToggle=button(R.string.settings,navigation,()->{});
  settingsContent=column();settingsContent.setPadding(dp(8),0,dp(8),0);settingsContent.setVisibility(View.GONE);navigation.addView(settingsContent,new LinearLayout.LayoutParams(-1,-2));
  setDrawerButtonIcons(settingsToggle,R.drawable.ic_settings,R.drawable.ic_expand_more);settingsToggle.setContentDescription(UiText.text("Indstillinger, fold ud"));
  settingsToggle.setOnClickListener(view->{boolean expanded=settingsContent.getVisibility()!=View.VISIBLE;settingsContent.setVisibility(expanded?View.VISIBLE:View.GONE);settingsToggle.setSelected(expanded);setDrawerButtonIcons(settingsToggle,R.drawable.ic_settings,expanded?R.drawable.ic_expand_less:R.drawable.ic_expand_more);settingsToggle.setContentDescription(UiText.text(expanded?"Indstillinger, fold sammen":"Indstillinger, fold ud"));});
  TextView startLabel=text(UiText.text("Opstartsside"),14,Color.WHITE);settingsContent.addView(startLabel);
  startupPageChoice=dropdown();startupPageChoice.setContentDescription(UiText.text("Opstartsside"));settingsContent.addView(startupPageChoice);refreshStartupPageChoice();
  startupPageChoice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> parent){}public void onItemSelected(AdapterView<?> parent,View view,int position,long id){if(position<0||position>=startupPageNames.size()||position!=startupPageChoice.getSelectedItemPosition())return;String name=startupPageNames.get(position);if(name.equals(StartupPages.selected(library)))return;if(!changeLibrary(()->StartupPages.select(library,name)))refreshStartupPageChoice();}});
  startupViewChoice=dropdown();startupViewChoice.setContentDescription(UiText.text("Visning ved opstart"));startupViewChoice.setAdapter(boldDropdown(new String[]{"Alle","Favoritter"}));settingsContent.addView(startupViewChoice);refreshStartupPageChoice();
  startupViewChoice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> parent){}public void onItemSelected(AdapterView<?> parent,View view,int position,long id){if(refreshingStartup||startupViewChoice.getVisibility()!=View.VISIBLE||position!=startupViewChoice.getSelectedItemPosition()||(position==1)==StartupPages.favorites(library))return;if(!changeLibrary(()->{library.startupFavorites=position==1;library.pageFavorites.put(StartupPages.selected(library),position==1);}))refreshStartupPageChoice();}});
  AppCompatCheckBox keepScreen=new AppCompatCheckBox(this);keepScreen.setText(R.string.keep_screen_on_fullscreen);keepScreen.setChecked(library.keepScreenOnFullscreen);keepScreen.setPadding(0,dp(12),0,dp(12));settingsContent.addView(keepScreen);boolean[] revertingScreen={false};keepScreen.setOnCheckedChangeListener((button,checked)->{if(revertingScreen[0])return;if(!changeLibrary(()->library.keepScreenOnFullscreen=checked)){revertingScreen[0]=true;keepScreen.setChecked(library.keepScreenOnFullscreen);revertingScreen[0]=false;}FullscreenScreenAwake.apply(getWindow(),fullscreen&&!pipLayout&&library.keepScreenOnFullscreen);});
  playbackPreference(settingsContent,R.string.mini_player,true);
  AppCompatCheckBox dailyGuide=new AppCompatCheckBox(this);dailyGuide.setText(R.string.daily_guide_update);dailyGuide.setChecked(library.dailyGuideUpdate);dailyGuide.setPadding(0,dp(12),0,dp(12));settingsContent.addView(dailyGuide);boolean[] revertingGuide={false};dailyGuide.setOnCheckedChangeListener((button,checked)->{if(revertingGuide[0])return;if(!changeLibrary(()->library.dailyGuideUpdate=checked)){revertingGuide[0]=true;dailyGuide.setChecked(library.dailyGuideUpdate);revertingGuide[0]=false;}});
  AppCompatCheckBox listRecents=new AppCompatCheckBox(this);
  listRecents.setText(R.string.show_list_recents);
  listRecents.setChecked(library.showListRecents);
  listRecents.setPadding(0,dp(12),0,dp(12));
  settingsContent.addView(listRecents);
  listRecents.setOnCheckedChangeListener((button,checked)->{
   if(checked==library.showListRecents)return;
   if(changeLibrary(()->library.showListRecents=checked))RadioPlaybackService.refreshCarMusicRecents();
   else listRecents.setChecked(library.showListRecents);
  });
  button(R.string.home_buttons,settingsContent,()->{drawer.closeDrawer(androidx.core.view.GravityCompat.START);showHomeButtons();});
  button(R.string.tv_backup_lists,settingsContent,()->{drawer.closeDrawer(androidx.core.view.GravityCompat.START);showTvBackupLists();});
  Button languageButton=new Button(this);languageButton.setText("Sprog/Language");settingsContent.addView(languageButton);languageButton.setOnClickListener(view->{int[] selected={AppLanguage.saved(this).equals("en")?1:0};new AlertDialog.Builder(this).setTitle("Sprog/Language").setSingleChoiceItems(UiText.labels(new String[]{"Dansk","English"}),selected[0],(dialog,index)->selected[0]=index).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.save,(dialog,which)->{String code=selected[0]==1?"en":"da";if(changeLibrary(()->library.appLanguage=code)){AppLanguage.choose(this,code);PlaybackNotices.rename(this);RadioWidgetProvider.refresh(this);PageWidgetProvider.refresh(this);RadioPlaybackService.refreshCarStartPage();recreate();}}).show();});
  button(R.string.dot_meanings,settingsContent,()->{drawer.closeDrawer(androidx.core.view.GravityCompat.START);showDotMeanings();});
  button(R.string.source_icon_meanings,settingsContent,()->{
   drawer.closeDrawer(androidx.core.view.GravityCompat.START);
   showSourceIconMeanings();
  });
  button(R.string.reset_history,settingsContent,()->{drawer.closeDrawer(androidx.core.view.GravityCompat.START);new AlertDialog.Builder(this).setTitle(R.string.reset_history).setMessage(R.string.confirm_reset_history).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.reset_history,(dialog,which)->{PlaybackHistory.clear(this);PlaybackTracker.resetPlayers();CastPlayback.resetProgress(this);resumePosition=0;changeLibrary(()->library.lastPlayedPosition=0);localPanel.playbackChanged();pcloudPanel.playbackChanged();favoriteHub.refresh();adapter.notifyDataSetChanged();UiText.toast(this,"Lyttede/sete er nulstillet.",Toast.LENGTH_SHORT).show();}).show();});
  button(R.string.reset_recents,settingsContent,()->{
   drawer.closeDrawer(androidx.core.view.GravityCompat.START);
   new AlertDialog.Builder(this).setTitle(R.string.reset_recents).setMessage(R.string.confirm_reset_recents)
    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.reset_recents,(dialog,which)->{
     RecentPlayback.clear(this);
     localPanel.refreshStreamingResults();
    }).show();
  });
  button(R.string.clear_favorites,settingsContent,()->{
   drawer.closeDrawer(androidx.core.view.GravityCompat.START);
   showClearFavorites();
  });
  button(R.string.import_export,settingsContent,()->{drawer.closeDrawer(androidx.core.view.GravityCompat.START);showSettingsTransfer();});
  Button updateButton=button(R.string.update_all,settingsContent,()->{drawer.closeDrawer(androidx.core.view.GravityCompat.START);confirmUpdateAll();});updateButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF2E7D32));updateButton.setTextColor(Color.WHITE);
  Button resetButton=button(R.string.reset_app,settingsContent,()->{drawer.closeDrawer(androidx.core.view.GravityCompat.START);confirmReset();});resetButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFD32F2F));resetButton.setTextColor(Color.WHITE);
  View autoDivider=new View(this);autoDivider.setBackgroundColor(0xFF666666);LinearLayout.LayoutParams dividerSpace=new LinearLayout.LayoutParams(-1,dp(1));dividerSpace.topMargin=dp(16);dividerSpace.bottomMargin=dp(12);settingsContent.addView(autoDivider,dividerSpace);
  Button autoButton=button(R.string.android_auto,settingsContent,()->{drawer.closeDrawer(androidx.core.view.GravityCompat.START);showAndroidAutoSettings();});autoButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));autoButton.setTextColor(Color.BLACK);setDrawerButtonIcons(autoButton,R.drawable.ic_car,0);autoButton.setCompoundDrawablePadding(dp(12));autoButton.setPadding(dp(16),autoButton.getPaddingTop(),dp(16),autoButton.getPaddingBottom());
  navigation.addView(new Space(this),new LinearLayout.LayoutParams(-1,0,1));
  TextView credit=text(getString(R.string.developer_credit),11,Color.rgb(136,136,136));credit.setGravity(Gravity.CENTER);credit.setPadding(0,dp(16),0,0);navigation.addView(credit,new LinearLayout.LayoutParams(-1,-2));
  ScrollView menu=new ScrollView(this);menu.setFillViewport(true);menu.addView(navigation);
  DrawerLayout.LayoutParams params=new DrawerLayout.LayoutParams(dp(280),-1);params.gravity=androidx.core.view.GravityCompat.START;drawer.addView(menu,params);
 }
 @androidx.annotation.ChecksSdkIntAtLeast(api=26)
 private boolean supportsMiniPlayer() {
  return android.os.Build.VERSION.SDK_INT>=26 && getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE);
 }
 private void playbackPreference(LinearLayout menu,int label,boolean mini) {
  AppCompatCheckBox toggle=new AppCompatCheckBox(this);toggle.setText(label);toggle.setChecked(mini?library.miniPlayer:library.autoPlayLast);toggle.setPadding(0,dp(12),0,dp(12));menu.addView(toggle);
  if(mini) toggle.setEnabled(supportsMiniPlayer());
  boolean[] restoring={false};toggle.setOnCheckedChangeListener((button,checked)->{
   if(restoring[0]) return;
   if(!changeLibrary(()->{if(mini) library.miniPlayer=checked;else library.autoPlayLast=checked;})) {
    restoring[0]=true;button.setChecked(mini?library.miniPlayer:library.autoPlayLast);restoring[0]=false;
   }
   updateMiniPlayerParams();
  });
 }
 private void rememberPlayback() {
  if(selected==null) return;
  long position=player!=null?Math.max(0,player.getCurrentPosition()):resumePosition;
  CastSession session=connectedCast();
  if(session!=null && session.getRemoteMediaClient()!=null) position=Math.max(0,session.getRemoteMediaClient().getApproximateStreamPosition());
  LocalMedia file=localPlayerAttached?LocalAudioService.current():null;
  long saved=selected.kind==Playlist.Kind.TV||file!=null&&file.historyDisabled||CastPlayback.historyDisabled(this)?0:position;Playlist.Channel channel=tvAnchor!=null?tvAnchor.channel:selected;
  changeLibrary(()->{library.lastPlayed=channel;library.lastPlayedPosition=saved;});
 }
 private boolean miniPlaybackReady(){return miniPlayerSource()!=null;}
 Player miniPlayerSource(){
  LocalMedia file=localPlayerAttached?LocalAudioService.current():null;
  if(localPlayerAttached&&(file==null||file.audio()||file.image()))return null;
  return !videoAudioOnly&&library.miniPlayer&&supportsMiniPlayer()&&selected!=null&&player!=null
   &&player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_IDLE
   &&player.getPlaybackState()!=Player.STATE_ENDED&&connectedCast()==null&&!isFinishing()?player:null;
 }
 @androidx.annotation.RequiresApi(26)
 private android.app.PictureInPictureParams miniParams() {
  android.app.PictureInPictureParams.Builder params=new android.app.PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16,9));
  android.graphics.Rect bounds=new android.graphics.Rect();if(video!=null && playbackPanel.isShown() && video.getGlobalVisibleRect(bounds)) params.setSourceRectHint(bounds);
  if(android.os.Build.VERSION.SDK_INT>=31) params.setAutoEnterEnabled(false);
  return params.build();
 }
 private void updateMiniPlayerParams() {
  if(android.os.Build.VERSION.SDK_INT>=31 && supportsMiniPlayer() && !isInPictureInPictureMode()) {
   try {setPictureInPictureParams(miniParams());} catch(IllegalStateException|IllegalArgumentException|SecurityException ignored) { }
  }
 }
 private boolean enterMiniPlayer() {
  if(!miniPlaybackReady())return false;
  if(isInPictureInPictureMode()) return true;
  rememberPlayback();playbackPanel.hideControls();
  try {return enterPictureInPictureMode(miniParams());}
  catch(IllegalStateException|IllegalArgumentException|SecurityException e) {return false;}
 }
 @Override public void onPictureInPictureModeChanged(boolean inPip,android.content.res.Configuration config) {
  super.onPictureInPictureModeChanged(inPip,config);FullscreenScreenAwake.apply(getWindow(),!inPip&&fullscreen&&library.keepScreenOnFullscreen);
  if(inPip && !pipLayout) {
   pipLayout=true;pipWasActive=true;pipPlaybackKey=selected==null?null:selected.url;pipWasFullscreen=fullscreen;collapseSettings();drawer.closeDrawers();
   if(!fullscreen) {content.removeView(playbackPanel);fullscreenHost.addView(playbackPanel,new FrameLayout.LayoutParams(-1,-1));}
   drawer.setVisibility(View.GONE);fullscreenHost.setVisibility(View.VISIBLE);showVideoPanel(true);playbackPanel.fullscreenLayout(true);
  } else if(!inPip && pipLayout) {
   pipLayout=false;
   getWindow().getDecorView().post(this::finishClosedMiniPlayer);
   if(!pipWasFullscreen) {fullscreenHost.removeView(playbackPanel);content.addView(playbackPanel,panelIndex,new LinearLayout.LayoutParams(-1,-2));fullscreenHost.setVisibility(View.GONE);drawer.setVisibility(View.VISIBLE);playbackPanel.fullscreenLayout(false);showVideoPanel(!videoMinimized);}
  }
  playbackPanel.refresh();
  if(!inPip&&notificationPlayerRequested)getWindow().getDecorView().post(this::openNotificationPlayer);
 }
 private void finishClosedMiniPlayer(){
  if(!pipWasActive||activityStarted||isDestroyed()||isChangingConfigurations()
    ||videoInPictureInPicture()&&!isFinishing())return;
  pipWasActive=false;
  String key=pipPlaybackKey;
  pipPlaybackKey=null;
  if(key==null||connectedCast()!=null)return;
  LocalMedia current=LocalAudioService.current();
  if(!localPlayerAttached&&current!=null&&key.equals(current.uri)){
   ParkedPlayback.clearIfSelected(this,key);
   LocalAudioService.dismissPlayback();
  }
  if(selected!=null&&key.equals(selected.url))stopPlaybackState();
 }
 private void firstRunSetup(){if(isFinishing()||isDestroyed())return;if(getSharedPreferences("app_language",0).contains("language")){StartupPermissions.request(this);return;}new AlertDialog.Builder(this).setTitle("Choose language").setItems(new String[]{"Dansk (Danish)","English"},(dialog,index)->{String code=index==1?"en":"da";if(changeLibrary(()->library.appLanguage=code)){AppLanguage.choose(this,code);if(code.equals("da"))getWindow().getDecorView().post(()->StartupPermissions.request(this));else recreate();}}).setCancelable(false).show();}
 private void requestNotificationPermission() {
  if(android.os.Build.VERSION.SDK_INT>=33 && androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED && !getPreferences(0).getBoolean("notifications_requested",false)) {
   getPreferences(0).edit().putBoolean("notifications_requested",true).apply();notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS);
  }
 }
 private android.app.PendingIntent videoAction(String action,int request) {
  return android.app.PendingIntent.getBroadcast(this,request,new android.content.Intent(action).setPackage(getPackageName()),android.app.PendingIntent.FLAG_UPDATE_CURRENT|android.app.PendingIntent.FLAG_IMMUTABLE);
 }
 private void updateVideoMediaButtons(){
  List<androidx.media3.session.CommandButton> buttons=Collections.emptyList();
  if(selected!=null&&!TvRecordingService.active()){
   if(playbackPanel.needsLive())buttons=Collections.singletonList(SystemPlaybackControls.liveButton());
   else if(!playbackPanel.liveChannel()&&player!=null)buttons=SystemPlaybackControls.seekButtons(player);
  }
  SystemPlaybackControls.updateVideo(videoSession,buttons);
 }
 // Android exempts genuine media-session notifications from POST_NOTIFICATIONS.
 @android.annotation.SuppressLint({"MissingPermission","NotificationPermission"})
 private void updateVideoNotification() {
  android.app.NotificationManager manager=(android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE);
  int notificationId=VideoAudioForegroundService.NOTIFICATION_ID;
  boolean active=videoSession!=null&&selected!=null&&player!=null&&connectedCast()==null;
  if(active&&(videoAudioOnly||backgroundPlayback)&&player.getPlaybackState()!=Player.STATE_IDLE){
   var notification=PlaybackNotification.video(this,videoSession,videoAction(VIDEO_TOGGLE,10),videoAction(VIDEO_STOP,11),
    playbackPanel.needsLive()?videoAction(SystemPlaybackControls.LIVE,12):null,
    !playbackPanel.liveChannel()&&!TvRecordingService.active()&&SystemPlaybackControls.canSeek(player)?videoAction(SystemPlaybackControls.BACK,13):null,
    !playbackPanel.liveChannel()&&!TvRecordingService.active()&&SystemPlaybackControls.canSeek(player)?videoAction(SystemPlaybackControls.FORWARD,14):null);
   if(videoAudioOnly&&VideoAudioForegroundService.show(this,notification))return;
   VideoAudioForegroundService.hide(this);
   if(backgroundPlayback)manager.notify(notificationId,notification);
   else manager.cancel(notificationId);
  }else{
   VideoAudioForegroundService.hide(this);
   manager.cancel(notificationId);
  }
 }
 private void loadVideoArtwork(Playlist.Channel channel,androidx.media3.common.MediaItem item) {
  int generation=++videoArtworkGeneration;
  if(PlaybackArtwork.bundled(this,channel.name) || channel.logoUrl.isEmpty()) return;
  videoArtworkWorker.execute(()->{
   byte[] data=PlaybackArtwork.remote(this,channel.logoUrl);if(data==null) return;
   runOnUiThread(()->{
    if(isDestroyed() || generation!=videoArtworkGeneration || selected==null || !selected.url.equals(channel.url) || player==null) return;
    player.replaceMediaItem(0,item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkData(data,androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()).build());updateVideoNotification();
   });
  });
 }
 private void showFavoriteKind(boolean radio) {showFavoriteTab(radio?1:0);}
 private int selectedFavoriteTab(){return currentFavoriteTab;}
 private void updateFavoriteTabVisibility(){
  List<Integer> available=new ArrayList<>();List<String> labels=new ArrayList<>();int[] resources={R.string.tv,R.string.radio,R.string.local_files,R.string.pcloud,R.string.films,R.string.series};
  for(int tab:Library.favoriteTabOrder())if(library.hasFavoriteTab(tab)){available.add(tab);labels.add(getString(resources[tab]));}
  choosingFavoriteTab=true;
  if(!available.equals(favoriteCategoryIds)){favoriteCategoryIds.clear();favoriteCategoryIds.addAll(available);ArrayAdapter<String> choices=new UiArrayAdapter<String>(this,android.R.layout.simple_spinner_item,labels){
   private View bold(View view){if(view instanceof TextView)((TextView)view).setTypeface(null,android.graphics.Typeface.BOLD);return view;}
   @Override public View getView(int position,View recycled,ViewGroup parent){return bold(super.getView(position,recycled,parent));}
   @Override public View getDropDownView(int position,View recycled,ViewGroup parent){return bold(super.getDropDownView(position,recycled,parent));}
  };choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);favoriteCategories.setAdapter(choices);}
  int position=favoriteCategoryIds.indexOf(currentFavoriteTab);if(position>=0&&favoriteCategories.getSelectedItemPosition()!=position)favoriteCategories.setSelection(position);
  favoriteCategories.setVisibility(favoritesPage&&!available.isEmpty()?View.VISIBLE:View.GONE);choosingFavoriteTab=false;
 }
 private void updateHeaderOutputs(){
  boolean home=atFavoritesHome();if(headerOutputs==null||headerFrame==null)return;
  boolean inHeading=!home&&destinationHeader!=null&&destinationHeader.getVisibility()==View.VISIBLE;
  ViewGroup target=inHeading?destinationRow:headerFrame;if(headerOutputs.getParent()!=target){((ViewGroup)headerOutputs.getParent()).removeView(headerOutputs);if(inHeading)destinationRow.addView(headerOutputs,destinationRow.getChildCount()-1,new LinearLayout.LayoutParams(-2,dp(48)));else headerFrame.addView(headerOutputs,new FrameLayout.LayoutParams(-2,dp(48),Gravity.RIGHT|Gravity.CENTER_VERTICAL));}
  headerFrame.setVisibility(inHeading?View.GONE:View.VISIBLE);ViewGroup.LayoutParams headerSize=headerFrame.getLayoutParams();headerSize.height=dp(home?64:48);headerFrame.setLayoutParams(headerSize);headerBrandSlot.setVisibility(home?View.VISIBLE:View.GONE);headerOutputs.setVisibility(home?View.GONE:View.VISIBLE);
  FrameLayout.LayoutParams position=(FrameLayout.LayoutParams)headerBrandSlot.getLayoutParams();position.leftMargin=dp(48);position.rightMargin=dp(48);headerBrandSlot.setLayoutParams(position);
 }

 private boolean backWithinPage(){
  if(favoriteHubMode)return favoriteHub.backFromFolder();
  if(pcloudMode)return pcloudPanel.back();
  if(radioMode)return radioPanel.back();
  if(localMode)return localPanel.back();
  return false;
 }
 private boolean atFavoritesHome(){return favoriteHubMode&&favoriteHub!=null&&favoriteHub.isHome();}
 private SpacedRadioGroup streamingSearchChoices;
 private RadioButton streamingAll,streamingGroups;

 private void addStreamingSearchChoices(){
  streamingSearchChoices=new SpacedRadioGroup(this,false);
  int choicePadding=getResources().getDimensionPixelSize(R.dimen.search_choice_vertical_padding);
  streamingSearchChoices.setPadding(0,choicePadding,0,choicePadding);
  streamingAll=streamingSearchChoice();
  streamingAll.setText(R.string.streaming_search_tv);
  streamingGroups=streamingSearchChoice();
  streamingGroups.setText(R.string.streaming_search_groups);
  streamingSearchChoices.addChoice(streamingAll,dp(44));
  streamingSearchChoices.addChoice(streamingGroups,dp(44));
  streamingSearchChoices.check(streamingAll.getId());
  streamingSearchChoices.setVisibility(View.GONE);
  destinationHeader.addView(streamingSearchChoices,new LinearLayout.LayoutParams(-1,-2));
  streamingSearchChoices.setOnCheckedChangeListener((group,id)->{
   if(localMode&&destination.equals("TV")&&streamingSearchChoices.isShown())
    localPanel.setGroupSearch(id==streamingGroups.getId());
  });
 }

 private RadioButton streamingSearchChoice(){
  RadioButton button=new RadioButton(this);
  button.setId(View.generateViewId());
  button.setTextColor(Color.WHITE);
  button.setTextSize(14);
  button.setButtonDrawable(R.drawable.music_choice_indicator);
  button.setButtonTintList(new android.content.res.ColorStateList(
   new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{0xFF3686FF,0xFFAAAAAA}));
  button.setPaddingRelative(dp(6),0,0,0);
  return button;
 }

 private void showStreamingSearchChoices(boolean show){
  streamingSearchChoices.setVisibility(show?View.VISIBLE:View.GONE);
  streamingSearchChoices.check(streamingAll.getId());
 }
 private void showFavoritesHome(){if(recordingBlocked())return;
  pageRoot.setFocusableInTouchMode(true);
  PlaybackKeyboard.focusPage(pageRoot);
  minimizeVideo();drawer.closeDrawer(androidx.core.view.GravityCompat.START);favoritesPage=true;favoritesMode=true;radioMode=false;localMode=false;pcloudMode=false;favoriteHubMode=true;
  radioPanel.setVisibility(View.GONE);localPanel.setVisibility(View.GONE);pcloudPanel.setVisibility(View.GONE);list.setVisibility(View.GONE);pageTitle.setVisibility(View.GONE);sections.setVisibility(View.GONE);groupControls.setVisibility(View.GONE);search.setVisibility(View.GONE);status.setVisibility(View.GONE);favoriteCategories.setVisibility(View.GONE);favoriteHub.setVisibility(View.VISIBLE);favoriteHub.showHome();
 }
 private void refreshStartupPageChoice(){if(startupPageChoice==null)return;java.util.List<String> names=StartupPages.choices(library);if(!names.equals(startupPageNames)){startupPageNames=names;startupPageChoice.setAdapter(boldDropdown(names.toArray(new String[0])));}int index=names.indexOf(StartupPages.selected(library));if(startupPageChoice.getSelectedItemPosition()!=index)startupPageChoice.setSelection(index);if(startupViewChoice!=null){refreshingStartup=true;startupViewChoice.setVisibility((StartupPages.HOME.equals(StartupPages.selected(library))||"Podcast".equals(StartupPages.selected(library)))?View.GONE:View.VISIBLE);startupViewChoice.setSelection(StartupPages.favorites(library)?1:0);refreshingStartup=false;}}
 private void openStartupPage(){if(getIntent().getBooleanExtra("openDrawer",false)){showFavoritesHome();return;}String shortcut=getIntent().getStringExtra(PageShortcut.EXTRA);getIntent().removeExtra(PageShortcut.EXTRA);if(PageShortcut.valid(shortcut)){openDestination(shortcut);return;}String name=getIntent().getBooleanExtra("favoritesHome",false)?StartupPages.HOME:StartupPages.selected(library);if(StartupPages.HOME.equals(name))showFavoritesHome();else openDestination(name,StartupPages.favorites(library));}
 private void moveDestinationFilters(boolean inHeader){if(groupControls==null||pageRoot==null||destinationHeader==null)return;LinearLayout target=inHeader?destinationHeader:pageRoot;if(groupControls.getParent()==target)return;if(groupControls.getParent()!=null)((ViewGroup)groupControls.getParent()).removeView(groupControls);int index=inHeader?3:pageRoot.indexOfChild(search);LinearLayout.LayoutParams spacing=new LinearLayout.LayoutParams(-1,dp(48));if(inHeader){spacing.setMarginStart(dp(4));spacing.setMarginEnd(dp(4));spacing.topMargin=dp(8);spacing.bottomMargin=dp(4);}target.addView(groupControls,index<0?target.getChildCount():index,spacing);}
 private void restoreDestinationSearch(String query){
  destinationSearch.setTextSilently(destinationSearch.getVisibility()==View.VISIBLE?query:"");
  searchDestination();
 }
 private void searchDestination(){if(destination.isEmpty())return;String value=destinationSearch.input.getText().toString();if(favoriteHubMode)favoriteHub.setSearchQuery(value);else if(radioMode)radioPanel.setSearchQuery(value);else if(localMode)localPanel.setSearchQuery(value);else if(pcloudMode)pcloudPanel.setSearchQuery(value);else search.setText(value);}
 private void openDestination(String name){openDestination(name,null);}
 private void openDestination(String name,Boolean favoriteOverride){
  openDestination(name,favoriteOverride,true);
 }
 private void openDestination(String name,Boolean favoriteOverride,boolean restoreLocation){
  if(recordingBlocked())return;if(name.equals("Musik")){showFavoritesHome();openMusic(favoriteOverride);return;}
  if(name.equals("Podcast")){
   showFavoritesHome();
   MusicActivity.setVideoHost(this);
   android.content.Intent podcast=new android.content.Intent(this,DrPodcastsActivity.class);
   if(favoriteOverride!=null)podcast.putExtra("startupFavorites",favoriteOverride.booleanValue());
   startActivity(podcast);
   return;
  }
  boolean restoreVideo=name.equals(videoPage)&&!name.isEmpty();
  if(restoreVideo)rememberVideoPage();
  boolean saved=favoriteOverride!=null?favoriteOverride:library.pageFavorites.getOrDefault(name,restoreVideo&&videoPageFavorites);int kind=java.util.Arrays.asList("TV","Film","Serier").indexOf(name);
  if(kind==0&&saved){showFavoritesHome();favoriteHub.showTvList(0);}
  else if(kind>=0)openLocal(saved,name);
  else if(name.equals("Radio")){openRadio(false);radioPanel.open(saved);}
  else if(name.equals("Lokale filer")||LocalMediaPage.isTyped(name))openLocal(saved,name);
  else if(name.equals("Cloud")){
   if(saved)openLocal(true,name);else openPcloud();
  }else return;
  destination=name;destinationSearch.input.setCursorVisible(true);destinationSearch.input.setText("");destinationSearch.setVisibility(View.VISIBLE);destinationTitle.setText(UiText.text(name));destinationTitle.setMaxLines(name.equals("Lokale filer")?1:Integer.MAX_VALUE);destinationTitle.setEllipsize(name.equals("Lokale filer")?android.text.TextUtils.TruncateAt.END:null);if(android.os.Build.VERSION.SDK_INT>=26){if(name.equals("Lokale filer"))destinationTitle.setAutoSizeTextTypeUniformWithConfiguration(18,28,1,android.util.TypedValue.COMPLEX_UNIT_SP);else{destinationTitle.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);destinationTitle.setTextSize(28);}}HomePageIcons.showInHeading(destinationTitle,name);destinationFavorites.setFavorites(saved);showStreamingSearchChoices(kind==0&&!saved);destinationFavorites.setVisibility(name.equals("Podcast")?View.GONE:View.VISIBLE);((LinearLayout.LayoutParams)destinationFavorites.getLayoutParams()).topMargin=kind==0&&!saved?0:dp(8);destinationHeader.setVisibility(View.VISIBLE);localPanel.setHeadingManaged(true);pcloudPanel.setHeadingManaged(true);radioPanel.setHeadingManaged(true);favoriteHub.setHeadingManaged(true);pageTitle.setVisibility(View.GONE);if(kind>=0)sections.setVisibility(View.GONE);updateHeaderOutputs();filter();
  if(name.equals("Serier")&&!saved)seriesIndex.warmUp();
  if(restoreVideo&&(favoriteOverride==null||saved==videoPageFavorites)){
   if(restoreLocation&&localMode)localPanel.restoreFolderPath(videoLocalFolders);
   if(restoreLocation&&pcloudMode)pcloudPanel.restoreFolderPath(videoCloudFolders);
   if(kind>=0&&!localMode&&!saved&&!videoPageGroup.isEmpty()){
    for(int i=1;i<groups.getCount();i++)if(videoPageGroup.equals(groups.getItemAtPosition(i))){groups.setSelection(i);break;}
   }
   if(restoreLocation)restoreDestinationSearch(videoPageQuery);
   if(selected!=null||LocalAudioService.current()!=null||CastPlayback.connected(this)){
    videoMinimized=false;
    if(localPlayerAttached||LocalAudioService.current()!=null)syncLocalPlayback();
    else if(selected!=null){showVideoPanel(true);playbackPanel.refresh();}
   }
  }
  if(saved||"Cloud".equals(name)){
   pageRoot.setFocusableInTouchMode(true);
   PlaybackKeyboard.focusPage(pageRoot);
  }else{
   focusDestinationSearch(name);
  }
 }
 private PlaybackListOrigin.MainList playbackListLocation(){
  String page=destination;
  int tv=favoriteHubMode?favoriteHub.tvListIndex():-1;
  if(page.isEmpty()&&tv>=0)page="TV";
  if(page.isEmpty())return null;
  return new PlaybackListOrigin.MainList(page,tv>=0||destinationFavorites.favoritesSelected(),
   destinationSearch.input.getText().toString(),localMode?localPanel.folderPath():List.of(),
   pcloudMode?pcloudPanel.folderPath():List.of(),localMode?localPanel.streamingLocation():null,-1,tv);
 }
 private void rememberFileList(LocalMedia selected,List<LocalMedia> queue){
  var origin=playbackListLocation();
  for(LocalMedia file:queue)if(!file.folder)PlaybackListOrigin.remember(file.uri,origin);
  PlaybackListOrigin.remember(selected.uri,origin);
 }
 private void rememberItemList(FavoriteLists.Item selected,List<FavoriteLists.Item> queue){
  var origin=playbackListLocation();
  for(FavoriteLists.Item item:queue)PlaybackListOrigin.remember(videoUri(item),origin);
  PlaybackListOrigin.remember(videoUri(selected),origin);
 }
 private boolean openPlaybackListIntent(android.content.Intent intent){
  String key=intent.getStringExtra(PlaybackListOrigin.EXTRA);
  intent.removeExtra(PlaybackListOrigin.EXTRA);
  if(PlaybackListOrigin.location(key) instanceof PlaybackListOrigin.MainList origin){
   showPlaybackList(origin);
   return true;
  }
  return false;
 }
 void showPlaybackList(PlaybackListOrigin.MainList origin){
  if(recordingBlocked())return;
  closeFullscreenAudio();
  exitFullscreen();
  openDestination(origin.page(),origin.favorites());
  if(!origin.page().equals(destination))return;
  if(origin.tvList()>0&&favoriteHubMode)favoriteHub.showTvList(origin.tvList());
  if(localMode)localPanel.restoreFolderPath(origin.localFolders());
  if(pcloudMode)pcloudPanel.restoreFolderPath(origin.cloudFolders());
  if(radioMode)radioPanel.restoreCountry(origin.country());
  if(localMode&&origin.streaming()!=null&&origin.streaming().groups())streamingGroups.setChecked(true);
  restoreDestinationSearch(origin.query());
  if(localMode)localPanel.restoreStreamingLocation(origin.streaming());
  PlaybackKeyboard.focusPage(pageRoot);
 }
 private boolean openPlayingList(){
  String key=PlaybackListOrigin.activeKey(this);
  if(key.isEmpty()&&selected!=null)key=tvAnchor!=null?tvAnchor.channel.url:selected.url;
  if(PlaybackListOrigin.open(this,key))return true;
  if(tvAnchor!=null&&!tvAnchor.channel.url.equals(key)&&PlaybackListOrigin.open(this,tvAnchor.channel.url))return true;
  if(selected==null||videoPage.isEmpty())return false;
  openDestination(videoPage,videoPageFavorites);
  return true;
 }

 private void focusDestinationSearch(String name){
  EditText input=destinationSearch.input;
  if(!input.requestFocus())return;
  destinationSearch.moveCursorToEnd();
  input.post(()->{
   if(isFinishing()||isDestroyed()||!name.equals(destination)||destinationFavorites.favoritesSelected()
     ||!input.isShown()||!input.hasFocus())return;
   androidx.core.view.WindowCompat.getInsetsController(getWindow(),input)
    .show(androidx.core.view.WindowInsetsCompat.Type.ime());
  });
 }
 private void openMusic(){openMusic(null);}
 private void openMusic(Boolean favorites){
  if(recordingBlocked())return;
  drawer.closeDrawer(androidx.core.view.GravityCompat.START);
  MusicActivity.setVideoHost(this);
  android.content.Intent intent=new android.content.Intent(this,MusicActivity.class);
  if(favorites!=null)intent.putExtra("startupFavorites",favorites.booleanValue());
  startActivity(intent);
 }
 private void resumeParkedFile(ParkedPlayback choice){
  choice=choice.withSavedTimeline(this);
  List<LocalMedia> queue=RecentPlayback.fileQueue(this,choice.file);
  playLocal(choice.file,choice.position,queue,true);
 }
 private void resumeParkedPlayback(ParkedPlayback choice){
  if(recordingBlocked())return;
  if(choice.video!=null||choice.file!=null&&!choice.file.audio())closeFullscreenAudio();
  if(choice.radio!=null){
   requestNotificationPermission();
   androidx.core.content.ContextCompat.startForegroundService(this,RadioPlaybackService.playIntent(this,choice.radio));
  }else if(choice.file!=null){
   resumeParkedFile(choice);
  }else{
   FavoriteLists.Item item=FavoriteLists.of(new Library.Entry("",choice.video));
   playVideoQueueItem(choice.video.kind,item,RecentPlayback.videoQueue(this,choice.video.kind,item),choice.position);
  }
 }
 RadioBar.VideoActions barVideoActions(Runnable openPlayer){return barVideoActions(openPlayer,false);}
 private RadioBar.VideoActions barVideoActions(Runnable openPlayer,boolean inline){
  return new RadioBar.VideoActions(){
   @Override public PlaybackPanel panel(){return playbackPanel;}
   @Override public boolean audioOnly(){return videoAudioOnly&&selected!=null&&player!=null;}
   @Override public void showVideo(){confirmVideoPictureSwitch();}
   @Override public String programme(Playlist.Channel parkedChannel){return currentTvProgramme(parkedChannel);}
   public boolean stop(){if(recordingBlocked())return false;stopPlaybackState();return true;}
   public boolean openPlayingList(){return MainActivity.this.openPlayingList();}
   public void resumeParked(ParkedPlayback choice){resumeParkedPlayback(choice);}
   public FavoriteLists.Item downloadItem(){return selected!=null&&selected.kind!=Playlist.Kind.TV?FavoriteLists.of(new Library.Entry("",selected)):null;}
   public Object artwork(){
    if(selected==null)return null;
    String bundled=localLogos.find(selected.name);if(bundled!=null)return bundled;
    if(!selected.logoUrl.isEmpty())return LogoRequests.model(selected.logoUrl,selected.url);
    if(player!=null){
     androidx.media3.common.MediaMetadata metadata=player.getMediaMetadata();
     if(metadata.artworkData!=null&&metadata.artworkData.length>0)return metadata.artworkData;
     if(metadata.artworkUri!=null)return metadata.artworkUri;
    }
    return PcloudDocument.is(selected.url)?new LocalMedia(selected.url,selected.name,"video/*",false):null;
   }
   public long position(){return player==null?0:player.getCurrentPosition();}public long duration(){return player==null?0:player.getDuration();}
   public Player player(){return player;}
   public boolean upperVideoVisible(){
    return inline&&selected!=null&&playbackPanel.getVisibility()==View.VISIBLE;
   }
   public RadioStation radioTarget(String id,int direction){return RadioFavoriteNavigation.adjacent(library,id,direction);}
   public String title(){return selected==null?"":selected.name;}
   public boolean playing(){CastSession session=connectedCast();if(session!=null&&session.getRemoteMediaClient()!=null)return session.getRemoteMediaClient().isPlaying()||session.getRemoteMediaClient().isBuffering();return player!=null&&player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_IDLE&&player.getPlaybackState()!=Player.STATE_ENDED;}
   public boolean liveChannel(){return selected!=null&&selected.kind==Playlist.Kind.TV&&playbackPanel.liveChannel();}
   public boolean liveNow(){return playbackPanel.liveNow();}
   public boolean needsLive(){return playbackPanel.needsLive();}
   public void goLive(){goToLive();}
   public void chooseCast(){castRouteButton.performClick();}
   public void toggle(){togglePlaybackState();}
   public void open(){openPlayer.run();}
  };
 }
 void stopVideoForMusic(){
  if(!localPlayerAttached&&selected!=null&&connectedCast()==null)stopPlaybackState();
 }
 private void showFavoriteTab(int tab){if(tab==6){showFavoritesHome();return;}openDestination(tab==7?"Cloud":tab==1?"Radio":tab==2?"Lokale filer":tab==3?"Musik":tab==4?"Film":tab==5?"Serier":new String[]{"TV","Film","Serier"}[library.favoritesStartKind]);}

 private void openLocal(boolean favorites,String page) {if(recordingBlocked())return;
  minimizeVideo();
  pcloudMode=false;pcloudPanel.setVisibility(View.GONE);
  exitFullscreen();drawer.closeDrawer(androidx.core.view.GravityCompat.START);list.cancelFavoriteGesture();
  favoritesPage=false;favoritesMode=false;radioMode=false;localMode=true;radioPanel.setVisibility(View.GONE);localPanel.setVisibility(View.VISIBLE);localPanel.open(favorites,page);filter();
 }
 private void showPcloudAccount(){
  if(library.pcloud==null){showPcloudLogin();return;}
  drawer.closeDrawer(androidx.core.view.GravityCompat.START);
  ImageView logo=new ImageView(this);
  logo.setImageResource(R.drawable.pcloud_dialog_logo);
  logo.setContentDescription(getString(R.string.pcloud_provider));
  androidx.core.view.ViewCompat.setAccessibilityHeading(logo,true);
  FrameLayout heading=new FrameLayout(this);
  heading.setPaddingRelative(dp(24),dp(20),dp(24),dp(8));
  heading.addView(logo,new FrameLayout.LayoutParams(dp(54),dp(35),Gravity.START));
  new AlertDialog.Builder(this).setCustomTitle(heading).setItems(new String[]{getString(R.string.pcloud_media_sources),UiText.text("Opdatér"),UiText.text("Log ud")},(dialog,which)->{
   switch(which){
    case 0:showPcloudFolders();break;
    case 1:if(pcloudMode)pcloudPanel.refresh();else openDestination("Cloud",false);break;
    case 2:logoutPcloud();break;
   }
  }).setNegativeButton(android.R.string.cancel,null).show();
 }
 private void showPcloudFolders(){
  showMediaSources("Cloud",true);
 }
 private void openPcloud(){if(recordingBlocked())return;
  minimizeVideo();
  exitFullscreen();drawer.closeDrawer(androidx.core.view.GravityCompat.START);list.cancelFavoriteGesture();pcloudMode=true;localMode=false;radioMode=false;favoritesPage=false;favoritesMode=false;localPanel.setVisibility(View.GONE);radioPanel.setVisibility(View.GONE);pcloudPanel.setVisibility(View.VISIBLE);pcloudPanel.open();filter();
 }
 private void logoutPcloud(){
  if(!changeLibrary(()->{library.pcloud=null;library.pcloudFolders.clear();}))return;
  LocalMedia current=LocalAudioService.current();if(current!=null&&PcloudDocument.is(current.uri))stopService(new android.content.Intent(this,LocalAudioService.class));if(CastPlayback.pcloud(this))CastPlayback.stop(this);if("Cloud".equals(destination))openDestination("Cloud");
 }
 private void showPcloudLogin(){
  showPcloudLogin(()->{openDestination("Cloud",false);showPcloudFolders();});
 }
 private void showPcloudLogin(Runnable connected){
  drawer.closeDrawer(androidx.core.view.GravityCompat.START);
  PcloudOAuth.open(this,new PcloudOAuth.Result(){
   @Override public void authorized(String host,String token){
    localWorker.execute(()->{
     try{
      var api=new PcloudApi(host,token,new okhttp3.OkHttpClient());
      PcloudAccount account=PcloudAccount.oauth(host,api.email(),token);
      new WebDavClient(account).list(okhttp3.HttpUrl.get(account.server));
      runOnUiThread(()->{
       if(isDestroyed()||isFinishing())return;
       if(changeLibrary(()->{
        if(library.pcloud!=null&&!library.pcloud.id.equals(account.id))library.pcloudFolders.clear();
        library.pcloud=account;
       }))connected.run();
      });
     }catch(java.io.IOException|IllegalArgumentException unavailable){
      runOnUiThread(this::failed);
     }
    });
   }
   @Override public void failed(){
    if(!isDestroyed()&&!isFinishing())UiText.toast(MainActivity.this,"pCloud-login mislykkedes. Prøv igen.",Toast.LENGTH_LONG).show();
   }
  });
 }
 private void showDotMeanings(){
  LinearLayout legend=legendContent();
  int[] colors={PlaybackStatus.color(true,new PlaybackMark(0,0,false)),
   PlaybackStatus.color(false,new PlaybackMark(1,100,false)),
   PlaybackStatus.color(false,new PlaybackMark(100,100,true))};
  int[] labels={R.string.dot_white_meaning,R.string.dot_yellow_meaning,R.string.dot_green_meaning};
  for(int index=0;index<labels.length;index++){
   View dot=new View(this);
   android.graphics.drawable.GradientDrawable circle=new android.graphics.drawable.GradientDrawable();
   circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
   circle.setColor(colors[index]);
   dot.setBackground(circle);
   dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   addLegendRow(legend,dot,16,labels[index]);
  }
  showLegend(R.string.dot_meanings,legend);
 }

 private void showSourceIconMeanings(){
  LinearLayout legend=legendContent();
  addLegendRow(legend,SearchSourceIcon.INTERNET.legendIcon(this),24,R.string.source_globe_meaning);
  addLegendRow(legend,SearchSourceIcon.CLOUD.legendIcon(this),24,R.string.source_cloud_meaning);
  addLegendRow(legend,SearchSourceIcon.LOCAL.legendIcon(this),24,R.string.source_folder_meaning);
  showLegend(R.string.source_icon_meanings,legend);
 }

 private LinearLayout legendContent(){
  LinearLayout legend=column();
  legend.setPadding(dp(24),dp(8),dp(24),dp(8));
  return legend;
 }

 private void addLegendRow(LinearLayout legend,View icon,int size,int label){
  LinearLayout row=new LinearLayout(this);
  row.setGravity(Gravity.CENTER_VERTICAL);
  row.setMinimumHeight(dp(56));
  row.setPadding(0,dp(10),0,dp(10));
  LinearLayout.LayoutParams iconSpace=new LinearLayout.LayoutParams(dp(size),dp(size));
  iconSpace.setMarginEnd(dp(16));
  row.addView(icon,iconSpace);
  row.addView(text(getString(label),16,Color.WHITE),new LinearLayout.LayoutParams(0,-2,1));
  legend.addView(row,new LinearLayout.LayoutParams(-1,-2));
 }

 private void showLegend(int title,LinearLayout legend){
  new AlertDialog.Builder(this).setTitle(title).setView(legend).setPositiveButton(android.R.string.ok,null).show();
 }
 private void showTvBackupLists(){new AlertDialog.Builder(this).setTitle(UiText.text("TV backup-lister")).setItems(UiText.labels(new String[]{"TV Backupliste 1","TV Backupliste 2","TV Backupliste 3"}),(dialog,index)->{showFavoritesHome();favoriteHub.showTvList(index+1);}).setNegativeButton(UiText.text("Luk"),null).show();}
 private void switchTvBackup(){if(recordingBlocked())return;if(tvAnchor==null)return;TvFavorites.Match match=TvFavorites.next(library,tvAnchor,tvBackupIndex,selected==null?tvActiveUrl:selected.url);if(match==null){UiText.toast(this,"Ingen anden TV-liste har en kanal med samme navn.",Toast.LENGTH_SHORT).show();return;}tvBackupIndex=match.index;tvActiveUrl=match.entry.channel.url;play(match.entry.channel);playbackPanel.showControls();if(adapter!=null)adapter.notifyDataSetChanged();favoriteHub.programmeChanged();}
 private boolean showStreamingGroupActions(View anchor,Playlist.Kind kind,String group){
  PopupMenu menu=new StablePopupMenu(this,anchor);
  String[] lists=groupFavoriteLists(kind);
  for(int index=0;index<lists.length;index++){
   int listIndex=index;
   menu.getMenu().add(0,index+1,MediaMenuOrder.FAVORITE+index,FavoritePicker.actionLabel(this,false,lists[index]))
    .setOnMenuItemClickListener(item->{
     List<Library.Entry> entries=kind==Playlist.Kind.SERIES
      ?seriesIndex.searchSeries(group,"",Integer.MAX_VALUE)
      :combinedCatalog.search(kind,group,"",Integer.MAX_VALUE);
     saveGroupFavorites(entries,kind,listIndex,lists[listIndex]);
     return true;
    });
  }
  MediaDetails.add(menu,this,group);
  menu.show();
  return true;
 }

 private String[] groupFavoriteLists(Playlist.Kind kind){
  return kind==Playlist.Kind.TV
   ?new String[]{FavoriteLists.displayName("TV"),"TV Backupliste 1","TV Backupliste 2","TV Backupliste 3"}
   :new String[]{FavoriteLists.displayName(kind==Playlist.Kind.FILM?"Film":"Serier")};
 }

 private void showGroupFavoriteMenu(View anchor,String group){PopupMenu menu=new StablePopupMenu(this,anchor);menu.getMenu().add(0,0,MediaMenuOrder.FAVORITE,UiText.text("Tilføj gruppe til favoritter")).setOnMenuItemClickListener(item->{addGroupToFavorites(group);return true;});if(currentKind!=Playlist.Kind.TV){List<Library.Entry> entries=new ArrayList<>();if(!sourceCatalogs.isEmpty())entries.addAll(combinedCatalog.filter(currentKind,group,""));else if(activeSource!=null)for(Playlist.Channel channel:catalog.filter(currentKind,group,""))entries.add(new Library.Entry(activeSource.id,channel));MediaDownloads.addGroup(menu,this,entries,group);}MediaDetails.add(menu,this,group);menu.show();}
 private void addGroupToFavorites(String group){
  Playlist.Kind kind=currentKind;
  List<Library.Entry> entries=new ArrayList<>();
  if(!sourceCatalogs.isEmpty())entries.addAll(combinedCatalog.filter(kind,group,""));
  else if(activeSource!=null)for(Playlist.Channel channel:catalog.filter(kind,group,""))entries.add(new Library.Entry(activeSource.id,channel));
  if(entries.isEmpty())return;
  String[] choices=groupFavoriteLists(kind);
  new AlertDialog.Builder(this).setTitle(UiText.text("Tilføj gruppen til favoritliste"))
   .setItems(UiText.labels(choices),(dialog,index)->saveGroupFavorites(entries,kind,index,choices[index]))
   .setNegativeButton(UiText.text("Annuller"),null).show();
 }

 private void saveGroupFavorites(List<Library.Entry> entries,Playlist.Kind kind,int index,String list){
  if(entries.isEmpty())return;
  if(changeLibrary(()->{
   if(kind==Playlist.Kind.TV){
    TvFavorites.addGroup(library,entries,index);
   }else{
    for(Library.Entry entry:entries)FavoriteLists.assignStreaming(library,FavoriteLists.of(entry),kind.ordinal());
   }
  })){
   UiText.toast(this,UiText.text("Tilføjet til")+" "+UiText.text(list),Toast.LENGTH_SHORT).show();
   filter();
  }
 }
 private void showAndroidAutoSettings(){
  LinearLayout content=column();
  content.setPadding(dp(20),dp(8),dp(20),0);
  TextView tabsLabel=text(getString(R.string.android_auto_visible_tabs),16,Color.WHITE);
  tabsLabel.setTypeface(null,android.graphics.Typeface.BOLD);
  content.addView(tabsLabel);
  Map<String,AppCompatCheckBox> tabs=new LinkedHashMap<>();
  for(String page:AndroidAutoPages.TABS){
   AppCompatCheckBox tab=new AppCompatCheckBox(this);
   tab.setText(AndroidAutoPages.TV.equals(page)?getString(R.string.android_auto_tv_audio_only):UiText.text(AndroidAutoPages.label(page)));
   tab.setMinHeight(dp(48));
   setAndroidAutoPageIcon(tab,page);
   tab.setChecked(library.androidAutoTabVisible(page));
   content.addView(tab);
   tabs.put(page,tab);
  }

  TextView heading=text(UiText.text("Standardside"),16,Color.WHITE);
  heading.setTypeface(null,android.graphics.Typeface.BOLD);
  heading.setPadding(0,dp(16),0,dp(4));
  content.addView(heading);
  RadioGroup choices=new RadioGroup(this);
  choices.setOrientation(RadioGroup.VERTICAL);
  content.addView(choices);
  Map<String,RadioButton> startPages=new LinkedHashMap<>();
  for(String page:AndroidAutoPages.TABS){
   RadioButton choice=new RadioButton(this);
   choice.setId(View.generateViewId());
   choice.setText(AndroidAutoPages.TV.equals(page)?getString(R.string.android_auto_tv_audio_only):UiText.text(AndroidAutoPages.label(page)));
   choice.setMinHeight(dp(48));
   setAndroidAutoPageIcon(choice,page);
   choice.setEnabled(tabs.get(page).isChecked());
   choices.addView(choice,new RadioGroup.LayoutParams(-1,-2));
   startPages.put(page,choice);
  }
  Runnable pickFirstVisible=()->choices.check(startPages.values().stream().filter(View::isEnabled)
   .findFirst().map(View::getId).orElse(View.NO_ID));
  RadioButton preferred=startPages.get(library.visibleAndroidAutoStartPage());
  if(preferred==null)pickFirstVisible.run();else choices.check(preferred.getId());
  tabs.forEach((page,tab)->tab.setOnCheckedChangeListener((button,visible)->{
   RadioButton choice=startPages.get(page);
   choice.setEnabled(visible);
   if(!visible&&choice.isChecked()||choices.getCheckedRadioButtonId()==View.NO_ID)pickFirstVisible.run();
  }));
  TextView viewLabel=text(getString(R.string.android_auto_default_view),16,Color.WHITE);
  viewLabel.setTypeface(null,android.graphics.Typeface.BOLD);
  viewLabel.setPadding(0,dp(16),0,dp(4));
  content.addView(viewLabel);
  Map<String,Spinner> pageViews=new LinkedHashMap<>();
  for(String page:List.of(AndroidAutoPages.MUSIC)){
   TextView label=text(UiText.text(AndroidAutoPages.label(page)),15,Color.WHITE);
   setAndroidAutoPageIcon(label,page);
   label.setGravity(Gravity.CENTER_VERTICAL);
   label.setMinHeight(dp(40));
   content.addView(label);
   Spinner view=dropdown();
   view.setAdapter(boldDropdown(new String[]{"Alle","Favoritter"}));
   view.setSelection(library.androidAutoShowsFavorites(page)?1:0);
   view.setMinimumHeight(dp(48));
   LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,-2);
   row.bottomMargin=dp(8);
   content.addView(view,row);
   pageViews.put(page,view);
  }
  AppCompatCheckBox autoplay=new AppCompatCheckBox(this);autoplay.setText(UiText.text("Afspil automatisk seneste"));autoplay.setChecked(library.androidAutoAutoPlay);autoplay.setPadding(0,dp(12),0,dp(12));content.addView(autoplay);ScrollView scroll=new ScrollView(this);scroll.addView(content);
  new AlertDialog.Builder(this).setTitle(R.string.android_auto).setView(scroll).setNegativeButton(UiText.text("Annuller"),null).setPositiveButton(UiText.text("Gem"),(dialog,which)->{if(changeLibrary(()->{tabs.forEach((page,tab)->library.setAndroidAutoTabVisible(page,tab.isChecked()));library.androidAutoStartPage=startPages.entrySet().stream().filter(entry->entry.getValue().isChecked()).findFirst().map(Map.Entry::getKey).orElse(AndroidAutoPages.ROOT);pageViews.forEach((page,view)->library.setAndroidAutoPageFavorites(page,view.getSelectedItemPosition()==1));library.androidAutoAutoPlay=autoplay.isChecked();}))RadioPlaybackService.refreshCarStartPage();}).show();
 }
 private void setAndroidAutoPageIcon(TextView label,String page){
  HomePageIcons.showInHeading(label,AndroidAutoPages.label(page));
  var icon=label.getCompoundDrawablesRelative()[0];
  icon.setColorFilter(new android.graphics.PorterDuffColorFilter(Color.WHITE,android.graphics.PorterDuff.Mode.SRC_IN));
 }
 private void showHomeButtons(){
  String[] names=FavoriteHomeOrder.NAMES;
  CharSequence[] labels=Arrays.copyOf(UiText.labels(names),names.length+1,CharSequence[].class);
  labels[names.length]=getString(R.string.show_home_recents);
  boolean[] checked=new boolean[labels.length];
  for(int i=0;i<names.length;i++)checked[i]=!library.hiddenHomeButtons.contains(names[i]);
  checked[names.length]=library.showHomeRecents;
  new AlertDialog.Builder(this).setTitle(R.string.home_buttons)
   .setMultiChoiceItems(labels,checked,(dialog,which,selected)->checked[which]=selected)
   .setNegativeButton(UiText.text("Annuller"),null).setPositiveButton(UiText.text("Gem"),(dialog,which)->{
    if(changeLibrary(()->{
     library.hiddenHomeButtons.clear();
     for(int i=0;i<names.length;i++)if(!checked[i])library.hiddenHomeButtons.add(names[i]);
     library.showHomeRecents=checked[names.length];
    }))favoriteHub.rebuildHome();
   }).show();
 }
 private void showSettingsTransfer(){
  if(settingsTransferBusy){UiText.toast(this,"Vent, til overførslen er færdig.",Toast.LENGTH_SHORT).show();return;}
  new AlertDialog.Builder(this).setTitle(R.string.import_export).setItems(UiText.labels(new String[]{"Importér opsætning","Eksportér opsætning"}),(dialog,which)->{
   android.content.Intent intent=new android.content.Intent(which==0?android.content.Intent.ACTION_OPEN_DOCUMENT:android.content.Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
   if(which==0){intent.setType("*/*");intent.putExtra(android.content.Intent.EXTRA_MIME_TYPES,new String[]{"application/json","text/plain","application/octet-stream"});}else {intent.setType("application/json");intent.putExtra(android.content.Intent.EXTRA_TITLE,UiText.text("Stream-opsætning.json"));}
   try{startActivityForResult(intent,which==0?7210:7211);}catch(android.content.ActivityNotFoundException unavailable){UiText.toast(this,"Telefonen har ingen filvælger.",Toast.LENGTH_LONG).show();}
  }).setNegativeButton(android.R.string.cancel,null).show();
 }
 private void exportSettings(android.net.Uri uri){
  if(settingsTransferBusy)return;if(!storageReadable){UiText.toast(this,R.string.storage_failed,Toast.LENGTH_LONG).show();return;}
  final String settings;final Map<String,Map<String,Object>> preferences;
  try{PlaybackTracker.flushAll();CastHistory.capture(true);PlaybackHistory.flush(this);settings=library.toJson();preferences=AppSettingsState.capture(this);}catch(Exception invalid){UiText.toast(this,"Kunne ikke eksportere opsætningen.",Toast.LENGTH_LONG).show();return;}settingsTransferBusy=true;
  settingsWorker.execute(()->{boolean success=false;try{byte[] bytes=SettingsBackup.encode(Library.fromJson(settings),preferences);try(java.io.OutputStream output=getContentResolver().openOutputStream(uri,"wt")){if(output==null)throw new java.io.IOException();output.write(bytes);output.flush();}success=true;}catch(Exception failure){}boolean saved=success;runOnUiThread(()->{if(isDestroyed())return;settingsTransferBusy=false;UiText.toast(this,saved?"Hele opsætningen er eksporteret, inklusive logins og afspilningshistorik.":"Kunne ikke eksportere opsætningen.",Toast.LENGTH_LONG).show();});});
 }
 private void importSettings(android.net.Uri uri){
  if(settingsTransferBusy)return;settingsTransferBusy=true;
  settingsWorker.execute(()->{try{SettingsBackup.Snapshot imported;try(java.io.InputStream input=getContentResolver().openInputStream(uri)){imported=SettingsBackup.decodeSnapshot(input);}runOnUiThread(()->applyImportedSettings(imported));}catch(Exception invalid){runOnUiThread(()->{if(isDestroyed())return;settingsTransferBusy=false;UiText.toast(this,"Filen kunne ikke importeres. Den nuværende opsætning er bevaret.",Toast.LENGTH_LONG).show();});}});
 }
 private void applyImportedSettings(SettingsBackup.Snapshot imported){
  if(isDestroyed()||isFinishing())return;
  final Library previous;final Map<String,Map<String,Object>> previousPreferences;
  try{PlaybackTracker.flushAll();CastHistory.capture(true);PlaybackHistory.flush(this);previous=Library.fromJson(library.toJson());previousPreferences=AppSettingsState.capture(this);}catch(Exception failure){settingsTransferBusy=false;UiText.toast(this,"Opsætningen kunne ikke importeres.",Toast.LENGTH_LONG).show();return;}
  applyingSettings=true;ParkedPlayback.clear(this);PlaybackHistory.suspend();PlaybackTracker.detachAll();PlaybackShutdown.stopAll(this);stopPlaybackState();
  settingsWorker.execute(()->{try{store.save(imported.library);AppSettingsState.restore(this,imported.preferences);runOnUiThread(()->{PlaybackHistory.reload();finishImportedSettings(imported.library);});}catch(Exception failure){boolean recovered=true;try{store.save(previous);AppSettingsState.restore(this,previousPreferences);}catch(Exception rollbackFailure){recovered=false;}boolean restored=recovered;runOnUiThread(()->{PlaybackHistory.reload();if(isDestroyed())return;applyingSettings=false;settingsTransferBusy=false;UiText.toast(this,restored?"Import mislykkedes. Den tidligere opsætning er gendannet.":"Import mislykkedes. Opsætningen kunne ikke gendannes fuldt. Prøv at importere igen.",Toast.LENGTH_LONG).show();});}});
 }
 private void finishImportedSettings(Library imported){
  if(isDestroyed()||isFinishing())return;getPreferences(0).edit().remove("playlist").apply();
  library=imported;AppLanguage.choose(this,library.appLanguage);PageWidgetProvider.refresh(this);storageReadable=true;DailyGuideJob.sync(this,library);RadioWidgetProvider.refresh(this);ImageSession.favoritesChanged();
  UiText.toast(this,hasLocalDocumentAccess(imported)?getString(R.string.settings_import_complete):
   getString(R.string.settings_import_document_access),Toast.LENGTH_LONG).show();recreate();
 }
 private boolean hasLocalDocumentAccess(Library settings){
  List<LocalMedia> documents=new ArrayList<>(settings.localFiles);
  documents.addAll(settings.localFavorites);
  documents.addAll(settings.imageFavorites);
  for(List<LocalMedia> sources:settings.mediaSources.values())documents.addAll(sources);
  List<android.content.UriPermission> grants=getContentResolver().getPersistedUriPermissions();
  for(LocalMedia entry:documents){
   if(SearchSourceIcon.forUri(entry.uri)!=SearchSourceIcon.LOCAL)continue;
   android.net.Uri document=android.net.Uri.parse(entry.uri);
   if(grants.stream().noneMatch(grant->grantCoversDocument(grant,document)))return false;
  }
  return true;
 }
 private boolean grantCoversDocument(android.content.UriPermission grant,android.net.Uri document){
  if(!grant.isReadPermission())return false;
  android.net.Uri allowed=grant.getUri();
  if(allowed.equals(document))return true;
  try{
   return java.util.Objects.equals(document.getAuthority(),allowed.getAuthority())
    &&android.provider.DocumentsContract.getTreeDocumentId(document)
     .equals(android.provider.DocumentsContract.getTreeDocumentId(allowed));
  }catch(IllegalArgumentException invalid){return false;}
 }
 private void showLocalSourceOptions(){
  showMediaSources("Lokale filer",false);
 }
 private List<LocalMedia> mediaSourceEntries(String page){
  if("Cloud".equals(page))return library.pcloudFolders;
  if("Lokale filer".equals(page))return library.localFiles;
  return library.mediaSources.getOrDefault(page,Collections.emptyList());
 }
 private void showMediaSources(String page,boolean cloud){
  FolderSourceView view=new FolderSourceView(this);
  int title=cloud?R.string.pcloud:R.string.local_files;
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(view)
   .setPositiveButton(android.R.string.ok,null).create();
  LinearLayout add=view.actions();
  view.button(add,R.string.add_source_files,()->{dialog.dismiss();pickSource(page,cloud,false);});
  view.button(add,R.string.add_source_folder,()->{dialog.dismiss();pickSource(page,cloud,true);});
  List<LocalMedia> entries=mediaSourceEntries(page);
  List<LocalMedia> shown=new ArrayList<>();
  for(LocalMedia entry:entries)if(cloud==PcloudDocument.is(entry.uri))shown.add(entry);
  if(!shown.isEmpty())view.section(getString(R.string.selected_media_sources));
  else if("Cloud".equals(page))view.label(view.content,getString(R.string.pcloud_entire_drive));
  for(LocalMedia entry:shown){
   view.label(view.content,entry.displayName());
   LinearLayout actions=view.actions();
   if("Lokale filer".equals(page)&&entry.folder)view.button(actions,R.string.change_source_folder,()->{
    replacingLocalFolder=entry.uri;
    dialog.dismiss();
    pickLocal(true);
   });
   view.button(actions,entry.folder?R.string.remove_source_folder:R.string.remove_source_file,()->{
    if(!changeLibrary(()->{
     if("Lokale filer".equals(page))library.removeLocal(entry.uri);
     else entries.removeIf(item->item.uri.equals(entry.uri));
    }))return;
    refreshMediaPage(page);
    dialog.dismiss();
    showMediaSources(page,cloud);
   });
  }
  dialog.show();
 }
 private void pickSource(String page,boolean cloud,boolean folders){
  if(cloud)pickCloudMedia(page,folders);
  else pickMedia(page,folders);
 }
 private void refreshMediaPage(String page){
  if(page.equals("Podcast"))PodcastFolderCovers.invalidate(this);
  if(page.equals(destination))openDestination(page);
 }
 private void pickMedia(String page,boolean folder){
  pickingMediaPage=page;
  replacingLocalFolder=null;
  pickLocal(folder);
 }
 private void pickCloudMedia(String page,boolean folders){
  PcloudAccount account=library.pcloud;
  if(account==null){showPcloudLogin(()->pickCloudMedia(page,folders));return;}
  List<LocalMedia> selected=new ArrayList<>();
  for(LocalMedia entry:mediaSourceEntries(page)){
   if(LocalMediaPage.cloudAvailable(account,entry))selected.add(entry);
  }
  new PcloudFolderPicker(this,localWorker,account,selected,"Cloud".equals(page)?"":page,folders,entries->{
   if(library.pcloud==null||!account.id.equals(library.pcloud.id))return false;
   if(!changeLibrary(()->{
    List<LocalMedia> sources="Cloud".equals(page)?library.pcloudFolders
     :library.mediaSources.computeIfAbsent(page,key->new ArrayList<>());
    sources.removeIf(entry->LocalMediaPage.cloudAvailable(account,entry));
    sources.addAll(entries);
   }))return false;
   refreshMediaPage(page);
   return true;
  }).show();
 }
 private void pickLocal(boolean folder) {
  android.content.Intent intent=new android.content.Intent(folder?android.content.Intent.ACTION_OPEN_DOCUMENT_TREE:android.content.Intent.ACTION_OPEN_DOCUMENT);
  intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION|android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
  if(folder && replacingLocalFolder!=null && android.os.Build.VERSION.SDK_INT>=26) intent.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,android.net.Uri.parse(replacingLocalFolder));
  if(!folder&&LocalMediaPage.isTyped(pickingMediaPage)){intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);intent.setType("video/*");intent.putExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE,true);}
  else if(!folder&&LocalMediaPage.hasSources(pickingMediaPage)){intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);intent.setType("audio/*");intent.putExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE,true);}
  else if(!folder) {intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);intent.setType("*/*");intent.putExtra(android.content.Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*","image/*"});intent.putExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE,true);}
  try {startActivityForResult(intent,folder?7202:7201);}catch(android.content.ActivityNotFoundException error) {pickingMediaPage=null;UiText.toast(this,"Ingen filvælger er tilgængelig på enheden.",Toast.LENGTH_LONG).show();}
 }
 @Override protected void onSaveInstanceState(Bundle state) {state.putString("replacingLocalFolder",replacingLocalFolder);state.putString("pickingMediaPage",pickingMediaPage);state.putString("pickingSubtitleFor",pickingSubtitleFor);state.putBoolean("videoMinimized",videoMinimized);super.onSaveInstanceState(state);}
 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==7304&&pendingCastVideo!=null){
  Playlist.Channel channel=pendingCastVideo;pendingCastVideo=null;
  if(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)play(channel,pendingCastVideoPosition);
 }if(request==7320){if(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)confirmTvRecording();else UiText.toast(this,"Tillad adgang for at optage og vise optagelsesnotifikationen.",Toast.LENGTH_LONG).show();}if(request==7303&&results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)headerCast.performClick();if(request==7301&&results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED){castRouteButton.performClick();}if(request==7300&&pendingCastFile!=null){LocalMedia file=pendingCastFile;pendingCastFile=null;if(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)playLocal(file,pendingCastPosition,pendingCastQueue==null?Collections.singletonList(file):pendingCastQueue,pendingCastResumeParked);else UiText.toast(this,"Adgang til lokalt netværk kræves for at caste lokale filer.",Toast.LENGTH_LONG).show();}}
 private String pickingSubtitleFor="";
 private void pickSubtitleFile(){
  pickingSubtitleFor=playbackPanel.currentSubtitleKey();
  if(pickingSubtitleFor.isEmpty())return;
  android.content.Intent picker=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
   .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*")
   .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
  try{startActivityForResult(picker,7212);}
  catch(android.content.ActivityNotFoundException unavailable){
   UiText.toast(this,R.string.subtitle_read_failed,Toast.LENGTH_LONG).show();
  }
 }
 @Override protected void onActivityResult(int request,int result,android.content.Intent data) {
  super.onActivityResult(request,result,data);
  if(request==7212){
   String key=pickingSubtitleFor;
   pickingSubtitleFor="";
   if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!key.isEmpty()){
    android.net.Uri uri=data.getData();
    localWorker.execute(()->{
     try{
      SrtSubtitles subtitles=SrtSubtitles.read(getContentResolver().openInputStream(uri));
      runOnUiThread(()->{if(!isDestroyed())playbackPanel.setExternalSubtitle(key,subtitles);});
     }catch(java.io.IOException|RuntimeException invalid){
      runOnUiThread(()->{if(!isDestroyed())UiText.toast(this,R.string.subtitle_read_failed,Toast.LENGTH_LONG).show();});
     }
    });
   }
   return;
  }
  if(request==7210||request==7211){if(result==RESULT_OK&&data!=null&&data.getData()!=null){if(request==7210)importSettings(data.getData());else exportSettings(data.getData());}return;}
  if(request!=7201&&request!=7202)return;
  String mediaPage=pickingMediaPage;
  pickingMediaPage=null;
  boolean folder=request==7202;
  String replace=folder?replacingLocalFolder:null;
  replacingLocalFolder=null;
  if(result!=RESULT_OK||data==null)return;
  List<android.net.Uri> uris=new ArrayList<>();
  if(data.getClipData()!=null) for(int i=0;i<data.getClipData().getItemCount();i++) uris.add(data.getClipData().getItemAt(i).getUri());else if(data.getData()!=null) uris.add(data.getData());
  int grants=data.getFlags()&android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION;
  localWorker.execute(()->{
   List<LocalMedia> linked=new ArrayList<>();boolean failed=false;
   for(android.net.Uri uri:uris) try {if(grants==0) throw new SecurityException("Read grant missing");getContentResolver().takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);LocalMedia entry=LocalMedia.describe(this,uri,folder);if(!entry.supported()||!LocalMediaPage.includes(mediaPage,entry)) throw new IllegalArgumentException("Unsupported media");linked.add(entry);}catch(Exception error) {failed=true;}
   boolean incomplete=failed;runOnUiThread(()->{if(isDestroyed()) return;if(!linked.isEmpty()&&changeLibrary(()->{
    for(LocalMedia entry:linked){
     if(LocalMediaPage.hasSources(mediaPage)){
      List<LocalMedia> sources=library.mediaSources.computeIfAbsent(mediaPage,key->new ArrayList<>());
      if(sources.stream().noneMatch(old->old.uri.equals(entry.uri)))sources.add(entry);
     }else if(replace!=null&&library.localFiles.stream().anyMatch(old->old.folder&&old.uri.equals(replace)))library.replaceLocalFolder(replace,entry);
     else library.addLocal(entry);
    }
   }))refreshMediaPage(LocalMediaPage.hasSources(mediaPage)?mediaPage:"Lokale filer");if(incomplete) UiText.toast(this,"En eller flere filer kunne ikke tilføjes. Vælg lyd/video fra en placering med varig læseadgang.",Toast.LENGTH_LONG).show();});
  });
 }
 void playPodcastVideo(LocalMedia entry,List<LocalMedia> queue,long position){playLocal(entry,position,queue);}
 private void chooseLocalPlayback(LocalMedia entry,List<LocalMedia> queue){
  PlaybackStartChoice.show(this,entry.displayName(),PlaybackHistory.resume(this,entry),
   position->playLocal(entry,position,queue));
 }
 private void playLocal(LocalMedia entry,long position,List<LocalMedia> queue) {
  playLocal(entry,position,queue,false);
 }
 private void playLocal(LocalMedia entry,long position,List<LocalMedia> queue,boolean resumeParked) {
  if(recordingBlocked())return;resetVideoAudioMode();videoContinuation=null;PlaybackKeyboard.hide(this);
  waitingCloudCastVideo=null;
  if(entry.image()){startActivity(ImageViewerActivity.intent(this,entry,queue));return;}
  if(!entry.audio()){
   if(!CastPlayback.connected(this)&&!startingFullscreenParkedVideo)exitFullscreen();
   RecentPlayback.rememberVideo(this,LocalMediaPage.streamingKind(destination),FavoriteLists.of(entry));
  }
  if(CastPlayback.connected(this)){if(android.os.Build.VERSION.SDK_INT>=37&&checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK")!=android.content.pm.PackageManager.PERMISSION_GRANTED){pendingCastFile=entry;pendingCastResumeParked=resumeParked;pendingCastPosition=position;pendingCastQueue=new ArrayList<>(queue);requestPermissions(new String[]{"android.permission.ACCESS_LOCAL_NETWORK"},7300);return;}CastPlayback.playLocal(this,entry,queue,position,resumeParked);if(!entry.audio()){
    if(!continuingVideoQueue)beginVideoPage();
    waitingCloudCastVideo=entry;
    waitingCloudCastSelection=CastPlayback.selection();
    playbackPanel.expectCastMedia(entry.uri);
    showCastFile(entry,true);
    openCastVideo(entry.displayName());
    watchRemote();
    syncCloudCastVideo();
   }else{
    closeVideoPage();
    if(selected!=null&&selected.url.startsWith("content:"))hideCloudCastVideo();
    startActivity(AudioPlayerActivity.openingFile(this,entry,true));
   }
   return;}
  LocalMedia current=LocalAudioService.current();
  ExoPlayer currentPlayer=LocalAudioService.player();
  if(current!=null&&current.uri.equals(entry.uri)
    &&new LocalQueue(queue,entry).matchesOrder(new LocalQueue(LocalAudioService.queue(),current))
    &&currentPlayer!=null&&currentPlayer.getPlayWhenReady()
    &&currentPlayer.getPlaybackState()!=Player.STATE_IDLE&&currentPlayer.getPlaybackState()!=Player.STATE_ENDED){
   if(!currentPlayer.isCurrentMediaItemLive())currentPlayer.seekTo(position);
   if(!entry.audio()){
    if(!continuingVideoQueue)beginVideoPage();
    acceptLocalPlayback=true;
    videoMinimized=false;
    syncLocalPlayback();
   }
   return;
  }
  videoMinimized=false;requestNotificationPermission();
  if(player!=null&&!localPlayerAttached) {stopPlaybackState();if(videoSession!=null) {videoSession.release();videoSession=null;}PlaybackTracker.detach(player);BluetoothOutputButton.unregister(player);loudness.detach();player.release();player=null;video.setPlayer(null);}
  if(!entry.audio()){
   if(!continuingVideoQueue)beginVideoPage();
   pendingLocalVideo=entry.uri;
   detachLocalPlayback();
  }else{pendingLocalVideo=null;closeVideoPage();}
  acceptLocalPlayback=true;
  stopService(new android.content.Intent(this,RadioPlaybackService.class));
  try {androidx.core.content.ContextCompat.startForegroundService(this,LocalAudioService.playIntent(this,entry,queue).putExtra("position",position).putExtra("resumeParked",resumeParked));}
  catch(RuntimeException error) {pendingLocalVideo=null;android.util.Log.e("StreamLocalPlayback","Could not start media service",error);UiText.toast(this,"Afspilningen kunne ikke startes. Prøv igen, mens appen er åben.",Toast.LENGTH_LONG).show();}
 }
 private void syncCloudCastVideo(){
  LocalMedia file=waitingCloudCastVideo;
  if(file!=null){
   if(!CastPlayback.selectionCurrent(waitingCloudCastSelection)){
    waitingCloudCastVideo=null;
    return;
   }
   if(!file.uri.equals(CastPlayback.historyKey(this)))return;
   waitingCloudCastVideo=null;
   boolean inline=onVideoPage();
   showCastFile(file,inline);
   return;
  }
  FavoriteLists.Item cast=CastPlayback.downloadItem(this);
  if(cast==null||cast.file==null||cast.file.image())return;
  if(cast.file.audio()){
   if(selected!=null&&selected.url.startsWith("content:"))hideCloudCastVideo();
  }else if(selected==null||!cast.file.uri.equals(selected.url)){
   showCastFile(cast.file,selected!=null&&!videoMinimized&&onVideoPage());
  }
 }

 private void hideCloudCastVideo(){
  acceptLocalPlayback=false;
  detachLocalPlayback();
  selected=null;
  videoMinimized=true;
  exitFullscreen();
  showVideoPanel(false);
 }

 private void showCastFile(LocalMedia entry){
  beginVideoPage();
  showCastFile(entry,true);
 }
 private void showCastFile(LocalMedia entry,boolean inline){
  acceptLocalPlayback=false;
  detachLocalPlayback();
  selected=new Playlist.Channel(entry.name,entry.uri,"",Playlist.Kind.FILM,null);
  videoMinimized=!inline;
  video.setPlayer(null);
  video.setVisibility(View.VISIBLE);
  playbackPanel.setTitle(entry.name);
  showVideoPanel(inline);
  watchRemote();
  playbackPanel.refresh();
 }
 private void detachLocalPlayback() {
  if(!localPlayerAttached) return;
  video.setPlayer(null);player=null;selected=null;localPlayerAttached=false;video.setKeepScreenOn(false);
 }
 private void syncLocalPlayback() {
  if(localPanel!=null) localPanel.playbackChanged();if(pcloudPanel!=null)pcloudPanel.playbackChanged();
  LocalMedia entry=LocalAudioService.current();ExoPlayer shared=LocalAudioService.player();
  if(pendingLocalVideo!=null){
   if(entry==null||!pendingLocalVideo.equals(entry.uri))return;
   pendingLocalVideo=null;
  }
  if(entry==null||shared==null) {if(localPlayerAttached) {if(selected!=null)closeVideoPage();detachLocalPlayback();exitFullscreen();showVideoPanel(false);updateMiniPlayerParams();}return;}
  if(!acceptLocalPlayback) return;
  if(player!=null&&!localPlayerAttached) {if(videoSession!=null) {videoSession.release();videoSession=null;}PlaybackTracker.detach(player);BluetoothOutputButton.unregister(player);loudness.detach();player.release();}
  player=shared;localPlayerAttached=true;
  if(entry.audio()) {resetVideoAudioMode();selected=null;video.setPlayer(null);video.setKeepScreenOn(false);exitFullscreen();showVideoPanel(false);}
  else {selected=new Playlist.Channel(entry.name,entry.uri,"",Playlist.Kind.FILM,null);video.setVisibility(View.VISIBLE);playbackPanel.setTitle(entry.name);showVideoPanel(fullscreen||pipLayout||!videoMinimized);video.setKeepScreenOn(FullscreenScreenAwake.keep(fullscreen&&!pipLayout,library.keepScreenOnFullscreen,!videoAudioOnly&&(pipLayout||!videoMinimized)&&player.isPlaying()));}
  playbackPanel.refresh();updateMiniPlayerParams();hideFullscreenSystemBars();
 }
 private void openRadio(boolean favorites) {if(recordingBlocked())return;
  minimizeVideo();
  pcloudMode=false;if(pcloudPanel!=null)pcloudPanel.setVisibility(View.GONE);localMode=false;localPanel.setVisibility(View.GONE);
  exitFullscreen();list.cancelFavoriteGesture();drawer.closeDrawer(androidx.core.view.GravityCompat.START);
  if(favorites) {showFavoriteKind(true);return;}
  favoritesPage=false;favoritesMode=false;radioMode=true;radioPanel.setVisibility(View.VISIBLE);filter();radioPanel.open(false);
 }
 private void navigate(boolean favorites) {if(recordingBlocked())return;
  minimizeVideo();
  if(favorites) {drawer.closeDrawer(androidx.core.view.GravityCompat.START);showFavoritesHome();return;}
  pcloudMode=false;if(pcloudPanel!=null)pcloudPanel.setVisibility(View.GONE);localMode=false;localPanel.setVisibility(View.GONE);favoritesPage=false;list.cancelFavoriteGesture();radioMode=false;radioPanel.setVisibility(View.GONE);drawer.closeDrawer(androidx.core.view.GravityCompat.START);favoritesMode=favorites;search.setText("");chooseFirstKind();rebuildGroups();

 }
 private void chooseFirstKind() {
  int named=java.util.Arrays.asList("TV","Film","Serier").indexOf(destination);if(named>=0){currentKind=Playlist.Kind.values()[named];kindButtons[named].setChecked(true);return;}
  if(favoritesMode && !library.favorites.isEmpty()) currentKind=library.favorites.get(0).channel.kind;
  else if(!favoritesMode && !catalog.items.isEmpty()) currentKind=catalog.items.get(0).kind;
  kindButtons[currentKind.ordinal()].setChecked(true);
 }
 private void rebuildGroups() {
  LinkedHashSet<String> names=new LinkedHashSet<>();
  if(favoritesMode) {for(Library.Entry entry:library.favorites) if(entry.channel.kind==currentKind && !entry.channel.group.isEmpty()) names.add(entry.channel.group);}
  else names.addAll(catalog.groups(currentKind));
  List<String> labels=new ArrayList<>();labels.add(getString(R.string.all_groups));labels.addAll(names);
  ArrayAdapter<String> choices=new UiArrayAdapter<String>(this,android.R.layout.simple_spinner_item,labels){@Override public View getView(int position,View recycled,ViewGroup parent){return parent instanceof ListView?super.getDropDownView(position,recycled,parent):super.getView(position,recycled,parent);}};choices.setDropDownViewResource(R.layout.group_dropdown_item);groups.setAdapter(choices);filter();
 }
 private void filter() {
  updateHeaderOutputs();
  if(adapter==null) return;if(favoriteHubMode){favoriteHub.refresh();return;}
  int previousFavoriteTab=selectedFavoriteTab();updateFavoriteTabVisibility();
  if(favoritesPage){int available=Math.max(0,library.availableFavoriteTab(previousFavoriteTab));if(available!=previousFavoriteTab){showFavoriteTab(available);return;}}

  list.setVisibility(radioMode||localMode||pcloudMode?View.GONE:View.VISIBLE);
  if(radioMode||localMode||pcloudMode) {pageTitle.setVisibility(View.GONE);sections.setVisibility(View.GONE);groupControls.setVisibility(View.GONE);search.setVisibility(View.GONE);status.setVisibility(View.GONE);return;}
  pageTitle.setVisibility(favoritesMode||!destination.isEmpty()?View.GONE:View.VISIBLE);
  pageTitle.setText(favoritesMode?"":getString(R.string.streaming_title));
  String group=groups.getSelectedItemPosition()>0?String.valueOf(groups.getSelectedItem()):null;
  sections.setVisibility(favoritesMode||!destination.isEmpty()?View.GONE:View.VISIBLE);
  groupControls.setVisibility(favoritesMode?View.GONE:View.VISIBLE);
  search.setVisibility(favoritesPage||!destination.isEmpty()?View.GONE:View.VISIBLE);
  if(favoritesMode) {
   visible=new ArrayList<>();
   Playlist.Kind kind=Library.favoriteKind(selectedFavoriteTab());
   String name=kind==Playlist.Kind.TV?"TV 1":kind==Playlist.Kind.FILM?"Film":"Serier";
   for(FavoriteLists.Item item:FavoriteLists.orderedItems(library,name))if(item.stream!=null)visible.add(item.stream);
  }
  else {
   visible=new ArrayList<>();
   String query=search.getText().toString().trim();
   if(!SearchQuery.partial(query)){
    if(!sourceCatalogs.isEmpty())visible.addAll(combinedCatalog.filter(currentKind,group,query));
    else if(activeSource!=null)for(Playlist.Channel channel:catalog.filter(currentKind,group,query))visible.add(new Library.Entry(activeSource.id,channel));
   }
  }
  adapter.notifyDataSetChanged();
  if(playbackPanel!=null && playbackPanel.getVisibility()==View.VISIBLE && selected!=null) {status.setVisibility(View.GONE);return;}
  if(!loading) {status.setText("");status.setVisibility(View.GONE);}
 }
 private boolean changeLibrary(Runnable change) {
  if(applyingSettings)return false;
  if(!storageReadable) {status.setText(R.string.storage_failed);return false;}
  String previous;
  try {previous=library.toJson();} catch(Exception e) {status.setText(R.string.storage_failed);return false;}
  try {change.run();store.save(library);if(startupPageChoice!=null)startupPageChoice.post(this::refreshStartupPageChoice);DailyGuideJob.sync(this,library);RadioWidgetProvider.refresh(this);if(favoriteCategories!=null&&favoritesPage)favoriteCategories.post(()->{if(!isDestroyed()&&favoritesPage)filter();});return true;}
  catch(Exception e) {
   try {library=Library.fromJson(previous);} catch(Exception ignored) {storageReadable=false;}
   status.setText(R.string.storage_failed);UiText.toast(this,R.string.storage_failed,Toast.LENGTH_LONG).show();return false;
  }
 }
 private void showClearFavorites() {
  FavoriteLists.ClearTarget[] targets = FavoriteLists.ClearTarget.values();
  CharSequence[] labels = new CharSequence[targets.length];
  for (int i = 0; i < targets.length; i++) {
   FavoriteLists.ClearTarget target = targets[i];
   labels[i] = target == FavoriteLists.ClearTarget.ALL
    ? getString(R.string.all_favorite_lists) : target.tvIndex >= 0
     ? UiText.text(target.tvIndex == 0 ? FavoriteLists.displayName("TV") : "TV Backupliste "+target.tvIndex) : UiText.text(FavoriteLists.displayName(target.name));
  }
  new AlertDialog.Builder(this).setTitle(R.string.clear_favorites)
   .setItems(labels, (dialog, index) -> new AlertDialog.Builder(this)
    .setTitle(R.string.clear_favorites)
    .setMessage(targets[index] == FavoriteLists.ClearTarget.ALL
     ? getString(R.string.confirm_clear_all_favorites)
     : getString(R.string.confirm_clear_favorite_list, labels[index]))
    .setNegativeButton(android.R.string.cancel, null)
    .setPositiveButton(R.string.clear_favorites, (confirmation, which) -> {
     if (changeLibrary(() -> targets[index].clear(library))) {
      SaavnMusic.favoriteVersion++;
      musicFavoriteVersion = SaavnMusic.favoriteVersion;
      if (localMode) localPanel.reload();
      else localPanel.playbackChanged();
      pcloudPanel.playbackChanged();
      radioPanel.favoritesChanged();
      filter();
      RadioPlaybackService.refreshCarStartPage();
      Toast.makeText(this, R.string.favorites_cleared, Toast.LENGTH_SHORT).show();
     }
    }).show())
   .setNegativeButton(android.R.string.cancel, null).show();
 }
 private void showPodcastSource(){
  showAudioSourceChoices(R.string.podcast_source,"Podcast",this::showPodcastInternetSources);
 }
 private void showPodcastRssSources(){
  var feeds=new ArrayList<LocalMedia>();
  for(LocalMedia source:mediaSourceEntries("Podcast"))if(RssPodcasts.collection(source.uri))feeds.add(source);
  String[] names=feeds.stream().map(LocalMedia::displayName).toArray(String[]::new);
  new AlertDialog.Builder(this).setTitle(R.string.podcast_rss_sources)
   .setItems(names,(dialog,index)->{
    LocalMedia feed=feeds.get(index);
    new AlertDialog.Builder(this).setTitle(feed.displayName())
     .setMessage(R.string.podcast_rss_remove)
     .setNegativeButton(android.R.string.cancel,null)
     .setPositiveButton(android.R.string.ok,(confirm,which)->{
      if(changeLibrary(()->mediaSourceEntries("Podcast").removeIf(source->source.uri.equals(feed.uri))))showPodcastRssSources();
     }).show();
   }).setNegativeButton(android.R.string.cancel,null)
   .setPositiveButton(R.string.podcast_rss_add,(dialog,which)->addPodcastRssSource()).show();
 }

 private void addPodcastRssSource(){
  FolderSourceView form=new FolderSourceView(this);
  EditText address=form.field(getString(R.string.podcast_rss_link),android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.podcast_rss_add).setView(form)
   .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,null).create();
  dialog.show();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view->{
   String link=address.getText().toString();
   view.setEnabled(false);
   localWorker.execute(()->{
    try{
     LocalMedia feed=RssPodcasts.load(link).folder();
     runOnUiThread(()->{
      if(isDestroyed()||!dialog.isShowing())return;
      view.setEnabled(true);
      if(!changeLibrary(()->{
       var sources=library.mediaSources.computeIfAbsent("Podcast",key->new ArrayList<>());
       sources.removeIf(source->source.uri.equals(feed.uri));
       sources.add(feed);
      }))return;
      dialog.dismiss();
      openDestination("Podcast",false);
     });
    }catch(Exception unavailable){
     runOnUiThread(()->{
      if(isDestroyed()||!dialog.isShowing())return;
      view.setEnabled(true);
      address.setError(getString(R.string.podcast_rss_error));
     });
    }
   });
  });
 }
 private void showPodcastInternetSources(){
  showSourceAddresses(R.string.podcast_source,new String[]{library.podcastApiUrl,library.archiveApiUrl},
   values->{
    if(!changeLibrary(()->{library.podcastApiUrl=values[0];library.archiveApiUrl=values[1];}))return false;
    PodcastFolderCovers.invalidate(this);
    return true;
   },null);
 }
 private void showRadioSource(){
  showSourceAddresses(R.string.radio_source,new String[]{library.radioApiUrl},values->{
   if(!changeLibrary(()->library.radioApiUrl=values[0]))return false;
   radioPanel.sourceChanged();
   return true;
  },null);
 }
 private void showSourceAddresses(int title,String[] values,java.util.function.Predicate<String[]> save,Runnable cloud){
  FolderSourceView form=new FolderSourceView(this);
  EditText[] fields=new EditText[values.length];
  for(int i=0;i<values.length;i++){
   EditText address=form.field(getString(R.string.numbered_source,i+1),
    android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
   address.setText(values[i]);
   fields[i]=address;
  }
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(form)
   .setNegativeButton(android.R.string.cancel,null)
   .setPositiveButton(R.string.save,null).create();
  if(cloud!=null)form.button(form.content,R.string.choose_cloud_sources,()->{dialog.dismiss();cloud.run();});
  dialog.setOnShowListener(shown->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view->{
   String[] addresses=new String[fields.length];
   for(int i=0;i<fields.length;i++){
    try{addresses[i]=DrLydCatalog.endpoint(fields[i].getText().toString()).toString();}
    catch(IllegalArgumentException invalid){fields[i].setError(getString(R.string.podcast_api_invalid));fields[i].requestFocus();return;}
   }
   if(save.test(addresses))dialog.dismiss();
  }));
  dialog.show();
 }
 private void showSources(Playlist.Kind kind,boolean xtream) {
  if(loading||updatingAll) {UiText.toast(this,R.string.wait_loading,Toast.LENGTH_SHORT).show();return;}
  List<Library.Source> sources=new ArrayList<>(library.sources);
  FolderSourceView view=new FolderSourceView(this);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(xtream?R.string.source_xtream:R.string.source_m3u).setView(view)
   .setNegativeButton(android.R.string.cancel,null).create();
  view.button(view.content,xtream?R.string.xtream_login:R.string.add_m3u,()->{dialog.dismiss();showSourceEditor(null,xtream,kind);});
  for(Library.Source source:sources){
   if(source.xtream!=xtream||!source.includes(kind))continue;
   view.section(source.name);
   LinearLayout actions=view.actions();
   view.button(actions,R.string.edit_source_button,()->{dialog.dismiss();showSourceEditor(source,source.xtream,kind);});
   view.button(actions,R.string.delete,()->new AlertDialog.Builder(this)
    .setTitle(R.string.remove_source).setMessage(getString(R.string.remove_source_note,source.name))
    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.remove_source,(confirmation,selected)->{
     if(changeLibrary(()->{
      int remaining=source.sections&~Library.Source.section(kind);
      if(remaining==0)library.removeSource(source.id);
      else library.addSource(source.withSections(remaining));
     })){
      if(library.findSource(source.id)==null){sourceCatalogs.remove(source.id);cachedSourceConfigs.remove(source.id);}rebuildStreamingCatalog();
      dialog.dismiss();rebuildGroups();showSources(kind,xtream);
     }
    }).show());
  }
  dialog.show();
 }
 private void showSourceEditor(Library.Source existing,boolean xtream,Playlist.Kind kind) {
  FolderSourceView form=new FolderSourceView(this);
  EditText name=form.field(getString(R.string.source_name),android.text.InputType.TYPE_CLASS_TEXT);
  EditText address=form.field(getString(xtream?R.string.xtream_server:R.string.playlist_hint),android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
  EditText username=xtream?form.field(getString(R.string.xtream_user),android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS):null;
  EditText password=xtream?form.field(getString(R.string.xtream_password),android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD):null;
  if(existing!=null) {name.setText(existing.name);address.setText(existing.server);if(username!=null) username.setText(existing.username);if(password!=null) password.setText(existing.password);}
  if(password!=null) password.setSaveEnabled(false);
  List<Library.Guide> choices=new ArrayList<>(library.guides);List<String> labels=new ArrayList<>();labels.add(getString(R.string.no_epg));for(Library.Guide guide:choices) labels.add(guide.name);
  Spinner epg=dropdown();ArrayAdapter<String> epgChoices=new UiArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);epgChoices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);epg.setAdapter(epgChoices);if(kind==Playlist.Kind.TV){form.caption(getString(R.string.select_epg),epg);form.content.addView(epg,new LinearLayout.LayoutParams(-1,dp(48)));}
  if(existing!=null) for(int i=0;i<choices.size();i++) if(choices.get(i).id.equals(existing.epgId)) epg.setSelection(i+1);
  epg.setVisibility(kind==Playlist.Kind.TV?View.VISIBLE:View.GONE);
  CheckBox film=kind==Playlist.Kind.TV?form.checkbox(form.content,getString(R.string.source_also_films),
   existing!=null&&existing.includes(Playlist.Kind.FILM),null):null;
  CheckBox series=kind==Playlist.Kind.TV?form.checkbox(form.content,getString(R.string.source_also_series),
   existing!=null&&existing.includes(Playlist.Kind.SERIES),null):null;
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(existing!=null?R.string.edit_source:xtream?R.string.xtream_login:R.string.add_m3u).setView(form).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.save_source,null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   try {
    Library.Source source=xtream?Library.Source.xtream(name.getText().toString(),address.getText().toString(),username.getText().toString(),password.getText().toString()):Library.Source.m3u(name.getText().toString(),address.getText().toString());
    String epgId=epg.getSelectedItemPosition()>0?choices.get(epg.getSelectedItemPosition()-1).id:"";
    if(kind!=Playlist.Kind.TV&&existing!=null)epgId=existing.epgId;
    int scope=existing==null||kind==Playlist.Kind.TV?Library.Source.section(kind):existing.sections;
    if(film!=null&&film.isChecked())scope|=Library.Source.section(Playlist.Kind.FILM);
    if(series!=null&&series.isChecked())scope|=Library.Source.section(Playlist.Kind.SERIES);
    source=source.withEpg(epgId).withSections(scope);
    if(existing!=null) {
     Library.Source edited=new Library.Source(existing.id,source.name,source.server,source.username,source.password,source.xtream,epgId,scope);
     if(!changeLibrary(()->library.addSource(edited))) return;
     source=edited;if(activeSource!=null && activeSource.id.equals(edited.id)) activeSource=edited;
    }
    dialog.dismiss();loadSource(source);
   } catch(IllegalArgumentException e) {address.setError(getString(xtream?R.string.xtream_invalid:R.string.invalid_url));}
  }));dialog.show();
 }
 private String currentTvProgramme(Playlist.Channel parkedChannel){
  Playlist.Channel channel=parkedChannel!=null?parkedChannel:
   CastPlayback.hasMedia(this)?CastPlayback.playingChannel():selected;
  if(channel==null||channel.kind!=Playlist.Kind.TV)return "";
  Library.Entry entry=parkedChannel==null?tvAnchor:null;
  if(entry==null){
   for(Library.Entry favorite:library.favorites){
    if(favorite.channel.kind==Playlist.Kind.TV&&favorite.channel.url.equals(channel.url)){
     entry=favorite;
     break;
    }
   }
  }
  if(entry==null)entry=combinedCatalog.television(channel.url);
  if(entry==null)return "";
  Library.Source source=library.findSource(entry.sourceId);
  EpgData guide=source==null?null:epgData.get(source.epgId);
  EpgData.Programme current=guide==null?null:guide.current(entry.channel,System.currentTimeMillis());
  return current==null?"":current.title.trim();
 }
 private String programmeTitle(Library.Entry entry,long now) {
  Library.Source source=library.findSource(entry.sourceId);
  if(entry.channel.kind!=Playlist.Kind.TV || source==null || library.findGuide(source.epgId)==null) return "";
  EpgData guide=epgData.get(source.epgId);EpgData.Programme programme=guide==null?null:guide.current(entry.channel,now);
  if(programme==null||programme.title.trim().isEmpty()){
   if(!updatingAll&&favoriteHubMode&&favoriteHub!=null&&favoriteHub.tvListIndex()>=0&&library.isFavorite(entry)&&guideRecovery.request(source.epgId,android.os.SystemClock.elapsedRealtime(),epgPending.contains(source.epgId))){String id=source.epgId;list.post(()->{if(isDestroyed()||isFinishing()||updatingAll)return;Library.Guide assigned=library.findGuide(id);if(assigned!=null)refreshGuide(assigned,true,true);});}
   return getString(epgPending.contains(source.epgId)?R.string.epg_loading:R.string.epg_no_programme);
  }
  return programme.title;
 }
 private void loadAssignedGuides(boolean force) {
  if(epgRepository==null || updatingAll) return;
  Set<String> ids=new LinkedHashSet<>();for(Library.Source source:library.sources) if(!source.epgId.isEmpty()) ids.add(source.epgId);
  for(String id:ids) {Library.Guide guide=library.findGuide(id);if(guide!=null) refreshGuide(guide,force);}
 }
 private void refreshGuide(Library.Guide guide,boolean force){refreshGuide(guide,force,false);}
 private void refreshGuide(Library.Guide guide,boolean force,boolean quiet) {
  long now=System.currentTimeMillis();Long attempted=epgAttempted.get(guide.id);
  if(epgPending.contains(guide.id)||(!force && attempted!=null && now-attempted<5*60*1000L)) return;
  epgPending.add(guide.id);epgAttempted.put(guide.id,now);
  epgWorker.execute(()->{
   EpgData cached=epgRepository.cached(guide);
   if(cached!=null) runOnUiThread(()->acceptGuide(guide,cached));
   try {if(force) {EpgData fetched=epgRepository.fetch(guide,System.currentTimeMillis());runOnUiThread(()->acceptGuide(guide,fetched));}}
   catch(Exception ignored) {if(force&&!quiet) runOnUiThread(()->{if(!isDestroyed()) UiText.toast(this,getString(R.string.epg_fetch_failed,guide.name),Toast.LENGTH_LONG).show();});}
   finally {runOnUiThread(()->{if(!isDestroyed()) {epgPending.remove(guide.id);adapter.notifyDataSetChanged();if(favoriteHub!=null)favoriteHub.programmeChanged();Library.Guide current=library.findGuide(guide.id);if(current!=null && !current.url.equals(guide.url)) {epgAttempted.remove(guide.id);refreshGuide(current,true);}}});}
  });
 }
 private void acceptGuide(Library.Guide guide,EpgData data) {
  if(isDestroyed()) return;Library.Guide current=library.findGuide(guide.id);
  if(current!=null && current.url.equals(guide.url)) {epgData.put(guide.id,data);playbackPanel.refresh();adapter.notifyDataSetChanged();if(favoriteHub!=null)favoriteHub.programmeChanged();}
 }
 private void showGuides() {
  if(loading||updatingAll) {UiText.toast(this,R.string.wait_loading,Toast.LENGTH_SHORT).show();return;}
  List<Library.Guide> guides=new ArrayList<>(library.guides);
  new AlertDialog.Builder(this).setTitle(R.string.tv_guide_sources).setAdapter(new UiArrayAdapter<>(this,android.R.layout.simple_list_item_1,guides),(dialog,position)->showGuideEditor(guides.get(position)))
   .setPositiveButton(R.string.add_epg,(dialog,which)->showGuideEditor(null)).setNegativeButton(android.R.string.cancel,null).show();
 }
 private void showGuideEditor(Library.Guide existing) {
  FolderSourceView form=new FolderSourceView(this);
  EditText name=form.field(getString(R.string.epg_name),android.text.InputType.TYPE_CLASS_TEXT);
  EditText url=form.field(getString(R.string.epg_url),android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
  if(existing!=null) {name.setText(existing.name);url.setText(existing.url);}
  AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(existing==null?R.string.add_epg:R.string.edit_epg).setView(form).setPositiveButton(R.string.save,null).setNegativeButton(android.R.string.cancel,null);
  if(existing!=null) builder.setNeutralButton(R.string.delete,(dialog,which)->{
   new AlertDialog.Builder(this).setTitle(R.string.delete_epg).setMessage(R.string.delete_epg_note).setNegativeButton(R.string.no,null).setPositiveButton(R.string.yes,(d,w)->{
    if(changeLibrary(()->library.removeGuide(existing.id))) {epgData.remove(existing.id);epgRepository.remove(existing);adapter.notifyDataSetChanged();if(favoriteHub!=null)favoriteHub.programmeChanged();}
   }).show();
  });
  AlertDialog dialog=builder.create();dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view->{
   try {
    Library.Guide created=Library.Guide.create(name.getText().toString(),url.getText().toString());
    Library.Guide guide=existing==null?created:new Library.Guide(existing.id,created.name,created.url);
    if(changeLibrary(()->library.putGuide(guide))) {epgData.remove(guide.id);epgAttempted.remove(guide.id);dialog.dismiss();refreshGuide(guide,true);}
   } catch(IllegalArgumentException e) {url.setError(getString(R.string.epg_invalid));}
  }));dialog.show();
 }
 private void confirmReset() {
  new AlertDialog.Builder(this).setTitle(R.string.reset_app).setMessage(R.string.reset_app_note).setNegativeButton(R.string.no,null).setPositiveButton(R.string.yes,(dialog,which)->{
   stopService(new android.content.Intent(this,RadioPlaybackService.class));
   if(player!=null) player.stop();
   if(cast!=null) cast.getSessionManager().endCurrentSession(true);
   android.app.ActivityManager manager=(android.app.ActivityManager)getSystemService(android.content.Context.ACTIVITY_SERVICE);
   if(manager==null || !manager.clearApplicationUserData()) UiText.toast(this,R.string.reset_failed,Toast.LENGTH_LONG).show();
  }).show();
 }
 private static final int UPDATE_GREEN=0xFF81C784,UPDATE_RED=0xFFEF7777;
 record SourceUpdate(String name,boolean success){}
 CharSequence updateSummary(List<SourceUpdate> results,boolean saved){
  android.text.SpannableStringBuilder summary=new android.text.SpannableStringBuilder();
  boolean allUpdated=saved&&results.stream().allMatch(SourceUpdate::success);
  if(allUpdated){
   appendUpdateText(summary,getString(R.string.all_sources_updated),UPDATE_GREEN);
   return summary;
  }
  for(SourceUpdate result:results){
   if(summary.length()>0)summary.append("\n");
   String line=getString(result.success?R.string.update_source_ok:R.string.update_source_failed,result.name);
   if(result.success)summary.append(line);
   else appendUpdateText(summary,line,UPDATE_RED);
  }
  if(!saved){
   if(summary.length()>0)summary.append("\n\n");
   appendUpdateText(summary,getString(R.string.storage_failed),UPDATE_RED);
  }
  return summary;
 }
 private static void appendUpdateText(android.text.SpannableStringBuilder summary,String text,int color){
  int start=summary.length();
  summary.append(text);
  summary.setSpan(new android.text.style.ForegroundColorSpan(color),start,summary.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
 }
 record SourceCheck(String name,java.util.concurrent.Callable<?> refresh){}
 List<SourceCheck> sourceChecks(Library settings,java.util.concurrent.Future<Boolean> radioRefresh){
  List<SourceCheck> checks=new ArrayList<>();
  String drAddress=settings.podcastApiUrl,archiveAddress=settings.archiveApiUrl;
  String musicAddress=settings.openSpotApiUrl,musicProxy=settings.openSpotProxyUrl;
  checks.add(new SourceCheck(getString(R.string.radio_source),()->{
   if(!radioRefresh.get())throw new java.io.IOException("Radio source incomplete");
   return null;
  }));
  checks.add(new SourceCheck(getString(R.string.podcast_source)+" 1",
   ()->new DrLydCatalog(DrLydCatalog.client(),drAddress).refreshSeries()));
  checks.add(new SourceCheck(getString(R.string.podcast_source)+" 2",
   ()->new ArchiveAudio(ArchiveAudio.client(),archiveAddress).search("",1)));
  checks.add(new SourceCheck(getString(R.string.music_source_label),()->{
   OpenSpotSaavnApi.Page page=new OpenSpotSaavnApi(musicAddress,musicProxy).searchMusic("musik",0);
   SaavnMusic.remember(this,page.songs);
   return page;
  }));
  PcloudAccount cloud=settings.pcloud;
  Map<String,LocalMedia> linked=new LinkedHashMap<>();
  for(LocalMedia entry:settings.localFiles)linked.putIfAbsent(entry.uri,entry);
  for(LocalMedia folder:settings.pcloudFolders)linked.putIfAbsent(folder.uri,folder);
  for(List<LocalMedia> entries:settings.mediaSources.values())
   for(LocalMedia entry:entries)linked.putIfAbsent(entry.uri,entry);
  if(cloud!=null&&settings.pcloudFolders.isEmpty()){
   checks.add(new SourceCheck(getString(R.string.cloud_source),()->{
    WebDavClient client=new WebDavClient(cloud);
    try{return client.list(okhttp3.HttpUrl.get(cloud.server));}
    finally{client.cancel();}
   }));
  }
  for(LocalMedia entry:linked.values()){
   int provider=RssPodcasts.collection(entry.uri)?R.string.podcast_rss_sources:PcloudDocument.is(entry.uri)?R.string.pcloud:R.string.local_files;
   checks.add(new SourceCheck(getString(provider)+" · "+entry.displayName(),()->{
    refreshLinkedSource(entry,cloud);
    return null;
   }));
  }
  return checks;
 }
 private void refreshLinkedSource(LocalMedia entry,PcloudAccount account)throws java.io.IOException{
  if(RssPodcasts.collection(entry.uri)){
   try{RssPodcasts.load(RssPodcasts.feedUrl(entry.uri));}
   catch(Exception failure){throw new java.io.IOException("RSS-feed unavailable",failure);}
  }else if(PcloudDocument.is(entry.uri)){
   if(!LocalMediaPage.cloudAvailable(account,entry))throw new java.io.IOException("Cloud source unavailable");
   WebDavClient cloud=new WebDavClient(account);
   try{
    okhttp3.HttpUrl url=PcloudDocument.url(account,entry.uri);
    if(entry.folder)cloud.list(url);
    else try(java.io.InputStream stream=cloud.open(url,0)){}
   }finally{cloud.cancel();}
  }else if(entry.folder)LocalMedia.children(this,entry);
  else try(android.database.Cursor cursor=getContentResolver().query(android.net.Uri.parse(entry.uri),
    new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
   if(cursor==null||!cursor.moveToFirst())throw new java.io.IOException("File unavailable");
  }
 }
 private void confirmUpdateAll(){
  if(loading||updatingAll){UiText.toast(this,R.string.wait_loading,Toast.LENGTH_SHORT).show();return;}
  new AlertDialog.Builder(this).setTitle(R.string.update_all)
   .setMessage(R.string.confirm_update_all)
   .setNegativeButton(android.R.string.cancel,null)
   .setPositiveButton(R.string.update_all,(dialog,which)->updateAll()).show();
 }
 private void updateAll() {
  if(loading||updatingAll) {UiText.toast(this,R.string.wait_loading,Toast.LENGTH_SHORT).show();return;}
  cancelCatalogRestore();updatingAll=true;
  List<Library.Source> sources=new ArrayList<>(library.sources);
  List<Library.Guide> guides=new ArrayList<>(library.guides);
  List<SourceCheck> checks=sourceChecks(library,radioPanel.refreshStations());
  int total=sources.size()+guides.size()+checks.size();
  TextView progress=text(getString(R.string.updating_all),14,Color.LTGRAY);progress.setPadding(dp(24),dp(16),dp(24),dp(16));
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.update_all).setView(progress).setCancelable(false).create();
  dialog.show();
  worker.execute(()->{
   Map<String,Catalog> catalogs=new LinkedHashMap<>();
   Map<String,EpgData> schedules=new LinkedHashMap<>();
   List<SourceUpdate> results=new ArrayList<>();
   int completed=0;
   CatalogStore cache=new CatalogStore(this);
   for(Library.Source source:sources) {
    updateSourceProgress(progress,++completed,total,source.name);
    try {
     Catalog fetched=source.xtream?new XtreamClient(source.server,source.username,source.password).load():
      new Catalog(new PlaylistLoader().load(source.server));
     if(!cache.save(source,fetched))throw new java.io.IOException("Catalog could not be saved");
     catalogs.put(source.id,fetched);
     results.add(new SourceUpdate(source.name,true));
    }catch(Exception error){results.add(new SourceUpdate(source.name,false));}
   }
   for(Library.Guide guide:guides) {
    updateSourceProgress(progress,++completed,total,guide.name);
    try {
     schedules.put(guide.id,epgRepository.fetch(guide,System.currentTimeMillis()));
     results.add(new SourceUpdate(guide.name,true));
    }catch(Exception error){results.add(new SourceUpdate(guide.name,false));}
   }
   for(SourceCheck check:checks){
    updateSourceProgress(progress,++completed,total,check.name);
    try{check.refresh.call();results.add(new SourceUpdate(check.name,true));}
    catch(Exception error){results.add(new SourceUpdate(check.name,false));}
   }
   runOnUiThread(()->{
    updatingAll=false;if(isDestroyed())return;dialog.dismiss();
    boolean saved=changeLibrary(()->{for(Map.Entry<String,Catalog> entry:catalogs.entrySet())library.refreshFavorites(entry.getKey(),entry.getValue().items);});
    for(Library.Source source:sources)if(catalogs.containsKey(source.id)){
     sourceCatalogs.put(source.id,catalogs.get(source.id));
     cachedSourceConfigs.put(source.id,source);
    }
    localPanel.invalidateSources();
    pcloudPanel.invalidateSources();
    rebuildStreamingCatalog();
    epgData.putAll(schedules);playbackPanel.refresh();if(favoriteHub!=null)favoriteHub.programmeChanged();for(String id:schedules.keySet())epgAttempted.put(id,System.currentTimeMillis());rebuildGroups();
    if(localMode)localPanel.reload();
    if(pcloudMode)pcloudPanel.refresh();
    new AlertDialog.Builder(this).setTitle(R.string.update_all).setMessage(updateSummary(results,saved)).setPositiveButton(android.R.string.ok,null).show();
   });
  });
 }
 private void updateSourceProgress(TextView progress,int step,int total,String name){
  runOnUiThread(()->{if(!isDestroyed())progress.setText(getString(R.string.update_progress,step,total,name));});
 }
 private void busy(boolean value) {loading=value;list.setEnabled(!value);}
 private void cancelCatalogRestore(){catalogRestoreGeneration++;if(catalogRestoreTask!=null)catalogRestoreTask.cancel(true);}
 private void restoreCatalogs(){
  List<Library.Source> sources=new ArrayList<>(library.sources);
  int restoreGeneration=++catalogRestoreGeneration;
  catalogRestoreTask=catalogReader.submit(()->{
   Map<Library.Source,Catalog> saved=new LinkedHashMap<>();
   CatalogStore cache=new CatalogStore(this);
   for(Library.Source source:sources){
    if(Thread.currentThread().isInterrupted())return;
    Catalog data=cache.load(source);
    if(data!=null)saved.put(source,data);
   }
   runOnUiThread(()->applyRestoredCatalogs(restoreGeneration,saved));
  });
 }
 private void applyRestoredCatalogs(int restoreGeneration,Map<Library.Source,Catalog> saved){
  if(isDestroyed()||applyingSettings||restoreGeneration!=catalogRestoreGeneration)return;
  for(Map.Entry<Library.Source,Catalog> entry:saved.entrySet()){
   Library.Source current=library.findSource(entry.getKey().id);
   if(current!=null&&CombinedCatalog.sameConnection(current,entry.getKey())&&!sourceCatalogs.containsKey(current.id)){
    sourceCatalogs.put(current.id,entry.getValue());
    cachedSourceConfigs.put(current.id,current);
   }
  }
  rebuildStreamingCatalog();
  if(!favoriteHubMode)chooseFirstKind();
  rebuildGroups();
 }
 private long nextAutomaticCatalogCheck;
 private void refreshStaleCatalogs(){
  if(library==null||loading||updatingAll||applyingSettings||library.sources.isEmpty())return;
  long now=System.currentTimeMillis();
  if(now<nextAutomaticCatalogCheck)return;
  nextAutomaticCatalogCheck=now+java.util.concurrent.TimeUnit.HOURS.toMillis(1);
  List<Library.Source> sources=new ArrayList<>(library.sources);
  worker.execute(()->{
   CatalogStore cache=new CatalogStore(this);
   Map<Library.Source,Catalog> refreshed=new LinkedHashMap<>();
   for(Library.Source source:sources){
    if(Thread.currentThread().isInterrupted())return;
    if(cache.age(source,now)<java.util.concurrent.TimeUnit.HOURS.toMillis(24))continue;
    try{
     Catalog catalog=source.xtream?new XtreamClient(source.server,source.username,source.password).load():new Catalog(new PlaylistLoader().load(source.server));
     if(cache.save(source,catalog))refreshed.put(source,catalog);
    }catch(Exception unavailable){}
   }
   if(refreshed.isEmpty())return;
   runOnUiThread(()->{
    if(isDestroyed()||loading||updatingAll||applyingSettings)return;
    for(Map.Entry<Library.Source,Catalog> entry:refreshed.entrySet()){
     Library.Source source=entry.getKey();
     if(!CombinedCatalog.sameConnection(source,library.findSource(source.id)))continue;
     sourceCatalogs.put(source.id,entry.getValue());
     cachedSourceConfigs.put(source.id,source);
     changeLibrary(()->library.refreshFavorites(source.id,entry.getValue().items));
    }
    rebuildStreamingCatalog();
    rebuildGroups();
   });
  });
 }
 private void rebuildStreamingCatalog(){
  Set<String> keep=new HashSet<>();for(Library.Source source:library.sources){keep.add(source.id);if(!CombinedCatalog.sameConnection(source,cachedSourceConfigs.get(source.id)))sourceCatalogs.remove(source.id);}
  sourceCatalogs.keySet().retainAll(keep);cachedSourceConfigs.keySet().retainAll(keep);combinedCatalog=new CombinedCatalog(library.sources,sourceCatalogs);catalog=combinedCatalog.catalog;activeSource=null;
  seriesIndex.configure(combinedCatalog,library.sources);
  if(destination.equals("Serier")&&!destinationFavorites.favoritesSelected())seriesIndex.warmUp();
  if(localMode&&LocalMediaPage.streamingKind(destination)!=null)localPanel.refreshStreamingResults();
 }
 private AlertDialog sourceLoadingDialog;
 private void loadSource(Library.Source source) {
  if(loading||updatingAll)return;
  cancelCatalogRestore();
  busy(true);
  sourceLoadingDialog=new AlertDialog.Builder(this).setMessage(R.string.loading_catalog).setCancelable(false).show();
  List<Library.Source> requested=new ArrayList<>(library.sources);int replace=-1;for(int i=0;i<requested.size();i++)if(requested.get(i).id.equals(source.id)||CombinedCatalog.sameConnection(requested.get(i),source)){replace=i;break;}if(replace<0)requested.add(source);else requested.set(replace,source);
  worker.execute(()->{
   Map<Library.Source,Catalog> loaded=new LinkedHashMap<>();List<String> failures=new ArrayList<>();Exception firstError=null;List<java.util.concurrent.Future<Catalog>> tasks=new ArrayList<>();
   for(Library.Source item:requested)tasks.add(streamingWorker.submit(()->{Catalog fetched=item.xtream?new XtreamClient(item.server,item.username,item.password).load():new Catalog(new PlaylistLoader().load(item.server));new CatalogStore(this).save(item,fetched);return fetched;}));
   for(int i=0;i<requested.size();i++)try{loaded.put(requested.get(i),tasks.get(i).get());}catch(Exception failure){failures.add(requested.get(i).name);Throwable cause=failure instanceof java.util.concurrent.ExecutionException?failure.getCause():failure;if(firstError==null)firstError=cause instanceof Exception?(Exception)cause:new java.io.IOException("Source failed");if(failure instanceof InterruptedException){Thread.currentThread().interrupt();break;}}
   Exception error=firstError;runOnUiThread(()->{
    dismissSourceLoading();
    if(isDestroyed()||applyingSettings)return;
    if(!loaded.isEmpty())changeLibrary(()->{for(Map.Entry<Library.Source,Catalog> entry:loaded.entrySet()){Library.Source saved=library.addSource(entry.getKey());sourceCatalogs.put(saved.id,entry.getValue());cachedSourceConfigs.put(saved.id,saved);if(!saved.id.equals(entry.getKey().id)){Catalog snapshot=entry.getValue();worker.execute(()->new CatalogStore(this).save(saved,snapshot));}library.refreshFavorites(saved.id,entry.getValue().items);}});
    rebuildStreamingCatalog();busy(false);if(!favoritesMode&&catalog.filter(currentKind,null,"").isEmpty()&&!catalog.items.isEmpty())chooseFirstKind();rebuildGroups();loadAssignedGuides(false);
    if(error!=null){if(catalog.items.isEmpty())UiText.toast(this,sourceErrorMessage(error),Toast.LENGTH_LONG).show();else UiText.toast(this,getString(R.string.update_failed_names,android.text.TextUtils.join(", ",failures)),Toast.LENGTH_LONG).show();}
   });
  });
 }
 private void dismissSourceLoading(){
  if(sourceLoadingDialog!=null){sourceLoadingDialog.dismiss();sourceLoadingDialog=null;}
 }
 private String sourceErrorMessage(Exception e) {
  String message;
  if(e instanceof PlaylistLoader.Failure) {
   int code=((PlaylistLoader.Failure)e).status;
   message=code==401||code==403?getString(R.string.auth_failed):code>0?getString(R.string.http_failed,code):code==-1?getString(R.string.list_too_large):getString(R.string.no_channels);
  } else if(e instanceof javax.net.ssl.SSLException) message=getString(R.string.tls_failed);
  else if(e instanceof java.io.InterruptedIOException) message=getString(R.string.timeout);
  else message=getString(R.string.network_failed);
  return message;
 }
 private record VideoContinuation(Playlist.Kind kind,List<FavoriteLists.Item> queue,int position){}
 private VideoContinuation videoContinuation;
 private boolean continuingVideoQueue;
 private static String videoUri(FavoriteLists.Item item){return item.file!=null?item.file.uri:item.stream.channel.url;}

 private void playListedVideo(Playlist.Kind kind,FavoriteLists.Item item,List<FavoriteLists.Item> displayed,boolean recent){
  if(recordingBlocked())return;
  List<FavoriteLists.Item> queue=recent?RecentPlayback.videoQueue(this,kind,item):displayed;
  if(!recent||PlaybackListOrigin.location(videoUri(item))==null)rememberItemList(item,queue);
  long position=item.file!=null?PlaybackHistory.resume(this,item.file):savedVideoPosition(item.stream.channel);
  PlaybackStartChoice.show(this,item.name(),position,start->playVideoQueueItem(kind,item,queue,start));
 }
 private void playVideoQueueItem(Playlist.Kind kind,FavoriteLists.Item item,List<FavoriteLists.Item> queue,long position){
  RecentPlayback.rememberVideo(this,kind,item);
  RecentPlayback.rememberVideoQueue(this,kind,item,queue);
  if(item.stream!=null){
   if(kind==Playlist.Kind.TV&&favoriteHubMode&&favoriteHub.tvListIndex()==0&&!favoriteHub.isHome()){
    tvAnchor=item.stream;tvBackupIndex=0;tvActiveUrl=item.stream.channel.url;
    play(item.stream.channel,position);
   }else if(position>=0){
    tvAnchor=null;tvBackupIndex=0;tvActiveUrl=null;
    play(item.stream.channel,position);
   }else open(item.stream);
  }else{
   List<LocalMedia> files=new ArrayList<>();
   boolean nativeQueue=queue.stream().allMatch(candidate->candidate.file!=null);
   if(nativeQueue){
    for(FavoriteLists.Item candidate:queue)if(candidate.file!=null)files.add(candidate.file);
   }else files.add(item.file);
   playLocal(item.file,Math.max(0,position),files);
   if(nativeQueue)return;
  }
  for(int i=0;i<queue.size();i++){
   if(videoUri(queue.get(i)).equals(videoUri(item))){
    videoContinuation=new VideoContinuation(kind,queue,i);
    break;
   }
  }
 }
 private void advanceVideoQueue(String ended){
  VideoContinuation current=videoContinuation;
  if(current==null||!videoUri(current.queue.get(current.position)).equals(ended))return;
  videoContinuation=null;
  int next=current.position+1;
  if(next<current.queue.size())playbackPanel.post(()->{
   if(videoContinuation!=null||selected==null||!selected.url.equals(ended))return;
   if(backgroundPlayback&&!videoAudioOnly&&!videoInPictureInPicture()&&connectedCast()==null)return;
   continuingVideoQueue=true;
   try{playVideoQueueItem(current.kind,current.queue.get(next),current.queue,0);}
   finally{continuingVideoQueue=false;}
  });
 }
 private void open(Library.Entry entry) {
  if(recordingBlocked())return;
  tvAnchor=null;tvBackupIndex=0;tvActiveUrl=null;
  if(entry.channel.seriesId==null){
   RecentPlayback.rememberVideo(this,entry.channel.kind,FavoriteLists.of(entry));
   PlaybackStartChoice.show(this,entry.channel.name,savedVideoPosition(entry.channel),position->play(entry.channel,position));
   localPanel.refreshStreamingResults();
   return;
  }
  openDestination("Serier",favoritesMode);
  localPanel.browseSeries(entry);
 }
 private final class ChannelAdapter extends BaseAdapter {
  public int getCount() {return visible.size();}
  public Library.Entry getItem(int position) {return visible.get(position);}
  public long getItemId(int position) {return position;}
  public View getView(int position,View recycled,ViewGroup parent) {
   Row row;
   if(recycled==null) {
    LinearLayout layout=new LinearLayout(MainActivity.this);layout.setGravity(Gravity.CENTER_VERTICAL);MediaListStyle.playableRow(layout);
    row=new Row();row.logo=new ImageView(MainActivity.this);row.logo.setScaleType(ImageView.ScaleType.FIT_CENTER);layout.addView(row.logo,new LinearLayout.LayoutParams(dp(48),dp(48)));
    LinearLayout labels=column();labels.setPadding(MediaListStyle.iconGap(labels),0,dp(4),0);row.name=text("",16,Color.WHITE);row.name.setMaxLines(2);labels.addView(row.name);row.group=text("",12,Color.LTGRAY);row.group.setMaxLines(1);labels.addView(row.group);layout.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
    row.sourceIcon=SearchSourceIcon.addTo(layout);row.indicator=NowPlayingIndicator.addTo(layout);layout.setTag(row);recycled=ProgressRows.wrap(layout,"",false);
   } else row=(Row)recycled.getTag();
   Library.Entry entry=getItem(position);Playlist.Channel channel=entry.channel;row.name.setText(favoritesMode?FavoriteLists.name(library,channel.kind==Playlist.Kind.TV?"TV 1":channel.kind==Playlist.Kind.FILM?"Film":"Serier",FavoriteLists.of(entry),channel.name):channel.name);
   Library.Source source=library.findSource(entry.sourceId);
   if(favoritesMode) {
    String programme=programmeTitle(entry,System.currentTimeMillis());row.group.setText(programme);row.group.setMaxLines(Integer.MAX_VALUE);row.group.setEllipsize(null);row.group.setTextColor(Color.rgb(170,170,170));row.group.setVisibility(programme.isEmpty()?View.GONE:View.VISIBLE);
   } else {row.group.setMaxLines(1);row.group.setText(channel.group);row.group.setVisibility(View.VISIBLE);}
   row.logo.setContentDescription(getString(R.string.logo_for,channel.name));
   String bundled=localLogos.find(channel.name);
   Object logoModel=channel.seriesId!=null?null:bundled==null?LogoRequests.model(channel.logoUrl,source==null?null:source.server):bundled;
   int fallback=MediaFallback.streamIcon(channel);
   Glide.with(MainActivity.this).load(logoModel).signature(com.bumptech.glide.signature.ApplicationVersionSignature.obtain(MainActivity.this)).placeholder(fallback).error(fallback).override(dp(96),dp(96)).fitCenter().into(row.logo);
   recycled.setAlpha(list.isPicked(position)?0.6f:1f);
   boolean playing=isChannelPlaying(channel);NowPlayingIndicator.show(row.indicator,playing);row.name.setTypeface(null,playing?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);row.group.setTypeface(null,playing?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);

   SearchSourceIcon.bind(row.sourceIcon,!favoritesMode&&SearchQuery.ready(search.getText())?SearchSourceIcon.INTERNET:null);
   ProgressRows.bind(recycled,channel.url,channel.kind!=Playlist.Kind.TV&&channel.seriesId==null);return recycled;
  }
 }
 private boolean isFilePlaying(LocalMedia file){return LocalAudioService.playing(file.uri)||RadioPlaybackService.playingFile(file.uri)||CastPlayback.playingLocal(this,file.uri)||localPlayerAttached&&selected!=null&&selected.url.equals(file.uri)&&player!=null&&player.isPlaying();}
 private boolean isChannelPlaying(Playlist.Channel channel) {
  if(selected==null || !(tvAnchor!=null?tvAnchor.channel.url:selected.url).equals(channel.url)) return false;
  CastSession session=connectedCast();return session!=null && session.getRemoteMediaClient()!=null?(session.getRemoteMediaClient().isPlaying()||session.getRemoteMediaClient().isBuffering()):player!=null && player.isPlaying();
 }
 private static final class Row {ImageView logo,sourceIcon;TextView name,group;View indicator;}
 boolean externalPlaybackAvailable(){return selected!=null&&(player==null||player.getPlaybackState()!=Player.STATE_ENDED)||ExternalPlaybackActivity.available(this);}
 void refreshExternalOutputSpacing(){updateHeaderOutputs();}
 void openExternalPlayback(){if(recordingBlocked())return;if(selected!=null&&!localPlayerAttached)ExternalPlaybackActivity.openVideo(this,selected,player);else ExternalPlaybackActivity.open(this);}
 private boolean recordingTouchBlocked;
 @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
  if(event.getActionMasked()==android.view.MotionEvent.ACTION_DOWN){recordingTouchBlocked=false;if(TvRecordingService.active()&&playbackPanel!=null){int[] location=new int[2];playbackPanel.getLocationOnScreen(location);android.graphics.Rect bounds=new android.graphics.Rect(location[0],location[1],location[0]+playbackPanel.getWidth(),location[1]+playbackPanel.getHeight());if(!bounds.contains((int)event.getRawX(),(int)event.getRawY())){recordingBlocked();recordingTouchBlocked=true;}}}
  if(recordingTouchBlocked){if(event.getActionMasked()==android.view.MotionEvent.ACTION_UP||event.getActionMasked()==android.view.MotionEvent.ACTION_CANCEL)recordingTouchBlocked=false;return true;}return super.dispatchTouchEvent(event);
 }
 private boolean recordingBlocked(){if(!TvRecordingService.active())return false;UiText.toast(this,"Stop optagelsen, før du skifter afspilning eller forlader siden.",Toast.LENGTH_SHORT).show();return true;}
 private void confirmTvRecording(){
  if(TvRecordingService.active()){TvRecordingService.stop(this);playbackPanel.refresh();return;}
  if(selected==null||selected.kind!=Playlist.Kind.TV)return;
  Playlist.Channel channel=selected;
  new AlertDialog.Builder(this).setTitle(UiText.text("Start TV-optagelse?")).setMessage(UiText.text("Vil du optage "+channel.name+"?\n\nOptagelsen gemmes i Download. Du kan ikke skifte kanal eller lukke appen med tilbage-knappen, før optagelsen er stoppet.")).setNegativeButton(UiText.text("Annuller"),null).setPositiveButton(UiText.text("Start optagelse"),(dialog,which)->{
   if(selected==null||!selected.url.equals(channel.url)||TvRecordingService.active())return;
   if(android.os.Build.VERSION.SDK_INT<=28&&checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},7320);return;}
   if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},7320);return;}
   try{TvRecordingService.start(this,channel);playbackPanel.refresh();}catch(RuntimeException error){UiText.toast(this,"Optagelsen kunne ikke startes.",Toast.LENGTH_LONG).show();}
  }).show();
 }
 private long savedVideoPosition(Playlist.Channel channel){
  if(channel.kind==Playlist.Kind.TV)return 0;
  PlaybackMark previous=PlaybackHistory.get(this,channel.url);
  if(previous.duration>0)return previous.resume();
  return library.lastPlayed!=null&&library.lastPlayed.url.equals(channel.url)?library.lastPlayedPosition:0;
 }
 private void play(Playlist.Channel channel){play(channel,-1);}
 private void play(Playlist.Channel channel,long requestedPosition) {
  if(recordingBlocked())return;
  if(channel.kind!=Playlist.Kind.TV&&!channel.url.startsWith("content:")&&CastPlayback.connected(this)
    &&android.os.Build.VERSION.SDK_INT>=37&&checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK")!=android.content.pm.PackageManager.PERMISSION_GRANTED){
   pendingCastVideo=channel;pendingCastVideoPosition=requestedPosition;
   requestPermissions(new String[]{"android.permission.ACCESS_LOCAL_NETWORK"},7304);
   return;
  }
  resetVideoAudioMode();videoContinuation=null;if(connectedCast()==null&&!startingFullscreenParkedVideo)exitFullscreen();pendingLocalVideo=null;PlaybackKeyboard.hide(this);
  if(tvAnchor!=null&&(channel.kind!=Playlist.Kind.TV||!channel.url.equals(tvActiveUrl))){tvAnchor=null;tvBackupIndex=0;tvActiveUrl=null;}
  final int castRequest=++castLoadGeneration;
  videoMinimized=false;
  acceptLocalPlayback=false;detachLocalPlayback();
  requestNotificationPermission();
  RadioPlaybackService.stopForSourceSwitch(this);LocalAudioService.stopForSourceSwitch(this);
  status.setVisibility(View.VISIBLE);
  boolean same=selected!=null && selected.url.equals(channel.url);
  if(!same) resumePosition=0;else rememberPlayback();
  if(channel.url.startsWith("content:")){playLocal(new LocalMedia(channel.url,channel.name,"video/*",false),requestedPosition>=0?requestedPosition:savedVideoPosition(channel),localPanel.playbackEntries());return;}
  if(!continuingVideoQueue&&!same)beginVideoPage();
  selected=channel;PlaybackMark previous=PlaybackHistory.get(this,channel.url);long legacyPosition=library.lastPlayed!=null&&library.lastPlayed.url.equals(channel.url)?library.lastPlayedPosition:resumePosition;long savedPosition=channel.kind==Playlist.Kind.TV?0:requestedPosition>=0?requestedPosition:previous.duration>0?previous.resume():legacyPosition;ParkedPlayback.selectVideo(this,channel,savedPosition);changeLibrary(()->{library.lastPlayed=tvAnchor!=null?tvAnchor.channel:channel;library.lastPlayedPosition=savedPosition;});CastSession session=connectedCast();playbackPanel.setTitle(channel.name);showVideoPanel(true);if(session==null)playbackPanel.hideControls();status.setVisibility(View.GONE);hideFullscreenSystemBars();
  if(session!=null && session.isConnected() && session.getRemoteMediaClient()!=null) {
   video.setPlayer(null);
   playbackPanel.expectCastMedia(channel.url);
   openCastVideo(channel.name);
   if(player!=null){player.stop();player.clearMediaItems();}
   watchRemote();
   CastHistory.beforeLoad();final int selectedRequest=CastPlayback.beginSelection();String sessionId=session.getSessionId();
   Runnable resolveCast=()->{CastStream stream=CastStream.resolve(channel.url,channel.kind==Playlist.Kind.TV);runOnUiThread(()->{
    CastSession current=connectedCast();if(!CastPlayback.selectionCurrent(selectedRequest)||isDestroyed()||castRequest!=castLoadGeneration||current==null||!java.util.Objects.equals(sessionId,current.getSessionId())||current.getRemoteMediaClient()==null)return;
    if(channel.kind!=Playlist.Kind.TV){
     if(stream.type.equals("application/x-mpegURL")||stream.type.equals("application/dash+xml")){
      CastPlayback.loadVideo(this,channel,stream.url,stream.type,savedPosition,0,false);
     }else LocalCastService.castVideo(this,channel,stream,savedPosition);
     return;
    }
    MediaMetadata metadata=new MediaMetadata(stream.type.startsWith("audio/")?MediaMetadata.MEDIA_TYPE_MUSIC_TRACK:MediaMetadata.MEDIA_TYPE_MOVIE);metadata.putString(MediaMetadata.KEY_TITLE,channel.name);if(stream.type.startsWith("audio/")){metadata.putString(MediaMetadata.KEY_ARTIST,UiText.text(PlaybackText.SOURCE));metadata.putString(MediaMetadata.KEY_SUBTITLE,UiText.text(PlaybackText.SOURCE));}
    if(okhttp3.HttpUrl.parse(channel.logoUrl)!=null)metadata.addImage(new com.google.android.gms.common.images.WebImage(android.net.Uri.parse(channel.logoUrl)));
    CastPlayback.streamLoaded(channel,stream.url);MediaInfo media=new MediaInfo.Builder(stream.url).setContentType(stream.type).setStreamType(channel.kind==Playlist.Kind.TV?MediaInfo.STREAM_TYPE_LIVE:MediaInfo.STREAM_TYPE_BUFFERED).setMetadata(metadata).build();
    MediaLoadRequestData.Builder request=new MediaLoadRequestData.Builder().setMediaInfo(media).setAutoplay(true);if(channel.kind!=Playlist.Kind.TV)request.setCurrentTime(savedPosition);
    current.getRemoteMediaClient().load(request.build()).setResultCallback(result->{if(!CastPlayback.selectionCurrent(selectedRequest)||castRequest!=castLoadGeneration||isDestroyed())return;if(result.getStatus().isSuccess())CastPlayback.releaseLocalServer(this);else{status.setVisibility(View.VISIBLE);status.setText(R.string.cast_stream_failed);}});
   });};
   if(session.getRemoteMediaClient().getMediaInfo()!=null)session.getRemoteMediaClient().stop().setResultCallback(result->{if(!isDestroyed()&&castRequest==castLoadGeneration)castStreamWorker.execute(resolveCast);});else castStreamWorker.execute(resolveCast);
  } else {
   video.setVisibility(View.VISIBLE);
   if(player==null) {
    SubtitleTiming timing=new SubtitleTiming(this);
    player=new ExoPlayer.Builder(this,timing).setSeekBackIncrementMs(10000).setSeekForwardIncrementMs(10000).build();timing.attach(player);player.setWakeMode(androidx.media3.common.C.WAKE_MODE_NETWORK);PlaybackTracker.attach(this,player);loudness.attach(player);BluetoothOutputButton.register(this,player);player.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder().setUsage(androidx.media3.common.C.USAGE_MEDIA).setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);
    player.addListener(new Player.Listener() {
     @Override public void onPlaybackStateChanged(int state){
      if(state==Player.STATE_ENDED&&selected!=null)advanceVideoQueue(selected.url);
     }
     @Override public void onPlayerError(PlaybackException e) {
      if(!backgroundPlayback||videoAudioOnly||videoInPictureInPicture())
       UiText.toast(MainActivity.this,R.string.playback_failed,Toast.LENGTH_SHORT).show();
     }
     @Override public void onEvents(Player source,Player.Events events) {video.setKeepScreenOn(FullscreenScreenAwake.keep(fullscreen&&!pipLayout,library.keepScreenOnFullscreen,!videoAudioOnly&&!videoMinimized&&source.isPlaying()));playbackPanel.refresh();updateVideoMediaButtons();updateVideoNotification();updateMiniPlayerParams();if(localMode&&LocalMediaPage.streamingKind(destination)!=null)localPanel.playbackChanged();if(adapter!=null) adapter.notifyDataSetChanged();}
    });
   }
   if(videoSession==null)videoSession=new androidx.media3.session.MediaSession.Builder(this,player).setId("stream-video").setCallback(SystemPlaybackControls.callback(this::stopPlaybackState,()->{if(playbackPanel.liveChannel())goToLive();},()->false)).setSessionActivity(PlaybackNotices.open(this,10)).build();
   attachUpperVideo();
   androidx.media3.common.MediaMetadata metadata=PlaybackText.metadata(channel.name).setArtworkData(PlaybackArtwork.local(this,channel.name),androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER).build();
   android.os.Bundle historyExtras=new android.os.Bundle();historyExtras.putBoolean("history_live",channel.kind==Playlist.Kind.TV);metadata=metadata.buildUpon().setExtras(historyExtras).build();
   MediaItem item=new MediaItem.Builder().setMediaId(channel.url).setUri(channel.url).setMediaMetadata(metadata).build();
   if(channel.kind!=Playlist.Kind.TV && savedPosition>0) player.setMediaItem(item,savedPosition);
   else player.setMediaItem(item);
   loadVideoArtwork(channel,item);
   player.prepare();player.play();updateMiniPlayerParams();playbackPanel.hideControls();playbackPanel.refresh();status.setVisibility(View.GONE);
  }
 }
 private CastSession connectedCast() {

  CastSession session=cast==null?null:cast.getSessionManager().getCurrentCastSession();return session!=null && session.isConnected()?session:null;
 }
 private void watchRemote() {
  CastSession session=connectedCast();com.google.android.gms.cast.framework.media.RemoteMediaClient remote=session==null?null:session.getRemoteMediaClient();
  if(watchedRemote==remote) return;
  if(watchedRemote!=null) watchedRemote.unregisterCallback(remoteUpdates);
  watchedRemote=remote;if(watchedRemote!=null) watchedRemote.registerCallback(remoteUpdates);
 }
 private void goToLive(){
  playbackPanel.resetLive();
  CastSession session=connectedCast();if(session!=null){LivePlayback.goLive(session.getRemoteMediaClient());return;}
  if(selected!=null&&selected.kind==Playlist.Kind.TV&&!selected.url.startsWith("content:")){resumePosition=0;play(selected);playbackPanel.resetLive();}
  else if(player!=null&&player.isCurrentMediaItemLive()){player.seekToDefaultPosition();player.play();}
 }
 private void togglePlaybackState() {
  if(recordingBlocked())return;
  if(fullscreenParkedVideo!=null){
   ParkedPlayback saved=fullscreenParkedVideo;
   fullscreenParkedVideo=null;
   startingFullscreenParkedVideo=true;
   try{resumeParkedPlayback(saved);}
   finally{startingFullscreenParkedVideo=false;}
   playbackPanel.showControls();
   return;
  }
  if(localPlayerAttached) {startService(LocalAudioService.command(this,LocalAudioService.TOGGLE));return;}
  CastSession session=connectedCast();
  if(session!=null && session.getRemoteMediaClient()!=null) {
   var remote=session.getRemoteMediaClient();if(remote.isPlaying()||remote.isBuffering()) remote.pause();else if(remote.isLiveStream())LivePlayback.goLive(remote);else remote.play();
  } else if(player!=null) {if(player.getPlayWhenReady()) player.pause();else if(playbackPanel.liveChannel())goToLive();else {if(player.getPlaybackState()==Player.STATE_IDLE) player.prepare();player.play();}}
  else if(selected!=null) play(selected);
  playbackPanel.refresh();updateMiniPlayerParams();
 }
 private void confirmVideoPictureSwitch(){
  if(selected==null||player==null||connectedCast()!=null||recordingBlocked())return;
  String currentUrl=selected.url;
  Player currentPlayer=player;
  boolean onlyAudio=videoAudioOnly;
  new AlertDialog.Builder(this)
   .setTitle(onlyAudio?R.string.confirm_video_and_audio:R.string.confirm_video_audio_only)
   .setNegativeButton(android.R.string.cancel,null)
   .setPositiveButton(android.R.string.ok,(dialog,which)->{
    if(isFinishing()||isDestroyed()||selected==null||!currentUrl.equals(selected.url)
      ||player!=currentPlayer||videoAudioOnly!=onlyAudio)return;
    if(onlyAudio)restoreVideoPicture();
    else setVideoAudioOnly(true);
   }).show();
 }
 private void restoreVideoPicture(){
  if(connectedCast()!=null||recordingBlocked())return;
  boolean openFullscreen=fullscreenAudio!=null||!onVideoPage();
  setVideoAudioOnly(false);
  if(!videoAudioOnly&&openFullscreen)enterFullscreen();
 }
 private void setVideoAudioOnly(boolean enabled){
  if(videoAudioOnly==enabled||selected==null||player==null||connectedCast()!=null||recordingBlocked())return;
  if(!enabled)closeFullscreenAudio();
  videoAudioOnly=enabled;
  player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
   .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO,enabled).build());
  if(enabled){
   exitFullscreen();
   playbackPanel.hideControls();
   showVideoPanel(false);
   video.setKeepScreenOn(false);
  }else{
   videoMinimized=false;
   showVideoPanel(true);
   playbackPanel.showControls();
  }
  updateMiniPlayerParams();
  playbackPanel.refresh();
  updateVideoNotification();
 }

 private void resetVideoAudioMode(){
  if(!videoAudioOnly)return;
  closeFullscreenAudio();
  videoAudioOnly=false;
  VideoAudioForegroundService.hide(this);
  ExoPlayer target=player==null?LocalAudioService.player():player;
  if(target!=null)target.setTrackSelectionParameters(target.getTrackSelectionParameters().buildUpon()
   .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO,false).build());
 }

 private void stopPlaybackState() {
  if(recordingBlocked())return;
  resetVideoAudioMode();
  if(selected!=null)ParkedPlayback.clearIfSelected(this,selected.url);
  castLoadGeneration++;
  videoContinuation=null;
  closeVideoPage();
  rememberPlayback();tvAnchor=null;tvActiveUrl=null;tvBackupIndex=0;videoArtworkGeneration++;
  CastSession session=connectedCast();if(session!=null && session.getRemoteMediaClient()!=null)CastPlayback.stop(this);
  if(localPlayerAttached) {acceptLocalPlayback=false;startService(LocalAudioService.command(this,LocalAudioService.STOP));detachLocalPlayback();}else if(player!=null){player.pause();player.stop();player.clearMediaItems();video.setPlayer(null);}exitFullscreen();selected=null;showVideoPanel(false);video.setKeepScreenOn(false);resumePosition=0;updateMiniPlayerParams();hideFullscreenSystemBars();
  if(videoSession!=null){videoSession.release();videoSession=null;}
  status.setText("");status.setVisibility(View.GONE);updateVideoNotification();if(localPanel!=null)localPanel.playbackChanged();if(pcloudPanel!=null)pcloudPanel.playbackChanged();if(adapter!=null)adapter.notifyDataSetChanged();if(favoriteHub!=null)favoriteHub.programmeChanged();
 }
 private boolean videoInPictureInPicture(){
  return pipLayout||android.os.Build.VERSION.SDK_INT>=24&&isInPictureInPictureMode();
 }
 void openParkedPlayback(){
  if(fullscreen||fullscreenAudio!=null||videoInPictureInPicture())return;
  ParkedPlayback saved=ParkedPlayback.read(this);
  if(saved==null)return;
  if(saved.video==null&&(saved.file==null||saved.file.audio())){
   openFullscreenAudio();
   return;
  }
  fullscreenParkedVideo=saved.withSavedTimeline(this);
  playbackPanel.setTitle(saved.video==null?saved.file.displayFileName():saved.video.name);
  showFullscreenVideo();
 }
 void openFullscreenAudio(){
  if(fullscreenAudio!=null||fullscreen||videoInPictureInPicture())return;
  if((selected==null||player==null)&&ParkedPlayback.read(this)==null)return;
  PlaybackKeyboard.hide(this);
  fullscreenAudio=new RadioBar(this,()->{},barVideoActions(()->{}),this::closeFullscreenAudio);
  androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(fullscreenAudio,(view,insets)->{
   androidx.core.graphics.Insets bars=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()|androidx.core.view.WindowInsetsCompat.Type.displayCutout());
   view.setPadding(bars.left+dp(20),bars.top+dp(8),bars.right+dp(20),bars.bottom+dp(16));
   return insets;
  });
  fullscreenHost.addView(fullscreenAudio,new FrameLayout.LayoutParams(-1,-1));
  fullscreenHost.setVisibility(View.VISIBLE);
  drawer.setVisibility(View.GONE);
  androidx.core.view.ViewCompat.requestApplyInsets(fullscreenHost);
 }
 private void closeFullscreenAudio(){
  if(fullscreenAudio==null)return;
  fullscreenHost.removeView(fullscreenAudio);
  fullscreenAudio=null;
  fullscreenHost.setVisibility(View.GONE);
  drawer.setVisibility(View.VISIBLE);
 }
 private void openCastVideo(String name){
  playbackPanel.setTitle(name);
  enterFullscreen(true);
  if(fullscreen)playbackPanel.showControls();
 }
 private void enterFullscreen() {
  boolean castingVideo=CastPlayback.hasMedia(this)&&!CastPlayback.audio(this)&&!CastPlayback.image(this);
  if(castingVideo)playbackPanel.setTitle(CastPlayback.title(this));
  enterFullscreen(castingVideo);
 }
 private void enterFullscreen(boolean castingVideo) {
  if(fullscreen||videoInPictureInPicture())return;
  if(videoAudioOnly&&!castingVideo){openFullscreenAudio();return;}
  if(!castingVideo&&(selected==null||player==null))return;
  showFullscreenVideo();
 }
 private void showFullscreenVideo(){
  closeFullscreenAudio();
  if(onVideoPage())videoMinimized=false;
  fullscreen=true;
  fullscreenLandscape=false;
  showVideoPanel(true);video.setKeepScreenOn(library.keepScreenOnFullscreen);FullscreenScreenAwake.apply(getWindow(),library.keepScreenOnFullscreen);
  collapseSettings();drawer.closeDrawer(androidx.core.view.GravityCompat.START);previousOrientation=getRequestedOrientation();
  if(android.os.Build.VERSION.SDK_INT>=28) previousCutoutMode=getWindow().getAttributes().layoutInDisplayCutoutMode;
  content.removeView(playbackPanel);fullscreenHost.addView(playbackPanel,new FrameLayout.LayoutParams(-1,-1));fullscreenHost.setVisibility(View.VISIBLE);drawer.setVisibility(View.GONE);
  playbackPanel.fullscreenLayout(true);
  setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
  hideFullscreenSystemBars();
  playbackPanel.showControls();
 }
 private void rotateFullscreen(){
  if(!fullscreen||videoInPictureInPicture())return;
  fullscreenLandscape=!fullscreenLandscape;
  setRequestedOrientation(fullscreenLandscape
   ?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
   :android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
  hideFullscreenSystemBars();
 }
 private void exitFullscreen() {
  if(!fullscreen) return;
  fullscreen=false;fullscreenLandscape=false;fullscreenParkedVideo=null;FullscreenScreenAwake.apply(getWindow(),false);fullscreenHost.removeView(playbackPanel);content.addView(playbackPanel,panelIndex,new LinearLayout.LayoutParams(-1,-2));fullscreenHost.setVisibility(View.GONE);drawer.setVisibility(View.VISIBLE);
  playbackPanel.fullscreenLayout(false);showVideoPanel(!videoMinimized);video.setKeepScreenOn(playbackPanel.getVisibility()==View.VISIBLE&&player!=null&&player.isPlaying());getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
  if(android.os.Build.VERSION.SDK_INT>=28) {android.view.WindowManager.LayoutParams params=getWindow().getAttributes();params.layoutInDisplayCutoutMode=previousCutoutMode;getWindow().setAttributes(params);}
  androidx.core.view.WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView()).show(androidx.core.view.WindowInsetsCompat.Type.systemBars());setRequestedOrientation(previousOrientation);hideFullscreenSystemBars();
 }
 private void hideFullscreenSystemBars() {
  if(!fullscreen||!fullscreenLandscape) {
   getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
   androidx.core.view.WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView()).show(androidx.core.view.WindowInsetsCompat.Type.systemBars());
   if(fullscreen)androidx.core.view.ViewCompat.requestApplyInsets(fullscreenHost);
   else if(content!=null)androidx.core.view.ViewCompat.requestApplyInsets(content);
   return;
  }
  androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
  getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
  if(android.os.Build.VERSION.SDK_INT>=28) {
   android.view.WindowManager.LayoutParams params=getWindow().getAttributes();
   params.layoutInDisplayCutoutMode=android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;getWindow().setAttributes(params);
  }
  androidx.core.view.WindowInsetsControllerCompat bars=androidx.core.view.WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView());
  bars.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
 }
 @Override public void onWindowFocusChanged(boolean hasFocus) {super.onWindowFocusChanged(hasFocus);if(hasFocus){
  if(selected!=null&&video!=null&&playbackPanel.getVisibility()==View.VISIBLE&&connectedCast()==null){
   video.setPlayer(null);
   attachUpperVideo();
  }
  hideFullscreenSystemBars();
 }}
 @Override public void onConfigurationChanged(android.content.res.Configuration configuration) {super.onConfigurationChanged(configuration);hideFullscreenSystemBars();}
 private long imageFavoriteVersion=ImageSession.favoriteVersion;
 @Override protected void onStart() {super.onStart();if(musicFavoriteVersion!=SaavnMusic.favoriteVersion){try{library=store.load();musicFavoriteVersion=SaavnMusic.favoriteVersion;if(favoriteHub!=null)favoriteHub.refresh();if(localPanel!=null)localPanel.playbackChanged();if(pcloudPanel!=null)pcloudPanel.playbackChanged();if(adapter!=null)adapter.notifyDataSetChanged();}catch(Exception ignored){}}if(getIntent().getBooleanExtra("favoritesHome",false)){getIntent().removeExtra("favoritesHome");showFavoritesHome();}if(imageFavoriteVersion!=ImageSession.favoriteVersion){try{Library fresh=store.load();library.imageFavorites.clear();library.imageFavorites.addAll(fresh.imageFavorites);library.favoriteAssignments.clear();library.favoriteAssignments.putAll(fresh.favoriteAssignments);library.fileFavoriteLists.clear();library.fileFavoriteLists.putAll(fresh.fileFavoriteLists);library.favoriteKinds.clear();library.favoriteKinds.putAll(fresh.favoriteKinds);library.favoriteOrder.clear();library.favoriteOrder.addAll(fresh.favoriteOrder);library.favoriteListOrders.clear();library.favoriteListOrders.putAll(fresh.favoriteListOrders);library.favoriteNames.clear();library.favoriteNames.putAll(fresh.favoriteNames);imageFavoriteVersion=ImageSession.favoriteVersion;if(favoritesPage&&localMode)localPanel.reload();else if(localPanel!=null)localPanel.playbackChanged();if(pcloudPanel!=null)pcloudPanel.playbackChanged();if(favoritesPage)filter();}catch(Exception ignored){}}activityStarted=true;FullscreenScreenAwake.apply(getWindow(),fullscreen&&!pipLayout&&library.keepScreenOnFullscreen);syncLocalPlayback();}
 @Override protected void onResume() {super.onResume();openingStreamPage=false;if(!videoInPictureInPicture())pipWasActive=false;if(localMode)localPanel.scrollToPlayingRow();else if(pcloudMode)pcloudPanel.scrollToPlayingRow();else if(radioMode)radioPanel.scrollToPlayingRow();else if(favoriteHubMode&&!favoriteHub.isHome())favoriteHub.scrollToPlayingRow();if(radioPanel!=null)radioPanel.refreshIfStale();refreshStaleCatalogs();if(LocalAudioService.current()!=null) syncLocalPlayback();backgroundPlayback=false;updateVideoNotification();if(playbackPanel!=null) playbackPanel.refresh();hideFullscreenSystemBars();if(list!=null) {list.removeCallbacks(epgTick);list.postDelayed(epgTick,60000);loadAssignedGuides(false);}}
 private boolean parkedPreparationAttempted;
 private void prepareParkedAudio(){
  if(parkedPreparationAttempted||!activityStarted||!atFavoritesHome()||isFinishing()||isDestroyed()
    ||notificationPlayerRequested||selected!=null||LocalAudioService.current()!=null
    ||CastPlayback.connected(this)||RadioPlaybackService.selectedStation()!=null||RadioPlaybackService.selectedFile()!=null)return;
  parkedPreparationAttempted=true;
  ParkedPlayback parked=ParkedPlayback.read(this);
  if(parked==null||parked.file==null||!parked.file.audio()||parked.file.historyDisabled||PlaybackHistory.music(parked.file))return;
  parked=parked.withSavedTimeline(this);
  List<LocalMedia> queue=RecentPlayback.fileQueue(this,parked.file);
  try{
   androidx.core.content.ContextCompat.startForegroundService(this,LocalAudioService.prepareParkedIntent(this,parked,queue));
  }catch(RuntimeException unavailable){
   android.util.Log.w("StreamLocalPlayback","Could not prepare the recent episode on startup",unavailable);
  }
 }
 @Override protected void onPostResume(){
  super.onPostResume();
  if(atFavoritesHome()){
   PlaybackKeyboard.hideIfNoEditor(pageRoot);
   pageRoot.post(this::prepareParkedAudio);
  }
  if(notificationPlayerRequested)getWindow().getDecorView().post(this::openNotificationPlayer);
 }
 private void snapshotPlayback(){
  if(!applyingSettings)ParkedPlayback.capture(this,localPlayerAttached?null:selected,localPlayerAttached?null:player);
 }
 private boolean openingStreamPage;
 @Override public void startActivity(android.content.Intent intent,android.os.Bundle options){
  android.content.ComponentName target=intent.getComponent();
  boolean internal=target!=null&&getPackageName().equals(target.getPackageName());
  if(internal)openingStreamPage=true;
  try{super.startActivity(intent,options);}
  catch(RuntimeException failure){if(internal)openingStreamPage=false;throw failure;}
 }
 @Override protected void onUserLeaveHint(){
  super.onUserLeaveHint();
  if(!openingStreamPage)enterMiniPlayer();
 }
 @Override protected void onPause() {
  backgroundPlayback=true;
  if(selected!=null&&player!=null&&!openingStreamPage&&!videoAudioOnly&&!videoInPictureInPicture()&&!isChangingConfigurations())
   player.pause();
  rememberPlayback();snapshotPlayback();updateVideoNotification();
  super.onPause();
 }
 @Override protected void onStop() {FullscreenScreenAwake.apply(getWindow(),false);rememberPlayback();snapshotPlayback();if(list!=null) list.removeCallbacks(epgTick);super.onStop();activityStarted=false;finishClosedMiniPlayer();if(localPlayerAttached&&!openingStreamPage&&!videoInPictureInPicture())detachLocalPlayback();if(playbackPanel!=null) playbackPanel.refresh();updateMiniPlayerParams();if(adapter!=null) adapter.notifyDataSetChanged();updateVideoNotification();}
 @Override protected void onDestroy() {
  VideoAudioForegroundService.hide(this);
  dismissSourceLoading();
  if(miniBar!=null)miniBar.releasePreview();
  boolean closing=isFinishing()&&!isChangingConfigurations();
  if(closing)snapshotPlayback();
  if(localPlayerAttached)detachLocalPlayback();
  else if(player!=null){
   if(videoSession!=null){videoSession.release();videoSession=null;}
   PlaybackTracker.detach(player);
   BluetoothOutputButton.unregister(player);
   loudness.detach();
   player.release();
   player=null;
   video.setPlayer(null);
  }
  if(closing)PlaybackShutdown.stopPhone(this);
  if(watchedRemote!=null) watchedRemote.unregisterCallback(remoteUpdates);if(cast!=null) cast.getSessionManager().removeSessionManagerListener(sessions,CastSession.class);castLoadGeneration++;castStreamWorker.shutdownNow();videoArtworkGeneration++;videoArtworkWorker.shutdownNow();settingsWorker.shutdownNow();unregisterReceiver(videoTransport);if(videoSession!=null){videoSession.release();videoSession=null;}((android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(2002);worker.shutdownNow();catalogReader.shutdownNow();streamingWorker.shutdownNow();seriesIndex.close();localWorker.shutdownNow();if(favoriteHub!=null)favoriteHub.close();if(localPanel!=null) localPanel.close();if(pcloudPanel!=null)pcloudPanel.close();epgWorker.shutdownNow();if(radioPanel!=null) radioPanel.close();super.onDestroy();}
}
