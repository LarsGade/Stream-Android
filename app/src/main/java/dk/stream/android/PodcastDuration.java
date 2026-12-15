package dk.stream.android;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import java.util.regex.Pattern;

final class PodcastDuration {
 private static final Pattern ISO=Pattern.compile("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+(?:\\.\\d+)?)S)?");

 static long fromSeconds(String value){
  if(value==null||value.isEmpty())return 0;
  try{
   double seconds=0;
   var iso=ISO.matcher(value);
   if(iso.matches()){
    for(int part=1;part<=3;part++)seconds=seconds*60+(iso.group(part)==null?0:Double.parseDouble(iso.group(part)));
   }else{
    for(String part:value.split(":",-1))seconds=seconds*60+Double.parseDouble(part);
   }
   return seconds>0&&seconds<=Long.MAX_VALUE/1000d?Math.round(seconds*1000):0;
  }catch(NumberFormatException invalid){return 0;}
 }

 static long read(Context context,LocalMedia file){
  if(SaavnMusic.is(file.uri)){
   try{return SaavnMusic.resolve(context,SaavnMusic.id(file.uri),false).duration*1000;}
   catch(Exception unavailable){return 0;}
  }
  MediaMetadataRetriever retriever=null;
  try{
   retriever=new MediaMetadataRetriever();
   if(PcloudDocument.is(file.uri)){
    PcloudAccount account=new LibraryStore(context).cloudAccount();
    if(account==null)return 0;
    WebDavClient.metadataSource(retriever,account,PcloudDocument.url(account,file.uri));
   }else if(OnlinePodcast.episode(file.uri)){
    retriever.setDataSource(OnlinePodcast.audioUrl(Uri.parse(file.uri)),java.util.Collections.emptyMap());
   }else retriever.setDataSource(context,Uri.parse(file.uri));
   return Math.max(0,Long.parseLong(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)));
  }catch(Exception unavailable){return 0;}
  finally{if(retriever!=null)try{retriever.release();}catch(Exception ignored){}}
 }

 private PodcastDuration(){}
}
