package dk.stream.android;

import android.content.Context;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.media3.common.*;
import androidx.media3.session.*;
import androidx.media3.session.MediaLibraryService.*;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.*;
import java.util.*;

/** All disk and Radio Browser work happens outside the media session's main thread. */
@androidx.media3.common.util.UnstableApi
public final class CarRadioCallback implements MediaLibrarySession.Callback {
 private static final long AUTOPLAY_TIMEOUT_MS=20000;
 private final Handler main=new Handler(Looper.getMainLooper());
 private long firstCarConnectionAt;
 private int connectionGeneration;
 private boolean closed;
 private Runnable phonePlaybackChanged=()->{};
 private Runnable useOwnPlayer=()->{};

 void setPlaybackBridge(Runnable phonePlaybackChanged,Runnable useOwnPlayer){
  this.phonePlaybackChanged=phonePlaybackChanged;
  this.useOwnPlayer=useOwnPlayer;
 }
 boolean hasCarController(){return !carConnections.isEmpty();}
 private final Set<MediaSession.ControllerInfo> carConnections=new HashSet<>();
 private final CarRadioCatalog catalog;private final Runnable liveAction,previousAction,nextAction,fileStopAction;
 private final ListeningExecutorService worker=MoreExecutors.listeningDecorator(java.util.concurrent.Executors.newSingleThreadExecutor());
 public CarRadioCallback(CarRadioCatalog catalog) {this(catalog,null);}
 public CarRadioCallback(CarRadioCatalog catalog,Runnable liveAction){this(catalog,liveAction,null,null);}
 public CarRadioCallback(CarRadioCatalog catalog,Runnable liveAction,Runnable previousAction,Runnable nextAction){this(catalog,liveAction,previousAction,nextAction,null);}
 CarRadioCallback(CarRadioCatalog catalog,Runnable liveAction,Runnable previousAction,Runnable nextAction,Runnable fileStopAction){
  this.catalog=catalog;this.liveAction=liveAction;this.previousAction=previousAction;this.nextAction=nextAction;this.fileStopAction=fileStopAction;
 }
 public static java.util.List<CommandButton> liveButtons(){return java.util.Collections.emptyList();}
 public static java.util.List<CommandButton> transportButtons(){return java.util.Collections.emptyList();}
 public void close() {closed=true;main.removeCallbacksAndMessages(null);carConnections.clear();worker.shutdownNow();}
 public void startPageChanged(MediaLibrarySession session){
  if(session==null||worker.isShutdown())return;
  worker.submit(()->{try{
   Map<String,Integer> counts=new LinkedHashMap<>();
   for(String page:List.of(AndroidAutoPages.ROOT,AndroidAutoPages.START,AndroidAutoPages.RADIO_MENU,AndroidAutoPages.MUSIC_MENU,AndroidAutoPages.PODCAST_MENU,AndroidAutoPages.TV))
    counts.put(page,catalog.children(page,0,Integer.MAX_VALUE).size());
   androidx.core.content.ContextCompat.getMainExecutor(catalog.context()).execute(()->{
    if(!closed)counts.forEach((page,count)->session.notifyChildrenChanged(page,count,null));
   });
  }catch(Exception unavailable){}});
 }

 void musicRecentsChanged(MediaLibrarySession session){
  if(session==null||worker.isShutdown())return;
  worker.submit(()->{try{
   String recent=AndroidAutoPages.MUSIC+"-all";
   int count=catalog.children(recent,0,Integer.MAX_VALUE).size();
   int menuCount=catalog.children(AndroidAutoPages.MUSIC_MENU,0,Integer.MAX_VALUE).size();
   androidx.core.content.ContextCompat.getMainExecutor(catalog.context()).execute(()->{
    if(closed)return;
    session.notifyChildrenChanged(recent,count,null);
    session.notifyChildrenChanged(AndroidAutoPages.MUSIC_MENU,menuCount,null);
   });
  }catch(Exception unavailable){}});
 }

