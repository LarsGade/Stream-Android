package dk.stream.android;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import okhttp3.mockwebserver.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class RadioSessionPlayerTest {
 @Test public void standardPausePreservesPositionAndPlaybackState() throws Exception {
  try(MockWebServer server=new MockWebServer()) {
   server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
   ExoPlayer delegate=new ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build();RadioSessionPlayer player=new RadioSessionPlayer(delegate,()->{});
   try {
    delegate.setMediaItem(MediaItem.fromUri(server.url("/live.mp3").toString()));player.play();delegate.seekTo(95000);
    player.pause();assertFalse(delegate.getPlayWhenReady());assertNotEquals(Player.STATE_IDLE,delegate.getPlaybackState());assertEquals(95000,delegate.getCurrentPosition());
    player.play();assertTrue(delegate.getPlayWhenReady());assertEquals(95000,delegate.getCurrentPosition());
    player.setPlayWhenReady(false);assertFalse(delegate.getPlayWhenReady());assertEquals(95000,delegate.getCurrentPosition());
    player.stop();assertEquals(Player.STATE_IDLE,delegate.getPlaybackState());assertFalse(delegate.getPlayWhenReady());
   } finally {delegate.release();}
  }
 }
 @Test public void standardNavigationCommandsSwitchRadioStations(){
  ExoPlayer delegate=new ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build();
  java.util.List<Integer> directions=new java.util.ArrayList<>();
  RadioSessionPlayer player=new RadioSessionPlayer(delegate,()->{},()->true,null,directions::add);
  try{
   delegate.setMediaItem(MediaItem.fromUri("https://example.com/live.mp3"));
   assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS));
   assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT));
   assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_FORWARD));
   player.seekToPrevious();
   player.seekToNextMediaItem();
   assertEquals(java.util.Arrays.asList(-1,1),directions);
  }finally{
   delegate.release();
  }
 }

 @Test public void stationNavigationFollowsTheListThatStartedPlayback(){
  RadioStation first=new RadioStation("first","First","https://example.com/first","");
  RadioStation second=new RadioStation("second","Second","https://example.com/second","");
  RadioStation third=new RadioStation("third","Third","https://example.com/third","");
  RadioFavoriteNavigation.rememberList(java.util.Arrays.asList(first,second,third));
  try{
   Library library=new Library();
   assertSame(first,RadioFavoriteNavigation.adjacent(library,second.id,-1));
   assertSame(third,RadioFavoriteNavigation.adjacent(library,second.id,1));
  }finally{
   RadioFavoriteNavigation.rememberList(java.util.Collections.emptyList());
  }
 }

 @Test public void standardPlayPauseCommandRemainsAvailableWhilePlayingAndStopped() {
  ExoPlayer delegate=new ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build();RadioSessionPlayer player=new RadioSessionPlayer(delegate,()->{});
  try {
   delegate.setMediaItem(MediaItem.fromUri("https://example.com/live.mp3"));assertTrue(player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE));
   delegate.setPlayWhenReady(true);assertTrue(player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE));
   player.pause();assertTrue(player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE));
   player.stop();assertTrue(player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE));
  } finally {delegate.release();}
 }
}
