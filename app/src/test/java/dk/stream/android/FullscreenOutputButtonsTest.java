package dk.stream.android;

import android.view.View;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class FullscreenOutputButtonsTest {
 @Test public void playbackBadgeShowsAudioOnlyAndCastTogether(){
  var context=RuntimeEnvironment.getApplication();
  var badge=new CastingStatus(context,true);
  var label=(TextView)badge.getChildAt(1);
  badge.show(false,true);
  assertEquals(View.VISIBLE,badge.getVisibility());
  assertEquals(context.getString(R.string.audio_only_status),label.getText());
  badge.show(true,true);
  assertEquals(context.getString(R.string.casting_audio_only_status),label.getText());
  badge.show(true,false);
  assertEquals(context.getString(R.string.casting_status),label.getText());
  badge.show(false,false);
  assertEquals(View.GONE,badge.getVisibility());
 }
 @Test public void muteIconFollowsTheActualMediaVolume(){
  var context=RuntimeEnvironment.getApplication();
  var audio=context.getSystemService(android.media.AudioManager.class);
  int stream=android.media.AudioManager.STREAM_MUSIC;
  var button=new android.widget.ImageButton(context);
  audio.setStreamVolume(stream,4,0);
  PlaybackMute.update(button,null);
  assertEquals(context.getString(R.string.mute_action),button.getContentDescription());

  PlaybackMute.toggle(context,null);
  PlaybackMute.update(button,null);
  assertEquals(context.getString(R.string.unmute_action),button.getContentDescription());

  PlaybackMute.toggle(context,null);
  PlaybackMute.update(button,null);
  assertEquals(4,audio.getStreamVolume(stream));
  assertEquals(context.getString(R.string.mute_action),button.getContentDescription());
  audio.setStreamVolume(stream,0,0);
  PlaybackMute.update(button,null);
  assertEquals(context.getString(R.string.unmute_action),button.getContentDescription());
 }
 @Test public void castMediaCardOpensStreamsFullscreenPlayer(){
  var context=RuntimeEnvironment.getApplication();
  var intent=org.robolectric.Shadows.shadowOf(PlaybackNotices.openCast(context)).getSavedIntent();
  assertEquals(MainActivity.class.getName(),intent.getComponent().getClassName());
  assertTrue(intent.getBooleanExtra("openFullPlayer",false));
  assertTrue(intent.getBooleanExtra("openCastPlayer",false));
 }
 @Test public void castMediaCardDisplaysCurrentContentMetadata(){
  var cast=new com.google.android.gms.cast.MediaMetadata(com.google.android.gms.cast.MediaMetadata.MEDIA_TYPE_MUSIC_TRACK);
  cast.putString(com.google.android.gms.cast.MediaMetadata.KEY_ARTIST,"L.O.C.");
  cast.putString(com.google.android.gms.cast.MediaMetadata.KEY_SUBTITLE,PlaybackText.SOURCE);
  var metadata=CastMediaNotice.mediaMetadata("Momentet",CastMediaNotice.description(cast),
   "https://example.com/cover.jpg",232000);
  assertEquals("Momentet",metadata.getDescription().getTitle().toString());
  assertEquals("L.O.C.",metadata.getDescription().getSubtitle().toString());
  assertEquals("https://example.com/cover.jpg",metadata.getDescription().getIconUri().toString());
  assertEquals(232000,metadata.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION));
 }
 @Test public void castMediaCardAdvertisesOnlyUsableControls(){
  var context=RuntimeEnvironment.getApplication();
  var live=CastMediaNotice.playbackState(context,true,false,false,false,false,0);
  assertEquals(android.media.session.PlaybackState.ACTION_PLAY|android.media.session.PlaybackState.ACTION_PAUSE
   |android.media.session.PlaybackState.ACTION_PLAY_PAUSE,live.getActions());
  assertTrue(live.getCustomActions().isEmpty());

  var episode=CastMediaNotice.playbackState(context,true,false,true,false,true,1200);
  assertEquals(0,episode.getActions()&android.media.session.PlaybackState.ACTION_STOP);
  assertEquals(0,episode.getActions()&android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS);
  assertTrue((episode.getActions()&android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT)!=0);
  assertTrue((episode.getActions()&android.media.session.PlaybackState.ACTION_SEEK_TO)!=0);
  assertEquals(2,episode.getCustomActions().size());
  assertTrue(PlaybackNotices.playerIntent(context).getBooleanExtra("openFullPlayer",false));
 }

 @Test public void unavailableRoutesAreHidden(){
  var context=new android.view.ContextThemeWrapper(RuntimeEnvironment.getApplication(),R.style.AppTheme);
  BluetoothOutputButton bluetooth=new BluetoothOutputButton(context);
  CastOutputButton cast=new CastOutputButton(context);

  assertEquals(View.GONE,bluetooth.getVisibility());
  assertFalse(bluetooth.isEnabled());
  assertEquals(View.GONE,cast.getVisibility());
  assertFalse(cast.isEnabled());

 }

 @Test public void onlyTheFullscreenPlaybackCardHasOutputButtons(){
  var context=new android.view.ContextThemeWrapper(RuntimeEnvironment.getApplication(),R.style.AppTheme);
  var mini=new RadioBar(context,()->{});
  var miniInfo=(android.widget.LinearLayout)mini.getChildAt(0);
  assertEquals(3,miniInfo.getChildCount());

  var bar=new RadioBar(context,()->{},null,()->{});
  var info=(android.widget.LinearLayout)bar.getChildAt(0);
  var outputs=(android.widget.LinearLayout)info.getChildAt(info.getChildCount()-1);
  assertTrue(outputs.getChildAt(0) instanceof AndroidAutoOutputButton);
  assertTrue(outputs.getChildAt(1) instanceof BluetoothOutputButton);
  assertTrue(outputs.getChildAt(2) instanceof CastOutputButton);
  assertEquals(View.GONE,outputs.getChildAt(0).getVisibility());
  assertEquals(View.GONE,outputs.getChildAt(1).getVisibility());
  assertEquals(View.GONE,outputs.getChildAt(2).getVisibility());
 }

 @Test public void tappingParkedRadioOpensFullscreenWithoutStartingPlayback(){
  org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication())
   .grantPermissions("dk.stream.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
  try(var controller=org.robolectric.Robolectric.buildActivity(MainActivity.class).setup()){
   MainActivity activity=controller.get();
   ParkedPlayback.selectRadio(activity,new RadioStation("test","Test FM","https://example.org/radio",""));
   RadioBar card=org.robolectric.util.ReflectionHelpers.getField(activity,"miniBar");
   card.refresh();
   assertEquals(View.VISIBLE,card.getVisibility());

   card.performClick();

   RadioBar fullscreen=org.robolectric.util.ReflectionHelpers.getField(activity,"fullscreenAudio");
   assertNotNull(fullscreen);
   assertEquals(View.VISIBLE,fullscreen.getVisibility());
   assertNull(RadioPlaybackService.selectedStation());
  }
 }

 @Test public void bluetoothAppearsWhenAnAudioDeviceConnects(){
  var context=RuntimeEnvironment.getApplication();
  var manager=context.getSystemService(android.media.AudioManager.class);
  var audio=org.robolectric.Shadows.shadowOf(manager);
  var headphones=org.robolectric.shadows.AudioDeviceInfoBuilder.newBuilder()
   .setType(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build();
  BluetoothOutputButton button=new BluetoothOutputButton(context);
  assertEquals(View.GONE,button.getVisibility());

  audio.setOutputDevices(java.util.List.of(headphones));
  org.robolectric.util.ReflectionHelpers.callInstanceMethod(button,"refresh");
  assertEquals(View.VISIBLE,button.getVisibility());
  assertTrue(button.isEnabled());

  audio.setOutputDevices(java.util.Collections.emptyList());
  org.robolectric.util.ReflectionHelpers.callInstanceMethod(button,"refresh");
  assertEquals(View.GONE,button.getVisibility());
 }

 @Test public void theBlueCastingLabelFollowsTheIcon(){
  var context=new android.view.ContextThemeWrapper(RuntimeEnvironment.getApplication(),R.style.AppTheme);
  CastingStatus status=new CastingStatus(context);
  status.show(true,false);

  assertEquals(View.VISIBLE,status.getVisibility());
  assertTrue(status.getChildAt(0) instanceof android.widget.ImageView);
  TextView label=(TextView)status.getChildAt(1);
  assertEquals(context.getString(R.string.casting_status),label.getText().toString());
  assertEquals(context.getColor(R.color.stream_blue),label.getCurrentTextColor());
  status.show(false,false);
  assertEquals(View.GONE,status.getVisibility());
 }
}
