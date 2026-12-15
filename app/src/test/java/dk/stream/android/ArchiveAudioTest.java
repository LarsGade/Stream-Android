package dk.stream.android;

import android.net.Uri;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class ArchiveAudioTest {
 @Test public void partialTitleSearchEscapesOperatorsAndKeepsExactQueries(){
  assertEquals("mediatype:audio AND title:bæl*",ArchiveAudio.query("bæl"));
  assertEquals("mediatype:audio AND title:a\\+b*",ArchiveAudio.query("A+B"));
  assertEquals("mediatype:audio AND title:\"Bæltestedet\"",ArchiveAudio.query("\"Bæltestedet\""));
 }
 @Test public void titleSearchOpensPublicAudioAndSkipsDuplicates() throws Exception {
  try(MockWebServer server=new MockWebServer()){
   server.enqueue(new MockResponse().setBody("{\"response\":{\"numFound\":80,\"docs\":[{\"identifier\":\"test-audio\",\"title\":\"Radio Arkiv\"}]}}"));
   server.enqueue(new MockResponse().setBody("{\"metadata\":{\"date\":\"2025-04-06\"},\"files\":["
    +"{\"name\":\"folder/Del 1.mp3\",\"title\":\"Del 1\",\"source\":\"original\"},"
    +"{\"name\":\"folder/Del 1.ogg\",\"source\":\"derivative\",\"original\":\"folder/Del 1.mp3\"},"
    +"{\"name\":\"cover.png\",\"source\":\"original\"},{\"name\":\"private.mp3\",\"private\":true}]}"));
   ArchiveAudio archive=new ArchiveAudio(ArchiveAudio.client(),server.url("/"));
   ArchiveAudio.Page page=archive.search("Rad Ark",1);
   assertTrue(page.more);
   assertEquals("mediatype:audio AND title:rad* AND title:ark*",
    server.takeRequest().getRequestUrl().queryParameter("q"));
   LocalMedia collection=page.collections.get(0);
   assertTrue(ArchiveAudio.isCollection(collection.uri));
   var episodes=archive.episodes(collection);
   assertEquals("/metadata/test-audio",server.takeRequest().getPath());
   assertEquals(1,episodes.size());
   LocalMedia episode=episodes.get(0);
   assertEquals("Del 1",episode.displayName());
   assertEquals("https://archive.org/download/test-audio/cover.png",episode.artwork);
   assertEquals("",collection.artwork);
   assertEquals("06.04.2025",episode.publicationDate);
   assertEquals(collection.uri,ArchiveAudio.collectionForEpisode(episode.uri).uri);
   assertEquals("https://archive.org/download/test-audio/folder/Del%201.mp3",
    OnlinePodcast.audioUrl(Uri.parse(episode.uri)));
  }
 }
}
