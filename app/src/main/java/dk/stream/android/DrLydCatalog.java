package dk.stream.android;

import android.net.Uri;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class DrLydCatalog {
 static final String DEFAULT = "https://api.dr.dk/radio/v5/";
 private final HttpUrl root;
 private static final String AUTHORITY = "dk.stream.android.drlyd";
 static final String HLS = "audio/vnd.apple.mpegurl";
 private final OkHttpClient client;

 static OkHttpClient client() {
  return new OkHttpClient.Builder().followRedirects(false)
   .callTimeout(12, java.util.concurrent.TimeUnit.SECONDS).build();
 }

 DrLydCatalog(OkHttpClient client,String address) {
  this.client = client;
  root = endpoint(address);
 }

 static HttpUrl endpoint(String address) {
  HttpUrl url = OpenSpotSaavnApi.endpoint(address);
  return url.encodedPath().endsWith("/") ? url
   : url.newBuilder().encodedPath(url.encodedPath()+"/").build();
 }

 private Object get(HttpUrl url) throws IOException, JSONException {
  try (Response response = client.newCall("api.dr.dk".equals(url.host()) && url.isHttps() && url.port()==443
   ? DrRadioGuide.request(url) : new okhttp3.Request.Builder().url(url).header("Accept","application/json").build()).execute()) {
   if (!response.isSuccessful() || response.body() == null) throw new IOException("DR HTTP " + response.code());
   return new org.json.JSONTokener(response.body().string()).nextValue();
  }
 }

 private List<JSONObject> pages(HttpUrl pageUrl,JSONObject page) throws IOException, JSONException {
  List<JSONObject> items = new ArrayList<>();
  visitPages(pageUrl,page,items::addAll);
  return items;
 }

 private void visitPages(HttpUrl pageUrl,JSONObject page,java.util.function.Consumer<List<JSONObject>> receive)
  throws IOException,JSONException {
  java.util.Set<HttpUrl> seen = new java.util.HashSet<>();
  while (true) {
   JSONArray result = page.getJSONArray("items");
   List<JSONObject> items=new ArrayList<>();
   for (int i=0;i<result.length();i++)items.add(result.getJSONObject(i));
   receive.accept(items);
   String next = page.isNull("next")?"":page.optString("next", "");
   if (next.isEmpty() || result.length() == 0) return;
   HttpUrl url = pageUrl.resolve(next);
   if (url == null || !root.scheme().equals(url.scheme()) || !root.host().equals(url.host())
       || url.port() != root.port() || !url.encodedPath().startsWith(root.encodedPath()) || !seen.add(url)) {
    throw new IOException("Invalid DR catalogue page");
   }
   page = (JSONObject) get(url);
   pageUrl = url;
  }
 }

 private static HttpUrl refreshedRoot;
 private static List<Series> refreshedSeries;

 List<Series> refreshSeries() throws IOException, JSONException {
  return refreshSeries(ignored->{});
 }

 private List<Series> refreshSeries(java.util.function.Consumer<List<Series>> receive) throws IOException,JSONException {
  List<Series> series=series(receive);
  synchronized(DrLydCatalog.class){
   refreshedRoot=root;
   refreshedSeries=new ArrayList<>(series);
  }
  return series;
 }

 List<Series> currentSeries(java.util.function.Consumer<List<Series>> receive) throws IOException, JSONException {
  try{return refreshSeries(receive);}
  catch(IOException|JSONException unavailable){
   synchronized(DrLydCatalog.class){
    if(root.equals(refreshedRoot))return new ArrayList<>(refreshedSeries);
   }
   throw unavailable;
  }
 }

 List<Series> series() throws IOException, JSONException {
  return series(ignored->{});
 }

 private List<Series> series(java.util.function.Consumer<List<Series>> receive) throws IOException,JSONException {
  LinkedHashMap<String,Series> result=new LinkedHashMap<>();
  HttpUrl url=root.resolve("series?limit=100");
  visitPages(url,(JSONObject)get(url),items->{
   for(JSONObject item:items){
    String id=item.optString("productionNumber","");
    String title=item.optString("title","").trim();
    if(!id.isEmpty()&&!title.isEmpty())result.put(id,new Series(id,title,item.optString("description",""),artwork(item)));
   }
   receive.accept(new ArrayList<>(result.values()));
  });
  return new ArrayList<>(result.values());
 }

 Series seriesForEpisode(String uri) throws IOException, JSONException {
  String title=PodcastTitles.series(uri);
  String id=Uri.parse(uri).getLastPathSegment();
  if(!isEpisode(uri)||id==null||id.isEmpty())throw new IOException("Invalid DR episode reference");
  JSONObject item=(JSONObject)get(root.newBuilder().addPathSegment("episodes").addPathSegment(id).build());
  JSONObject parent=item.optJSONObject("series");
  if(parent!=null){
   String parentId=parent.optString("productionNumber","");
   String name=parent.optString("title",title).trim();
   if(!parentId.isEmpty()&&!name.isEmpty())return new Series(parentId,name,"",artwork(parent));
  }
  if(!title.isEmpty()){
   Series match=null;
   for(Series entry:series()){
    if(!title.equalsIgnoreCase(entry.title))continue;
    if(match!=null)throw new IOException("Multiple series match the episode");
    match=entry;
   }
   if(match!=null)return match;
  }
  throw new IOException("No series for the episode");
 }

 List<LocalMedia> episodes(Series series) throws IOException, JSONException {
  HttpUrl url = root.newBuilder().addPathSegment("series").addPathSegment(series.id)
   .addPathSegments("episodes/groups").addQueryParameter("limit", "100").build();
  JSONArray groups = (JSONArray) get(url);
  LinkedHashMap<String,LocalMedia> result = new LinkedHashMap<>();
  for (int i = 0; i < groups.length(); i++) {
   for (JSONObject item : pages(url,groups.getJSONObject(i))) {
    LocalMedia audio = episode(item, series.title, series.artwork);
    if (audio != null) result.put(item.getString("productionNumber"), audio);
   }
  }
  return new ArrayList<>(result.values());
 }

 static String artwork(JSONObject item) {
  JSONArray images=item.optJSONArray("imageAssets");
  if(images==null)return "";
  String alternative="";
  for(int i=0;i<images.length();i++){
   JSONObject image=images.optJSONObject(i);
   if(image==null)continue;
   HttpUrl url=HttpUrl.parse(image.optString("url",""));
   String id=image.optString("id","");
   String candidate=url!=null&&url.isHttps()?url.toString():id.isEmpty()?""
    :HttpUrl.get("https://asset.dr.dk/drlyd/images/").newBuilder().addPathSegment(id)
     .addQueryParameter("im","AspectCrop=(512,512),xPosition=.5,yPosition=.5;Resize=(512,512)").build().toString();
   if(candidate.isEmpty())continue;
   if("1:1".equals(image.optString("ratio")))return candidate;
   if(alternative.isEmpty())alternative=candidate;
  }
  return alternative;
 }

 static LocalMedia episode(JSONObject item, String series, String seriesArtwork) {
  String id = item.optString("productionNumber", "");
  String title = item.optString("title", "").trim();
  JSONArray assets = item.optJSONArray("audioAssets");
  if (id.isEmpty() || title.isEmpty() || !item.optBoolean("isAvailableOnDemand", true) || assets == null) return null;
  HttpUrl mp3 = null, hls = null;
  int bitrate = -1;
  for (int i = 0; i < assets.length(); i++) {
   JSONObject asset = assets.optJSONObject(i);
   if (asset == null) continue;
   HttpUrl url = HttpUrl.parse(asset.optString("url", ""));
   if (url == null || !url.isHttps()) continue;
   String format = asset.optString("format");
   int rate = asset.optInt("bitrate");
   if (format.equalsIgnoreCase("mp3") && rate > bitrate) { mp3 = url; bitrate = rate; }
   else if (format.equalsIgnoreCase("HLS") && hls == null) hls = url;
  }
  HttpUrl audio = mp3 == null ? hls : mp3;
  if (audio == null) return null;
  Uri uri = new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(id)
   .appendQueryParameter("audio", audio.toString()).appendQueryParameter("series", series).build();
  String image=artwork(item);
  long duration=item.optLong("durationInMilliseconds",item.optLong("durationMillis",0));
  if(duration<=0)duration=PodcastDuration.fromSeconds(item.optString("duration",""));
  return new LocalMedia(uri.toString(), title, mp3 == null ? HLS : "audio/mpeg", false,
   image.isEmpty()?seriesArtwork:image,true,publicationDate(item.optString("publishTime","")),duration);
 }

 static String publicationDate(String timestamp) {
  if(timestamp.length()<10 || !timestamp.substring(0,10).matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")
      || timestamp.length()>10 && timestamp.charAt(10)!='T')return "";
  java.text.SimpleDateFormat parser=new java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.ROOT);
  parser.setLenient(false);
  try{
   parser.parse(timestamp.substring(0,10));
   return timestamp.substring(8,10)+"."+timestamp.substring(5,7)+"."+timestamp.substring(0,4);
  }catch(java.text.ParseException invalid){return "";}
 }

 String resolveArtwork(LocalMedia file) throws IOException, JSONException {
  if(!file.artwork.isEmpty())return file.artwork;
  if(!isEpisode(file.uri)&&!isSeries(file.uri))return "";
  String id=Uri.parse(file.uri).getLastPathSegment();
  if(id==null||id.isEmpty())return "";
  JSONObject item=(JSONObject)get(root.newBuilder().addPathSegment(isSeries(file.uri)?"series":"episodes")
   .addPathSegment(id).build());
  String image=artwork(item);
  if(!image.isEmpty()||isSeries(file.uri))return image;
  JSONObject parent=item.optJSONObject("series");
  if(parent==null)return "";
  image=artwork(parent);
  String parentId=parent.optString("productionNumber","");
  if(!image.isEmpty()||parentId.isEmpty())return image;
  return artwork((JSONObject)get(root.newBuilder().addPathSegment("series").addPathSegment(parentId).build()));
 }

 static boolean isSeries(String key) {
  return key != null && key.startsWith("content://" + AUTHORITY + "/series/");
 }

 static boolean isEpisode(String key) {
  return key != null && key.startsWith("content://" + AUTHORITY + "/") && !isSeries(key);
 }

 static LocalMedia seriesReference(Series series) {
  Uri uri = new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("series").appendPath(series.id).build();
  return new LocalMedia(uri.toString(), series.title, "vnd.android.document/directory", true, series.artwork, true);
 }

 List<LocalMedia> episodes(LocalMedia series) throws IOException, JSONException {
  String id = Uri.parse(series.uri).getLastPathSegment();
  if (!isSeries(series.uri) || id == null || id.isEmpty()) throw new IOException("Invalid DR series reference");
  return episodes(new Series(id, series.name, "", series.artwork));
 }

 static String audioUrl(Uri reference) throws IOException {
  String value = reference.getQueryParameter("audio");
  HttpUrl url = value == null ? null : HttpUrl.parse(value);
  if (url == null || !url.isHttps()) throw new IOException("Invalid DR audio link");
  return url.toString();
 }

 static final class Series {
  final String id, title, description, artwork;
  Series(String id, String title, String description,String artwork) {
   this.artwork=artwork;
   this.id = id;
   this.title = title;
   this.description = description;
  }
  @Override public String toString() { return title; }
 }
}
