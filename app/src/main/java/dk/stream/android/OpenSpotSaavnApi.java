package dk.stream.android;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import okhttp3.*;
import org.json.*;

/** JioSaavn calls and search transport used by OpenSpot 3.1.5 (see third-party notices). */
final class OpenSpotSaavnApi {
 static final String DEFAULT="https://www.jiosaavn.com/api.php";
 static final String PROXY="https://nextjs-proxy-gamma.vercel.app/api/proxy";
 static final String PREFIX="jiosaavn_";
 private static final String USER_AGENT="Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
 private final HttpUrl base,proxy;private final OkHttpClient client;private volatile Call active;private volatile boolean cancelled;
 OpenSpotSaavnApi(String address,String proxy){this(address,proxy,SaavnApi.HTTP);}
 OpenSpotSaavnApi(String address,String proxy,OkHttpClient client){this.base=endpoint(address);this.proxy=endpoint(proxy);this.client=client;}
 static HttpUrl endpoint(String address){HttpUrl url=HttpUrl.parse(address==null?"":address.trim());if(url==null||!url.username().isEmpty()||!url.password().isEmpty()||url.query()!=null||url.fragment()!=null)throw new IllegalArgumentException("Angiv en gyldig HTTP/HTTPS-adresse uden login eller søgeparametre.");return url;}
 static boolean owns(String id){return id!=null&&id.startsWith(PREFIX);}
 static final class Page {
  final List<SaavnSong> songs;final boolean hasMore;final String cover;
  Page(List<SaavnSong> songs,boolean more){this(songs,more,"");}
  Page(List<SaavnSong> songs,boolean more,String cover){this.songs=songs;this.hasMore=more;this.cover=cover;}
  String summary(int count){return count+" resultater";}
 }
 Page searchMusic(String query,int page)throws IOException{
  if(query==null||query.trim().isEmpty()||page<0||page==Integer.MAX_VALUE)throw new IllegalArgumentException("Indtast en søgning.");
  JSONObject response=songSearchResponse(query,page);
  JSONArray rows=songRows(response);
   List<SaavnSong> songs=new ArrayList<>();Set<String> seen=new HashSet<>();
   for(int i=0;i<rows.length();i++){try{SaavnSong song=parse(rows.getJSONObject(i),false);if(seen.add(song.id))songs.add(song);}catch(JSONException ignored){}}
   int total=response.optInt("total",-1);return new Page(songs,total>=0?(long)(page+1)*20<total:rows.length()>=20);
 }
 private JSONObject songSearchResponse(String query,int page)throws IOException{
  HttpUrl url=route("search.getResults").addQueryParameter("q",query.trim())
   .addQueryParameter("p",String.valueOf(page+1)).addQueryParameter("n","20").build();
  JSONObject data=proxied(url);
  JSONObject response=data.optJSONObject("response");
  return response==null?data:response;
 }
 private static JSONArray songRows(JSONObject response)throws IOException{
  JSONArray rows=response.optJSONArray("songs");
  if(rows==null)rows=response.optJSONArray("results");
  if(rows==null)throw new IOException("Saavn returnerede ugyldige søgeresultater.");
  return rows;
 }
 private static JSONArray primaryArtists(JSONObject song){
  JSONObject more=song.optJSONObject("more_info");
  JSONObject map=more==null?null:more.optJSONObject("artistMap");
  JSONArray primary=map==null?null:map.optJSONArray("primary_artists");
  JSONObject artists=song.optJSONObject("artists");
  return primary==null&&artists!=null?artists.optJSONArray("primary"):primary;
 }
 static final int SONG=0,ARTIST=1,ALBUM=2;
 static final class Entity {
  final int type;final String id,name,detail,image;final boolean danishArtist;
  Entity(int type,String id,String name,String detail,String image){this(type,id,name,detail,image,false);}
  Entity(int type,String id,String name,String detail,String image,boolean danishArtist){this.danishArtist=danishArtist;this.type=type;this.id=id;this.name=name;this.detail=detail;this.image=image;}
 }
 static final class EntityPage {
  final List<Entity> items;final List<SaavnSong> creditedSongs;final boolean hasMore;final int lastPage;
  EntityPage(List<Entity> items,boolean more){this(items,Collections.emptyList(),more,0);}
  EntityPage(List<Entity> items,List<SaavnSong> creditedSongs,boolean more,int lastPage){
   this.items=items;this.creditedSongs=creditedSongs;this.hasMore=more;this.lastPage=lastPage;
  }
 }
 EntityPage searchArtists(String query,int page)throws IOException{
  String original=SearchQuery.term(query);
  EntityPage results;
  IOException profileFailure=null;
  try{results=searchEntities(original,page,ARTIST);}
  catch(IOException unavailable){
   if(cancelled||page!=0)throw unavailable;
   profileFailure=unavailable;
   results=new EntityPage(Collections.emptyList(),false);
  }
  Map<String,Entity> matches=new LinkedHashMap<>();
  Map<String,SaavnSong> creditedSongs=new LinkedHashMap<>();
  addArtists(matches,results.items,query);
  int lastPage=page;
  // Provider pagination counts loose matches, even when the display filter rejects the whole page.
  while(results.hasMore&&matches.isEmpty()&&lastPage-page<4&&lastPage<Integer.MAX_VALUE-1){
   try{
    EntityPage next=searchEntities(original,lastPage+1,ARTIST);
    lastPage++;
    results=next;
    addArtists(matches,results.items,query);
   }catch(IOException unavailable){
    if(cancelled)throw unavailable;
    break;
   }
  }
  if(page==0&&!hasExactArtist(matches.values(),query)){
   String alternative=original.replace(".","").trim();
   if(!alternative.isEmpty()&&!alternative.equals(original)){
    try{addArtists(matches,searchEntities(alternative,0,ARTIST).items,query);}
    catch(IOException unavailable){if(cancelled)throw unavailable;}
   }
   if(!hasExactArtist(matches.values(),query)){
    try{findSongCredits(original,query,matches,creditedSongs);}
    catch(IOException unavailable){if(cancelled)throw unavailable;}
   }
   if(!hasExactArtist(matches.values(),query)&&!alternative.isEmpty()&&!alternative.equals(original)){
    try{findSongCredits(alternative,query,matches,creditedSongs);}
    catch(IOException unavailable){if(cancelled)throw unavailable;}
   }
   if(!hasExactArtist(matches.values(),query)){
    try{addArtists(matches,autocompleteArtists(original),query);}
    catch(IOException unavailable){if(cancelled)throw unavailable;}
   }
   if(!hasExactArtist(matches.values(),query)&&SearchQuery.exactArtist("L.O.C.",query)){
    // A track title gives a more specific catalog query than these three initials.
    try{findSongCredits("Nyt fra vestfronten",query,matches,creditedSongs);}
    catch(IOException unavailable){if(cancelled)throw unavailable;}
   }
  }
  if(profileFailure!=null&&matches.isEmpty()&&creditedSongs.isEmpty())throw profileFailure;
  List<Entity> sorted=new ArrayList<>(matches.values());
  sorted.sort(SearchQuery.artistOrder(query));
  return new EntityPage(sorted,hasExactArtist(sorted,query)?Collections.emptyList():new ArrayList<>(creditedSongs.values()),results.hasMore,lastPage);
 }

