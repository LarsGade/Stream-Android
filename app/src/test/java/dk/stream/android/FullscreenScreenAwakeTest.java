package dk.stream.android;
import java.io.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class FullscreenScreenAwakeTest {
 @Test public void newInstallHasTheRequestedDefaults()throws Exception{
  Library fresh=new Library();
  assertTrue(fresh.keepScreenOnFullscreen);
  assertTrue(fresh.miniPlayer);
  assertTrue(fresh.dailyGuideUpdate);
  assertEquals(RadioBrowser.DEFAULT,fresh.radioApiUrl);
  assertEquals(OpenSpotSaavnApi.DEFAULT,fresh.openSpotApiUrl);
  assertEquals(java.util.Arrays.asList(FavoriteHomeOrder.NAMES),fresh.favoriteHomeOrder);
  assertTrue(fresh.hiddenHomeButtons.isEmpty());
  for(String list:FavoriteHomeOrder.NAMES)assertTrue(FavoriteLists.orderedItems(fresh,list).isEmpty());
  assertTrue(fresh.tvFavoriteLists.isEmpty());
  assertNull(fresh.lastPlayed);
  assertEquals(0,fresh.lastPlayedPosition);
  org.json.JSONObject saved=new org.json.JSONObject(fresh.toJson());
  saved.remove("keepScreenOnFullscreen");
  assertTrue(Library.fromJson(saved.toString()).keepScreenOnFullscreen);
 }
 @Test public void choiceSurvivesRestartAndBackup()throws Exception{for(boolean enabled:new boolean[]{true,false}){Library library=new Library();library.keepScreenOnFullscreen=enabled;assertEquals(enabled,Library.fromJson(library.toJson()).keepScreenOnFullscreen);assertEquals(enabled,SettingsBackup.decode(new ByteArrayInputStream(SettingsBackup.encode(library))).keepScreenOnFullscreen);}}
 @Test public void fullscreenUsesPreferenceEvenWhilePausedOrPlaying(){for(boolean playing:new boolean[]{true,false}){assertTrue(FullscreenScreenAwake.keep(true,true,playing));assertFalse(FullscreenScreenAwake.keep(true,false,playing));}}
 @Test public void leavingFullscreenRestoresOrdinaryPlaybackBehaviour(){assertFalse(FullscreenScreenAwake.keep(false,true,false));assertTrue(FullscreenScreenAwake.keep(false,false,true));}
}
