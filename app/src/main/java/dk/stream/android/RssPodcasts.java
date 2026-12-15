package dk.stream.android;

import android.net.Uri;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

/** Public RSS feeds with directly playable audio enclosures. */
final class RssPodcasts {
 private static final String AUTHORITY="dk.stream.android.podcast.rss";
 private static final int FEED_LIMIT=8*1024*1024;
 private static final OkHttpClient HTTP=new OkHttpClient.Builder()
  .callTimeout(15,TimeUnit.SECONDS).followSslRedirects(false).build();

 record Feed(LocalMedia folder,List<LocalMedia> episodes){}
 private static final class Episode {
  String title="",url="",mime="",artwork="",published="";
  long duration;
 }

 static boolean collection(String uri){return kind(uri,"feed");}
 static boolean episode(String uri){return kind(uri,"episode");}
 private static boolean kind(String value,String path){
  if(value==null)return false;
  Uri uri=Uri.parse(value);
  return "content".equals(uri.getScheme())&&AUTHORITY.equals(uri.getAuthority())&&("/"+path).equals(uri.getPath());
 }

 static String audioUrl(Uri uri)throws IOException{
  HttpUrl url=address(uri.getQueryParameter("audio"));
  if(!episode(uri.toString())||url==null)throw new IOException("Ugyldigt RSS-episodelink");
  return url.toString();
 }

 static String feedUrl(String reference){
  return Uri.parse(reference).getQueryParameter("feed");
 }

 static Feed load(String value)throws Exception{
  HttpUrl source=address(value);
  if(source==null)throw new IOException("Indtast et offentligt RSS-link");
  try(var response=HTTP.newCall(new Request.Builder().url(source).build()).execute()){
   var body=response.body();
   if(!response.isSuccessful()||body==null||body.contentLength()>FEED_LIMIT
     ||body.source().request(FEED_LIMIT+1L))throw new IOException("RSS-feedet kunne ikke hentes");
   return parse(source,response.request().url(),body.byteStream());
  }
 }

 static Feed parse(HttpUrl source,HttpUrl base,InputStream input)throws Exception{
  var factory=XmlPullParserFactory.newInstance();
  factory.setNamespaceAware(true);
  var xml=factory.newPullParser();
  xml.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
  xml.setInput(input,null);
  String title="",artwork="";
  boolean rss=false;
  int channel=0,item=0;
  Episode current=null;
  var candidates=new ArrayList<Episode>();
  for(int event=xml.nextToken();event!=XmlPullParser.END_DOCUMENT;event=xml.nextToken()){
   if(event==XmlPullParser.DOCDECL)throw new IOException("Ugyldigt RSS-feed");
   if(event==XmlPullParser.END_TAG){
    if(item!=0&&xml.getDepth()==item){
     if(!current.title.isEmpty()&&!current.url.isEmpty())candidates.add(current);
     item=0;
     current=null;
    }
    if(xml.getDepth()==channel)channel=0;
   }
   if(event!=XmlPullParser.START_TAG)continue;
   int depth=xml.getDepth();
   String name=xml.getName();
   if(depth==1)rss="rss".equals(name);
   if(depth==2&&rss&&"channel".equals(name))channel=depth;
   if(channel==0)continue;
   if(depth==channel+1){
    if("item".equals(name)){item=depth;current=new Episode();}
    else if("title".equals(name))title=xml.nextText().trim();
    else if("image".equals(name)){
     String url=resolve(base,xml.getAttributeValue(null,"href"));
     if(!url.isEmpty())artwork=url;
    }
   }else if(current==null&&depth==channel+2&&"url".equals(name)&&artwork.isEmpty()){
    artwork=resolve(base,xml.nextText().trim());
   }else if(current!=null&&depth==item+1){
    switch(name){
     case "title" -> current.title=xml.nextText().trim();
     case "duration" -> current.duration=PodcastDuration.fromSeconds(xml.nextText().trim());
     case "pubDate" -> current.published=date(xml.nextText().trim());
     case "image" -> current.artwork=resolve(base,xml.getAttributeValue(null,"href"));
     case "enclosure" -> {
      String url=resolve(base,xml.getAttributeValue(null,"url"));
      String mime=xml.getAttributeValue(null,"type");
      if(current.url.isEmpty()&&!url.isEmpty()&&mime!=null&&mime.startsWith("audio/")){
       current.url=url;
       current.mime=mime;
      }
     }
    }
   }
  }
  if(title.isEmpty()||candidates.isEmpty())throw new IOException("RSS-feedet indeholder ingen lydafsnit");
  String folderUri=reference("feed",source.toString()).build().toString();
  var folder=new LocalMedia(folderUri,title,"",true,artwork,true);
  var episodes=new ArrayList<LocalMedia>();
  Set<String> seen=new HashSet<>();
  for(Episode episode:candidates){
   if(!seen.add(episode.url))continue;
   String uri=reference("episode",source.toString()).appendQueryParameter("audio",episode.url)
    .appendQueryParameter("series",title).build().toString();
   episodes.add(new LocalMedia(uri,episode.title,episode.mime,false,
    episode.artwork.isEmpty()?artwork:episode.artwork,true,episode.published,episode.duration));
  }
  return new Feed(folder,List.copyOf(episodes));
 }

 private static Uri.Builder reference(String type,String feed){
  return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(type)
   .appendQueryParameter("feed",feed);
 }

 private static HttpUrl address(String value){
  HttpUrl url=value==null?null:HttpUrl.parse(value.trim());
  return url!=null&&url.username().isEmpty()&&url.password().isEmpty()?url:null;
 }

 private static String resolve(HttpUrl base,String value){
  if(value==null||value.isBlank())return "";
  HttpUrl url=base.resolve(value.trim());
  return url==null||address(url.toString())==null?"":url.toString();
 }

 private static String date(String value){
  try{
   var format=new java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z",Locale.US);
   return new java.text.SimpleDateFormat("dd.MM.yyyy",Locale.ROOT).format(format.parse(value));
  }catch(Exception invalid){return "";}
 }

 private RssPodcasts(){}
}
