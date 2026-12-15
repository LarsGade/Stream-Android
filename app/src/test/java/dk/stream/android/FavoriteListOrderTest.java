package dk.stream.android;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class FavoriteListOrderTest {
 @Test public void movingSharedFilesLeavesTheOtherListInItsOriginalOrder() throws Exception {
  Library library=new Library();
  FavoriteLists.Item first=file("A"), second=file("B");
  for(FavoriteLists.Item item:Arrays.asList(first,second)){
   FavoriteLists.assignHome(library,item,"Lokale filer");
   FavoriteLists.assignHome(library,item,"Podcast");
  }
  FavoriteLists.move(library,"Podcast",FavoriteLists.items(library,"Podcast"),first,1);
  Library restored=Library.fromJson(library.toJson());
  assertOrder(restored,"Podcast",second,first);
  assertOrder(restored,"Lokale filer",first,second);
 }

 @Test public void renamedFavoriteKeepsItsIdentityAndItsNameInOtherLists() throws Exception {
  Library library=new Library();
  FavoriteLists.Item episode=file("Episode");
  FavoriteLists.assignHome(library,episode,"Podcast");
  FavoriteLists.assignHome(library,episode,"Lokale filer");
  FavoriteLists.rename(library,"Podcast",episode," Ny titel ");
  Library restored=Library.fromJson(library.toJson());
  FavoriteLists.Item saved=FavoriteLists.items(restored,"Podcast").get(0);
  assertEquals(episode.key(),saved.key());
  assertEquals("Ny titel",FavoriteLists.name(restored,"Podcast",saved,saved.name()));
  assertEquals(saved.name(),FavoriteLists.name(restored,"Lokale filer",saved,saved.name()));
  FavoriteLists.remove(restored,saved,"Podcast");
  assertTrue(FavoriteLists.isInList(restored,saved,"Lokale filer"));
  assertEquals(saved.name(),FavoriteLists.name(restored,"Podcast",saved,saved.name()));
 }
 @Test public void movingBackupChannelsLeavesPrimaryTvOrderIntact(){
  Library library=new Library();
  Library.Source source=Library.Source.m3u("TV","https://example.org/channels");
  library.sources.add(source);
  Library.Entry first=new Library.Entry(source.id,new Playlist.Channel("A","https://example.org/a",""));
  Library.Entry second=new Library.Entry(source.id,new Playlist.Channel("B","https://example.org/b",""));
  TvFavorites.set(library,first,3);
  TvFavorites.set(library,second,3);
  FavoriteLists.move(library,"TV 2",FavoriteLists.items(library,"TV 2"),FavoriteLists.of(first),1);
  assertEquals(Arrays.asList(first,second),TvFavorites.list(library,0));
  assertEquals(Arrays.asList(second,first),TvFavorites.list(library,1));
 }

 private static FavoriteLists.Item file(String name){
  return FavoriteLists.of(new LocalMedia("content://files/"+name,name+".mp3","audio/mpeg",false));
 }
 private static void assertOrder(Library library,String name,FavoriteLists.Item first,FavoriteLists.Item second){
  List<FavoriteLists.Item> order=FavoriteLists.items(library,name);
  assertEquals(2,order.size());
  assertEquals(first.key(),order.get(0).key());
  assertEquals(second.key(),order.get(1).key());
 }
}
