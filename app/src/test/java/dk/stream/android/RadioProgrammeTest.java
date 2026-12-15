package dk.stream.android;

import android.view.View;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Metadata;
import androidx.media3.common.Player;
import androidx.media3.extractor.metadata.icy.IcyInfo;
import androidx.media3.extractor.metadata.id3.TextInformationFrame;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class RadioProgrammeTest {
 @Test public void streamTitlesUpdateOrClearTheSubtitle(){
  assertNull(RadioProgramme.streamTitle(icy("I dagens udsendelse taler vi om nyheder.")));
  assertNull(RadioProgramme.streamTitle(new Metadata(new TextInformationFrame("TXXX","description",List.of("En beskrivelse.")))));
  assertEquals("Morgenradio",RadioProgramme.streamTitle(new Metadata(new TextInformationFrame("TXXX","programme_title",List.of(" Morgenradio ")))));
  assertEquals("Aftenradio",RadioProgramme.streamTitle(
      new Metadata(new TextInformationFrame("TIT2",null,List.of("Aftenradio")))));
  assertNull(RadioProgramme.streamTitle(icy(null)));
  assertEquals("",RadioProgramme.streamTitle(titleFrame(" ")));
  assertEquals("",RadioProgramme.subtitle(" Test FM ","Test FM"));
 }

 @Test public void knownStationsUseOnlyTheProgrammePartOfTheirStreamMetadata(){
  RadioStation radio4=new RadioStation("4","Radio IIII","https://netradio.radio4.dk/radio4","");
  assertEquals("Station IIII",RadioProgramme.streamTitle(icy("Nu: Station IIII - 17:05: Ingen dumme spørgsmål"),radio4));
  assertEquals("",RadioProgramme.streamTitle(icy("I dagens udsendelse taler vi om nyheder."),radio4));
  RadioStation r8dio=new RadioStation("8","r8Dio","https://s3.radio.co/s7cd1ffe2f/listen","");
  assertEquals("Klunketid",RadioProgramme.streamTitle(icy("Klunketid - Claus Meyer"),r8dio));
  assertEquals("",RadioProgramme.streamTitle(icy("r8Dio - En reklame"),r8dio));
  assertEquals("",RadioProgramme.streamTitle(icy("En beskrivelse uden udsendelsesnavn"),r8dio));
 }

 @Test public void readsProgrammeFromIcyMetadataWithoutStartingPlayback()throws Exception{
  var station=new RadioStation("8","r8Dio","https://s3.radio.co/s7cd1ffe2f/listen","");
  var output=new java.io.ByteArrayOutputStream();
  output.write(new byte[8]);
  output.write(0);
  output.write(new byte[8]);
  byte[] title="StreamTitle='Undskyld vi roder - Rasmus';".getBytes(java.nio.charset.StandardCharsets.UTF_8);
  int units=(title.length+15)/16;
  output.write(units);
  output.write(java.util.Arrays.copyOf(title,units*16));
  assertEquals("Undskyld vi roder",IcyRadioGuide.readProgramme(
   new java.io.ByteArrayInputStream(output.toByteArray()),8,station));
 }
 @Test public void playerShowsProgrammeOnlyWhenTheStationProvidesIt()throws Exception{
  var service=Robolectric.buildService(RadioPlaybackService.class).create();
  try {
   RadioPlaybackService radio=service.get();
   assertTrue(radio.getSessions().contains(radio.onGetSession(null)));
   Player player=ReflectionHelpers.getField(radio,"player");
   Player.Listener listener=ReflectionHelpers.getField(radio,"radioEvents");
   RadioRecoveryState recovery=ReflectionHelpers.getField(radio,"recovery");
   recovery.request(0);
   select(radio,player,"first","Test FM");
   try(var controller=Robolectric.buildActivity(AudioPlayerActivity.class).setup()){
    AudioPlayerActivity activity=controller.get();
    TextView title=ReflectionHelpers.getField(activity,"title");
    TextView subtitle=ReflectionHelpers.getField(activity,"artist");
    assertEquals(View.GONE,subtitle.getVisibility());

    listener.onMetadata(icy("I dagens udsendelse taler vi om nyheder."));
    ReflectionHelpers.callInstanceMethod(activity,"refresh");
    assertEquals(View.GONE,subtitle.getVisibility());

    listener.onMetadata(titleFrame("Morgenradio"));
    ReflectionHelpers.callInstanceMethod(activity,"refresh");
    assertEquals("Test FM",title.getText().toString());
    assertEquals("Morgenradio",subtitle.getText().toString());
    assertEquals(View.VISIBLE,subtitle.getVisibility());
    var metadata=radio.onGetSession(null).getPlayer().getMediaMetadata();
    assertEquals("Test FM",metadata.title);
    assertEquals("Test FM",metadata.displayTitle);
    assertEquals("Morgenradio",metadata.artist);
    assertEquals("Morgenradio",metadata.subtitle);
    assertEquals(PlaybackText.SOURCE,metadata.albumTitle);
    var platformMetadata=ReflectionHelpers.<androidx.media3.session.legacy.MediaMetadataCompat>callStaticMethod(
        Class.forName("androidx.media3.session.LegacyConversions"),"convertToMediaMetadataCompat",
        ReflectionHelpers.ClassParameter.from(androidx.media3.common.MediaMetadata.class,metadata),
        ReflectionHelpers.ClassParameter.from(String.class,"first"),
        ReflectionHelpers.ClassParameter.from(android.net.Uri.class,null),
        ReflectionHelpers.ClassParameter.from(long.class,0L),
        ReflectionHelpers.ClassParameter.from(android.graphics.Bitmap.class,null));
    assertEquals("Test FM",platformMetadata.getString(android.media.MediaMetadata.METADATA_KEY_TITLE));
    assertEquals("Morgenradio",platformMetadata.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE));
    assertEquals(PlaybackText.SOURCE,platformMetadata.getString(android.media.MediaMetadata.METADATA_KEY_ALBUM));
    android.app.Notification notification=ReflectionHelpers.callInstanceMethod(radio,"notification",
        ReflectionHelpers.ClassParameter.from(androidx.media3.session.MediaSession.class,radio.onGetSession(null)));
    assertEquals("Test FM",notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE));
    assertEquals("Morgenradio",notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT));
    assertEquals(R.drawable.ic_previous,notification.actions[0].getIcon().getResId());
    assertEquals(R.drawable.ic_next,notification.actions[2].getIcon().getResId());
    assertEquals(PlaybackText.SOURCE,notification.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT));

    select(radio,player,"second","Anden station");
    ReflectionHelpers.callInstanceMethod(activity,"refresh");
    assertEquals("Anden station",title.getText().toString());
    metadata=radio.onGetSession(null).getPlayer().getMediaMetadata();
    assertEquals("Anden station",metadata.title);
    assertEquals("Anden station",metadata.displayTitle);
    assertEquals("",metadata.artist);
    assertEquals("",metadata.subtitle);
    assertNull(metadata.albumTitle);
    notification=ReflectionHelpers.callInstanceMethod(radio,"notification",
        ReflectionHelpers.ClassParameter.from(androidx.media3.session.MediaSession.class,radio.onGetSession(null)));
    assertNull(notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT));
    assertEquals(View.GONE,subtitle.getVisibility());
   }
  }finally{
   service.destroy();
  }
 }

 @Test public void programmeUpdateRepostsThePlayingNotification(){
  var service=Robolectric.buildService(RadioPlaybackService.class).create();
  try{
   RadioPlaybackService radio=service.get();
   Player player=ReflectionHelpers.getField(radio,"player");
   Player.Listener listener=ReflectionHelpers.getField(radio,"radioEvents");
   RadioRecoveryState recovery=ReflectionHelpers.getField(radio,"recovery");
   recovery.request(0);
   select(radio,player,"first","Test FM");
   player.play();
   var manager=radio.getSystemService(android.app.NotificationManager.class);
   android.app.Notification initial=ReflectionHelpers.callInstanceMethod(radio,"notification",
       ReflectionHelpers.ClassParameter.from(androidx.media3.session.MediaSession.class,radio.onGetSession(null)));
   manager.notify(2001,initial);
   listener.onMetadata(titleFrame("Morgenradio"));
   ReflectionHelpers.callInstanceMethod(radio,"refreshPlayingRadioNotification");
   assertTrue(player.getPlayWhenReady());
   var card=java.util.Arrays.stream(manager.getActiveNotifications())
       .filter(entry->entry.getId()==2001).findFirst().orElseThrow().getNotification();
   assertEquals("Morgenradio",card.extras.getCharSequence(android.app.Notification.EXTRA_TEXT));
   assertEquals(R.drawable.ic_pause,card.actions[1].getIcon().getResId());
   assertTrue(radio.onGetSession(null).getMediaButtonPreferences().isEmpty());
  }finally{
   service.destroy();
  }
 }

 private static Metadata titleFrame(String title){
  return new Metadata(new TextInformationFrame("TIT2",null,List.of(title)));
 }

 private static Metadata icy(String title){
  return new Metadata(new IcyInfo(new byte[0],title,null));
 }

 private static void select(RadioPlaybackService radio,Player player,String id,String name){
  String url="https://example.com/"+id;
  ReflectionHelpers.setField(radio,"current",new RadioStation(id,name,url,""));
  player.setMediaItem(new MediaItem.Builder().setMediaId(id).setUri(url).build());
 }
}