 @Override public MediaSession.ConnectionResult onConnect(MediaSession session,MediaSession.ControllerInfo controller) {
  if(liveAction==null)return MediaSession.ConnectionResult.accept(MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS,MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS);
  if(carController(session,controller)&&AndroidAutoConnection.streamDetached())
   return MediaSession.ConnectionResult.accept(SessionCommands.EMPTY,Player.Commands.EMPTY);
  return SystemPlaybackControls.connection(session,controller,carCommands(),true);
 }
 private SessionCommands carCommands(){
  SessionCommands.Builder commands=MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon();
  if(fileStopAction!=null)SystemPlaybackControls.addSeekCommands(commands);
  return commands.build();
 }
 void updateCarCommands(MediaSession session){
  boolean disconnected=AndroidAutoConnection.streamDetached();
  for(MediaSession.ControllerInfo controller:carConnections){
   session.setAvailableCommands(controller,disconnected?SessionCommands.EMPTY:carCommands(),
    disconnected?Player.Commands.EMPTY:SystemPlaybackControls.playerCommands(true));
  }
 }
 private boolean carController(MediaSession session,MediaSession.ControllerInfo controller){return session.isAutomotiveController(controller)||session.isAutoCompanionController(controller)||"com.google.android.projection.gearhead".equals(controller.getPackageName());}
 private boolean playingPhoneAudio(MediaSession session){
  return session.getPlayer()==LocalAudioService.player();
 }
 private void alignLastSelection(MediaSession session,MediaSession.ControllerInfo controller){
  if(!carController(session,controller)||playingPhoneAudio(session))return;
  LastAudioSelection selection=LastAudio.read(catalog.context());
  MediaItem current=session.getPlayer().getCurrentMediaItem();
  if(selection==null||current==null||CarTvCatalog.item(current))return;
  LocalMedia file=CarAudioCatalog.file(current);
  String key=file!=null?"file:"+file.uri:current.mediaId.startsWith(CarRadioCatalog.PREFIX)
   ?current.mediaId:"radio:"+current.mediaId;
  if(!selection.key().equals(key)){
   session.getPlayer().pause();
   session.getPlayer().clearMediaItems();
  }
 }
 @Override public void onPostConnect(MediaSession session,MediaSession.ControllerInfo controller){
  if(!carController(session,controller))return;
  boolean first=carConnections.isEmpty();
  carConnections.add(controller);
  phonePlaybackChanged.run();
  if(first){
   AndroidAutoConnection.refresh();
   if(AndroidAutoConnection.projected())projectionChanged(session);
  }
 }

 private record ResumePlan(MediaSession.MediaItemsWithStartPosition replacement){}
 private String currentKey(MediaSession session){
  MediaItem item=session.getPlayer().getCurrentMediaItem();
  if(item==null)return null;
  if(playingPhoneAudio(session))return "file:"+item.mediaId;
  if(CarTvCatalog.item(item))return "tv:"+item.mediaId;
  LocalMedia file=CarAudioCatalog.file(item);
  if(file!=null)return "file:"+file.uri;
  return item.mediaId.startsWith(CarRadioCatalog.PREFIX)?item.mediaId:"radio:"+item.mediaId;
 }

 // The projection can reconnect without Media3 creating a new controller.
 void projectionChanged(MediaSession session){
  int connection=++connectionGeneration;
  main.removeCallbacksAndMessages(null);
  if(closed||!CarStartup.shouldResume(AndroidAutoConnection.projected(),
    AndroidAutoConnection.streamDetached(),session.getPlayer().getPlayWhenReady()||BluetoothPlayback.hasActivePlayback()))return;
  firstCarConnectionAt=SystemClock.elapsedRealtime();
  BluetoothPlayback.outputChanged();
  PlaybackTracker.flushAll();
  CastHistory.capture(true);
  String initial=currentKey(session);
  ListenableFuture<ResumePlan> resume=worker.submit(()->{
   if(!new LibraryStore(catalog.context()).load().androidAutoAutoPlay)return null;
   LastAudioSelection last=LastAudio.read(catalog.context());
   if(last==null)return null;
   return new ResumePlan(CarStartup.reuseQueue(initial,last.key())?null:lastSelection());
  });
  Futures.addCallback(resume,new FutureCallback<ResumePlan>(){
   public void onSuccess(ResumePlan plan){
    if(plan==null)return;
    resumeAfterProjection(session,initial,plan,connection);
   }
   public void onFailure(Throwable failure){android.util.Log.w("StreamAuto","Cannot restore last selection",failure);}
  },androidx.core.content.ContextCompat.getMainExecutor(catalog.context()));
 }
 private void resumeAfterProjection(MediaSession session,String initial,ResumePlan plan,int connection){
  if(closed||connection!=connectionGeneration||AndroidAutoConnection.streamDetached()
    ||!Objects.equals(currentKey(session),initial)||!AndroidAutoConnection.projected()||BluetoothPlayback.hasActivePlayback()
    ||ExternalOutputState.pending()||CastPlayback.connected(catalog.context())||session.getPlayer().getPlayWhenReady()
    ||LocalAudioService.player()!=null&&LocalAudioService.player().getPlayWhenReady())return;
  if(!AndroidAutoConnection.readyForPlayback()){
   if(SystemClock.elapsedRealtime()-firstCarConnectionAt<AUTOPLAY_TIMEOUT_MS)
    main.postDelayed(()->resumeAfterProjection(session,initial,plan,connection),100);
   return;
  }
  var selection=plan.replacement();
  if(selection!=null){
   if(playingPhoneAudio(session))useOwnPlayer.run();
   LocalMedia selected=CarAudioCatalog.file(selection.mediaItems.get(selection.startIndex));
   long position=selected==null?selection.startPositionMs:PlaybackHistory.carMark(catalog.context(),selected).resume();
   session.getPlayer().setMediaItems(selection.mediaItems,selection.startIndex,position);
  }
  Player player=session.getPlayer();
  if(selection==null&&initial!=null&&initial.startsWith("file:")){
   LocalMedia file=playingPhoneAudio(session)?LocalAudioService.current():CarAudioCatalog.file(player.getCurrentMediaItem());
   if(file!=null&&!file.historyDisabled){
    PlaybackMark saved=PlaybackHistory.carMark(catalog.context(),file);
    if(saved.hasPosition&&saved.resume()!=player.getCurrentPosition())player.seekTo(saved.resume());
   }
  }
  if(player.getPlaybackState()==Player.STATE_ENDED)player.seekToDefaultPosition();
  try{
   if(player.getPlaybackState()==Player.STATE_IDLE)player.prepare();
   player.play();
  }catch(IllegalStateException unavailable){
   android.util.Log.w("StreamAuto","Playback unavailable",unavailable);
  }
 }

