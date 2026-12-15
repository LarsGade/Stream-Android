package dk.stream.android;

import android.content.Intent;
import androidx.media3.common.Player;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import okhttp3.mockwebserver.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class RadioPlaybackServiceTest {
 @Test public void carPlaybackDisablesVideoTracks(){
  var controller=Robolectric.buildService(RadioPlaybackService.class).create();
  try{
   Player player=controller.get().onGetSession(null).getPlayer();
   assertTrue(player.getTrackSelectionParameters().disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_VIDEO));
  }finally{controller.destroy();}
 }
 @Test public void sourceSwitchClearsThePlayerEvenBeforeTheBoundServiceIsDestroyed(){
  ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();try{service.onStartCommand(RadioPlaybackService.playIntent(service,new RadioStation("old","Old radio","https://example.com/old.mp3","")),0,1);Player retained=service.onGetSession(null).getPlayer();assertTrue(retained.getPlayWhenReady());RadioPlaybackService.stopForSourceSwitch(service);assertSame(retained,service.onGetSession(null).getPlayer());assertEquals(0,retained.getMediaItemCount());assertFalse(retained.getPlayWhenReady());assertNull(RadioPlaybackService.selectedStation());assertFalse(RadioPlaybackService.recovering());retained.play();assertEquals(0,retained.getMediaItemCount());assertFalse(retained.getPlayWhenReady());}finally{controller.destroy();}
 }
 @Test public void taskRemovalStopsPlaybackAndClearsQueue(){
  verifyParkedStation(false);
 }
 @Test public void taskRemovalAlsoParksPausedPlayback(){
  verifyParkedStation(true);
 }
 private void verifyParkedStation(boolean paused){
  ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();
  RadioPlaybackService service=controller.get();
  try{
   RadioStation station=new RadioStation("station","Radio","https://example.com/radio.mp3","");
   service.onStartCommand(RadioPlaybackService.playIntent(service,station),0,1);
   Player player=service.onGetSession(null).getPlayer();
   assertTrue(player.getPlayWhenReady());
   if(paused)player.pause();
   service.onTaskRemoved(new Intent());
   assertFalse(player.getPlayWhenReady());
   assertEquals(0,player.getMediaItemCount());
   assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
   assertNull(RadioPlaybackService.selectedStation());
   assertEquals(station.id,ParkedPlayback.read(service).radio.id);
  }finally{ParkedPlayback.clear(service);controller.destroy();}
 }
 @Test public void transientAudioFocusLossKeepsTheStationAndRespectsManualPause() throws Exception {
  try(MockWebServer server=new MockWebServer()) {
   server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
   ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();
   RadioPlaybackService service=controller.get();
   try {
    RadioStation station=new RadioStation("station","Radio",server.url("/radio.mp3").toString(),"");
    service.onStartCommand(RadioPlaybackService.playIntent(service,station),0,1);
    Player player=service.onGetSession(null).getPlayer();
    android.media.AudioManager audio=service.getSystemService(android.media.AudioManager.class);
    android.media.AudioManager.OnAudioFocusChangeListener focus=org.robolectric.util.ReflectionHelpers.callInstanceMethod(Shadows.shadowOf(audio).getLastAudioFocusRequest().audioFocusRequest,"getOnAudioFocusChangeListener");
    focus.onAudioFocusChange(android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertEquals(Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS,player.getPlaybackSuppressionReason());
    assertTrue(player.getPlayWhenReady());
    assertEquals(station.id,RadioPlaybackService.selectedStation().id);
    focus.onAudioFocusChange(android.media.AudioManager.AUDIOFOCUS_GAIN);
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertEquals(Player.PLAYBACK_SUPPRESSION_REASON_NONE,player.getPlaybackSuppressionReason());
    assertTrue(player.getPlayWhenReady());
    focus.onAudioFocusChange(android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    player.pause();
    focus.onAudioFocusChange(android.media.AudioManager.AUDIOFOCUS_GAIN);
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    assertFalse(player.getPlayWhenReady());
   } finally {controller.destroy();}
  }
 }
 @Test public void pausedNotificationSwipeStopsAndClearsRadio() throws Exception {
  ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();
  try{RadioStation station=new RadioStation("station","Radio","https://example.com/radio.mp3","");service.onStartCommand(RadioPlaybackService.playIntent(service,station),0,1);Player player=service.onGetSession(null).getPlayer();player.pause();
   java.lang.reflect.Method method=RadioPlaybackService.class.getDeclaredMethod("notification",androidx.media3.session.MediaSession.class);method.setAccessible(true);android.app.Notification notification=(android.app.Notification)method.invoke(service,service.onGetSession(null));assertEquals(0,notification.flags&android.app.Notification.FLAG_ONGOING_EVENT);assertNotNull(notification.deleteIntent);notification.contentIntent.send();Intent screen=Shadows.shadowOf(service.getApplication()).getNextStartedActivity();assertEquals(AudioPlayerActivity.class.getName(),screen.getComponent().getClassName());assertEquals(3,notification.actions.length);
   notification.actions[2].actionIntent.send();Intent live=Shadows.shadowOf(service.getApplication()).getNextStartedService();assertEquals(RadioPlaybackService.LIVE,live.getAction());
   notification.deleteIntent.send();Intent dismiss=Shadows.shadowOf(service.getApplication()).getNextStartedService();assertEquals(RadioPlaybackService.STOP,dismiss.getAction());service.onStartCommand(dismiss,0,2);assertEquals(Player.STATE_IDLE,player.getPlaybackState());assertEquals(0,player.getMediaItemCount());assertNull(RadioPlaybackService.selectedStation());assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
  }finally{controller.destroy();}
 }
 @Test public void liveIsAvailableAsASystemSessionCommand() throws Exception {
  ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();
  try{RadioStation station=new RadioStation("station","Radio","https://example.com/radio.mp3","");service.onStartCommand(RadioPlaybackService.playIntent(service,station),0,1);Player player=service.onGetSession(null).getPlayer();player.pause();
   CarRadioCallback callback=org.robolectric.util.ReflectionHelpers.getField(service,"carCallback");androidx.media3.session.SessionCommand live=new androidx.media3.session.SessionCommand(RadioPlaybackService.LIVE,android.os.Bundle.EMPTY);
   assertTrue(callback.onConnect(service.onGetSession(null),null).availableSessionCommands.contains(live));assertEquals(androidx.media3.session.SessionResult.RESULT_SUCCESS,callback.onCustomCommand(service.onGetSession(null),null,live,android.os.Bundle.EMPTY).get().resultCode);assertTrue(player.getPlayWhenReady());assertFalse(RadioPlaybackService.needsLive());
  }finally{controller.destroy();}
 }
 @Test public void pauseUpdatesASwipeableCardWithoutReopeningTheShade(){
  ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();
  try{service.onStartCommand(RadioPlaybackService.playIntent(service,new RadioStation("station","Radio","https://example.com/radio.mp3","")),0,1);service.onGetSession(null).getPlayer().pause();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   android.app.Notification notification=Shadows.shadowOf((android.app.NotificationManager)service.getSystemService(android.content.Context.NOTIFICATION_SERVICE)).getNotification(2001);assertNotNull(notification);assertEquals(0,notification.flags&(android.app.Notification.FLAG_ONGOING_EVENT|android.app.Notification.FLAG_FOREGROUND_SERVICE));assertNotNull(notification.deleteIntent);
  }finally{controller.destroy();}
 }
 @Test public void wideWidgetPausesAndStartsAFreshLivePlayer(){
  ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();
  try{RadioStation station=new RadioStation("station","Radio","https://example.com/radio.mp3","");service.onStartCommand(RadioPlaybackService.playIntent(service,station),0,1);Player player=service.onGetSession(null).getPlayer();player.seekTo(15000);
   Intent toggle=RadioPlaybackService.internalIntent(service,RadioPlaybackService.WIDE_WIDGET_TOGGLE).putExtra("favoriteId",station.id);service.onStartCommand(toggle,0,2);
   assertFalse(player.getPlayWhenReady());assertEquals(station.id,RadioPlaybackService.selectedStation().id);
   assertEquals(1,player.getMediaItemCount());assertFalse(Shadows.shadowOf(service).isStoppedBySelf());
   service.onStartCommand(toggle,0,3);
   Player live=service.onGetSession(null).getPlayer();
   assertNotSame(player,live);assertTrue(live.getPlayWhenReady());assertFalse(RadioPlaybackService.needsLive());
  }finally{controller.destroy();}
 }
 @Test public void serviceStartsForegroundMediaSessionWithStandardPause() throws Exception {
  try(MockWebServer server=new MockWebServer()) {
   server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
   ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();
   try {
    RadioStation station=new RadioStation("station","P1",server.url("/radio.mp3").toString(),"");
    service.onStartCommand(RadioPlaybackService.playIntent(service,station),0,1);Player player=service.onGetSession(null).getPlayer();
    assertTrue(player.getPlayWhenReady());assertEquals("P1",RadioPlaybackService.nowPlaying());assertTrue(RadioPlaybackService.playing(station.id));assertNotNull(Shadows.shadowOf(service).getLastForegroundNotification());
    Intent toggle=RadioPlaybackService.playIntent(service,station).setAction(RadioPlaybackService.TOGGLE);
    service.onStartCommand(toggle,0,2);assertFalse(player.getPlayWhenReady());assertNotEquals(Player.STATE_IDLE,player.getPlaybackState());assertFalse(RadioPlaybackService.playing(station.id));
    service.onStartCommand(toggle,0,3);assertTrue(player.getPlayWhenReady());
    service.onStartCommand(RadioPlaybackService.internalIntent(service,RadioPlaybackService.STOP),0,4);assertEquals("",RadioPlaybackService.nowPlaying());assertEquals(Player.STATE_IDLE,player.getPlaybackState());
   } finally {controller.destroy();}
   assertFalse(RadioPlaybackService.playing("station"));
  }
 }
 @org.robolectric.annotation.Implements(value=LibraryStore.class,isInAndroidSdk=false)
 public static class WidgetLibraryStore {
  static Library library=new Library();
  @org.robolectric.annotation.Implementation
  protected Library load(){return library;}
 }
 @Test @Config(shadows=WidgetLibraryStore.class)
 public void queueWidgetArrowsPreservePausedAndPlayingStates() throws Exception {
  try(MockWebServer server=new MockWebServer()){
   for(int i=0;i<3;i++)server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
   ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();
   RadioPlaybackService service=controller.get();
   try{
    var widgets=Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(service));
    int widget=widgets.createWidget(RadioQueueWidgetProvider.class,R.layout.radio_widget_queue);
    var info=new android.appwidget.AppWidgetProviderInfo();
    info.provider=new android.content.ComponentName(service,RadioQueueWidgetProvider.class);
    widgets.putWidgetInfo(widget,info);
    RadioStation a=new RadioStation("first","First",server.url("/first.mp3").toString(),"");
    RadioStation b=new RadioStation("second","Second",server.url("/second.mp3").toString(),"");
    Library library=new Library();
    library.radioFavorites.add(a);
    library.radioFavorites.add(b);
    WidgetLibraryStore.library=library;
    assertEquals(2,new LibraryStore(service).load().radioFavorites.size());
    assertTrue(RadioQueueWidgetProvider.owns(service,widget));
    RadioQueueWidgetPreferences.bind(service,widget,java.util.List.of(a.id,b.id));
    java.util.function.Function<String,Intent> action=command->RadioPlaybackService.internalIntent(service,command)
     .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,widget);
    Player player=service.onGetSession(null).getPlayer();

    service.onStartCommand(action.apply(RadioPlaybackService.QUEUE_WIDGET_NEXT),0,1);
    assertEquals(b.id,RadioWidgetProvider.favoriteId(service,widget));
    assertFalse(player.getPlayWhenReady());
    service.onStartCommand(action.apply(RadioPlaybackService.QUEUE_WIDGET_TOGGLE),0,2);
    assertTrue(RadioPlaybackService.playing(b.id));
    service.onStartCommand(action.apply(RadioPlaybackService.QUEUE_WIDGET_PREVIOUS),0,3);
    assertTrue(RadioPlaybackService.playing(a.id));
    service.onStartCommand(action.apply(RadioPlaybackService.QUEUE_WIDGET_TOGGLE),0,4);
    service.onStartCommand(action.apply(RadioPlaybackService.QUEUE_WIDGET_NEXT),0,5);
    assertEquals(b.id,RadioWidgetProvider.favoriteId(service,widget));
    assertFalse(player.getPlayWhenReady());
    service.onStartCommand(action.apply(RadioPlaybackService.QUEUE_WIDGET_TOGGLE),0,6);
    assertTrue(RadioPlaybackService.playing(b.id));
   }finally{controller.destroy();WidgetLibraryStore.library=null;}
  }
 }
 @Test public void widgetBrieflyShowsPauseAndKeepsTheStation() throws Exception {
  try(MockWebServer server=new MockWebServer()) {
   server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
   ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();
   try {
    int widgetId=Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(service)).createWidget(RadioWidgetProvider.class,R.layout.radio_widget);
    RadioStation station=new RadioStation("station","DR P1",server.url("/radio.mp3").toString(),"");
    Intent toggle=RadioPlaybackService.playIntent(service,station).setAction(RadioPlaybackService.WIDGET_TOGGLE).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,widgetId);service.onStartCommand(toggle,0,1);
    android.content.Context context=service.getApplicationContext();android.view.View widget=RadioWidgetProvider.views(service,widgetId,station).apply(context,new android.widget.FrameLayout(context));
    assertEquals(service.getString(R.string.pause_action),widget.findViewById(R.id.widget_play).getContentDescription());
    assertEquals(1,((android.widget.ViewFlipper)widget.findViewById(R.id.widget_feedback)).getDisplayedChild());assertEquals(R.drawable.ic_play,Shadows.shadowOf(((android.widget.ImageView)widget.findViewById(R.id.widget_play)).getDrawable()).getCreatedFromResId());
    service.onStartCommand(toggle,0,2);assertFalse(RadioPlaybackService.playing(station.id));assertEquals(station.displayName(),RadioPlaybackService.nowPlaying());assertEquals(1,service.onGetSession(null).getPlayer().getMediaItemCount());assertFalse(Shadows.shadowOf(service).isStoppedBySelf());
    widget=RadioWidgetProvider.views(service,widgetId,station).apply(context,new android.widget.FrameLayout(context));assertEquals(R.drawable.ic_pause,Shadows.shadowOf(((android.widget.ImageView)widget.findViewById(R.id.widget_play)).getDrawable()).getCreatedFromResId());
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1100));widget=RadioWidgetProvider.views(service,widgetId,station).apply(context,new android.widget.FrameLayout(context));assertEquals(0,((android.widget.ViewFlipper)widget.findViewById(R.id.widget_feedback)).getDisplayedChild());
   } finally {controller.destroy();}
  }
 }
 @Test public void mediaNotificationPublishesArtworkAndSessionTokenAndTransportControls() throws Exception {
  try(MockWebServer server=new MockWebServer()) {
   server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();
   try {
    RadioStation station=new RadioStation("station","DR P1",server.url("/radio.mp3").toString(),"");service.onStartCommand(RadioPlaybackService.playIntent(service,station),0,1);
    androidx.media3.session.MediaSession session=service.onGetSession(null);assertNotNull(session.getPlayer().getMediaMetadata().artworkData);assertEquals("DR P1",session.getPlayer().getMediaMetadata().title.toString());
    java.lang.reflect.Method method=RadioPlaybackService.class.getDeclaredMethod("notification",androidx.media3.session.MediaSession.class);method.setAccessible(true);android.app.Notification notification=(android.app.Notification)method.invoke(service,session);
    assertEquals(0xFF3686FF,notification.color);assertTrue(notification.extras.getBoolean("android.colorized"));assertEquals(android.app.Notification.VISIBILITY_PUBLIC,notification.visibility);assertNotNull(notification.extras.getParcelable(android.app.Notification.EXTRA_MEDIA_SESSION));assertEquals("android.app.Notification$MediaStyle",notification.extras.getString(android.app.Notification.EXTRA_TEMPLATE));assertEquals(2,notification.actions.length);assertEquals(service.getString(R.string.play_action),notification.actions[0].title);assertEquals(service.getString(R.string.stop_action),notification.actions[1].title);assertNotNull(notification.getLargeIcon());
    notification.actions[0].actionIntent.send();Intent action=Shadows.shadowOf(service.getApplication()).getNextStartedService();assertEquals(RadioPlaybackService.LIVE,action.getAction());service.onStartCommand(action,0,2);assertTrue(service.onGetSession(null).getPlayer().getPlayWhenReady());
    action=RadioPlaybackService.internalIntent(service,RadioPlaybackService.STOP);service.onStartCommand(action,0,4);assertEquals("",RadioPlaybackService.nowPlaying());
   } finally {controller.destroy();}
  }
 }
 @Test @Config(sdk={28,36,37},shadows=PublishedMediaSession.class) public void standardSystemMediaControlsPublishPlayAndPauseAndAcceptBoth() throws Exception {
  try(MockWebServer server=new MockWebServer()) {
   server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
   ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();
   try {
    RadioStation station=new RadioStation("station","DR P1",server.url("/live.mp3").toString(),"");service.onStartCommand(RadioPlaybackService.playIntent(service,station),0,1);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    androidx.media3.session.MediaSession session=service.onGetSession(null);assertTrue(session.getPlayer().isCommandAvailable(Player.COMMAND_PLAY_PAUSE));
    android.os.Bundle hints=new android.os.Bundle();hints.putBoolean("androidx.media3.session.MediaNotificationManager",true);
    androidx.media3.session.MediaController phone=await(new androidx.media3.session.MediaController.Builder(service,session.getToken()).setConnectionHints(hints).buildAsync());
    try {
     android.media.session.PlaybackState state=PublishedMediaSession.lastState;assertNotNull(state);
     assertTrue((state.getActions() & (android.media.session.PlaybackState.ACTION_PAUSE|android.media.session.PlaybackState.ACTION_PLAY_PAUSE))!=0);
     assertTrue(phone.isCommandAvailable(Player.COMMAND_PLAY_PAUSE));assertTrue(phone.getCustomLayout().isEmpty());assertTrue(state.getCustomActions().isEmpty());
     assertTrue(session.getPlayer().getPlayWhenReady());phone.pause();
     long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
     while(session.getPlayer().getPlayWhenReady() && System.nanoTime()<deadline) {Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();Thread.sleep(10);}
     assertFalse(session.getPlayer().getPlayWhenReady());assertNotEquals(Player.STATE_IDLE,session.getPlayer().getPlaybackState());
     assertTrue(phone.isCommandAvailable(Player.COMMAND_PLAY_PAUSE));
     assertTrue((PublishedMediaSession.lastState.getActions() & (android.media.session.PlaybackState.ACTION_PLAY|android.media.session.PlaybackState.ACTION_PLAY_PAUSE))!=0);
     phone.play();deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
     while(!session.getPlayer().getPlayWhenReady() && System.nanoTime()<deadline) {Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();Thread.sleep(10);}
     assertTrue(session.getPlayer().getPlayWhenReady());
    } finally {phone.release();}
   } finally {controller.destroy();}
  }
 }
 @org.robolectric.annotation.Implements(android.media.session.MediaSession.class)
 public static class PublishedMediaSession extends org.robolectric.shadows.ShadowMediaSession {
  static android.media.session.PlaybackState lastState;
  @org.robolectric.annotation.Implementation protected void setPlaybackState(android.media.session.PlaybackState state) {lastState=state;}
 }
 private static <T> T await(com.google.common.util.concurrent.ListenableFuture<T> future) throws Exception {
  long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(8);
  while(!future.isDone() && System.nanoTime()<deadline) {Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();Thread.sleep(10);}
  return future.get(1,java.util.concurrent.TimeUnit.SECONDS);
 }
 @Test public void liveReloadsPausedStreamAtZeroWithoutChangingStationOrStandardControls() throws Exception {
  try(MockWebServer server=new MockWebServer()) {
   server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
   ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();
   try {
    RadioStation station=new RadioStation("station","DR P1",server.url("/live.mp3").toString(),"");service.onStartCommand(RadioPlaybackService.playIntent(service,station),0,1);
    Player player=service.onGetSession(null).getPlayer();player.seekTo(95000);player.pause();assertFalse(player.getPlayWhenReady());assertEquals(95000,player.getCurrentPosition());
    // Exported service ignores a forged Live command just like the other private transport intents.
    service.onStartCommand(new Intent(service,RadioPlaybackService.class).setAction(RadioPlaybackService.LIVE),0,2);assertFalse(player.getPlayWhenReady());assertEquals(95000,player.getCurrentPosition());
    androidx.media3.common.MediaItem before=player.getCurrentMediaItem();service.onStartCommand(RadioPlaybackService.internalIntent(service,RadioPlaybackService.LIVE),0,3);
    assertTrue(player.getPlayWhenReady());assertEquals(0,player.getCurrentPosition());assertEquals(before,player.getCurrentMediaItem());assertEquals("DR P1",RadioPlaybackService.nowPlaying());assertTrue(player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE));
    player.seekTo(45000);service.onStartCommand(RadioPlaybackService.internalIntent(service,RadioPlaybackService.LIVE),0,4);assertEquals(0,player.getCurrentPosition());assertTrue(player.getPlayWhenReady());
   } finally {controller.destroy();}
  }
 }
 @Test public void liveWithoutStationStopsCleanly() {
  ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();
  try {RadioPlaybackService service=controller.get();service.onStartCommand(RadioPlaybackService.internalIntent(service,RadioPlaybackService.LIVE),0,1);assertEquals("",RadioPlaybackService.nowPlaying());assertTrue(Shadows.shadowOf(service).isStoppedBySelf());} finally {controller.destroy();}
 }
 @Test public void invalidStationStopsCleanly() {
  ServiceController<RadioPlaybackService> controller=Robolectric.buildService(RadioPlaybackService.class).create();RadioPlaybackService service=controller.get();
  try {service.onStartCommand(RadioPlaybackService.internalIntent(service,RadioPlaybackService.PLAY).putExtra("station","not-json"),0,1);assertEquals("",RadioPlaybackService.nowPlaying());assertTrue(Shadows.shadowOf(service).isStoppedBySelf());} finally {controller.destroy();}
 }
}
