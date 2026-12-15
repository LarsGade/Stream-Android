package dk.stream.android;
import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import java.util.*;
/** Artwork comes only from the original media file, never from its programme name. */
@androidx.media3.common.util.UnstableApi
final class LocalFileArtwork {
 private static final byte[] MISSING_COVER=new byte[0];
 private static final android.util.LruCache<String,byte[]> cloudCovers=new android.util.LruCache<String,byte[]>(16*1024*1024){
  @Override protected int sizeOf(String uri,byte[] cover){return Math.max(1024,cover.length);}
 };
 static void clearCloudCovers(){cloudCovers.evictAll();}
 static String asset(LocalMedia file){return null;}
 static byte[] bytes(Context context,LocalMedia file){
  if(file==null||file.folder||file.image()||SaavnMusic.is(file.uri))return null;
  boolean cloud=PcloudDocument.is(file.uri);
  MediaMetadataRetriever retriever=null;
  try{
   if(cloud){
    PcloudAccount account=new LibraryStore(context).cloudAccount();
    if(account==null)return null;
    okhttp3.HttpUrl url=PcloudDocument.url(account,file.uri);
    byte[] cached=cloudCovers.get(file.uri);
    if(cached!=null)return cached==MISSING_COVER?null:cached;
    if(file.audio()){
     String name=file.name.toLowerCase(Locale.ROOT);
     if(name.endsWith(".mp3")||name.endsWith(".flac")||file.mime.equals("audio/mpeg")||file.mime.endsWith("flac")){
      try{
       byte[] cover=CloudAudioArtwork.read(new WebDavClient(account).streamClient(),url);
       if(cover!=null){cloudCovers.put(file.uri,cover);return cover;}
      }catch(Exception unavailable){/* The platform retriever handles other variants. */}
     }
    }
    retriever=new MediaMetadataRetriever();
    WebDavClient.metadataSource(retriever,account,url);
   }else{
    retriever=new MediaMetadataRetriever();
    retriever.setDataSource(context,Uri.parse(file.uri));
   }
   byte[] data=retriever.getEmbeddedPicture();
   if(data==null&&!file.audio()&&android.os.Build.VERSION.SDK_INT>=27){
    android.graphics.Bitmap frame=retriever.getScaledFrameAtTime(-1,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,192,192);
    if(frame!=null){
     try(java.io.ByteArrayOutputStream output=new java.io.ByteArrayOutputStream()){
      if(frame.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,output))data=output.toByteArray();
     }finally{frame.recycle();}
    }
   }
   if(data==null||data.length==0||data.length>CloudAudioArtwork.MAX_BYTES){
    // A successful metadata read without artwork need not be repeated on every bind.
    if(cloud&&file.audio())cloudCovers.put(file.uri,MISSING_COVER);
    return null;
   }
   if(cloud)cloudCovers.put(file.uri,data);
   return data;
  }catch(Exception unavailable){return null;}finally{try{if(retriever!=null)retriever.release();}catch(Exception ignored){}}
 }
 private LocalFileArtwork(){}
}
