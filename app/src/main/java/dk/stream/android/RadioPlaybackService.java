package dk.stream.android;

import android.app.*;
import android.content.*;
import android.os.Build;

import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.*;
import org.json.JSONObject;

/** Radio owns a foreground media session, so launcher widgets also work after the UI closes. */
@androidx.media3.common.util.UnstableApi
public final class RadioPlaybackService extends MediaLibraryService {
 public static final String PREVIOUS="dk.stream.android.RADIO_PREVIOUS",NEXT="dk.stream.android.RADIO_NEXT";
 public static final String QUEUE_WIDGET_TOGGLE="dk.stream.android.RADIO_QUEUE_TOGGLE",QUEUE_WIDGET_PREVIOUS="dk.stream.android.RADIO_QUEUE_PREVIOUS",QUEUE_WIDGET_NEXT="dk.stream.android.RADIO_QUEUE_NEXT";
 public static final String WIDE_WIDGET_TOGGLE="dk.stream.android.RADIO_WIDE_WIDGET_TOGGLE";
 public static final String LIVE="dk.stream.android.RADIO_LIVE",PLAY="dk.stream.android.RADIO_PLAY",TOGGLE="dk.stream.android.RADIO_TOGGLE",STOP="dk.stream.android.RADIO_STOP",WIDGET_TOGGLE="dk.stream.android.RADIO_WIDGET_TOGGLE",TRANSPORT_TOGGLE="dk.stream.android.RADIO_TRANSPORT_TOGGLE";
 private String programmeMediaId,programmeTitle="";
 static String programmeTitle(){
  if(selectedStation()==null||active.player.getCurrentMediaItem()==null
      ||!active.player.getCurrentMediaItem().mediaId.equals(active.programmeMediaId))return "";
  return active.programmeTitle;
 }
 static String displayProgramme(RadioStation station){
  if(station==null)return "";
  String title=DrRadioGuide.title(station);
  RadioStation selected=selectedStation();
  if(title.isEmpty()&&selected!=null&&station.id.equals(selected.id)&&!DrRadioGuide.programmeExpired(station))title=programmeTitle();
  if(title.isEmpty())title=IcyRadioGuide.title(station);
  return RadioProgramme.subtitle(title,station.displayName());
 }
 private static RadioPlaybackService active;
 static void stopForSourceSwitch(Context context){RadioPlaybackService service=active;if(service!=null)service.stopRadioPlayback();else context.stopService(new Intent(context,RadioPlaybackService.class));}
 static boolean running(){return active!=null;}
 static boolean hasCarController(){
  return active!=null&&active.carCallback!=null&&active.carCallback.hasCarController();
 }
 static void projectionChanged(){
  RadioPlaybackService service=active;
  if(service!=null&&service.session!=null&&service.carCallback!=null)
   service.carCallback.projectionChanged(service.session);
 }
 static void carOutputChanged(){
  RadioPlaybackService service=active;
  if(service!=null&&service.session!=null&&service.carCallback!=null)
   service.carCallback.updateCarCommands(service.session);
  phonePlaybackChanged();
 }
 static void phonePlaybackChanged(){
  LocalAudioService.refreshLoudness();
  RadioPlaybackService service=active;
  if(service!=null)service.loudness.updateForOutput();
  if(service!=null&&service.carCallback!=null)service.syncPhonePlayback(service.carCallback.hasCarController()||AndroidAutoConnection.projected());
 }
 void syncPhonePlayback(boolean carConnected){
  if(session==null)return;
  LocalMedia file=LocalAudioService.current();
  Player phone=LocalAudioService.player();
  Player target=carConnected&&!AndroidAutoConnection.streamDetached()&&file!=null&&file.audio()&&phone!=null&&player.getMediaItemCount()==0
   ?phone:sessionPlayer;
  if(target==sessionPlayer){useOwnPlayer();return;}
  if(session.getPlayer()!=target)session.setPlayer(target);
  if(target==phone)SystemPlaybackControls.updateAudio(session,SystemPlaybackControls.seekButtons(target),false,true);
 }
 private void useOwnPlayer(){
  if(session.getPlayer()!=sessionPlayer){
   session.setPlayer(sessionPlayer);
   SystemPlaybackControls.updateAudio(session,java.util.Collections.emptyList(),false,true);
  }
 }
 static void refreshCarMusicRecents(){
  RadioPlaybackService service=active;
  if(service!=null&&service.carCallback!=null)service.carCallback.musicRecentsChanged(service.session);
 }
 static void refreshCarStartPage(){RadioPlaybackService service=active;if(service!=null&&service.carCallback!=null)service.carCallback.startPageChanged(service.session);}
 static LocalMedia selectedFile(){return active==null||active.player==null?null:CarAudioCatalog.file(active.player.getCurrentMediaItem());}
 static boolean playingFile(String uri){LocalMedia file=selectedFile();return file!=null&&file.uri.equals(uri)&&active.player.getPlayWhenReady()&&active.player.getPlaybackState()!=Player.STATE_ENDED;}
 static RadioStation systemStationTarget(Player player,int direction){
  RadioPlaybackService service=active;
  if(service==null||service.sessionPlayer!=player||service.current==null)return null;
  try{return RadioFavoriteNavigation.adjacent(new LibraryStore(service).load(),service.current.id,direction);}
  catch(Exception unavailable){return null;}
 }
 public static RadioStation selectedStation() {return active!=null && active.player!=null && (active.player.getPlaybackState()!=Player.STATE_IDLE||active.recovery.wanted())?active.current:null;}
 private ExoPlayer player;
 private final PlaybackLoudness loudness=new PlaybackLoudness();
 private RadioSessionPlayer sessionPlayer;
 private MediaLibrarySession session;
 private CarRadioCatalog carCatalog;
 private CarRadioCallback carCallback;
 private RadioStation current;
 private String error="";
 private boolean behindLive;
 private ExoPlayer temporarilyInterruptedRadio;
 private final RadioRecoveryState recovery=new RadioRecoveryState();
 private final android.os.Handler recoveryHandler=new android.os.Handler(android.os.Looper.getMainLooper());
 private final Runnable recoveryTick=new Runnable(){public void run(){if(active!=RadioPlaybackService.this||player==null)return;if(current!=null&&LocalAudioService.current()==null&&!CastPlayback.hasMedia(RadioPlaybackService.this)&&recovery.retry(android.os.SystemClock.elapsedRealtime(),player.getCurrentPosition(),player.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE)){try{restartLivePlayer(null);}catch(RuntimeException failed){handleRadioFailure();}}publishProgramme();recoveryHandler.postDelayed(this,2000);}};
 public static boolean recovering(){return active!=null&&active.recovery.wanted()&&active.player!=null&&(active.player.getPlaybackState()==Player.STATE_IDLE||active.player.getPlaybackState()==Player.STATE_ENDED);}

