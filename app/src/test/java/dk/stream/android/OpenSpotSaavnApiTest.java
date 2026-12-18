package dk.stream.android;

import org.junit.*;
import static org.junit.Assert.*;
import okhttp3.*;
import okhttp3.mockwebserver.*;
import org.json.*;
import java.io.*;
import java.util.List;
import java.nio.charset.StandardCharsets;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

public class OpenSpotSaavnApiTest {
 private MockWebServer server;
 @Before public void setup()throws Exception{server=new MockWebServer();server.start();}
 @After public void close()throws Exception{server.shutdown();}
 private OpenSpotSaavnApi api(){return new OpenSpotSaavnApi(server.url("/api.php").toString(),server.url("/proxy").toString());}
 private static String encode(String value)throws Exception{Cipher cipher=Cipher.getInstance("DES/ECB/PKCS5Padding");cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec("38346591".getBytes(StandardCharsets.UTF_8),"DES"));return okio.ByteString.of(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8))).base64();}
 private JSONObject song()throws Exception{return new JSONObject().put("id","song01").put("title","Rock &amp; Roll").put("image","http://example.com/cover-150x150.jpg").put("more_info",new JSONObject().put("duration","250").put("album","Album").put("320kbps","true").put("encrypted_media_url",encode("https://example.com/audio_96.mp4")).put("artistMap",new JSONObject().put("primary_artists",new JSONArray().put(new JSONObject().put("name","Artist A")).put(new JSONObject().put("name","Artist B")))));}
 private void proxy(JSONObject response)throws Exception{server.enqueue(new MockResponse().setBody(new JSONObject().put("status",200).put("body",response.toString()).toString()));}
 @Test public void searchUsesSamePostTransportAndOneBasedPagesAsOpenSpot()throws Exception{
  proxy(new JSONObject().put("total",80).put("results",new JSONArray().put(song())));OpenSpotSaavnApi.Page result=api().searchMusic("A & B",0);RecordedRequest request=server.takeRequest();assertEquals("POST",request.getMethod());assertEquals("/proxy",request.getPath());JSONObject body=new JSONObject(request.getBody().readUtf8());assertEquals("GET",body.getString("method"));HttpUrl url=HttpUrl.get(body.getString("url"));assertEquals("/api.php",url.encodedPath());assertEquals("search.getResults",url.queryParameter("__call"));assertEquals("1",url.queryParameter("p"));assertEquals("20",url.queryParameter("n"));assertEquals("A & B",url.queryParameter("q"));assertEquals("web6dot0",url.queryParameter("ctx"));assertEquals("4",url.queryParameter("api_version"));assertTrue(body.getJSONObject("headers").getString("User-Agent").contains("Android"));assertTrue(result.hasMore);assertEquals("jiosaavn_song01",result.songs.get(0).id);assertEquals("",result.songs.get(0).stream);
 }
 @Test public void searchReadsNestedResponseAndLastPage()throws Exception{
  proxy(new JSONObject().put("response",new JSONObject().put("songs",new JSONArray().put(song())).put("total",21)));OpenSpotSaavnApi.Page page=api().searchMusic("Artist",1);assertEquals(1,page.songs.size());assertFalse(page.hasMore);JSONObject payload=new JSONObject(server.takeRequest().getBody().readUtf8());assertEquals("2",HttpUrl.get(payload.getString("url")).queryParameter("p"));
 }
 @Test public void detailsGoDirectAndResolveRawMetadataAndMediaAddress()throws Exception{
  server.enqueue(new MockResponse().setBody(new JSONObject().put("songs",new JSONArray().put(song())).toString()));SaavnSong song=api().song("jiosaavn_song01");RecordedRequest request=server.takeRequest();assertEquals("GET",request.getMethod());assertEquals("/api.php",request.getRequestUrl().encodedPath());assertEquals("song.getDetails",request.getRequestUrl().queryParameter("__call"));assertEquals("song01",request.getRequestUrl().queryParameter("pids"));assertEquals("Rock & Roll",song.title);assertEquals("Artist A, Artist B",song.artist);assertEquals("https://example.com/cover-500x500.jpg",song.image);assertEquals("https://example.com/audio_320.mp4",song.stream);assertEquals("Album",song.album);assertEquals(250,song.duration);
 }
 @Test public void doesNotInventHighQualityWhenNotAvailable()throws Exception{
  JSONObject song=song();song.getJSONObject("more_info").put("320kbps","false");server.enqueue(new MockResponse().setBody(new JSONObject().put("songs",new JSONArray().put(song)).toString()));assertEquals("https://example.com/audio_96.mp4",api().song("jiosaavn_song01").stream);
 }
 @Test public void wrongDetailsTrackIsRejectedInsteadOfPlayingAnotherSong()throws Exception{
  server.enqueue(new MockResponse().setBody(new JSONObject().put("songs",new JSONArray().put(song().put("id","different"))).toString()));try{api().song("jiosaavn_song01");fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("valgte sang"));}
 }
 @Test public void proxyUpstreamFailureIsNotShownAsEmptyCatalogue()throws Exception{
  server.enqueue(new MockResponse().setBody("{\"status\":403,\"body\":\"{}\"}"));try{api().searchMusic("Metallica",0);fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("403"));}
 }
 @Test public void missingProxyBodyIsReportedAsConnectionFailure()throws Exception{
  server.enqueue(new MockResponse().setBody("{}"));try{api().searchMusic("test",0);fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("intet svar"));}
 }
 @Test public void malformedRowsAreSkippedAndDuplicatesRemoved()throws Exception{
  proxy(new JSONObject().put("results",new JSONArray().put(song()).put(song()).put(new JSONObject()).put(song().put("id","../bad"))));assertEquals(1,api().searchMusic("test",0).songs.size());
 }
 @Test public void invalidEncodedMediaIsRejected()throws Exception{
  try{OpenSpotSaavnApi.decodeMedia("invalid");fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("ugyldig"));}
  try{OpenSpotSaavnApi.decodeMedia(encode("file:///private/file"));fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("ugyldig"));}
 }
 @Test public void decodedUrlMatchesPublishedFormat()throws Exception{assertEquals("https://example.com/track_96.mp4?x=1",OpenSpotSaavnApi.decodeMedia(encode("https://example.com/track_96.mp4?x=1")));}
 @Test public void connectionSettingsExportBothEndpointsAndPreserveOtherProviders()throws Exception{
  Library library=new Library();library.openSpotApiUrl="https://example.com/api.php";library.openSpotProxyUrl="https://example.com/search-proxy";library.audiusApiUrl="https://example.com/audius/";Library restored=SettingsBackup.decode(new ByteArrayInputStream(SettingsBackup.encode(library)));assertEquals(library.toJson(),restored.toJson());assertEquals("https://example.com/api.php",restored.openSpotApiUrl);
 }
 @Test public void olderSettingsGetOpenSpotConnectionWithoutChangingOldFavorites()throws Exception{
  JSONObject saved=new JSONObject(new Library().toJson());saved.remove("openSpotApiUrl");saved.remove("openSpotProxyUrl");Library restored=Library.fromJson(saved.toString());assertEquals(OpenSpotSaavnApi.DEFAULT,restored.openSpotApiUrl);assertEquals(OpenSpotSaavnApi.PROXY,restored.openSpotProxyUrl);assertFalse(OpenSpotSaavnApi.owns("audius_song01"));assertFalse(OpenSpotSaavnApi.owns("song01"));
 }
 @Test public void endpointCannotIncludeCredentials(){try{OpenSpotSaavnApi.endpoint("https://user:secret@example.com/api.php");fail();}catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("uden login"));}}
 private HttpUrl proxiedUrl()throws Exception{RecordedRequest request=server.takeRequest();assertEquals("POST",request.getMethod());return HttpUrl.get(new JSONObject(request.getBody().readUtf8()).getString("url"));}
 @Test public void artistRankingPutsAnExactNameFirstEvenAfterLoadingMore(){
  List<OpenSpotSaavnApi.Entity> artists=new java.util.ArrayList<>(List.of(
   new OpenSpotSaavnApi.Entity(1,"collab","Kandis & Git Persson","","",true),
   new OpenSpotSaavnApi.Entity(1,"partial","DJ Kandisky","","",true),
   new OpenSpotSaavnApi.Entity(1,"guest","Git Persson med Kandis","","",true)));
  artists.sort(SearchQuery.artistOrder("kandis"));
  assertEquals(List.of("collab","guest","partial"),artists.stream().map(artist->artist.id).collect(java.util.stream.Collectors.toList()));

  artists.add(new OpenSpotSaavnApi.Entity(1,"exact","  Kandis\u00a0","",""));
  artists.sort(SearchQuery.artistOrder("KANDIS"));
  assertEquals(List.of("exact","collab","guest","partial"),artists.stream().map(artist->artist.id).collect(java.util.stream.Collectors.toList()));
 }
 @Test public void artistSearchFindsANameWithPeriodsInSongCredits()throws Exception{
  var unrelated=new JSONObject().put("id","unrelated").put("name","Rain Sounds");
  var partial=new JSONObject().put("id","partial").put("name","Star Boy L.O.C");
  proxy(new JSONObject().put("artists",new JSONArray().put(unrelated).put(partial)));
  proxy(new JSONObject().put("artists",new JSONArray()));
  var realArtist=new JSONObject().put("id","correct").put("name","L.O.C.");
  var credits=new JSONObject().put("primary",new JSONArray().put(unrelated).put(realArtist));
  proxy(new JSONObject().put("songs",new JSONArray().put(new JSONObject().put("artists",credits))));

  var result=api().searchArtists("l.o.c.",0);
  assertEquals(List.of("correct"),result.items.stream()
   .map(artist->artist.id).collect(java.util.stream.Collectors.toList()));
  assertEquals("l.o.c.",proxiedUrl().queryParameter("q"));
  assertEquals("loc",proxiedUrl().queryParameter("q"));
  assertEquals("search.getResults",proxiedUrl().queryParameter("__call"));
 }
 @Test public void artistSearchFindsFlatSongCreditsAndRejectsOtherNames()throws Exception{
  var artists=new JSONArray();
  for(String name:List.of("Star Boy L.O.C.","Star Boy LOC","Nguyen Dinh Loc","Lochan Saksena"))
   artists.put(new JSONObject().put("id","artist"+artists.length()).put("name",name));
  proxy(new JSONObject().put("artists",artists));
  proxy(new JSONObject().put("artists",artists));
  proxy(new JSONObject().put("results",new JSONArray().put(new JSONObject()
   .put("primary_artists","L.O.C., Another Artist").put("primary_artists_id","real, other"))));

  var result=api().searchArtists("l.o.c.",0);
  assertEquals(1,result.items.size());
  assertEquals("real",result.items.get(0).id);
  assertEquals("L.O.C.",result.items.get(0).name);
 }

 @Test public void artistSearchCanUseTheCatalogAutocomplete()throws Exception{
  for(int index=0;index<2;index++)proxy(new JSONObject().put("artists",new JSONArray()));
  for(int index=0;index<2;index++)proxy(new JSONObject().put("songs",new JSONArray()));
  proxy(new JSONObject().put("artists",new JSONObject().put("data",new JSONArray()
   .put(new JSONObject().put("id","profile").put("title","L.O.C.")))));

  var result=api().searchArtists("l.o.c.",0);
  assertEquals(1,result.items.size());
  assertEquals("profile",result.items.get(0).id);
  for(int index=0;index<4;index++)proxiedUrl();
  assertEquals("autocomplete.get",proxiedUrl().queryParameter("__call"));
 }

 @Test public void artistSearchChecksARecordingWhenInitialsAreMissingFromTheIndex()throws Exception{
  for(int index=0;index<2;index++)proxy(new JSONObject().put("artists",new JSONArray()));
  for(int index=0;index<2;index++)proxy(new JSONObject().put("songs",new JSONArray()));
  proxy(new JSONObject().put("artists",new JSONObject().put("data",new JSONArray())));
  proxy(new JSONObject().put("results",new JSONArray().put(new JSONObject()
   .put("primary_artists","L.O.C.").put("primary_artists_id","real"))));

  var result=api().searchArtists("l.o.c.",0);
  assertEquals(1,result.items.size());
  assertEquals("real",result.items.get(0).id);
  for(int index=0;index<5;index++)proxiedUrl();
  assertEquals("Momentet",proxiedUrl().queryParameter("q"));
 }

 @Test public void artistSearchOmitsTracksWithoutAnArtistProfileId()throws Exception{
  for(int index=0;index<2;index++)proxy(new JSONObject().put("artists",new JSONArray()));
  for(int index=0;index<2;index++)proxy(new JSONObject().put("songs",new JSONArray()));
  proxy(new JSONObject().put("artists",new JSONObject().put("data",new JSONArray())));
  proxy(new JSONObject().put("results",new JSONArray()
   .put(new JSONObject().put("id","right").put("title","Momentet (feat. U$O)")
    .put("more_info",new JSONObject().put("singers","L.O.C.")))
   .put(new JSONObject().put("id","wrong").put("title","L.O.C.").put("singers","Star Boy LOC"))));

  var result=api().searchArtists("l.o.c.",0);
  assertTrue(result.items.isEmpty());
 }
 @Test public void artistSearchSkipsInternetPagesWithOnlyLooseMatches()throws Exception{
  var loose=new JSONObject().put("id","wrong").put("name","Star Boy L.O.C.");
  proxy(new JSONObject().put("artists",new JSONArray().put(loose)).put("total",42));
  proxy(new JSONObject().put("artists",new JSONArray().put(loose)).put("total",42));
  proxy(new JSONObject().put("artists",new JSONArray().put(new JSONObject()
   .put("id","right").put("name","L.O.C."))).put("total",42));

  var result=api().searchArtists("l.o.c.",0);
  assertEquals(List.of("right"),result.items.stream().map(artist->artist.id)
   .collect(java.util.stream.Collectors.toList()));
  assertEquals(2,result.lastPage);
  assertFalse(result.hasMore);
  for(int page=1;page<=3;page++)assertEquals(String.valueOf(page),proxiedUrl().queryParameter("p"));
 }
 @Test public void sameNamedArtistsKeepSeparateProfilesAndSongs()throws Exception{
  var first=new JSONObject().put("id","first").put("name","Same Name");
  var second=new JSONObject().put("id","second").put("name","Same Name");
  proxy(new JSONObject().put("artists",new JSONArray().put(first)).put("total",22));
  proxy(new JSONObject().put("artists",new JSONArray().put(first).put(second)).put("total",22));
  var firstSong=new JSONObject().put("id","song1").put("title","First song")
   .put("primary_artists","Same Name").put("primary_artists_id","first");
  var secondSong=new JSONObject().put("id","song2").put("title","Second song")
   .put("artists",new JSONObject().put("all",new JSONArray().put(second)));
  var mixed=new JSONObject().put("songs",new JSONArray().put(firstSong).put(secondSong));
  proxy(mixed);
  proxy(mixed);

  var api=api();
  var result=api.searchArtists("Same Name",0);
  assertEquals(List.of("first","second"),result.items.stream().map(artist->artist.id)
   .collect(java.util.stream.Collectors.toList()));
  assertEquals("1",proxiedUrl().queryParameter("p"));
  assertEquals("2",proxiedUrl().queryParameter("p"));
  assertEquals(List.of("jiosaavn_song1"),api.collection(result.items.get(0),0).songs.stream()
   .map(song->song.id).collect(java.util.stream.Collectors.toList()));
  assertEquals("first",proxiedUrl().queryParameter("artistId"));
  assertEquals(List.of("jiosaavn_song2"),api.collection(result.items.get(1),0).songs.stream()
   .map(song->song.id).collect(java.util.stream.Collectors.toList()));
  assertEquals("second",proxiedUrl().queryParameter("artistId"));
 }
 @Test public void rememberedSongCanIdentifyAnArtistProfileAfterReload()throws Exception{
  var known=new SaavnSong("jiosaavn_right","Momentet (feat. U$O)","L.O.C.","","","",232,
   "",true,"artist42","L.O.C.");
  var restored=SaavnSong.parse(known.json());

  var profile=OpenSpotSaavnApi.artistProfile(restored);
  assertEquals(OpenSpotSaavnApi.ARTIST,profile.type);
  assertEquals("artist42",profile.id);
  assertEquals("L.O.C.",profile.name);
  assertNull(OpenSpotSaavnApi.artistProfile(new SaavnSong("jiosaavn_no_profile","Track","L.O.C.","","","",232)));
 }
 @Test public void artistSearchUsesArtistEndpointAndReturnsProfiles()throws Exception{
  proxy(new JSONObject().put("response",new JSONObject().put("artists",new JSONArray().put(new JSONObject().put("id","42").put("name","Artist &amp; Band").put("image","https://example.com/150x150.jpg"))).put("total",25)));
  OpenSpotSaavnApi.EntityPage result=api().searchEntities("Artist",0,OpenSpotSaavnApi.ARTIST);assertEquals("search.getArtistResults",proxiedUrl().queryParameter("__call"));assertEquals(1,result.items.size());assertEquals("42",result.items.get(0).id);assertEquals("Artist & Band",result.items.get(0).name);assertEquals(OpenSpotSaavnApi.ARTIST,result.items.get(0).type);assertTrue(result.hasMore);
 }
 @Test public void albumSearchUsesAlbumEndpointAndReadsLastPage()throws Exception{
  proxy(new JSONObject().put("results",new JSONArray().put(new JSONObject().put("albumid","99").put("title","Album").put("year","2020"))).put("total",21));
  OpenSpotSaavnApi.EntityPage result=api().searchEntities("Album",1,OpenSpotSaavnApi.ALBUM);HttpUrl url=proxiedUrl();assertEquals("search.getAlbumResults",url.queryParameter("__call"));assertEquals("2",url.queryParameter("p"));assertEquals("99",result.items.get(0).id);assertTrue(result.items.get(0).detail.contains("2020"));assertFalse(result.hasMore);
 }
 @Test public void openingArtistUsesProfileIdAndLoadsNextSongPage()throws Exception{
  proxy(new JSONObject().put("topSongs",new JSONObject().put("songs",new JSONArray().put(song())).put("total",120)));
  OpenSpotSaavnApi.Page result=api().collection(new OpenSpotSaavnApi.Entity(OpenSpotSaavnApi.ARTIST,"42","Artist","",""),1);HttpUrl url=proxiedUrl();assertEquals("artist.getArtistMoreSong",url.queryParameter("__call"));assertEquals("42",url.queryParameter("artistId"));assertEquals("2",url.queryParameter("page"));assertEquals("50",url.queryParameter("n_song"));assertEquals(1,result.songs.size());assertTrue(result.hasMore);
 }
 @Test public void openingAlbumLoadsItsSongsWithoutArtistPagination()throws Exception{
  proxy(new JSONObject().put("list",new JSONArray().put(song())).put("song_count",12));OpenSpotSaavnApi.Page result=api().collection(new OpenSpotSaavnApi.Entity(OpenSpotSaavnApi.ALBUM,"99","Album","",""),0);HttpUrl url=proxiedUrl();assertEquals("content.getAlbumDetails",url.queryParameter("__call"));assertEquals("99",url.queryParameter("albumid"));assertNull(url.queryParameter("artistId"));assertEquals(1,result.songs.size());assertFalse(result.hasMore);
 }
 @Test public void searchIdentifiesDanishArtistMetadataAndKnownNames() throws Exception {
  JSONArray artists=new JSONArray()
   .put(new JSONObject().put("id","1").put("name","Artist One").put("country","DK"))
   .put(new JSONObject().put("id","2").put("name","Kim Larsen"))
   .put(new JSONObject().put("id","3").put("name","Christopher").put("country","US"));
  proxy(new JSONObject().put("artists",artists));
  OpenSpotSaavnApi.EntityPage result=api().searchEntities("test",0,OpenSpotSaavnApi.ARTIST);
  assertTrue(result.items.get(0).danishArtist);
  assertTrue(result.items.get(1).danishArtist);
  assertFalse(result.items.get(2).danishArtist);

  JSONObject track=song().put("artists",new JSONObject().put("primary",new JSONArray()
   .put(new JSONObject().put("name","Artist One").put("country","Denmark"))));
  track.getJSONObject("more_info").remove("artistMap");
  proxy(new JSONObject().put("songs",new JSONArray().put(track)));
  assertTrue(api().searchMusic("test",0).songs.get(0).danishArtist);
 }
 @Test public void primaryArtistReferenceSurvivesTheSongCache() throws Exception {
  JSONObject track=song();
  track.getJSONObject("more_info").getJSONObject("artistMap").getJSONArray("primary_artists")
   .getJSONObject(0).put("id","42");
  proxy(new JSONObject().put("songs",new JSONArray().put(track)));
  SaavnSong restored=SaavnSong.parse(api().searchMusic("test",0).songs.get(0).json());
  assertEquals("42",restored.artistId);
  assertEquals("Artist A",restored.primaryArtist);
  assertEquals("Artist A, Artist B",restored.artist);
 }
 @Test public void brokenCollectionIsNotShownAsEmptyAlbum()throws Exception{
  proxy(new JSONObject().put("error","unavailable"));try{api().collection(new OpenSpotSaavnApi.Entity(OpenSpotSaavnApi.ALBUM,"99","Album","",""),0);fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("ikke hente sangene"));}
 }
}
