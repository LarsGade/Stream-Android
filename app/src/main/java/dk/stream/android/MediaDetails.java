package dk.stream.android;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.graphics.Typeface;
import android.text.format.DateUtils;
import android.webkit.MimeTypeMap;
import android.widget.TextView;
import android.text.format.Formatter;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import androidx.appcompat.app.AlertDialog;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

final class MediaDetails {
 private static final java.util.concurrent.ExecutorService reader=Executors.newFixedThreadPool(2);

 static void add(PopupMenu menu,Context context,Object value){
  menu.getMenu().add(0,android.view.View.generateViewId(),MediaMenuOrder.DETAILS,UiText.text("Detaljer")).setOnMenuItemClickListener(item->{
   show(context,value);
   return true;
  });
 }

 static void folder(Context context,android.view.View anchor,String name){
  PopupMenu menu=new StablePopupMenu(context,anchor);
  add(menu,context,name);
  menu.show();
 }

 private static void show(Context context,Object value){
  if(value instanceof FavoriteLists.Item item)value=item.file!=null?item.file:item.stream!=null?item.stream:item.radio;
  Map<String,String> details=new LinkedHashMap<>();
  LocalMedia file=value instanceof LocalMedia media?media:null;
  if(file!=null){
   put(details,"Titel",file.displayName());
   put(details,"Filtype",file.folder?UiText.text("Mappe"):fileType(file.name,file.mime));
   put(details,"Kilde",UiText.text(PcloudDocument.is(file.uri)||DriveDocuments.is(file.uri)?"Cloud":OnlinePodcast.episode(file.uri)||OnlinePodcast.collection(file.uri)||SaavnMusic.is(file.uri)?"Internetkilde":"Lokale filer"));
   if(!file.folder){
    put(details,"Filnavn",file.name);
    put(details,"Dato",file.publicationDate);
    duration(details,file.durationMs>0?file.durationMs:PlaybackHistory.get(context,file.uri).duration);
    size(context,details,PcloudDocument.size(file.uri));
   }
  }else if(value instanceof Library.Entry entry){
   Playlist.Channel channel=entry.channel;
   put(details,"Titel",channel.name);
   put(details,"Gruppe",channel.group);
   put(details,"TV-Guide",channel.epgName);
   duration(details,PlaybackHistory.get(context,channel.url).duration);
   if(channel.seriesId==null)format(details,channel.url);
   put(details,"Kilde",UiText.text("Internetkilde"));
  }else if(value instanceof RadioStation station){
   put(details,"Titel",station.displayName());
   if(!station.displayName().equals(station.name))put(details,"Originaltitel",station.name);
   put(details,"Land",station.country);
   format(details,station.url);
   if(station.hls)details.putIfAbsent("Filtype","HLS");
  }else if(value instanceof SaavnSong song){
   put(details,"Titel",song.title);
   put(details,"Kunstner",song.artist);
   put(details,"Album",song.album);
   duration(details,song.duration*1000);
   format(details,song.stream);
   okhttp3.HttpUrl url=okhttp3.HttpUrl.parse(song.stream);
   if(url!=null){
    var quality=java.util.regex.Pattern.compile("_(96|160|320)\\.[a-z0-9]+$").matcher(url.encodedPath());
    if(quality.find())put(details,"Bitrate",quality.group(1)+" kbit/s");
   }
  }else if(value instanceof OpenSpotSaavnApi.Entity entity){
   put(details,"Titel",entity.name);
   if(entity.type==OpenSpotSaavnApi.ALBUM&&entity.detail.contains(" · "))put(details,"År",entity.detail.substring(entity.detail.lastIndexOf(" · ")+3));
  }else{
   put(details,"Titel",String.valueOf(value));
   put(details,"Filtype",UiText.text("Mappe"));
  }

  var builder=new AlertDialog.Builder(context);
  Context dialogContext=builder.getContext();
  ScrollView scroll=new ScrollView(dialogContext);
  LinearLayout fields=new LinearLayout(dialogContext);
  fields.setOrientation(LinearLayout.VERTICAL);
  int inset=Math.round(24*dialogContext.getResources().getDisplayMetrics().density);
  fields.setPadding(inset,0,inset,0);
  scroll.addView(fields);
  renderFields(fields,details);
  var dialog=builder.setTitle(UiText.text("Detaljer")).setView(scroll)
   .setPositiveButton(android.R.string.ok,null).show();
  TextView heading=dialog.findViewById(androidx.appcompat.R.id.alertTitle);
  if(heading!=null)heading.setTypeface(heading.getTypeface(),Typeface.BOLD);
  if(file==null||file.folder)return;
  Map<String,String> base=new LinkedHashMap<>(details);
  reader.execute(()->{
   readFile(context.getApplicationContext(),file,base);
   new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
    if(dialog.isShowing())renderFields(fields,base);
   });
  });
 }

 private static void readFile(Context context,LocalMedia file,Map<String,String> details){
  Uri uri=Uri.parse(file.uri);
  boolean cloud=PcloudDocument.is(file.uri);
  if(!cloud&&!OnlinePodcast.episode(file.uri)&&!SaavnMusic.is(file.uri)){
   try(var cursor=context.getContentResolver().query(uri,new String[]{OpenableColumns.SIZE},null,null,null)){
    if(cursor!=null&&cursor.moveToFirst()&&!cursor.isNull(0))size(context,details,cursor.getLong(0));
   }catch(RuntimeException unavailable){}
  }
  if(!details.containsKey("Filtype")){
   try{put(details,"Filtype",fileType(file.name,context.getContentResolver().getType(uri)));}
   catch(RuntimeException unavailable){}
  }
  if(file.image()||SaavnMusic.is(file.uri))return;
  MediaMetadataRetriever metadata=null;
  try{
   metadata=new MediaMetadataRetriever();
   if(cloud){
    PcloudAccount account=new LibraryStore(context).load().pcloud;
    if(account==null)return;
    WebDavClient.metadataSource(metadata,account,PcloudDocument.url(account,file.uri));
   }else if(OnlinePodcast.episode(file.uri))metadata.setDataSource(OnlinePodcast.audioUrl(uri),java.util.Collections.emptyMap());
   else metadata.setDataSource(context,uri);
   if(!details.containsKey("Filtype"))put(details,"Filtype",fileType(file.name,metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)));
   if(!details.containsKey("Varighed"))duration(details,number(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)));
   long bitrate=number(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE));
   if(bitrate>0)put(details,"Bitrate",Math.max(1,bitrate/1000)+" kbit/s");
   String width=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
   String height=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
   if(width!=null&&height!=null)put(details,"Opløsning",width+" × "+height);
   put(details,"Kunstner",metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST));
   put(details,"Album",metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM));
  }catch(Exception unavailable){}
  finally{if(metadata!=null)try{metadata.release();}catch(Exception ignored){}}
 }

 private static long number(String value){
  try{return Long.parseLong(value);}catch(NumberFormatException invalid){return 0;}
 }
 private static void duration(Map<String,String> details,long millis){
  if(millis>0)put(details,"Varighed",DateUtils.formatElapsedTime(millis/1000));
 }
 private static void size(Context context,Map<String,String> details,long size){
  if(size>=0)put(details,"Størrelse",Formatter.formatFileSize(context,size));
 }
 private static void format(Map<String,String> details,String address){
  okhttp3.HttpUrl url=okhttp3.HttpUrl.parse(address);
  if(url!=null)put(details,"Filtype",fileType(url.pathSegments().get(url.pathSize()-1),null));
 }

 static String fileType(String filename,String mime){
  int dot=filename.lastIndexOf('.');
  MimeTypeMap types=MimeTypeMap.getSingleton();
  if(dot>Math.max(filename.lastIndexOf('/'),0)){
   String extension=filename.substring(dot+1).toLowerCase(Locale.ROOT);
   if(types.hasExtension(extension)||switch(extension){
    case "m3u8","m3u","mpd","m4a","m4b","mkv","flac","opus","heic","avif","ts","webm"->true;
    default->false;
   })return extension.toUpperCase(Locale.ROOT);
  }
  if(mime==null)return "";
  String normalized=mime.split(";",2)[0].trim().toLowerCase(Locale.ROOT);
  if(normalized.equals("application/octet-stream"))return "";
  String extension=switch(normalized){
   case "audio/mpeg","audio/mp3","audio/x-mp3"->"mp3";
   case "audio/mp4","audio/x-m4a"->"m4a";
   case "video/mp4"->"mp4";
   case "audio/flac","audio/x-flac"->"flac";
   case "application/vnd.apple.mpegurl","application/x-mpegurl","audio/mpegurl","audio/x-mpegurl"->"m3u8";
   default->types.getExtensionFromMimeType(normalized);
  };
  return extension==null?"":extension.toUpperCase(Locale.ROOT);
 }
 private static void put(Map<String,String> details,String key,String value){
  if(value!=null&&!value.isBlank())details.put(key,value);
 }
 static void renderFields(LinearLayout fields,Map<String,String> details){
  fields.removeAllViews();
  Context context=fields.getContext();
  int gap=Math.round(12*context.getResources().getDisplayMetrics().density);
  details.forEach((key,value)->{
   TextView label=new TextView(context);
   label.setText(UiText.text(key));
   label.setTextSize(16);
   label.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
   label.getPaint().setFakeBoldText(!label.getTypeface().isBold());
   if(fields.getChildCount()>0)label.setPadding(0,gap,0,0);
   fields.addView(label);
   TextView content=new TextView(context);
   content.setText(value);
   content.setTextSize(16);
   content.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
   fields.addView(content);
  });
 }
 private MediaDetails(){}
}
