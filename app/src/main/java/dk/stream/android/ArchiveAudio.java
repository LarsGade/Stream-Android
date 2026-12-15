package dk.stream.android;

import android.net.Uri;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

final class ArchiveAudio {
 private static final String AUTHORITY="dk.stream.android.archiveaudio";
 static final String DEFAULT="https://archive.org/";
 private static final HttpUrl ROOT=HttpUrl.get(DEFAULT);
 private static final int PAGE_SIZE=30;
 private final OkHttpClient client;
 private final HttpUrl root;

 static OkHttpClient client(){return new OkHttpClient.Builder().callTimeout(12,TimeUnit.SECONDS).build();}
 ArchiveAudio(OkHttpClient client){this(client,ROOT);}
 ArchiveAudio(OkHttpClient client,String address){this(client,DrLydCatalog.endpoint(address));}
 ArchiveAudio(OkHttpClient client,HttpUrl root){this.client=client;this.root=root;}

 static final class Page {
  final List<LocalMedia> collections;
  final boolean more;
  Page(List<LocalMedia> collections,boolean more){this.collections=collections;this.more=more;}
 }

 Page search(String text,int page)throws Exception {
  HttpUrl url=root.newBuilder().addPathSegment("advancedsearch.php")
   .addQueryParameter("q",query(text)).addQueryParameter("fl[]","identifier")
   .addQueryParameter("fl[]","title").addQueryParameter("rows",Integer.toString(PAGE_SIZE))
   .addQueryParameter("page",Integer.toString(page)).addQueryParameter("output","json").build();
  JSONObject response=get(url).getJSONObject("response");
  JSONArray docs=response.getJSONArray("docs");
  List<LocalMedia> result=new ArrayList<>();
  for(int i=0;i<docs.length();i++){
   JSONObject item=docs.optJSONObject(i);
   if(item==null)continue;
   String id=item.optString("identifier","");
   String title=item.optString("title","").trim();
   if(validId(id)&&!title.isEmpty())result.add(collection(id,title));
  }
  return new Page(result,(long)page*PAGE_SIZE<response.optLong("numFound",0));
 }

 static String query(String text){
  String input=text.trim();
  boolean exact=SearchQuery.exact(input);
  StringBuilder query=new StringBuilder("mediatype:audio");
  for(String word:SearchQuery.term(input).split("\s+")){
   if(word.isEmpty())continue;
   query.append(" AND title:");
   if(exact){
    query.append('"').append(word.replace("\\","\\\\").replace("\"","\\\"")).append('"');
   }else{
    for(char character:word.toLowerCase(Locale.ROOT).toCharArray()){
     if("+-&|!(){}[]^\"~*?:\\/".indexOf(character)>=0)query.append('\\');
     query.append(character);
    }
    query.append('*');
   }
  }
  return query.toString();
 }

 List<LocalMedia> episodes(LocalMedia folder)throws Exception {
  String id=Uri.parse(folder.uri).getLastPathSegment();
  if(!isCollection(folder.uri)||!validId(id))throw new IOException("Invalid archive collection");
  JSONObject item=get(root.newBuilder().addPathSegment("metadata").addPathSegment(id).build());
  if(item.optBoolean("is_dark"))return new ArrayList<>();
  JSONObject metadata=item.optJSONObject("metadata");
  JSONArray files=item.getJSONArray("files");
  List<LocalMedia> originals=new ArrayList<>(),derivatives=new ArrayList<>();
  java.util.Set<String> originalNames=new java.util.HashSet<>();
  String image=cover(id,files);
  String date=metadata==null?"":DrLydCatalog.publicationDate(metadata.optString("date",""));
  for(int i=0;i<files.length();i++){
   JSONObject file=files.optJSONObject(i);
   if(file==null||file.optBoolean("private"))continue;
   String filename=file.optString("name","");
   if(filename.isEmpty())continue;
   String type=mime(filename);
   if(type.isEmpty())continue;
   String name=file.optString("title","").trim();
   if(name.isEmpty())name=filename.substring(filename.lastIndexOf('/')+1);
   Uri uri=new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("episode")
    .appendPath(id).appendPath(filename).appendQueryParameter("series",folder.name).build();
   LocalMedia episode=new LocalMedia(uri.toString(),name,type,false,image,true,date,PodcastDuration.fromSeconds(file.optString("length","")));
   if("derivative".equals(file.optString("source"))){
    derivatives.add(episode);
   }else{
    originals.add(episode);
    originalNames.add(filename);
   }
  }
  // Prefer the submitted playable file over its transcoded duplicates.
  List<LocalMedia> result=new ArrayList<>(originals);
  java.util.Set<String> covered=new java.util.HashSet<>(originalNames);
  java.util.Map<String,String> originalByFilename=new java.util.HashMap<>();
  for(int i=0;i<files.length();i++){
   JSONObject file=files.optJSONObject(i);
   if(file!=null)originalByFilename.put(file.optString("name",""),file.optString("original",""));
  }
  for(LocalMedia entry:derivatives){
   String filename=Uri.parse(entry.uri).getLastPathSegment();
   String original=originalByFilename.get(filename);
   if(original==null||original.isEmpty()||covered.add(original))result.add(entry);
  }
  return result;
 }

