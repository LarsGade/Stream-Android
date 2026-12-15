package dk.stream.android;

import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

final class PodcastTitles {
 static String series(String mediaKey){
  if(!OnlinePodcast.episode(mediaKey))return "";
  String series=Uri.parse(mediaKey).getQueryParameter("series");
  return series==null?"":series.trim();
 }

 static String series(LocalMedia episode){
  String name=series(episode.uri);
  if(!name.isEmpty())return name;
  int separator=episode.name.lastIndexOf(" / ");
  if(separator<0)return null;
  String parent=episode.name.substring(0,separator);
  int ancestor=parent.lastIndexOf(" / ");
  return ancestor<0?parent:parent.substring(ancestor+3);
 }

 static CharSequence bar(LocalMedia file,String mediaKey,String title){
  String series=series(mediaKey);
  String episode=file==null?title:file.displayName();
  return withDate(series.isEmpty()?episode:series+" - "+episode,file);
 }

 static CharSequence withDate(String title,LocalMedia file){
  if(file==null||file.publicationDate.isEmpty())return title;
  SpannableString result=new SpannableString(title+" ("+file.publicationDate+")");
  result.setSpan(new ForegroundColorSpan(0xFFAAAAAA),title.length()+1,result.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  return result;
 }

 private PodcastTitles(){}
}
