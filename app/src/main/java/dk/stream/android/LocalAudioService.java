package dk.stream.android;

import android.app.PendingIntent;
import android.content.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import androidx.media3.session.*;
import java.util.*;

/** Owns local playback across screens, including mixed audio/video queues. */
@androidx.media3.common.util.UnstableApi
public final class LocalAudioService extends MediaSessionService {
 public static final String PREVIOUS="local.PREVIOUS",NEXT="local.NEXT";
 public static final String PLAY="local.PLAY",TOGGLE="local.TOGGLE",STOP="local.STOP",CHANGED="dk.stream.android.LOCAL_CHANGED";
 private static LocalAudioService active;
 private static LocalQueue pendingQueue;
 private static String pendingToken;
 private ExoPlayer player;
 private final PlaybackLoudness loudness=new PlaybackLoudness();
 private MediaSession session;private final java.util.concurrent.ExecutorService musicArtwork=java.util.concurrent.Executors.newSingleThreadExecutor();private volatile int musicArtworkGeneration;
 private LocalMedia current;
 private boolean preparingParked;
 private List<LocalMedia> queue=Collections.emptyList();
 public static List<LocalMedia> queue(){return active==null?Collections.emptyList():new ArrayList<>(active.queue);}
 public static ExoPlayer player() {return active==null?null:active.player;}
 public static LocalMedia current() {return active==null?null:active.current;}
 public static boolean playing(String uri) {return current()!=null&&current().uri.equals(uri)&&player()!=null&&player().getPlayWhenReady()&&player().getPlaybackState()!=Player.STATE_ENDED&&player().getPlayerError()==null;}
 public static Intent command(Context context,String action) {return new Intent(context,LocalAudioService.class).setAction(action);}
 public static Intent playIntent(Context context,LocalMedia entry) {return playIntent(context,entry,Collections.singletonList(entry));}
 public static Intent playIntent(Context context,LocalMedia entry,List<LocalMedia> displayed) {
  // Pass only a small token through Binder, even for very large folders. If the process
  // dies before delivery, the selected URI remains a valid single-item fallback.
  pendingQueue=new LocalQueue(displayed,entry);pendingToken=UUID.randomUUID().toString();
  return command(context,PLAY).putExtra("queue",pendingToken).putExtra("uri",entry.uri).putExtra("name",entry.name).putExtra("mime",entry.mime).putExtra("artwork",entry.artwork).putExtra("podcast",entry.podcast).putExtra("publicationDate",entry.publicationDate).putExtra("podcastCoverKey",entry.podcastCoverKey).putExtra("historyDisabled",entry.historyDisabled);
 }
 static Intent prepareParkedIntent(Context context,ParkedPlayback saved,List<LocalMedia> queue){
  return playIntent(context,saved.file,queue).putExtra("position",saved.position)
   .putExtra("resumeParked",true).putExtra("prepareParked",true);
 }
 public static MediaItem item(LocalMedia entry) {
  android.os.Bundle extras=new android.os.Bundle();extras.putString("mime",entry.mime);extras.putString("name",entry.name);extras.putBoolean("podcast",entry.podcast);extras.putBoolean("history_disabled",entry.historyDisabled);extras.putString("artwork",entry.artwork);extras.putString("publicationDate",entry.publicationDate);extras.putString("podcastCoverKey",entry.podcastCoverKey);
  int mediaType=entry.audio()?MediaMetadata.MEDIA_TYPE_MUSIC:MediaMetadata.MEDIA_TYPE_VIDEO;
  if(MediaFallback.podcast(entry))mediaType=MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE;
  MediaMetadata metadata=PlaybackText.metadata(entry.displayName()).setMediaType(mediaType).setExtras(extras).build();
  if(SaavnMusic.is(entry.uri)){
   MediaMetadata.Builder info=metadata.buildUpon().setArtworkUri(SaavnMusic.cover(entry.uri));
   SaavnSong song=SaavnMusic.peek(SaavnMusic.id(entry.uri));
   if(song!=null)PlaybackText.audioMetadata(info,song.title,song.artist);
   metadata=info.build();
  }
  if(MediaFallback.podcast(entry)){
   MediaMetadata.Builder info=PlaybackText.audioMetadata(metadata.buildUpon(),entry.displayFileName(),PodcastTitles.series(entry));
   String cover=ArchiveAudio.knownCover(entry);
   if(!cover.isEmpty())info.setArtworkUri(android.net.Uri.parse(cover));
   metadata=info.build();
  }
  if(entry.audio())metadata=metadata.buildUpon()
   .setArtworkData(PlaybackArtwork.audioPlaceholder(entry),MediaMetadata.PICTURE_TYPE_FRONT_COVER).build();
  MediaItem.Builder item=new MediaItem.Builder().setMediaId(entry.uri).setUri(entry.uri).setMediaMetadata(metadata);
  if(DrLydCatalog.HLS.equals(entry.mime))item.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8);
  return item.build();
 }
 static void refreshLoudness(){
  if(active!=null)active.loudness.updateForOutput();
 }
 private void changed() {RadioPlaybackService.phonePlaybackChanged();sendBroadcast(new Intent(CHANGED).setPackage(getPackageName()));}
 static void stopForSourceSwitch(Context context){LocalAudioService service=active;if(service!=null)service.stopLocalPlayback();else context.stopService(new Intent(context,LocalAudioService.class));}
 static void dismissPlayback(){if(active!=null)active.stopLocalPlayback();}
 private void dismissLocalPlayback(){
  if(current!=null)ParkedPlayback.clearIfSelected(this,current.uri);
  stopLocalPlayback();
 }
 private void stopLocalPlayback(){current=null;queue=Collections.emptyList();pendingQueue=null;pendingToken=null;player.pause();player.stop();player.clearMediaItems();androidx.core.app.ServiceCompat.stopForeground(LocalAudioService.this,androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE);changed();stopSelf();}
 @Override public void onCreate() {
  super.onCreate();AndroidAutoConnection.attach(this);active=this;
  setMediaNotificationProvider(new DismissibleLocalNotifications(this));
  setListener(new MediaSessionService.Listener() {@Override public void onForegroundServiceStartNotAllowedException() {
   if(player!=null) player.pause();android.util.Log.e("StreamLocalPlayback","Android rejected foreground playback");
   UiText.toast(LocalAudioService.this,"Åbn Stream for at genoptage afspilningen.",android.widget.Toast.LENGTH_LONG).show();
  }});
  SubtitleTiming timing=new SubtitleTiming(this);
  timing.setEnableDecoderFallback(true);
  player=new ExoPlayer.Builder(this,timing).setMediaSourceFactory(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(()->new PcloudDataSource(this))).build();timing.attach(player);BluetoothOutputButton.register(this,player);PlaybackTracker.attach(this,player);loudness.updateForOutput();loudness.attach(player);
  player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);player.setHandleAudioBecomingNoisy(true);player.setWakeMode(C.WAKE_MODE_LOCAL);
  session=new MediaSession.Builder(this,player).setId("stream-local-playback").setCallback(SystemPlaybackControls.callback(this::dismissLocalPlayback,null,()->current!=null&&current.audio())).build();addSession(session);
  player.addListener(new Player.Listener() {
   @Override public void onPlayWhenReadyChanged(boolean ready,int reason){if(!ready)refreshPausedNotification();}
   @Override public void onMediaItemTransition(MediaItem item,int reason) {
    if(item==null) {current=null;SystemPlaybackControls.updatePrevious(session,false);changed();return;}
    android.os.Bundle extras=item.mediaMetadata.extras;
    current=new LocalMedia(item.mediaId,extras==null?String.valueOf(item.mediaMetadata.title):extras.getString("name",String.valueOf(item.mediaMetadata.title)),extras==null?"":extras.getString("mime",""),false,extras==null?"":extras.getString("artwork",""),extras!=null&&extras.getBoolean("podcast"),extras==null?"":extras.getString("publicationDate",""));
    if(extras!=null)current=current.withPodcastCover(extras.getString("podcastCoverKey","")).withHistoryDisabled(extras.getBoolean("history_disabled"));
    SystemPlaybackControls.updatePrevious(session,current.audio());
    RecentPlayback.rememberFileQueue(LocalAudioService.this,current,queue);
    if(current.audio()){
     if(!preparingParked||!ParkedPlayback.matchesFile(LocalAudioService.this,current.uri))
      LastAudio.file(LocalAudioService.this,current);
    }else ParkedPlayback.selectFile(LocalAudioService.this,current,player.getCurrentPosition());
    musicArtworkGeneration++;loadMusicArtwork(current);
    session.setSessionActivity(PlaybackNotices.open(LocalAudioService.this,30));changed();
   }
   @Override public void onEvents(Player source,Player.Events events) {boolean audio=current!=null&&current.audio();if(audio)SystemPlaybackControls.updateAudio(session,SystemPlaybackControls.seekButtons(player),true,true);else SystemPlaybackControls.updateVideo(session,SystemPlaybackControls.seekButtons(player));changed();}
   @Override public void onPlayerError(PlaybackException error) {
    android.util.Log.e("StreamLocalPlayback","Local playback failed: "+error.getErrorCodeName(),error);
    if(preparingParked&&!player.getPlayWhenReady()){
     stopLocalPlayback();
     return;
    }
    String message="Filen kan ikke afspilles. Kontrollér filformat og adgang til filen.";
    if(current==null||current.audio()||player.getPlayWhenReady())
     UiText.toast(LocalAudioService.this,message,android.widget.Toast.LENGTH_LONG).show();
    player.pause();androidx.core.app.ServiceCompat.stopForeground(LocalAudioService.this,androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE);changed();
   }
  });
 }

 private void loadMusicArtwork(LocalMedia file){
  if(player.getCurrentMediaItem()==null)return;
  int generation=musicArtworkGeneration;
  musicArtwork.execute(()->{
   if(generation!=musicArtworkGeneration)return;
   boolean streamedSong=SaavnMusic.is(file.uri);
   byte[] data=!file.podcastCoverKey.isEmpty()?sharedPodcastArtwork(file):streamedSong?SaavnMusic.artwork(this,file):OnlinePodcast.episode(file.uri)?podcastArtwork(file):LocalFileArtwork.bytes(this,file);
   SaavnSong song=streamedSong?SaavnMusic.peek(SaavnMusic.id(file.uri)):null;
   if(data==null&&song==null)return;
   new android.os.Handler(getMainLooper()).post(()->{
    if(active!=this||player==null||generation!=musicArtworkGeneration||current==null||!current.uri.equals(file.uri))return;
    MediaItem item=player.getCurrentMediaItem();
    if(item==null)return;
    MediaMetadata.Builder metadata=item.mediaMetadata.buildUpon();
    if(data!=null)metadata.setArtworkData(data,MediaMetadata.PICTURE_TYPE_FRONT_COVER);
    if(song!=null)PlaybackText.audioMetadata(metadata,song.title,song.artist);
    MediaMetadata updated=metadata.build();
    if(!updated.equals(item.mediaMetadata))player.replaceMediaItem(player.getCurrentMediaItemIndex(),item.buildUpon().setMediaMetadata(updated).build());
   });
  });
 }
 private byte[] sharedPodcastArtwork(LocalMedia file){
  Object cover=PodcastFolderCovers.playbackCover(this,file);
  if(!(cover instanceof java.io.File image))return null;
  android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
  options.inJustDecodeBounds=true;
  android.graphics.BitmapFactory.decodeFile(image.getPath(),options);
  options.inSampleSize=Math.max(1,Integer.highestOneBit(Math.max(options.outWidth,options.outHeight)/256));
  options.inJustDecodeBounds=false;
  android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeFile(image.getPath(),options);
  if(bitmap==null)return null;
  try{
   var output=new java.io.ByteArrayOutputStream();
   return bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,output)?output.toByteArray():null;
  }finally{bitmap.recycle();}
 }
 private byte[] podcastArtwork(LocalMedia file){
  try{
   if(ArchiveAudio.isEpisode(file.uri)){
    String cover=ArchiveAudio.knownCover(file);
    if(cover.isEmpty()&&!file.artwork.isEmpty())cover=new ArchiveAudio(ArchiveAudio.client(),new LibraryStore(this).load().archiveApiUrl).resolveCover(file);
    return PlaybackArtwork.remote(this,cover);
   }
   String url=file.artwork.isEmpty()?new DrLydCatalog(DrLydCatalog.client(),new LibraryStore(this).load().podcastApiUrl).resolveArtwork(file):file.artwork;
   return PlaybackArtwork.remote(this,url);
  }catch(Exception unavailable){return null;}
 }
 private void refreshPausedNotification(){if(BluetoothPlayback.waitingForOutput(player))return;PausedNotificationRefresh.update(this,session,2003,()->{PendingIntent toggle=PendingIntent.getService(this,31,command(this,TOGGLE),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);PendingIntent stop=PendingIntent.getService(this,32,command(this,STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);return PlaybackNotification.local(this,session,toggle,stop);});}
 @Override public void onUpdateNotification(MediaSession mediaSession,boolean foregroundRequired){if(BluetoothPlayback.waitingForOutput(player))return;super.onUpdateNotification(mediaSession,foregroundRequired&&mediaSession.getPlayer().getPlayWhenReady());}
 @Override public MediaSession onGetSession(MediaSession.ControllerInfo controller) {return session;}
 @Override public int onStartCommand(Intent intent,int flags,int startId) {
  super.onStartCommand(intent,flags,startId);if(intent==null) return START_NOT_STICKY;
  if(current!=null&&SystemPlaybackControls.seek(player,intent.getAction()))return START_NOT_STICKY;
  if(STOP.equals(intent.getAction())) {dismissLocalPlayback();}
  else if(TOGGLE.equals(intent.getAction())) {preparingParked=false;if(current!=null) {if(player.getPlaybackState()==Player.STATE_ENDED) {player.seekTo(0);player.play();}else if(player.getPlayWhenReady()) player.pause();else {if(player.getPlaybackState()==Player.STATE_IDLE) player.prepare();player.play();}}}
  else if(PREVIOUS.equals(intent.getAction())){if(player.hasPreviousMediaItem())player.seekToPreviousMediaItem();}
  else if(NEXT.equals(intent.getAction())){if(player.hasNextMediaItem())player.seekToNextMediaItem();}
  else if(PLAY.equals(intent.getAction())) {
   boolean prepareOnly=intent.getBooleanExtra("prepareParked",false);
   if(prepareOnly&&(!ParkedPlayback.matchesFile(this,intent.getStringExtra("uri"))||current!=null||CastPlayback.connected(this)||RadioPlaybackService.selectedStation()!=null
     ||RadioPlaybackService.selectedFile()!=null||!Objects.equals(pendingToken,intent.getStringExtra("queue")))){
    if(current==null)stopSelf(startId);
    return START_NOT_STICKY;
   }
   preparingParked=prepareOnly;
   try {
    LocalMedia entry=new LocalMedia(intent.getStringExtra("uri"),intent.getStringExtra("name"),intent.getStringExtra("mime"),false,intent.getStringExtra("artwork"),intent.getBooleanExtra("podcast",false),intent.getStringExtra("publicationDate")).withPodcastCover(intent.getStringExtra("podcastCoverKey")).withHistoryDisabled(intent.getBooleanExtra("historyDisabled",false));
    if(entry.image())throw new IllegalArgumentException("Use image viewer");
    if(SaavnMusic.is(entry.uri))SaavnMusic.load(this);
    boolean resumeParked=intent.getBooleanExtra("resumeParked",false);
    long position=PlaybackHistory.music(entry)?0:Math.max(0,intent.getLongExtra("position",PlaybackHistory.resume(this,entry)));
    LocalQueue queue=pendingQueue!=null&&Objects.equals(pendingToken,intent.getStringExtra("queue"))?pendingQueue:new LocalQueue(Collections.singletonList(entry),entry);
    this.queue=queue.entries;pendingQueue=null;pendingToken=null;if(CastPlayback.connected(this)){PendingIntent castToggle=PendingIntent.getService(this,31,command(this,TOGGLE),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);PendingIntent castStop=PendingIntent.getService(this,32,command(this,STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);startForeground(2003,PlaybackNotification.local(this,session,castToggle,castStop));CastPlayback.playLocal(this,entry,queue.entries,position,resumeParked);stopSelf();return START_NOT_STICKY;}RadioPlaybackService.stopForSourceSwitch(this);
    List<MediaItem> items=new ArrayList<>();boolean network=false;for(LocalMedia file:queue.entries){MediaItem media=item(file);items.add(media);network|=PcloudDocument.is(file.uri)||SaavnMusic.is(file.uri)||OnlinePodcast.episode(file.uri);}player.setWakeMode(network?C.WAKE_MODE_NETWORK:C.WAKE_MODE_LOCAL);
    player.setRepeatMode(Player.REPEAT_MODE_OFF);player.setShuffleModeEnabled(false);player.setMediaItems(items,queue.start,position);
    // Establish foreground immediately, before asynchronous file/decoder preparation.
    PendingIntent toggle=PendingIntent.getService(this,31,command(this,TOGGLE),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    PendingIntent stop=PendingIntent.getService(this,32,command(this,STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    startForeground(2003,PlaybackNotification.local(this,session,toggle,stop));
    player.setPlayWhenReady(!prepareOnly);
    player.prepare();
   } catch(Exception failure) {
    android.util.Log.e("StreamLocalPlayback","Could not start local playback",failure);
    current=null;player.stop();androidx.core.app.ServiceCompat.stopForeground(LocalAudioService.this,androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE);changed();stopSelf();
    if(!prepareOnly)UiText.toast(this,"Kan ikke åbne filen. Vælg filen igen, hvis adgangen er fjernet.",android.widget.Toast.LENGTH_LONG).show();
   }
  }
  return START_NOT_STICKY;
 }
 @Override public void onTaskRemoved(Intent rootIntent) {
  ParkedPlayback.capture(this,null,null);PlaybackShutdown.stopPhone(this);
 }
 @Override public void onDestroy() {musicArtworkGeneration++;musicArtwork.shutdownNow();androidx.core.app.ServiceCompat.stopForeground(this,androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE);if(active==this) active=null;current=null;RadioPlaybackService.phonePlaybackChanged();if(session!=null) session.release();if(player!=null){PlaybackTracker.detach(player);BluetoothOutputButton.unregister(player);loudness.detach();player.release();}changed();AndroidAutoConnection.detach();super.onDestroy();}
}
