package dk.stream.android;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import okhttp3.HttpUrl;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class RssPodcastsTest {
 @Test public void importsPublicEpisodesWithSharedCoverAndDuration()throws Exception{
  var source=HttpUrl.get("https://example.com/podcasts/feed.xml");
  String rss="""
   <rss xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"><channel>
    <title>Min podcast</title><itunes:image href="/cover.jpg"/>
    <item><title>Første episode</title><itunes:duration>4:11</itunes:duration>
     <enclosure url="ep1.mp3" type="audio/mpeg"/></item>
    <item><title>Duplikat</title><enclosure url="ep1.mp3" type="audio/mpeg"/></item>
    <item><title>Video</title><enclosure url="movie.mp4" type="video/mp4"/></item>
   </channel></rss>
   """;
  var feed=RssPodcasts.parse(source,source,new ByteArrayInputStream(rss.getBytes(StandardCharsets.UTF_8)));
  assertTrue(OnlinePodcast.collection(feed.folder().uri));
  assertEquals("Min podcast",feed.folder().displayName());
  assertEquals(1,feed.episodes().size());
  LocalMedia episode=feed.episodes().get(0);
  assertTrue(OnlinePodcast.episode(episode.uri));
  assertEquals(251000,episode.durationMs);
  assertEquals("https://example.com/cover.jpg",episode.artwork);
  assertEquals("https://example.com/podcasts/ep1.mp3",OnlinePodcast.audioUrl(android.net.Uri.parse(episode.uri)));
 }
}