 private JSONObject get(HttpUrl url)throws Exception {
  try(Response response=client.newCall(new Request.Builder().url(url).header("Accept","application/json").build()).execute()){
   if(!response.isSuccessful()||response.body()==null)throw new IOException("Archive HTTP "+response.code());
   return new JSONObject(response.body().string());
  }
 }

 static boolean isCollection(String key){return key!=null&&key.startsWith("content://"+AUTHORITY+"/collection/");}
 static boolean isEpisode(String key){return key!=null&&key.startsWith("content://"+AUTHORITY+"/episode/");}

 static LocalMedia collectionForEpisode(String key)throws IOException {
  Uri uri=Uri.parse(key);
  if(!isEpisode(key)||uri.getPathSegments().size()!=3||!validId(uri.getPathSegments().get(1)))throw new IOException("Invalid archive item");
  String id=uri.getPathSegments().get(1);
  String title=uri.getQueryParameter("series");
  return collection(id,title==null||title.isEmpty()?id:title);
 }

 private static LocalMedia collection(String id,String title){
  Uri uri=new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("collection").appendPath(id).build();
  return new LocalMedia(uri.toString(),title,"vnd.android.document/directory",true,"",true);
 }

 static String audioUrl(Uri uri)throws IOException {
  List<String> parts=uri.getPathSegments();
  if(!isEpisode(uri.toString())||parts.size()!=3||!validId(parts.get(1)))throw new IOException("Invalid archive audio reference");
  return fileUrl(parts.get(1),parts.get(2));
 }

 String resolveCover(LocalMedia file)throws Exception{
  LocalMedia folder=isEpisode(file.uri)?collectionForEpisode(file.uri):file;
  String id=Uri.parse(folder.uri).getLastPathSegment();
  if(!isCollection(folder.uri)||!validId(id))return "";
  JSONObject item=get(root.newBuilder().addPathSegment("metadata").addPathSegment(id).build());
  if(item.optBoolean("is_dark"))return "";
  return cover(id,item.getJSONArray("files"));
 }

 static String knownCover(LocalMedia file){
  if((isCollection(file.uri)||isEpisode(file.uri))&&file.artwork.contains("/services/img/"))return "";
  return file.artwork;
 }

 private static String cover(String id,JSONArray files){
  String fallback="";
  for(int i=0;i<files.length();i++){
   JSONObject file=files.optJSONObject(i);
   if(file==null||file.optBoolean("private"))continue;
   String name=file.optString("name","");
   String lower=name.toLowerCase(Locale.ROOT);
   if(lower.endsWith("__ia_thumb.jpg")||!lower.matches(".*\\.(jpg|jpeg|png|webp|gif)$"))continue;
   boolean itemImage=lower.endsWith("_itemimage.jpg")||"Item Image".equalsIgnoreCase(file.optString("format"));
   if(!itemImage&&!"original".equals(file.optString("source")))continue;
   try{
    String address=fileUrl(id,name);
    if(itemImage)return address;
    if(fallback.isEmpty())fallback=address;
   }catch(IOException invalid){}
  }
  return fallback;
 }

 private static String fileUrl(String id,String filename)throws IOException{
  HttpUrl.Builder url=ROOT.newBuilder().addPathSegment("download").addPathSegment(id);
  for(String part:filename.split("/",-1)){
   if(part.isEmpty()||part.equals(".")||part.equals("..")||part.indexOf('\\')>=0)throw new IOException("Invalid archive file path");
   url.addPathSegment(part);
  }
  return url.build().toString();
 }

 private static boolean validId(String id){return id!=null&&id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,199}");}

 static String mime(String name){
  String lower=name.toLowerCase(Locale.ROOT);
  if(lower.endsWith(".mp3"))return "audio/mpeg";
  if(lower.endsWith(".m4a")||lower.endsWith(".m4b"))return "audio/mp4";
  if(lower.endsWith(".ogg")||lower.endsWith(".oga")||lower.endsWith(".opus"))return "audio/ogg";
  if(lower.endsWith(".flac"))return "audio/flac";
  if(lower.endsWith(".wav"))return "audio/wav";
  if(lower.endsWith(".aac"))return "audio/aac";
  return "";
 }
}
