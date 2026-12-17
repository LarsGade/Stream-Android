package dk.stream.android;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import java.util.*;
import org.json.*;

/** References to user-selected documents. No media bytes are imported or copied. */
public final class LocalMedia {
 public final String uri,name,mime;
 final String artwork, publicationDate, podcastCoverKey;
 final boolean podcast,historyDisabled;
 final long durationMs;
 public final boolean folder;
 public LocalMedia(String uri,String name,String mime,boolean folder) {
  this(uri,name,mime,folder,"",false);
 }
 LocalMedia(String uri,String name,String mime,boolean folder,String artwork,boolean podcast) {
  this(uri,name,mime,folder,artwork,podcast,"");
 }
 LocalMedia(String uri,String name,String mime,boolean folder,String artwork,boolean podcast,String publicationDate) {
  this(uri,name,mime,folder,artwork,podcast,publicationDate,0);
 }
 LocalMedia(String uri,String name,String mime,boolean folder,String artwork,boolean podcast,String publicationDate,long durationMs) {
  this(uri,name,mime,folder,artwork,podcast,publicationDate,durationMs,"",false);
 }
 private LocalMedia(String uri,String name,String mime,boolean folder,String artwork,boolean podcast,String publicationDate,long durationMs,String podcastCoverKey,boolean historyDisabled) {
  this.historyDisabled=historyDisabled;
  this.podcastCoverKey=podcastCoverKey;
  this.durationMs=Math.max(0,durationMs);
  this.publicationDate=publicationDate==null?"":publicationDate;
  this.artwork=artwork==null?"":artwork;
  this.podcast=podcast;
  if(!"content".equals(java.net.URI.create(uri).getScheme())) throw new IllegalArgumentException("Document URI required");
  this.uri=uri;this.name=name==null?"Mediefil":name;this.mime=mime==null?"":mime;this.folder=folder;
 }
 LocalMedia withPodcastCover(String key){
  String coverKey=key==null?"":key;
  return podcastCoverKey.equals(coverKey)?this:new LocalMedia(uri,name,mime,folder,artwork,podcast,publicationDate,durationMs,coverKey,historyDisabled);
 }
 LocalMedia asPodcast(){return podcast?this:new LocalMedia(uri,name,mime,folder,artwork,true,publicationDate,durationMs,podcastCoverKey,historyDisabled);}
 LocalMedia withHistoryDisabled(boolean disabled){
  return disabled==historyDisabled?this:new LocalMedia(uri,name,mime,folder,artwork,podcast,publicationDate,durationMs,podcastCoverKey,disabled);
 }
 JSONObject playbackJson() throws JSONException {
  JSONObject value=json();
  if(historyDisabled)value.put("historyDisabled",true);
  return value;
 }
 public String displayName() {if(folder) return name;return name.replaceFirst("(?i)\\.(mp3|m4a|m4b|aac|flac|wav|ogg|opus|wma|aiff|alac|mp4|mkv|webm|avi|mov|m4v|mpeg|mpg|3gp|ts|jpg|jpeg|png|gif|webp|bmp|heic|heif|avif|svg|tif|tiff|ico)$","");}
 public String displayFileName(){String label=displayName();int slash=label.lastIndexOf(" / ");return slash<0?label:label.substring(slash+3);}
 public boolean image() {return !folder&&(mime.startsWith("image/")||name.toLowerCase(Locale.ROOT).matches(".*\\.(jpg|jpeg|png|gif|webp|bmp|heic|heif|avif|svg|tif|tiff|ico)$"));}
 public boolean audio() {return !image()&&!name.toLowerCase(Locale.ROOT).matches(".*\\.(mkv|avi|mov|m4v)$")&&(mime.startsWith("audio/") || name.toLowerCase(Locale.ROOT).matches(".*\\.(mp3|m4a|m4b|aac|flac|wav|ogg|opus|wma|aiff|alac|amr|aif|oga|mka|ac3|eac3|dts)$"));}
 private boolean videoExtension(){return name.toLowerCase(Locale.ROOT).matches(".*\\.(mp4|mkv|webm|avi|mov|m4v|mpeg|mpg|3gp|ts)$");}
 static boolean retiredReference(String uri){
  return uri.startsWith("content://dk.stream.android.youtube/");
 }
 public boolean supported() {return !retiredReference(uri)&&(folder || image() || audio() || mime.startsWith("video/") || videoExtension());}
 public JSONObject json() throws JSONException {
  JSONObject value=new JSONObject().put("uri",uri).put("name",name).put("mime",mime).put("folder",folder);
  if(!artwork.isEmpty())value.put("artwork",artwork);
  if(podcast)value.put("podcast",true);
  if(!podcastCoverKey.isEmpty())value.put("podcastCoverKey",podcastCoverKey);
  if(!publicationDate.isEmpty())value.put("publicationDate",publicationDate);
  if(durationMs>0)value.put("durationMs",durationMs);
  return value;
 }
 public static LocalMedia from(JSONObject value) throws JSONException {return new LocalMedia(value.getString("uri"),value.getString("name"),value.optString("mime",""),value.optBoolean("folder"),value.optString("artwork"),value.optBoolean("podcast"),value.optString("publicationDate",""),value.optLong("durationMs",0),value.optString("podcastCoverKey",""),value.optBoolean("historyDisabled"));}
 public static LocalMedia describe(Context context,Uri uri,boolean tree) {
  if(tree) uri=DocumentsContract.buildDocumentUriUsingTree(uri,DocumentsContract.getTreeDocumentId(uri));
  String name="",mime=context.getContentResolver().getType(uri);
  try(Cursor cursor=context.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {if(cursor!=null && cursor.moveToFirst()) name=cursor.getString(0);}
  if(name==null || name.isEmpty()) name=tree?"Mappe":"Mediefil";
  return new LocalMedia(uri.toString(),name,mime==null?"":mime,tree);
 }
 public static List<LocalMedia> children(Context context,LocalMedia folder) {
  Uri parent=Uri.parse(folder.uri),children=DocumentsContract.buildChildDocumentsUriUsingTree(parent,DocumentsContract.getDocumentId(parent));
  List<LocalMedia> result=new ArrayList<>();
  String[] columns={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE};
  try(Cursor cursor=context.getContentResolver().query(children,columns,null,null,null)) {
   if(cursor==null) throw new IllegalStateException("Mappe utilgængelig");
   while(cursor.moveToNext()) {
    String mime=cursor.getString(2);if(mime==null) mime="";
    LocalMedia entry=new LocalMedia(DocumentsContract.buildDocumentUriUsingTree(parent,cursor.getString(0)).toString(),cursor.getString(1),mime,DocumentsContract.Document.MIME_TYPE_DIR.equals(mime));
    if(entry.supported()) result.add(entry);
   }
  }
  Collections.sort(result,NaturalNameOrder.MEDIA);return result;
 }
 /** Iterative traversal includes every depth and guards against provider cycles. */
 public static List<LocalMedia> contents(Context context,LocalMedia root) {
  List<LocalMedia> direct=children(context,root);
  List<LocalMedia> result=new ArrayList<>(direct);
  ArrayDeque<LocalMedia> pending=new ArrayDeque<>();Set<String> visited=new HashSet<>();visited.add(root.uri);
  for(LocalMedia entry:direct) if(entry.folder) pending.add(entry);
  while(!pending.isEmpty()) {
   if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
   LocalMedia folder=pending.removeFirst();if(!visited.add(folder.uri)) continue;
   for(LocalMedia entry:children(context,folder)) {
    LocalMedia relative=new LocalMedia(entry.uri,folder.name+" / "+entry.name,entry.mime,entry.folder);
    if(entry.folder) pending.addLast(relative);else result.add(relative);
   }
  }
  return result;
 }
 @Override public String toString() {return name;}
}