 public static Player audioPlayer() {return active==null?null:active.sessionPlayer;}
 public static boolean needsLive() {return selectedStation()!=null && active.behindLive;}
 private final java.util.concurrent.ExecutorService artworkWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
 private int artworkGeneration;
 public static boolean playing(String id) {return active!=null && active.current!=null && active.current.id.equals(id) && active.player!=null && active.player.getPlayWhenReady();}
 public static String audibleStationId() {return active!=null && active.current!=null && active.player!=null && active.player.isPlaying()?active.current.id:"";}
 public static String nowPlaying() {LocalMedia file=selectedFile();return file!=null?file.displayName():active==null||active.current==null?"":active.current.displayName();}
 public static String error() {return active==null?"":active.error;}
 @android.annotation.SuppressLint("ApplySharedPref") // Widget PendingIntents must retain a valid token after process death.
 private static synchronized String commandToken(Context context) {
  android.content.SharedPreferences prefs=context.getSharedPreferences("radio_commands",MODE_PRIVATE);String value=prefs.getString("token",null);
  if(value==null) {value=java.util.UUID.randomUUID().toString();prefs.edit().putString("token",value).commit();}return value;
 }
 static Intent internalIntent(Context context,String action) {return new Intent(context,RadioPlaybackService.class).setAction(action).putExtra("command_token",commandToken(context));}
 public static Intent playIntent(Context context,RadioStation station) {
  Intent intent=internalIntent(context,PLAY);
  try {intent.putExtra("station",station.toJson().toString());} catch(Exception ignored) { }
  return intent;
 }
 @Override public void onCreate() {
  super.onCreate();AndroidAutoConnection.attach(this);active=this;
  createPlayer();
  setMediaNotificationProvider(new MediaNotification.Provider() {
   public MediaNotification createNotification(MediaSession mediaSession,com.google.common.collect.ImmutableList<CommandButton> buttons,MediaNotification.ActionFactory factory,MediaNotification.Provider.Callback callback) {return new MediaNotification(2001,notification(mediaSession));}
   public boolean handleCustomCommand(MediaSession mediaSession,String action,android.os.Bundle extras) {return false;}
  });
  carCatalog=new CarRadioCatalog(this);carCallback=new CarRadioCallback(carCatalog,()->onStartCommand(internalIntent(this,LIVE),0,0),()->onStartCommand(internalIntent(this,PREVIOUS),0,0),()->onStartCommand(internalIntent(this,NEXT),0,0),this::dismissRadioPlayback);
  carCallback.setPlaybackBridge(RadioPlaybackService::phonePlaybackChanged,this::useOwnPlayer);
  session=new MediaLibrarySession.Builder(this,sessionPlayer,carCallback).setId("stream-radio").setCustomLayout(CarRadioCallback.transportButtons()).setMediaButtonPreferences(CarRadioCallback.transportButtons()).setSessionActivity(PlaybackNotices.open(this,0)).build();
  addSession(session);
  phonePlaybackChanged();
  if(AndroidAutoConnection.projected())carCallback.projectionChanged(session);
  recoveryHandler.postDelayed(recoveryTick,2000);
 }
 private void createPlayer(){
  androidx.media3.datasource.DefaultHttpDataSource.Factory http=new androidx.media3.datasource.DefaultHttpDataSource.Factory().setUserAgent("Stream-Android").setConnectTimeoutMs(15000).setReadTimeoutMs(15000).setAllowCrossProtocolRedirects(true);
  player=new ExoPlayer.Builder(this,new androidx.media3.exoplayer.DefaultRenderersFactory(this).setEnableDecoderFallback(true)).setMediaSourceFactory(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory((()->new PcloudDataSource(this,new androidx.media3.datasource.DefaultDataSource.Factory(this,http))))).build();
  player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO,true).build());
  PlaybackTracker.attach(this,player);loudness.updateForOutput();loudness.attach(player);BluetoothOutputButton.register(this,player,this::resumeAfterBluetooth);player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);player.setHandleAudioBecomingNoisy(true);player.setWakeMode(C.WAKE_MODE_NETWORK);
  sessionPlayer=new RadioSessionPlayer(player,this::foreground,()->!ExternalOutputState.pending()&&(CarAudioCatalog.file(player.getCurrentMediaItem())!=null||CarTvCatalog.item(player.getCurrentMediaItem())||!BluetoothPlayback.resumeOther(player)),this::resumeRadio,direction->onStartCommand(internalIntent(this,direction<0?PREVIOUS:NEXT),0,0));player.addListener(radioEvents);
 }
 private void resumeAfterBluetooth(){
  if(current!=null&&player.getCurrentMediaItem()!=null){
   resumeRadio();
   return;
  }
  foreground();
  player.play();
 }
 private void resumeRadio(){if(player.getCurrentMediaItem()==null)return;
  if(CarTvCatalog.item(player.getCurrentMediaItem())){restartLivePlayer(null);return;}
  if(CarAudioCatalog.file(player.getCurrentMediaItem())!=null){foreground();if(player.getPlaybackState()==Player.STATE_ENDED)player.seekTo(0);if(player.getPlaybackState()==Player.STATE_IDLE)player.prepare();player.play();return;}recovery.request(android.os.SystemClock.elapsedRealtime());restartLivePlayer(null);}
 private void restartLivePlayer(MediaItem replacement){
  temporarilyInterruptedRadio=null;
  MediaItem item=replacement!=null?replacement:player.getCurrentMediaItem();if(item==null)return;programmeMediaId=null;programmeTitle="";
  ExoPlayer previous=player;
  int index=previous.getCurrentMediaItemIndex();
  java.util.List<MediaItem> queue=new java.util.ArrayList<>();
  if(previous.getMediaItemCount()>1&&item.equals(previous.getCurrentMediaItem())){
   for(int i=0;i<previous.getMediaItemCount();i++)queue.add(previous.getMediaItemAt(i));
  }
  previous.removeListener(radioEvents);PlaybackTracker.detach(previous);BluetoothOutputButton.unregister(previous);previous.pause();previous.stop();
  loudness.detach();
  createPlayer();
  if(queue.isEmpty())player.setMediaItem(item,C.TIME_UNSET);
  else player.setMediaItems(queue,index,C.TIME_UNSET);
  session.setPlayer(sessionPlayer);previous.release();
  foreground();player.prepare();player.play();behindLive=false;recovery.resetProgress(android.os.SystemClock.elapsedRealtime());RadioWidgetProvider.refresh(this);
 }
 private void handleRadioFailure(){error=getString(R.string.radio_error);android.util.Log.w("StreamRadio","Radio playback interrupted; rebuilding on retry");recovery.failure(android.os.SystemClock.elapsedRealtime());if(recovery.exhausted())player.pause();RadioWidgetProvider.refresh(this);}
 private void publishProgramme(){
  MediaItem item=player.getCurrentMediaItem();
  if(current==null||item==null||CarAudioCatalog.file(item)!=null)return;
  MediaMetadata metadata=PlaybackText.radioMetadata(item.mediaMetadata,current.displayName(),displayProgramme(current));
  if(!metadata.equals(item.mediaMetadata)){
   player.replaceMediaItem(player.getCurrentMediaItemIndex(),item.buildUpon().setMediaMetadata(metadata).build());
   if(player.getPlayWhenReady())recoveryHandler.post(this::refreshPlayingRadioNotification);
  }
 }
 private void refreshPlayingRadioNotification(){
  if(active!=this||session==null||current==null||!player.getPlayWhenReady())return;
  NotificationManager manager=getSystemService(NotificationManager.class);
  for(android.service.notification.StatusBarNotification posted:manager.getActiveNotifications()){
   if(posted.getId()==2001){
    manager.notify(2001,notification(session));
    return;
   }
  }
 }
 private final Player.Listener radioEvents=new Player.Listener() {
   @Override public void onPlaybackSuppressionReasonChanged(int reason){
    if(reason==Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS){
     if(current!=null&&player.getPlayWhenReady()&&player.getPlaybackState()==Player.STATE_READY){
      temporarilyInterruptedRadio=player;
      behindLive=true;
     }
     return;
    }
    if(reason!=Player.PLAYBACK_SUPPRESSION_REASON_NONE||temporarilyInterruptedRadio!=player)return;
    ExoPlayer interrupted=player;
    MediaItem item=interrupted.getCurrentMediaItem();
    recoveryHandler.post(()->{
     if(active!=RadioPlaybackService.this||player!=interrupted||temporarilyInterruptedRadio!=interrupted
       ||current==null||item==null||interrupted.getCurrentMediaItem()==null
       ||!item.mediaId.equals(interrupted.getCurrentMediaItem().mediaId)||!interrupted.getPlayWhenReady()
       ||interrupted.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE)return;
     resumeRadio();
    });
   }
   @Override public void onPlayWhenReadyChanged(boolean ready,int reason) {if(!ready)temporarilyInterruptedRadio=null;if(!ready&&(reason==Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST||reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS||reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY||reason==Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE)) recovery.pause();if(ready) error="";else if(current!=null && player.getPlaybackState()!=Player.STATE_IDLE) behindLive=true;if(!ready)refreshPausedNotification();}
   @Override public void onPlaybackStateChanged(int state) {if(state==Player.STATE_IDLE) behindLive=false;if(state==Player.STATE_ENDED&&recovery.wanted())recovery.failure(android.os.SystemClock.elapsedRealtime());}
   @Override public void onMetadata(Metadata metadata) {
    MediaItem item=player.getCurrentMediaItem();
    if(current==null||item==null||CarAudioCatalog.file(item)!=null)return;
    String title=RadioProgramme.streamTitle(metadata,current);
    if(title!=null){programmeMediaId=item.mediaId;programmeTitle=title;publishProgramme();}
   }
   @Override public void onMediaItemTransition(MediaItem item,int reason) {
    if(item==null||!item.mediaId.equals(programmeMediaId)){programmeMediaId=null;programmeTitle="";}
    if(CarTvCatalog.item(item)){
     current=null;recovery.pause();behindLive=false;error="";artworkGeneration++;
     LocalAudioService.stopForSourceSwitch(RadioPlaybackService.this);
    }
    LocalMedia selectedFile=CarAudioCatalog.file(item);
    if(selectedFile!=null){
     java.util.List<LocalMedia> files=new java.util.ArrayList<>();
     for(int index=0;index<player.getMediaItemCount();index++){
      LocalMedia file=CarAudioCatalog.file(player.getMediaItemAt(index));
      if(file!=null)files.add(file);
     }
     RecentPlayback.rememberFileQueue(RadioPlaybackService.this,selectedFile,files);
     LastAudio.file(RadioPlaybackService.this,selectedFile);current=null;recovery.pause();behindLive=false;error="";artworkGeneration++;loadFileArtwork(item);LocalAudioService.stopForSourceSwitch(RadioPlaybackService.this);RadioWidgetProvider.refresh(RadioPlaybackService.this);}
    if(item!=null&&item.mediaId.startsWith(CarRadioCatalog.PREFIX)
     &&(current==null||!item.mediaId.equals(CarRadioCatalog.PREFIX+current.id))){
     RadioStation station=carCatalog.known(item.mediaId);
     if(station!=null){
      LastAudio.radio(RadioPlaybackService.this,station);
      LocalAudioService.stopForSourceSwitch(RadioPlaybackService.this);
      behindLive=false;current=station;error="";loadArtwork(station);
     }
    }
    publishProgramme();
   }
   @Override public void onEvents(Player source,Player.Events events) {SystemPlaybackControls.updateAudio(session,CarAudioCatalog.file(player.getCurrentMediaItem())==null?java.util.Collections.emptyList():SystemPlaybackControls.seekButtons(player),false,true);RadioWidgetProvider.refresh(RadioPlaybackService.this);}
   @Override public void onPlayerError(PlaybackException failure) {if(CarTvCatalog.item(player.getCurrentMediaItem())){player.pause();return;}if(selectedFile()!=null){error="Lydfilen kan ikke afspilles. Kontrollér format og adgang til filen.";player.pause();UiText.toast(RadioPlaybackService.this,error,android.widget.Toast.LENGTH_LONG).show();}else handleRadioFailure();}
 };
 private void refreshPausedNotification(){if(BluetoothPlayback.waitingForOutput(player))return;PausedNotificationRefresh.update(this,session,2001,()->notification(session));}
 @Override public void onUpdateNotification(MediaSession mediaSession,boolean foregroundRequired){if(mediaSession.getPlayer()!=sessionPlayer||BluetoothPlayback.waitingForOutput(player))return;super.onUpdateNotification(mediaSession,foregroundRequired&&mediaSession.getPlayer().getPlayWhenReady());}
 @Override public MediaLibrarySession onGetSession(MediaSession.ControllerInfo controller) {return session;}
 private Notification notification(MediaSession mediaSession) {
  PendingIntent stop=PendingIntent.getService(this,1,internalIntent(this,STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  PendingIntent transport=PendingIntent.getService(this,4,internalIntent(this,TRANSPORT_TOGGLE),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  if(CarAudioCatalog.file(mediaSession.getPlayer().getCurrentMediaItem())!=null||CarTvCatalog.item(mediaSession.getPlayer().getCurrentMediaItem()))return PlaybackNotification.create(this,"stream_car_audio",mediaSession,transport,stop);
  return PlaybackNotification.radio(this,mediaSession,transport,stop);
 }
 private void foreground() {startForeground(2001,notification(session));}
 private void loadFileArtwork(MediaItem selected){LocalMedia file=CarAudioCatalog.file(selected);if(file==null)return;int generation=artworkGeneration;artworkWorker.execute(()->{byte[] data=PlaybackArtwork.audioBytes(this,file);if(data==null)return;new android.os.Handler(getMainLooper()).post(()->{if(active!=this||generation!=artworkGeneration||player==null)return;MediaItem item=player.getCurrentMediaItem();if(item!=null&&item.mediaId.equals(selected.mediaId))player.replaceMediaItem(player.getCurrentMediaItemIndex(),item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkData(data,MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()).build());});});}
 private void loadArtwork(RadioStation station) {
  int generation=++artworkGeneration;
  if(PlaybackArtwork.bundled(this,PlaybackArtwork.logoName(this,station)) || station.logo.isEmpty()) return;
  artworkWorker.execute(()->{
   byte[] data=PlaybackArtwork.remote(this,station.logo);if(data==null) return;
   new android.os.Handler(getMainLooper()).post(()->{
    if(active!=this || generation!=artworkGeneration || current==null || !current.id.equals(station.id)) return;
    MediaItem item=player.getCurrentMediaItem();if(item!=null) player.replaceMediaItem(player.getCurrentMediaItemIndex(),item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkData(data,MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()).build());
   });
  });
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId) {
  super.onStartCommand(intent,flags,startId);
  if(intent==null) return START_NOT_STICKY;
  String action=intent.getAction();
  boolean composite=StreamWidgetProvider.TOGGLE.equals(action)||StreamWidgetProvider.PREVIOUS.equals(action)||StreamWidgetProvider.NEXT.equals(action);
  if(composite){
   if(!commandToken(this).equals(intent.getStringExtra("command_token")))return START_NOT_STICKY;
   foreground();
   StreamWidgetProvider.RadioSelection selection=null;
   try{selection=StreamWidgetProvider.stationForAction(this,intent,new LibraryStore(this).load());}
   catch(Exception unavailable){}
   if(selection==null||!selection.playOnChange()){
    finishWidgetSelection(startId);
    return START_NOT_STICKY;
   }
   RadioStation target=selection.station();
   if(StreamWidgetProvider.TOGGLE.equals(action)&&(toggleCurrentRadio(target.id)||toggleCastRadio(target.id)))return START_NOT_STICKY;
   intent=playIntent(this,target);action=PLAY;
  }
  if(java.util.Arrays.asList(PLAY,TOGGLE,STOP,WIDGET_TOGGLE,TRANSPORT_TOGGLE,WIDE_WIDGET_TOGGLE,LIVE,PREVIOUS,NEXT,QUEUE_WIDGET_TOGGLE,QUEUE_WIDGET_PREVIOUS,QUEUE_WIDGET_NEXT).contains(action) && !commandToken(this).equals(intent.getStringExtra("command_token"))) return START_NOT_STICKY;
  if(QUEUE_WIDGET_TOGGLE.equals(action)||QUEUE_WIDGET_PREVIOUS.equals(action)||QUEUE_WIDGET_NEXT.equals(action)){
   int widget=intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID);
   foreground();
   try{
    java.util.List<RadioStation> stations=RadioQueueWidgetProvider.owns(this,widget)
     ?RadioQueueWidgetPreferences.stations(this,new LibraryStore(this).load(),widget)
     :java.util.Collections.emptyList();
    boolean toggle=QUEUE_WIDGET_TOGGLE.equals(action);
    RadioStation target=RadioQueueWidgetPreferences.current(this,stations,widget);
    if(target==null||!toggle&&stations.size()<2){
     finishWidgetSelection(startId);
     return START_NOT_STICKY;
    }
    if(!toggle){
     boolean wasPlaying=widgetPlaying(this,target.id);
     target=RadioWidgetQueue.adjacent(stations,target.id,QUEUE_WIDGET_PREVIOUS.equals(action)?-1:1);
     RadioWidgetProvider.bind(this,widget,target.id);
     if(!wasPlaying){
      finishWidgetSelection(startId);
      return START_NOT_STICKY;
     }
    }else{
     RadioWidgetProvider.bind(this,widget,target.id);
     if(toggleCurrentRadio(target.id)||toggleCastRadio(target.id))return START_NOT_STICKY;
    }
    intent=playIntent(this,target);action=PLAY;
   }catch(Exception failure){
    finishWidgetSelection(startId);
    return START_NOT_STICKY;
   }
  }
  if((SystemPlaybackControls.BACK.equals(action)||SystemPlaybackControls.FORWARD.equals(action))
      &&commandToken(this).equals(intent.getStringExtra("command_token"))&&selectedFile()!=null){
   SystemPlaybackControls.seek(player,action);
   return START_NOT_STICKY;
  }
  if(PREVIOUS.equals(action)||NEXT.equals(action)){if(current!=null&&player.getMediaItemCount()>1){
   int offset=PREVIOUS.equals(action)?-1:1;
   player.seekToDefaultPosition(Math.floorMod(player.getCurrentMediaItemIndex()+offset,player.getMediaItemCount()));
   if(!player.getPlayWhenReady())sessionPlayer.play();
   return START_NOT_STICKY;
  }if(selectedFile()!=null||CarTvCatalog.item(player.getCurrentMediaItem())){if(PREVIOUS.equals(action)&&player.hasPreviousMediaItem())player.seekToPreviousMediaItem();if(NEXT.equals(action)&&player.hasNextMediaItem())player.seekToNextMediaItem();return START_NOT_STICKY;}try{RadioStation station=RadioFavoriteNavigation.adjacent(new LibraryStore(this).load(),current==null?"":current.id,PREVIOUS.equals(action)?-1:1);if(station==null)return START_NOT_STICKY;intent=playIntent(this,station);action=PLAY;}catch(Exception unavailable){return START_NOT_STICKY;}}
  if(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH.equals(action)) {
   String query=intent.getStringExtra(android.app.SearchManager.QUERY);if(query==null||query.trim().isEmpty()) return START_NOT_STICKY;
   foreground();MediaItem request=new MediaItem.Builder().setRequestMetadata(new MediaItem.RequestMetadata.Builder().setSearchQuery(query).build()).build();
   com.google.common.util.concurrent.Futures.addCallback(carCallback.onAddMediaItems(session,null,java.util.Collections.singletonList(request)),new com.google.common.util.concurrent.FutureCallback<java.util.List<MediaItem>>() {
    public void onSuccess(java.util.List<MediaItem> items) {if(active!=RadioPlaybackService.this || items==null||items.isEmpty()) return;LocalMedia file=CarAudioCatalog.file(items.get(0));player.setMediaItem(items.get(0),file==null?C.TIME_UNSET:PlaybackHistory.resume(RadioPlaybackService.this,file));sessionPlayer.play();}
    public void onFailure(Throwable error) {if(active==RadioPlaybackService.this) {sessionPlayer.stop();androidx.core.app.ServiceCompat.stopForeground(RadioPlaybackService.this,androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE);stopSelf();}}
   },androidx.core.content.ContextCompat.getMainExecutor(this));return START_NOT_STICKY;
  }
  if(STOP.equals(action)) {
   dismissRadioPlayback();
   return START_NOT_STICKY;
  }
  if(LIVE.equals(action)) {
   MediaItem item=player.getCurrentMediaItem();
   if(current==null || item==null) {if(current==null) stopSelf();return START_NOT_STICKY;}
   foreground();error="";
   // Reload the item instead of resuming its paused buffer, including non-seekable MP3/AAC radio.
   recovery.request(android.os.SystemClock.elapsedRealtime());restartLivePlayer(item);behindLive=false;
   RadioWidgetProvider.refresh(this);return START_NOT_STICKY;
  }
  if(TRANSPORT_TOGGLE.equals(action)) {if(current==null&&selectedFile()==null&&!CarTvCatalog.item(player.getCurrentMediaItem())) {stopSelf();return START_NOT_STICKY;}if(player.getPlayWhenReady()) sessionPlayer.pause();else sessionPlayer.play();RadioWidgetProvider.refresh(this);return START_NOT_STICKY;}
  if(WIDE_WIDGET_TOGGLE.equals(action)&&current!=null&&current.id.equals(intent.getStringExtra("favoriteId"))){foreground();toggleCurrentRadio(current.id);return START_NOT_STICKY;}
  if(!PLAY.equals(action) && !TOGGLE.equals(action) && !WIDGET_TOGGLE.equals(action)&&!WIDE_WIDGET_TOGGLE.equals(action)) return START_NOT_STICKY;
  // A foreground-service PendingIntent must promptly show a notification even if the favorite was removed.
  foreground();
  try {
   RadioStation station;
   String favoriteId=intent.getStringExtra("favoriteId");
   if(favoriteId!=null) station=new LibraryStore(this).load().findRadio(favoriteId);
   else station=RadioStation.fromJson(new JSONObject(intent.getStringExtra("station")));
   if(station==null || okhttp3.HttpUrl.parse(station.url)==null) throw new IllegalArgumentException("Station missing");
   error="";
   boolean widget=WIDGET_TOGGLE.equals(action)||WIDE_WIDGET_TOGGLE.equals(action);
   if(WIDGET_TOGGLE.equals(action)) RadioWidgetProvider.showFeedback(this,intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID),!widgetPlaying(this,station.id));
   if(CastPlayback.connected(this)){
    if(!widget||!toggleCastRadio(station.id)){CastPlayback.playRadio(this,station);stopSelf();}
    return START_NOT_STICKY;
   }
   if((widget||TOGGLE.equals(action))&&toggleCurrentRadio(station.id))return START_NOT_STICKY;
   {
    LocalAudioService.stopForSourceSwitch(this);
    current=station;LastAudio.radio(this,station);
    recovery.request(android.os.SystemClock.elapsedRealtime());restartLivePlayer(carCatalog.item(station,true));behindLive=false;loadArtwork(station);
   }
   RadioWidgetProvider.refresh(this);
  } catch(Exception failure) {sessionPlayer.stop();current=null;androidx.core.app.ServiceCompat.stopForeground(this,androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE);stopSelf();RadioWidgetProvider.refresh(this);}
  return START_NOT_STICKY;
 }
 private void finishWidgetSelection(int startId){
  if(player.getMediaItemCount()==0){
   androidx.core.app.ServiceCompat.stopForeground(this,androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE);
   stopSelf(startId);
  }
  RadioWidgetProvider.refresh(this);
 }
 static boolean widgetPlaying(Context context,String stationId){
  return playing(stationId)||CastPlayback.radioPlaying(context,stationId);
 }
 private boolean toggleCurrentRadio(String id){
  if(current==null||!current.id.equals(id))return false;
  if(player.getPlayWhenReady())sessionPlayer.pause();else sessionPlayer.play();
  RadioWidgetProvider.refresh(this);
  return true;
 }
 private boolean toggleCastRadio(String id){
  RadioStation station=CastPlayback.radioStation(this);
  if(station==null||!station.id.equals(id))return false;
  com.google.android.gms.cast.framework.media.RemoteMediaClient remote=CastPlayback.remote(this);
  if(remote==null)return false;
  CastPlayback.toggleRadio(remote,remote.getMediaInfo());
  if(player.getMediaItemCount()==0)stopSelf();
  return true;
 }
 static void dismissPlayback(){if(active!=null)active.stopRadioPlayback();}
 private void dismissRadioPlayback(){
  LocalMedia file=selectedFile();
  if(file!=null)ParkedPlayback.clearIfSelected(this,file.uri);
  else if(current!=null)ParkedPlayback.clearIfSelected(this,current.id);
  stopRadioPlayback();
 }
 private void stopRadioPlayback(){
  recovery.pause();artworkGeneration++;current=null;error="";behindLive=false;sessionPlayer.stop();player.clearMediaItems();
  androidx.core.app.ServiceCompat.stopForeground(this,androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(2001);RadioWidgetProvider.refresh(this);stopSelf();
 }
 @Override public void onTaskRemoved(Intent rootIntent) {
  ParkedPlayback.capture(this,null,null);PlaybackShutdown.stopPhone(this);
 }
 @Override public void onDestroy() {recovery.pause();recoveryHandler.removeCallbacks(recoveryTick);androidx.core.app.ServiceCompat.stopForeground(this,androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE);artworkGeneration++;artworkWorker.shutdownNow();if(carCallback!=null) carCallback.close();if(active==this) active=null;if(session!=null){removeSession(session);session.release();}if(player!=null){PlaybackTracker.detach(player);BluetoothOutputButton.unregister(player);loudness.detach();player.release();}RadioWidgetProvider.refresh(this);AndroidAutoConnection.detach();super.onDestroy();}
}