 @Override public void onDisconnected(MediaSession session,MediaSession.ControllerInfo controller){
  if(carConnections.remove(controller)){
   if(carConnections.isEmpty()){
    connectionGeneration++;
    main.removeCallbacksAndMessages(null);
    BluetoothPlayback.pauseForCarDisconnect();
    session.getPlayer().pause();
   }
   phonePlaybackChanged.run();
  }
 }
 @Override public int onPlayerCommandRequest(MediaSession session,MediaSession.ControllerInfo controller,int command){
  if(AndroidAutoConnection.streamDetached()&&carController(session,controller))return SessionError.ERROR_INVALID_STATE;
  if(command==Player.COMMAND_PLAY_PAUSE){
   if(ExternalOutputState.pending())return SessionError.ERROR_INVALID_STATE;
   if(!session.getPlayer().getPlayWhenReady()&&AndroidAutoConnection.blockStart(session,controller))
    return SessionError.ERROR_INVALID_STATE;
  }
  if(command==Player.COMMAND_CHANGE_MEDIA_ITEMS&&playingPhoneAudio(session))return SessionError.ERROR_NOT_SUPPORTED;
  if(command==Player.COMMAND_PLAY_PAUSE)alignLastSelection(session,controller);
  return SessionResult.RESULT_SUCCESS;
 }
 private MediaSession.MediaItemsWithStartPosition lastSelection()throws Exception{
  if(ExternalOutputState.pending())throw new IllegalStateException("Ekstern overdragelse i gang.");
  Context context=catalog.context();
  LastAudioSelection selected=LastAudio.read(context);
  if(selected==null)throw new IllegalStateException("Ingen tidligere lydafspilning.");
  List<MediaItem> queue;
  int start=0;
  long position=C.TIME_UNSET;
  if(selected.file!=null){
   queue=catalog.resumeAudioQueue(selected.file);
   String uri=selected.file.uri;
   while(!CarAudioCatalog.file(queue.get(start)).uri.equals(uri))start++;
   position=PlaybackHistory.carMark(context,selected.file).resume();
  }else{
   MediaItem station=catalog.resumeRadio(selected.radio);
   queue=catalog.radioQueue(station);
   while(!queue.get(start).mediaId.equals(station.mediaId))start++;
  }
  return new MediaSession.MediaItemsWithStartPosition(queue,start,position);
 }
 @Override public ListenableFuture<MediaSession.MediaItemsWithStartPosition> onPlaybackResumption(MediaSession session,MediaSession.ControllerInfo controller){
  if(ExternalOutputState.pending()||AndroidAutoConnection.blockStart(session,controller))
   return Futures.immediateFailedFuture(new IllegalStateException("Afventer lydforbindelse."));
  PlaybackTracker.flushAll();
  CastHistory.capture(true);
  if(controller==null)return worker.submit(this::lastSelection);
  int connection=connectionGeneration;
  return Futures.transform(worker.submit(this::lastSelection),selection->{
   if(closed||connection!=connectionGeneration||AndroidAutoConnection.blockStart(session,controller))
    throw new IllegalStateException("Lydforbindelsen blev ændret.");
   return selection;
  },androidx.core.content.ContextCompat.getMainExecutor(catalog.context()));
 }
 @Override public ListenableFuture<SessionResult> onCustomCommand(MediaSession session,MediaSession.ControllerInfo controller,SessionCommand command,Bundle args){
  if(session.isMediaNotificationController(controller)&&SystemPlaybackControls.handleTrackCommand(session.getPlayer(),command.customAction))
   return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
  if(playingPhoneAudio(session)&&SystemPlaybackControls.seek(session.getPlayer(),command.customAction))
   return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
  if(fileStopAction!=null&&CarAudioCatalog.file(session.getPlayer().getCurrentMediaItem())!=null){
   if(SystemPlaybackControls.STOP.equals(command.customAction)){fileStopAction.run();return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));}
   if(SystemPlaybackControls.seek(session.getPlayer(),command.customAction))return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
  }
  if(liveAction!=null&&RadioPlaybackService.LIVE.equals(command.customAction)){liveAction.run();return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));}
  if(previousAction!=null&&RadioPlaybackService.PREVIOUS.equals(command.customAction)){previousAction.run();return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));}
  if(nextAction!=null&&RadioPlaybackService.NEXT.equals(command.customAction)){nextAction.run();return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));}
  return Futures.immediateFuture(new SessionResult(SessionError.ERROR_NOT_SUPPORTED));
 }
 @Override public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(MediaLibrarySession session,MediaSession.ControllerInfo controller,LibraryParams params) {
  Bundle extras=new Bundle();extras.putBoolean("android.media.browse.SEARCH_SUPPORTED",true);AndroidAutoPages.preferListLayout(extras);
  return Futures.immediateFuture(LibraryResult.ofItem(CarRadioCatalog.folder(AndroidAutoPages.START,"Stream"),new LibraryParams.Builder().setExtras(extras).build()));
 }
 @Override public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetChildren(MediaLibrarySession session,MediaSession.ControllerInfo controller,String parent,int page,int pageSize,LibraryParams params) {
  return worker.submit(()->{try {return LibraryResult.ofItemList(catalog.children(parent,page,pageSize),params);} catch(IllegalArgumentException e) {return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE);} catch(Exception e) {return LibraryResult.ofError(SessionError.ERROR_IO);}});
 }
 @Override public ListenableFuture<LibraryResult<MediaItem>> onGetItem(MediaLibrarySession session,MediaSession.ControllerInfo controller,String id) {
  return worker.submit(()->{try {if(CarTvCatalog.id(id))return LibraryResult.ofItem(catalog.tv.resolve(id,false),null);if(id.startsWith(CarAudioCatalog.FILE)||id.startsWith(CarAudioCatalog.FOLDER))return LibraryResult.ofItem(catalog.audioBrowseItem(id),null);if(AndroidAutoPages.folder(id))return LibraryResult.ofItem(CarRadioCatalog.folder(id,CarRadioCatalog.ROOT.equals(id)?"Alle sider":AndroidAutoPages.browseLabel(id)),null);return LibraryResult.ofItem(catalog.item(catalog.resolve(id),false),null);} catch(Exception e) {return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE);}});
 }
 @Override public ListenableFuture<LibraryResult<Void>> onSubscribe(MediaLibrarySession session,MediaSession.ControllerInfo controller,String parent,LibraryParams params) {
  if(!AndroidAutoPages.folder(parent)) return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE));
  return Futures.immediateFuture(LibraryResult.ofVoid(params));
 }
 private String lastSearchQuery="";
 private List<MediaItem> lastSearchResults=Collections.emptyList();
 private long lastSearchTime;

 @Override public ListenableFuture<LibraryResult<Void>> onSearch(MediaLibrarySession session,MediaSession.ControllerInfo controller,String query,LibraryParams params) {
  return worker.submit(()->{try {
   lastSearchResults=catalog.search(query);
   lastSearchQuery=query;
   lastSearchTime=android.os.SystemClock.elapsedRealtime();
   int count=lastSearchResults.size();
   if(session!=null&&controller!=null)new android.os.Handler(android.os.Looper.getMainLooper())
    .post(()->{if(!closed)session.notifySearchResultChanged(controller,query,count,params);});
   return LibraryResult.ofVoid(params);
  }catch(Exception e){return LibraryResult.ofError(SessionError.ERROR_IO);}});
 }
 @Override public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetSearchResult(MediaLibrarySession session,MediaSession.ControllerInfo controller,String query,int page,int pageSize,LibraryParams params) {
  if(page<0||pageSize<1)return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE));
  return worker.submit(()->{try {
   boolean fresh=query.equals(lastSearchQuery)&&android.os.SystemClock.elapsedRealtime()-lastSearchTime<30000;
   List<MediaItem> items=fresh?lastSearchResults:catalog.search(query);
   long start=(long)page*pageSize;
   return LibraryResult.ofItemList(start>=items.size()?Collections.emptyList():items.subList((int)start,(int)Math.min(items.size(),start+pageSize)),params);
  }catch(Exception e){return LibraryResult.ofError(SessionError.ERROR_IO);}});
 }
 @Override public ListenableFuture<MediaSession.MediaItemsWithStartPosition> onSetMediaItems(MediaSession session,MediaSession.ControllerInfo controller,List<MediaItem> items,int index,long position){
  var selection=Futures.transform(onAddMediaItems(session,controller,items),resolved->{
   int start=Math.max(0,index);
   if(resolved.size()==1){
    MediaItem selected=resolved.get(0);
    if(CarAudioCatalog.file(selected)!=null)resolved=catalog.audioQueue(selected.mediaId);
    else if(CarTvCatalog.item(selected)){
     try{
      List<MediaItem> channels=catalog.tv.list(true);
      if(channels.stream().anyMatch(channel->channel.mediaId.equals(selected.mediaId)))resolved=channels;
     }catch(Exception unavailable){}
    }else if(selected.mediaId.startsWith(CarRadioCatalog.PREFIX)){
     try{resolved=catalog.radioQueue(selected);}catch(Exception unavailable){}
    }
    start=0;
    for(int i=0;i<resolved.size();i++)if(resolved.get(i).mediaId.equals(selected.mediaId)){start=i;break;}
   }
   long resume=position;
   if(start<resolved.size()){
    LocalMedia file=CarAudioCatalog.file(resolved.get(start));
    if(resolved.get(start).mediaId.startsWith(CarRadioCatalog.PREFIX))resume=C.TIME_UNSET;
    else if(file!=null&&(resume==C.TIME_UNSET||resume==0))resume=PlaybackHistory.carMark(catalog.context(),file).resume();
   }
   return new MediaSession.MediaItemsWithStartPosition(resolved,start,resume);
  },MoreExecutors.directExecutor());
  if(session==null)return selection;
  return Futures.transform(selection,value->{
   if(!closed&&!value.mediaItems.isEmpty()&&playingPhoneAudio(session))useOwnPlayer.run();
   return value;
  },androidx.core.content.ContextCompat.getMainExecutor(catalog.context()));
 }
 @Override public ListenableFuture<List<MediaItem>> onAddMediaItems(MediaSession session,MediaSession.ControllerInfo controller,List<MediaItem> items) {
  return worker.submit(()->{List<MediaItem> resolved=new ArrayList<>();for(MediaItem item:items) {
   String id=item.mediaId;if(id.startsWith(CarAudioCatalog.FILE)){resolved.add(CarAudioCatalog.playable(catalog.context(),id));continue;}
   if(item.requestMetadata.searchQuery!=null) {String query=item.requestMetadata.searchQuery;String exact=null;for(RadioStation station:catalog.favorites()) if(LocalChannelLogos.key(station.displayName()).equals(LocalChannelLogos.key(query))) {exact=CarRadioCatalog.PREFIX+station.id;break;}
    List<MediaItem> results=exact==null?catalog.search(query):java.util.Collections.singletonList(new MediaItem.Builder().setMediaId(exact).build());if(results.isEmpty()) throw new IllegalArgumentException("No matching station");id=results.get(0).mediaId;}
   if(CarTvCatalog.id(id)){
    if(session!=null&&controller!=null&&!carController(session,controller))throw new IllegalArgumentException("TV is available to car controllers.");
    resolved.add(catalog.tv.resolve(id,true));
   }else resolved.add(id.startsWith(CarAudioCatalog.FILE)?CarAudioCatalog.playable(catalog.context(),id):catalog.item(catalog.resolve(id),true));
  }return resolved;});
 }
}