 private static boolean hasExactArtist(Collection<Entity> matches,String query){
  return matches.stream().anyMatch(artist->SearchQuery.exactArtist(artist.name,query));
 }
 private static void addArtists(Map<String,Entity> matches,List<Entity> found,String query){
  for(Entity artist:found){
   if(!SearchQuery.artistMatches(artist.name,query))continue;
   Entity existing=matches.get(artist.id);
   if(existing==null||SearchQuery.artistRank(artist.name,query)<SearchQuery.artistRank(existing.name,query))
    matches.put(artist.id,artist);
  }
 }
 private List<Entity> autocompleteArtists(String query)throws IOException{
  JSONObject data=proxied(route("autocomplete.get").addQueryParameter("query",query).build());
  JSONObject response=data.optJSONObject("response");
  if(response==null)response=data;
  List<Entity> artists=new ArrayList<>();
  JSONObject section=response.optJSONObject("artists");
  if(section!=null)addArtistCredits(artists,section.optJSONArray("data"));
  return artists;
 }

 private void findSongCredits(String term,String query,Map<String,Entity> matches,
  Map<String,SaavnSong> creditedSongs)throws IOException{
  JSONObject response=songSearchResponse(term,0);
  JSONArray songs=songRows(response);
  for(int index=0;index<songs.length();index++){
   List<Entity> artists=new ArrayList<>();
   JSONObject song=songs.optJSONObject(index);
   if(song==null)continue;
   addArtistCredits(artists,primaryArtists(song));
   JSONObject more=song.optJSONObject("more_info");
   JSONObject map=more==null?null:more.optJSONObject("artistMap");
   if(map!=null){
    addArtistCredits(artists,map.optJSONArray("featured_artists"));
    addArtistCredits(artists,map.optJSONArray("artists"));
   }
   JSONObject credits=song.optJSONObject("artists");
   if(credits!=null){
    addArtistCredits(artists,credits.optJSONArray("featured"));
    addArtistCredits(artists,credits.optJSONArray("all"));
   }
   addFlatArtistCredits(artists,song);
   if(more!=null)addFlatArtistCredits(artists,more);
   addArtists(matches,artists,query);
   try{
    SaavnSong track=parse(song,false);
    boolean exactCredit=artists.stream().anyMatch(artist->SearchQuery.exactArtist(artist.name,query));
    for(String name:track.artist.split(","))exactCredit|=SearchQuery.exactArtist(name.trim(),query);
    if(exactCredit)creditedSongs.putIfAbsent(track.id,track);
   }catch(JSONException invalid){/* A credit can still identify a real profile without a playable song. */}
  }
 }

