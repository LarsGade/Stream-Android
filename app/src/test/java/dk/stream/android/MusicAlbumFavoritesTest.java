package dk.stream.android;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class MusicAlbumFavoritesTest {
 private LocalMedia song(String id){return new LocalMedia("content://music/"+id.replace(" ","_"),id+".m4a","audio/mp4",false);}
 @Test public void addsAlbumInTrackOrderWithoutDuplicates(){Library library=new Library();LocalMedia old=song("Existing"),first=song("Z first"),second=song("A second");FavoriteLists.assign(library,FavoriteLists.of(old),"Musik");MusicAlbumFavorites.add(library,Arrays.asList(first,second,first));List<FavoriteLists.Item> favorites=FavoriteLists.items(library,"Musik");assertEquals(3,favorites.size());assertEquals(old.uri,favorites.get(0).file.uri);assertEquals(first.uri,favorites.get(1).file.uri);assertEquals(second.uri,favorites.get(2).file.uri);MusicAlbumFavorites.add(library,Arrays.asList(first,second));assertEquals(3,FavoriteLists.items(library,"Musik").size());}
 @Test public void albumOrderSurvivesPortableBackup()throws Exception{Library library=new Library();MusicAlbumFavorites.add(library,Arrays.asList(song("Z first"),song("A second")));Library restored=SettingsBackup.decode(new java.io.ByteArrayInputStream(SettingsBackup.encode(library)));assertEquals("Z first",FavoriteLists.items(restored,"Musik").get(0).name());assertEquals("A second",FavoriteLists.items(restored,"Musik").get(1).name());}
 @Test public void musicFavoritesStayOutOfFileFavoritesAfterBackup()throws Exception{
  Library library=new Library();
  LocalMedia single=new LocalMedia("content://"+SaavnMusic.AUTHORITY+"/song/single","Single.mp3","audio/mpeg",false);
  LocalMedia track=new LocalMedia("content://"+SaavnMusic.AUTHORITY+"/song/track","Track.mp3","audio/mpeg",false);
  LocalMedia local=song("Local file");
  FavoriteLists.assign(library,FavoriteLists.of(single),"Musik");
  MusicAlbumFavorites.add(library,Collections.singletonList(track));
  library.favoriteAssignments.put(FavoriteLists.of(track).key(),"Lokale filer");
  FavoriteLists.assign(library,FavoriteLists.of(local),"Lokale filer");
  Library restored=SettingsBackup.decode(new java.io.ByteArrayInputStream(SettingsBackup.encode(library)));
  assertEquals(2,FavoriteLists.items(restored,"Musik").size());
  assertEquals(1,restored.sourceFavorites(false).size());
  assertEquals(local.uri,restored.sourceFavorites(false).get(0).uri);
  assertTrue(restored.sourceFavorites(true).isEmpty());
  assertFalse(FavoriteLists.homeAllowed(FavoriteLists.of(track),"Film"));
 }
 @Test public void addingAndRemovingPodcastDoesNotChangeTheFileFavorite()throws Exception{
  Library library=new Library();
  LocalMedia file=song("Episode");
  FavoriteLists.Item item=FavoriteLists.of(file);
  FavoriteLists.assignHome(library,item,"Podcast");
  assertTrue(library.sourceFavorites(false).isEmpty());
  FavoriteLists.assignHome(library,item,"Lokale filer");
  Library restored=SettingsBackup.decode(new java.io.ByteArrayInputStream(SettingsBackup.encode(library)));
  assertTrue(FavoriteLists.isInList(restored,item,"Podcast"));
  assertEquals(file.uri,restored.sourceFavorites(false).get(0).uri);
  FavoriteLists.remove(restored,item,"Podcast");
  assertTrue(FavoriteLists.items(restored,"Podcast").isEmpty());
  assertEquals(file.uri,restored.sourceFavorites(false).get(0).uri);

  FavoriteLists.assignHome(restored,item,"Podcast");
  FavoriteLists.remove(restored,item,"Lokale filer");
  assertTrue(restored.sourceFavorites(false).isEmpty());
  assertTrue(FavoriteLists.isInList(restored,item,"Podcast"));
 }
}
