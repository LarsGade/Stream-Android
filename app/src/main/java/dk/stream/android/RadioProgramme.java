package dk.stream.android;

import androidx.media3.common.Metadata;
import androidx.media3.extractor.metadata.icy.IcyInfo;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import okhttp3.HttpUrl;
import androidx.media3.extractor.metadata.id3.TextInformationFrame;

@androidx.media3.common.util.UnstableApi
final class RadioProgramme {
 private static final Pattern RADIO_IIII_TITLE=Pattern.compile(
     "^Nu:\\s*(.*?)(?:\\s*[-–—]\\s*\\d{1,2}[.:]\\d{2}\\s*:.*)?$",Pattern.CASE_INSENSITIVE);
 private static final Pattern TITLE_SEPARATOR=Pattern.compile("\\s+[-–—]\\s+");
 private RadioProgramme(){}

 /** Null means no title update. A blank title explicitly clears the previous one. */
 static String streamTitle(Metadata metadata){
  for(int i=0;i<metadata.length();i++){
   Metadata.Entry entry=metadata.get(i);
   if(entry instanceof TextInformationFrame text&&isTitleFrame(text)&&!text.values.isEmpty()){
    return clean(text.values.get(0));
   }
  }
  return null;
 }

 static String streamTitle(Metadata metadata,RadioStation station){
  String title=streamTitle(metadata);
  if(title!=null)return title;
  for(int i=0;i<metadata.length();i++){
   if(metadata.get(i) instanceof IcyInfo icy&&icy.title!=null){
    String programme=icyProgramme(station,icy.title);
    if(programme!=null)return programme;
   }
  }
  return null;
 }

 static String icyProgramme(RadioStation station,String streamTitle){
  String endpoint=metadataEndpoint(station);
  String title=clean(streamTitle);
  if(RADIO_IIII_STREAM.equals(endpoint)){
   Matcher match=RADIO_IIII_TITLE.matcher(title);
   return match.matches()?clean(match.group(1)):"";
  }
  if(R8DIO_STREAM.equals(endpoint)){
   Matcher separator=TITLE_SEPARATOR.matcher(title);
   if(!separator.find())return "";
   String programme=clean(title.substring(0,separator.start()));
   return programme.equalsIgnoreCase("r8Dio")?"":programme;
  }
  return null;
 }

 private static final String RADIO_IIII_STREAM="https://netradio.radio4.dk/radio4";
 private static final String R8DIO_STREAM="https://s3.radio.co/s7cd1ffe2f/listen";

 static String metadataEndpoint(RadioStation station){
  HttpUrl url=HttpUrl.parse(station.url);
  String name=station.name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
  if(name.equals("radioiiii")||name.equals("radio4")||url!=null&&url.host().equals("netradio.radio4.dk"))return RADIO_IIII_STREAM;
  if(name.equals("r8dio")||url!=null&&url.encodedPath().startsWith("/s7cd1ffe2f/")&&url.host().endsWith(".radio.co"))return R8DIO_STREAM;
  return null;
 }

 private static boolean isTitleFrame(TextInformationFrame frame){
  if("TIT2".equals(frame.id)||"TT2".equals(frame.id))return true;
  if(!"TXXX".equals(frame.id)||frame.description==null)return false;
  String field=frame.description.toLowerCase(java.util.Locale.ROOT).replaceAll("[ _-]","");
  return field.equals("programmetitle")||field.equals("programtitle");
 }

 static String subtitle(String value,CharSequence stationName){
  String title=clean(value);
  return title.equalsIgnoreCase(clean(stationName==null?null:stationName.toString()))
      ||title.equalsIgnoreCase(PlaybackText.SOURCE)
      ||title.equalsIgnoreCase(UiText.text(PlaybackText.SOURCE))?"":title;
 }

 private static String clean(String value){
  return value==null?"":value.replace('\0',' ').trim();
 }
}
