package dk.stream.android;

import java.util.List;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;
import static org.junit.Assert.*;

public class DrLydCatalogTest {
 @Test public void sourceDefaultsAndCustomAddressesSurviveStorage() throws Exception {
  Library fresh=new Library();
  assertEquals(DrLydCatalog.DEFAULT,fresh.podcastApiUrl);
  assertEquals(ArchiveAudio.DEFAULT,fresh.archiveApiUrl);
  assertEquals(RadioBrowser.DEFAULT,fresh.radioApiUrl);
  assertEquals(OpenSpotSaavnApi.DEFAULT,fresh.openSpotApiUrl);
  assertTrue(fresh.hiddenHomeButtons.isEmpty());

  fresh.archiveApiUrl="https://example.org/archive";
  fresh.radioApiUrl="https://example.org/radio";
  Library saved=Library.fromJson(fresh.toJson());
  assertEquals("https://example.org/archive/",saved.archiveApiUrl);
  assertEquals("https://example.org/radio/",saved.radioApiUrl);
 }
 @Test public void usesConfiguredSourceAndFollowsRelativePages() throws Exception {
  try(MockWebServer server=new MockWebServer()){
   server.enqueue(new MockResponse().setBody("{\"items\":[{\"productionNumber\":\"1\",\"title\":\"First\"}],\"next\":\"?offset=1\"}"));
   server.enqueue(new MockResponse().setBody("{\"items\":[{\"productionNumber\":\"2\",\"title\":\"Second\"}],\"next\":null}"));
   String address=server.url("/catalogue").toString();
   java.util.List<Integer> batchSizes=new java.util.ArrayList<>();
   List<DrLydCatalog.Series> series=new DrLydCatalog(DrLydCatalog.client(),address)
    .currentSeries(batch->batchSizes.add(batch.size()));
   assertEquals(java.util.Arrays.asList(1,2),batchSizes);
   assertEquals(2,series.size());
   assertEquals("Second",series.get(1).title);
   assertNull(server.takeRequest().getHeader("x-apikey"));
   assertEquals("/catalogue/series?offset=1",server.takeRequest().getPath());
   Library library=new Library();
   library.podcastApiUrl=address;
   assertEquals(address+"/",Library.fromJson(library.toJson()).podcastApiUrl);
  }
 }

 @Test public void shortSearchesAreDistinctFromAnEmptyField(){
  assertFalse(SearchQuery.partial(""));
  assertTrue(SearchQuery.partial("d"));
  assertTrue(SearchQuery.ready(" dr "));
  assertFalse(SearchQuery.ready("🎧"));
  assertTrue(SearchQuery.ready("a🎧"));
 }
 @Test public void quotedSearchMatchesOnlyTheWholeTitle(){
  String quoted="\"DR P1\"";
  assertTrue(SearchQuery.ready(quoted));
  assertTrue(SearchQuery.matches("dr p1",quoted));
  assertFalse(SearchQuery.matches("DR P1 Extra",quoted));
  assertFalse(SearchQuery.matches("Live DR P1",quoted));
  assertFalse(SearchQuery.matches("Different title","Different title DR P1",quoted));
  assertTrue(SearchQuery.matches("DR P1 Extra","DR P1"));
  assertTrue(SearchQuery.ready("\"DR\""));
  assertFalse(SearchQuery.ready("\"D\""));
  assertFalse(SearchQuery.ready("\"DR P1"));
 }
 @Test public void episodeTitleMatchesAllSearchTerms(){
  assertTrue(DrEpisodeIndex.matches("På tur med en astronaut",new String[]{"astronaut","tur"}));
  assertFalse(DrEpisodeIndex.matches("På tur med en astronaut",new String[]{"astronaut","mars"}));
 }
 @Test public void publicationDateUsesTheSourceCalendarDayAndSurvivesSaving() throws Exception {
  String date=DrLydCatalog.publicationDate("2026-04-05T00:30:00+02:00");
  assertEquals("05.04.2026",date);
  assertEquals("",DrLydCatalog.publicationDate("2026-02-30"));
  assertEquals("",DrLydCatalog.publicationDate(""));
  LocalMedia episode=new LocalMedia("content://dk.stream.android.drlyd/42","Episode","audio/mpeg",false,"",true,date,PodcastDuration.fromSeconds("PT1H2M3.5S"));
  LocalMedia restored=LocalMedia.from(episode.json());
  assertEquals(date,restored.publicationDate);
  assertEquals(3723500,restored.durationMs);
  assertEquals(63000,PodcastDuration.fromSeconds("01:03"));
 }
}
