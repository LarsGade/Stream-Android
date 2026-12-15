package dk.stream.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class ClearFavoritesTest {
 @Test public void clearingPodcastPreservesOtherMembershipAndFiles() throws Exception {
  Library library = new Library();
  LocalMedia file = new LocalMedia("content://documents/episode", "Episode.mp3", "audio/mpeg", false);
  FavoriteLists.Item item = FavoriteLists.of(file);
  library.addLocal(file);
  FavoriteLists.assign(library, item, "Lokale filer");
  FavoriteLists.assign(library, item, "Podcast");

  FavoriteLists.ClearTarget.PODCAST.clear(library);

  Library restored = Library.fromJson(library.toJson());
  assertTrue(FavoriteLists.items(restored, "Podcast").isEmpty());
  assertTrue(FavoriteLists.isInList(restored, item, "Lokale filer"));
  assertEquals(1, restored.localFiles.size());
 }

 @Test public void oldDrFavoritesMoveToPodcastAndClearWithIt() throws Exception {
  Library library = new Library();
  FavoriteLists.Item dr = FavoriteLists.of(new LocalMedia(
   "content://dk.stream.android.drlyd/123", "DR episode", "audio/mpeg", false));
  FavoriteLists.Item local = FavoriteLists.of(new LocalMedia(
   "content://documents/episode", "Local episode", "audio/mpeg", false));
  FavoriteLists.assign(library, dr, "DR");
  FavoriteLists.assign(library, local, "Podcast");
  FavoriteLists.assign(library, local, "Lokale filer");

  Library restored = Library.fromJson(library.toJson());
  assertEquals(2, FavoriteLists.items(restored, "Podcast").size());
  assertTrue(FavoriteLists.items(restored, "DR").isEmpty());
  FavoriteLists.ClearTarget.PODCAST.clear(restored);
  assertFalse(FavoriteLists.contains(restored, dr));
  assertTrue(FavoriteLists.isInList(restored, local, "Lokale filer"));
 }

 @Test public void eachTvListCanBeClearedIndependently() {
  FavoriteLists.ClearTarget[] lists = {
   FavoriteLists.ClearTarget.TV_ONE, FavoriteLists.ClearTarget.TV_TWO,
   FavoriteLists.ClearTarget.TV_THREE, FavoriteLists.ClearTarget.TV_FOUR
  };
  for (int index = 0; index < lists.length; index++) {
   Library library = new Library();
   Library.Entry channel = new Library.Entry("source", new Playlist.Channel("DR1", "https://example.com/dr1", ""));
   TvFavorites.set(library, channel, 15);

   lists[index].clear(library);

   assertTrue(TvFavorites.list(library, index).isEmpty());
   assertEquals(15 & ~(1 << index), TvFavorites.mask(library, channel));
  }
 }

 @Test public void clearingAllRemovesBackupOnlyChannelsAndMemberships() {
  Library library = new Library();
  Library.Entry channel = new Library.Entry("source", new Playlist.Channel("DR1", "https://example.com/dr1", ""));
  TvFavorites.add(library, channel, 3);
  FavoriteLists.assign(library, FavoriteLists.of(
   new LocalMedia("content://documents/episode", "Episode.mp3", "audio/mpeg", false)), "Podcast");
  library.addRadio(new RadioStation("id", "Radio", "https://example.com/radio", ""));

  FavoriteLists.ClearTarget.ALL.clear(library);

  assertTrue(library.favorites.isEmpty());
  assertTrue(library.radioFavorites.isEmpty());
  assertTrue(library.localFavorites.isEmpty());
  assertTrue(library.tvFavoriteLists.isEmpty());
  assertTrue(library.fileFavoriteLists.isEmpty());
  assertTrue(library.favoriteAssignments.isEmpty());
 }
}
