package dk.stream.android;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class DriveDocumentsTest {
 @Test public void driveRootsSurviveLibraryReloadAndFavoritesBelongToCloud() throws Exception {
  LocalMedia file=new LocalMedia("content://com.google.android.apps.docs.storage/document/123",
   "Song.mp3","audio/mpeg",false);
  Library settings=new Library();
  settings.driveDocuments.add(file);
  FavoriteLists.assignHome(settings,FavoriteLists.of(file),"Cloud");

  Library restored=Library.fromJson(settings.toJson());
  assertEquals(file.uri,restored.driveDocuments.get(0).uri);
  assertEquals(file.uri,restored.sourceFavorites(true).get(0).uri);
  assertTrue(restored.sourceFavorites(false).isEmpty());
  assertFalse(FavoriteLists.homeAllowed(FavoriteLists.of(file),"Lokale filer"));
 }

 @Test public void oldSettingsHaveNoDriveSource() throws Exception {
  JSONObject oldSettings=new JSONObject(new Library().toJson());
  oldSettings.remove("driveDocuments");
  assertTrue(Library.fromJson(oldSettings.toString()).driveDocuments.isEmpty());
  assertFalse(DriveDocuments.is("content://another.provider/document/123"));
 }
}
