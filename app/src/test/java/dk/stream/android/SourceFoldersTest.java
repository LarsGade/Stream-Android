package dk.stream.android;

import java.io.ByteArrayInputStream;
import okhttp3.HttpUrl;
import org.junit.Test;
import static org.junit.Assert.*;

public class SourceFoldersTest {
 @Test public void legacyVideoFavoritesAreRemovedWithoutAffectingLocalFiles() throws Exception {
  Library library=new Library();
  LocalMedia retired=new LocalMedia("content://dk.stream.android.youtube/abcdefghijk","Old","video/youtube",false);
  LocalMedia local=new LocalMedia("content://docs/video","Local.mp4","video/mp4",false);
  library.localFavorites.add(retired);
  FavoriteLists.assignHome(library,FavoriteLists.of(local),"Lokale filer");
  Library restored=SettingsBackup.decode(new ByteArrayInputStream(SettingsBackup.encode(library)));
  assertEquals(1,restored.localFavorites.size());
  assertEquals(local.uri,restored.localFavorites.get(0).uri);
 }
 @Test public void localAndPcloudFoldersSurviveSettingsBackup() throws Exception {
  Library library=new Library();
  library.addLocal(new LocalMedia("content://docs/tree/music/document/music","Musik","",true));
  library.addLocal(new LocalMedia("content://docs/tree/films/document/films","Film","",true));
  library.pcloud=new PcloudAccount(PcloudAccount.EU,"user@example.org","password");
  for(String name:new String[]{"Podcasts","Music"}){
   String uri=PcloudDocument.uri(library.pcloud,HttpUrl.get(PcloudAccount.EU+name+"/"),-1);
   library.pcloudFolders.add(new LocalMedia(uri,name,"",true));
  }

  Library restored=SettingsBackup.decode(new ByteArrayInputStream(SettingsBackup.encode(library)));
  assertEquals(2,restored.localFiles.size());
  assertEquals(2,restored.pcloudFolders.size());
  assertEquals("/Podcasts/",PcloudDocument.url(restored.pcloud,restored.pcloudFolders.get(0).uri).encodedPath());
  assertEquals("/Music/",PcloudDocument.url(restored.pcloud,restored.pcloudFolders.get(1).uri).encodedPath());
 }
 @Test public void selectedAudioFilesAndFoldersSurviveBackup()throws Exception{
  Library library=new Library();
  library.pcloud=new PcloudAccount(PcloudAccount.EU,"user@example.org","password");
  LocalMedia local=new LocalMedia("content://docs/track","Track.flac","audio/flac",false);
  LocalMedia folder=new LocalMedia("content://docs/tree/audio/document/audio","Audio","",true);
  String uri=PcloudDocument.uri(library.pcloud,HttpUrl.get(PcloudAccount.EU+"song.mp3"),20);
  LocalMedia cloud=new LocalMedia(uri,"Song.mp3","audio/mpeg",false);
  library.mediaSources.put("Musik",java.util.List.of(local,folder,cloud));
  library.mediaSources.put("Podcast",java.util.List.of(local));
  library.pcloudFolders.add(cloud);
  Library restored=SettingsBackup.decode(new ByteArrayInputStream(SettingsBackup.encode(library)));
  assertEquals(java.util.List.of(local.uri,folder.uri,cloud.uri),
   restored.mediaSources.get("Musik").stream().map(entry->entry.uri).collect(java.util.stream.Collectors.toList()));
  assertEquals(local.uri,restored.mediaSources.get("Podcast").get(0).uri);
  assertEquals(cloud.uri,restored.pcloudFolders.get(0).uri);
  assertFalse(LocalMediaPage.includes("Musik",new LocalMedia("content://docs/clip","Clip.mp4","video/mp4",false)));
 }
 @Test public void removedPageSourcesMoveToLocalAndCloud() throws Exception {
  Library library=new Library();
  library.pcloud=new PcloudAccount(PcloudAccount.EU,"user@example.org","password");
  LocalMedia folder=new LocalMedia("content://docs/tree/photos/document/photos","Photos","",true);
  String cloudUri=PcloudDocument.uri(library.pcloud,HttpUrl.get(PcloudAccount.EU+"clip.mp4"),20);
  LocalMedia video=new LocalMedia(cloudUri,"clip.mp4","video/mp4",false);
  library.mediaSources.put("Billeder",java.util.Collections.singletonList(folder));
  library.mediaSources.put("Videoer",java.util.Collections.singletonList(video));
  Library restored=SettingsBackup.decode(new ByteArrayInputStream(SettingsBackup.encode(library)));
  assertEquals(folder.uri,restored.localFiles.get(0).uri);
  assertEquals(video.uri,restored.sourceFavorites(true).get(0).uri);
  assertTrue(LocalMediaPage.cloudAvailable(restored.pcloud,video));
  assertFalse(restored.mediaSources.containsKey("Billeder"));
  assertFalse(restored.mediaSources.containsKey("Videoer"));
 }
 @Test public void streamingSourceScopeSurvivesBackupAndFiltersTheCatalog()throws Exception{
  Library library=new Library();
  Library.Source original=library.addSource(Library.Source.m3u("TV","https://example.org/list")
   .withSections(Library.Source.section(Playlist.Kind.TV)|Library.Source.section(Playlist.Kind.SERIES)));
  Library restored=Library.fromJson(library.toJson());
  Library.Source source=restored.findSource(original.id);
  assertTrue(source.includes(Playlist.Kind.TV));
  assertTrue(source.includes(Playlist.Kind.SERIES));
  assertFalse(source.includes(Playlist.Kind.FILM));
  var movie=new Playlist.Channel("Film","https://example.org/film.mp4","",Playlist.Kind.FILM,null);
  var catalog=new CombinedCatalog(restored.sources,java.util.Map.of(source.id,new Catalog(java.util.List.of(movie))));
  assertTrue(catalog.search(Playlist.Kind.FILM,"Film",20).isEmpty());
 }
 @Test public void filmFilesAndFavoritesSurviveBackup()throws Exception{
  Library library=new Library();
  LocalMedia film=new LocalMedia("content://docs/film","Film.mp4","video/mp4",false);
  library.mediaSources.put("Film",java.util.List.of(film));
  FavoriteLists.assignHome(library,FavoriteLists.of(film),"Film");
  Library restored=Library.fromJson(library.toJson());
  assertEquals(film.uri,restored.mediaSources.get("Film").get(0).uri);
  assertEquals(film.uri,FavoriteLists.streamingItems(restored,"Film").get(0).file.uri);
  assertFalse(FavoriteLists.isInList(restored,FavoriteLists.of(film),"Videoer"));
 }
 @Test public void podcastAcceptsCloudAudioWithoutAddingItToFavorites()throws Exception{
  Library library=new Library();
  library.pcloud=new PcloudAccount(PcloudAccount.EU,"user@example.org","password");
  LocalMedia audio=new LocalMedia(PcloudDocument.uri(library.pcloud,HttpUrl.get(PcloudAccount.EU+"episode.mp3"),20),
   "Episode.mp3","audio/mpeg",false);
  library.mediaSources.put("Podcast",java.util.Collections.singletonList(audio));
  Library restored=Library.fromJson(library.toJson());
  assertEquals(audio.uri,restored.mediaSources.get("Podcast").get(0).uri);
  assertTrue(FavoriteLists.items(restored,"Podcast").isEmpty());
  assertFalse(LocalMediaPage.includes("Podcast",new LocalMedia(audio.uri,"Clip.mp4","video/mp4",false)));
 }
}
