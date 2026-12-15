package dk.stream.android;

import android.os.SystemClock;
import java.io.IOException;
import java.text.Normalizer;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import okhttp3.*;
import org.json.*;

final class DrRadioGuide {
 private static final Pattern TIMESTAMP=Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2}):(\\d{2})(?:\\.\\d+)?(Z|[+-]\\d{2}:?\\d{2})");
 private static final OkHttpClient HTTP=new OkHttpClient.Builder().callTimeout(8,TimeUnit.SECONDS).build();
 private static final Request SCHEDULE=request(HttpUrl.get("https://api.dr.dk/radio/v5/schedules/all/now"));
 static Request request(HttpUrl url){
  return new Request.Builder().url(url).header("Accept","application/json")
   .header("x-apikey","6Wkh8s98Afx1ZAaTT4FuWODTmvWGDPpR").build(); // Public DR Lyd web client key.
 }
 private static Map<String,Programme> schedule=Collections.emptyMap();
 private static long refreshAfter;
 private static boolean loading;
 private static long retryDelay=5000;

 private DrRadioGuide(){}

 static synchronized String title(RadioStation station){
  if(station==null||!isDr(station))return "";
  long now=System.currentTimeMillis();
  Programme programme=find(schedule,station);
  if(!loading&&SystemClock.elapsedRealtime()>=refreshAfter)fetch();
  return programme==null?"":programme.titleAt(now);
 }

 static synchronized long widgetRefreshDelay(){
  return loading?1000:Math.max(1000,refreshAfter-SystemClock.elapsedRealtime());
 }

 private static void fetch(){
  loading=true;
  HTTP.newCall(SCHEDULE).enqueue(new Callback(){
   @Override public void onFailure(Call call,IOException failure){complete(null);}
   @Override public void onResponse(Call call,Response response){
    Map<String,Programme> result=null;
    try(response){
     if(response.isSuccessful()&&response.body()!=null)result=parse(response.body().string());
    }catch(IOException|JSONException ignored){}
    complete(result);
   }
  });
 }

 private static synchronized void complete(Map<String,Programme> result){
  loading=false;
  long delay;
  if(result==null||result.isEmpty()){
   delay=retryDelay;
   retryDelay=Math.min(60000,retryDelay*2);
  }else{
   schedule=result;
   retryDelay=5000;
   delay=refreshDelay(result,System.currentTimeMillis());
  }
  refreshAfter=SystemClock.elapsedRealtime()+delay;
 }

 static long refreshDelay(Map<String,Programme> programmes,long now){
  long delay=30000;
  for(Programme programme:programmes.values()){
   if(programme.end<=now)return 2000;
   delay=Math.min(delay,programme.end-now);
  }
  return delay;
 }

 static synchronized boolean programmeExpired(RadioStation station){
  Programme programme=find(schedule,station);
  return programme!=null&&programme.end<=System.currentTimeMillis();
 }

 static Map<String,Programme> parse(String json)throws JSONException{
  JSONArray entries=new JSONArray(json);
  Map<String,Programme> result=new HashMap<>();
  for(int i=0;i<entries.length();i++){
   JSONObject entry=entries.optJSONObject(i);
   JSONObject channel=entry==null?null:entry.optJSONObject("channel");
   if(channel==null||!"Live".equals(entry.optString("type","Live")))continue;
   String title=entry.optString("title","").trim();
   long start=time(entry.optString("startTime")),end=time(entry.optString("endTime"));
   if(title.isEmpty()||entry.isNull("title")||start<0||end<=start)continue;
   Programme programme=new Programme(title,start,end);
   String name=channelName(channel.optString("title")),slug=channelName(channel.optString("slug"));
   if(!name.isEmpty())result.put(name,programme);
   if(!slug.isEmpty())result.put(slug,programme);
   JSONArray assets=entry.optJSONArray("audioAssets");
   if(assets==null)continue;
   for(int j=0;j<assets.length();j++){
    JSONObject asset=assets.optJSONObject(j);
    String key=asset==null?"":streamKey(asset.optString("url"));
    if(!key.isEmpty())result.put(key,programme);
   }
  }
  return result;
 }

 static Programme find(Map<String,Programme> schedule,RadioStation station){
  if(!isDr(station))return null;
  Programme stream=schedule.get(streamKey(station.url));
  return stream==null?schedule.get(channelName(station.name)):stream;
 }

 static boolean isDr(RadioStation station){
  HttpUrl url=HttpUrl.parse(station.url);
  String host=url==null?"":url.host();
  String name=station.name.toLowerCase(Locale.ROOT).trim();
  return name.matches("dr[ ._-]*p[1-8].*")||host.equals("dr.dk")||host.endsWith(".dr.dk")
      ||host.startsWith("drliveradio")&&host.endsWith(".akamaized.net");
 }

 private static String channelName(String name){
  String normalized=Normalizer.normalize(name.toLowerCase(Locale.ROOT).replace("&"," og ").replace("ø","o"),Normalizer.Form.NFD)
      .replaceAll("\\p{M}","").replaceAll("[^a-z0-9]","");
  return normalized.startsWith("drp")?normalized.substring(2):normalized;
 }

 private static String streamKey(String value){
  HttpUrl url=HttpUrl.parse(value);
  return url==null?"":url.host()+url.encodedPath();
 }

 private static long time(String value){
  Matcher match=TIMESTAMP.matcher(value);
  if(!match.matches())return -1;
  return EpgData.time(match.group(1)+match.group(2)+match.group(3)+match.group(4)+match.group(5)+match.group(6)+match.group(7));
 }

 static final class Programme {
  final String title;
  final long start,end;
  Programme(String title,long start,long end){this.title=title;this.start=start;this.end=end;}
  String titleAt(long now){return start<=now&&now<end?title:"";}
 }
}