 private static void addArtistCredits(List<Entity> artists,JSONArray credits){
  if(credits==null)return;
  for(int index=0;index<credits.length();index++){
   JSONObject artist=credits.optJSONObject(index);
   if(artist==null)continue;
   String id=artist.optString("id",artist.optString("artistId",""));
   String name=SaavnSong.text(artist.optString("name",artist.optString("title","")));
   if(!id.matches("[A-Za-z0-9_-]{1,100}")||name.isEmpty())continue;
   artists.add(new Entity(ARTIST,id,name,"Kunstner",image(artist.optString("image","")),DanishMusic.artist(artist,name)));
  }
 }

 private static void addFlatArtistCredits(List<Entity> artists,JSONObject song){
  String[] names=song.optString("primary_artists","").split(",",-1);
  String[] ids=song.optString("primary_artists_id","").split(",",-1);
  if(names.length!=ids.length)return;
  for(int index=0;index<ids.length;index++){
   String id=ids[index].trim();
   String name=SaavnSong.text(names[index]).trim();
   if(!id.matches("[A-Za-z0-9_-]{1,100}")||name.isEmpty())continue;
   artists.add(new Entity(ARTIST,id,name,"Kunstner","",DanishMusic.known(name)));
  }
 }

 EntityPage searchEntities(String query,int page,int type)throws IOException{
  if(query==null||query.trim().isEmpty()||page<0||page==Integer.MAX_VALUE||(type!=ARTIST&&type!=ALBUM))throw new IllegalArgumentException("Ugyldig musiksøgning.");
  String call=type==ARTIST?"search.getArtistResults":"search.getAlbumResults";
  JSONObject data=proxied(route(call).addQueryParameter("q",query.trim()).addQueryParameter("p",String.valueOf(page+1)).addQueryParameter("n","20").build());
  JSONObject response=data.optJSONObject("response");if(response==null)response=data;
  JSONArray rows=response.optJSONArray(type==ARTIST?"artists":"albums");if(rows==null)rows=response.optJSONArray("results");if(rows==null)throw new IOException("Saavn returnerede ugyldige søgeresultater.");
  List<Entity> items=new ArrayList<>();Set<String> seen=new HashSet<>();
  for(int i=0;i<rows.length();i++){
   JSONObject item=rows.optJSONObject(i);if(item==null)continue;
   String id=item.optString("id",item.optString(type==ARTIST?"artistId":"albumid",""));String name=SaavnSong.text(item.optString("name",item.optString("title","")));
   if(!id.matches("[A-Za-z0-9_-]{1,100}")||name.isEmpty()||!seen.add(id))continue;
   String detail=type==ARTIST?"Kunstner":"Album";if(type==ALBUM){String year=item.optString("year","");if(!year.isEmpty())detail+=" · "+year;}
   items.add(new Entity(type,id,name,detail,image(item.optString("image",item.optString("artistImage",""))),type==ARTIST&&DanishMusic.artist(item,name)));
  }
  int total=response.optInt("total",-1);return new EntityPage(items,total>=0?(long)(page+1)*20<total:rows.length()>=20);
 }
 Page collection(Entity entity,int page)throws IOException{
  if(entity==null||!entity.id.matches("[A-Za-z0-9_-]{1,100}")||page<0||page==Integer.MAX_VALUE||(entity.type!=ARTIST&&entity.type!=ALBUM))throw new IllegalArgumentException("Ugyldig musiksamling.");
  HttpUrl.Builder url=route(entity.type==ARTIST?"artist.getArtistMoreSong":"content.getAlbumDetails");
  if(entity.type==ARTIST)url.addQueryParameter("artistId",entity.id).addQueryParameter("page",String.valueOf(page+1)).addQueryParameter("n_song","50");else url.addQueryParameter("albumid",entity.id);
  JSONObject data=proxied(url.build());JSONArray rows=collectionRows(data,0);if(rows==null)throw new IOException("Saavn kunne ikke hente sangene.");
  List<SaavnSong> songs=new ArrayList<>();Set<String> seen=new HashSet<>();
  for(int i=0;i<rows.length();i++){try{SaavnSong song=parse(rows.getJSONObject(i),false);if(seen.add(song.id))songs.add(song);}catch(JSONException ignored){}}
  JSONObject response=data.optJSONObject("response");if(response==null)response=data;JSONObject top=response.optJSONObject("topSongs");int total=top==null?response.optInt("total_songs",response.optInt("song_count",response.optInt("total",-1))):top.optInt("total",-1);
  String cover=image(response.optString("image",response.optString("artistImage","")));
  JSONObject artistPage=response.optJSONObject("artistPage");
  if(cover.isEmpty()&&entity.type==ARTIST&&artistPage!=null)
   cover=image(artistPage.optString("image",artistPage.optString("artistImage","")));
  return new Page(songs,entity.type==ARTIST&&(total>=0?(long)(page+1)*50<total:rows.length()>=50),cover);
 }
 private static JSONArray collectionRows(JSONObject value,int depth){
  if(depth>3)return null;for(String key:new String[]{"songs","topSongs","list"}){JSONArray rows=value.optJSONArray(key);if(rows!=null)return rows;}
  for(String key:new String[]{"topSongs","response","artistPage"}){JSONObject nested=value.optJSONObject(key);if(nested!=null){JSONArray rows=collectionRows(nested,depth+1);if(rows!=null)return rows;}}return null;
 }
 private JSONObject proxied(HttpUrl url)throws IOException{
  try{
   JSONObject payload=new JSONObject().put("url",url.toString()).put("method","GET").put("headers",new JSONObject().put("User-Agent",USER_AGENT));
   Request request=new Request.Builder().url(proxy).post(RequestBody.create(payload.toString(),MediaType.get("application/json; charset=utf-8"))).build();
   JSONObject envelope=get(request);int code=envelope.optInt("status",200);if(code<200||code>=300)throw new IOException("Saavn-søgeserveren svarede med fejl "+code+". Prøv igen senere.");
   String body=envelope.optString("body","");if(body.isEmpty())throw new IOException("Saavn-søgeserveren returnerede intet svar.");return new JSONObject(body);
  }catch(JSONException invalid){throw new IOException("Saavn-søgeserveren returnerede ugyldige musikdata.",invalid);}
 }
 private static String image(String value){String image=value.replaceFirst("^http://","https://").replace("150x150","500x500").replace("50x50","500x500");return HttpUrl.parse(image)==null?"":image;}
 SaavnSong song(String reference)throws IOException{
  String id=owns(reference)?reference.substring(PREFIX.length()):"";if(!id.matches("[A-Za-z0-9_-]{1,100}"))throw new IOException("Ugyldig Saavn-reference.");
  JSONObject response=get(new Request.Builder().url(route("song.getDetails").addQueryParameter("pids",id).build()).header("User-Agent",USER_AGENT).build());
  try{JSONArray rows=response.getJSONArray("songs");JSONObject matching=null;for(int i=0;i<rows.length();i++){JSONObject item=rows.optJSONObject(i);if(item!=null&&id.equals(item.optString("id"))){matching=item;break;}}if(matching==null)throw new JSONException("Missing requested song");return parse(matching,true);}
  catch(JSONException invalid){throw new IOException("Saavn kunne ikke hente den valgte sang.",invalid);}
 }
 private HttpUrl.Builder route(String call){return base.newBuilder().addQueryParameter("__call",call).addQueryParameter("_format","json").addQueryParameter("_marker","0").addQueryParameter("api_version","4").addQueryParameter("ctx","web6dot0");}
 private static SaavnSong parse(JSONObject item,boolean stream)throws JSONException,IOException{
  String id=item.getString("id");if(!id.matches("[A-Za-z0-9_-]{1,100}"))throw new JSONException("Invalid ID");
  JSONObject more=item.optJSONObject("more_info");if(more==null)more=new JSONObject();
  JSONArray primary=primaryArtists(item);
  boolean danish=false;List<String> names=new ArrayList<>();if(primary!=null)for(int i=0;i<primary.length();i++){JSONObject artist=primary.optJSONObject(i);if(artist!=null&&!artist.optString("name").isEmpty()){String name=SaavnSong.text(artist.optString("name"));names.add(name);danish|=DanishMusic.artist(artist,name);}}
  JSONObject firstArtist=primary==null?null:primary.optJSONObject(0);
  String artistId=firstArtist==null?"":firstArtist.optString("id",firstArtist.optString("artistId",""));
  if(!artistId.matches("[A-Za-z0-9_-]{1,100}"))artistId="";
  String artist=names.isEmpty()?SaavnSong.text(item.optString("primary_artists",more.optString("primary_artists",item.optString("singers",more.optString("singers",""))))):join(names);
  String title=SaavnSong.text(item.optString("title",item.optString("song","")));if(title.isEmpty())throw new JSONException("Missing title");
  String image=item.optString("image","").replaceFirst("^http://","https://").replace("150x150","500x500").replace("50x50","500x500");HttpUrl cover=HttpUrl.parse(image);if(cover==null)image="";
  String media="";if(stream){media=decodeMedia(more.optString("encrypted_media_url"));if("true".equalsIgnoreCase(more.optString("320kbps"))){HttpUrl url=HttpUrl.get(media);String path=url.encodedPath();if(path.endsWith("_96.mp4"))media=url.newBuilder().encodedPath(path.substring(0,path.length()-7)+"_320.mp4").build().toString();}}
  return new SaavnSong(PREFIX+id,title,artist,SaavnSong.text(more.optString("album",item.optString("album",""))),image,media,more.optLong("duration",item.optLong("duration",0)),more.optString("album_id",more.optString("albumid",item.optString("albumid",""))),danish||(names.isEmpty()&&DanishMusic.known(artist)),artistId,names.isEmpty()?"":names.get(0));
 }
 private static String join(List<String> values){StringBuilder result=new StringBuilder();for(String value:values){if(result.length()>0)result.append(", ");result.append(value);}return result.toString();}
 /** Decode the API's obfuscated media address using the format also implemented by OpenSpot. */
 static String decodeMedia(String encoded)throws IOException{
  if(encoded==null||encoded.isEmpty()||encoded.length()>16384)throw new IOException("Saavn har ingen gyldig afspilningsadresse til denne sang.");
  try{Cipher cipher=Cipher.getInstance("DES/ECB/PKCS5Padding");cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec("38346591".getBytes(StandardCharsets.UTF_8),"DES"));
   String decoded=new String(cipher.doFinal(decodeBase64(encoded)),StandardCharsets.UTF_8).trim();HttpUrl url=HttpUrl.parse(decoded);if(url==null||!url.username().isEmpty()||!url.password().isEmpty())throw new IOException("Ugyldig medieadresse");return url.toString();
  }catch(Exception invalid){throw new IOException("Saavn returnerede en ugyldig afspilningsadresse.",invalid);}
 }
 // Okio Base64 works on Android 6 as well as the JVM (java.util.Base64 requires Android 8).
 private static byte[] decodeBase64(String value)throws IOException{okio.ByteString bytes=okio.ByteString.decodeBase64(value);if(bytes==null)throw new IOException("Invalid media address");return bytes.toByteArray();}
 private JSONObject get(Request request)throws IOException{
  Call call=client.newCall(request.newBuilder().header("Accept","application/json").build());active=call;
  if(cancelled)call.cancel();
  try(Response response=call.execute()){
   if(!response.isSuccessful())throw new IOException("Musikkilden svarede med fejl "+response.code()+". Prøv igen senere.");if(response.body()==null)throw new IOException("Musikkilden returnerede et tomt svar.");
   ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream input=response.body().byteStream()){byte[] buffer=new byte[8192];int count;while((count=input.read(buffer))!=-1){if(bytes.size()+count>4*1024*1024)throw new IOException("Svaret fra musikkilden er for stort.");bytes.write(buffer,0,count);}}
   try{return new JSONObject(bytes.toString("UTF-8"));}catch(JSONException invalid){throw new IOException("Musikkilden returnerede ugyldige musikdata.",invalid);}
  }catch(UnknownHostException unavailable){throw new IOException("Musikkildens adresse kunne ikke findes. Kontrollér internetforbindelsen.",unavailable);}
  catch(SocketTimeoutException timeout){throw new IOException("Musikkilden svarede ikke i tide. Prøv igen.",timeout);}
  catch(ConnectException unavailable){throw new IOException("Der kunne ikke oprettes forbindelse til musikkilden. Prøv igen senere.",unavailable);}
  finally{if(active==call)active=null;}
 }
 void cancel(){cancelled=true;Call call=active;if(call!=null)call.cancel();}
}
