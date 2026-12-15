package dk.stream.android;

import android.os.SystemClock;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import okhttp3.*;

final class IcyRadioGuide {
 private static final long REFRESH_MS=15000;
 private static final long MAX_TITLE_AGE_MS=90000;
 private static final OkHttpClient HTTP=new OkHttpClient.Builder().callTimeout(8,TimeUnit.SECONDS).build();
 private static final Pattern STREAM_TITLE=Pattern.compile("StreamTitle='(.*?)';",Pattern.CASE_INSENSITIVE|Pattern.DOTALL);
 private static final Map<String,Entry> entries=new HashMap<>();

 private static final class Entry {
  String title="";
  long receivedAt,nextFetch;
  boolean running;
 }

 static synchronized String title(RadioStation station){
  String endpoint=RadioProgramme.metadataEndpoint(station);
  if(endpoint==null)return "";
  Entry entry=entries.computeIfAbsent(endpoint,key->new Entry());
  long now=SystemClock.elapsedRealtime();
  if(!entry.running&&now>=entry.nextFetch)fetch(station,endpoint,entry);
  return now-entry.receivedAt<MAX_TITLE_AGE_MS?entry.title:"";
 }

 static synchronized long refreshDelay(RadioStation station){
  Entry entry=entries.get(RadioProgramme.metadataEndpoint(station));
  return entry==null||entry.running?1000:Math.max(1000,entry.nextFetch-SystemClock.elapsedRealtime());
 }

 private static void fetch(RadioStation station,String endpoint,Entry entry){
  entry.running=true;
  Request request=new Request.Builder().url(endpoint).header("Icy-MetaData","1").build();
  HTTP.newCall(request).enqueue(new Callback(){
   @Override public void onFailure(Call call,IOException failure){complete(entry,null);}
   @Override public void onResponse(Call call,Response response){
    String programme=null;
    try(response){
     if(response.isSuccessful()&&response.body()!=null){
      int interval=Integer.parseInt(response.header("icy-metaint","0"));
      programme=readProgramme(response.body().byteStream(),interval,station);
     }
    }catch(IOException|NumberFormatException unavailable){}
    complete(entry,programme);
   }
  });
 }

 private static synchronized void complete(Entry entry,String programme){
  long now=SystemClock.elapsedRealtime();
  if(programme!=null&&!programme.isBlank()){
   entry.title=programme;
   entry.receivedAt=now;
  }
  entry.running=false;
  entry.nextFetch=now+REFRESH_MS;
 }

 static String readProgramme(InputStream input,int interval,RadioStation station)throws IOException{
  if(interval<=0||interval>512*1024)return "";
  byte[] buffer=new byte[8192];
  for(int block=0;block<3;block++){
   for(int remaining=interval;remaining>0;){
    int read=input.read(buffer,0,Math.min(remaining,buffer.length));
    if(read<0)return "";
    remaining-=read;
   }
   int units=input.read();
   if(units<0)return "";
   byte[] metadata=new byte[units*16];
   for(int offset=0;offset<metadata.length;){
    int read=input.read(metadata,offset,metadata.length-offset);
    if(read<0)throw new EOFException("Incomplete ICY metadata");
    offset+=read;
   }
   var match=STREAM_TITLE.matcher(decode(metadata));
   if(match.find()){
    String programme=RadioProgramme.icyProgramme(station,match.group(1));
    if(programme!=null&&!programme.isEmpty())return programme;
   }
  }
  return "";
 }

 private static String decode(byte[] metadata){
  try{return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(metadata)).toString();}
  catch(CharacterCodingException invalid){return new String(metadata,java.nio.charset.Charset.forName("windows-1252"));}
 }

 private IcyRadioGuide(){}
}
