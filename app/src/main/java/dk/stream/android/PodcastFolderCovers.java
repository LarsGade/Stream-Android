package dk.stream.android;

import android.content.Context;
import android.util.AtomicFile;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.signature.ObjectKey;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

final class PodcastFolderCovers {
 private static final String PREFS="podcast_folder_covers";
 private static final int MAX_ENTRIES=256;
 private static final long MAX_CACHE_BYTES=128L*1024*1024;

 static long generation(Context context){
  return context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getLong("generation",0);
 }

 static synchronized void invalidate(Context context){
  context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit()
   .putLong("generation",generation(context)+1).apply();
  LocalFileArtwork.clearCloudCovers();
 }

 static String playbackCoverIdentity(Context context,LocalMedia file){
  return "podcast-folder:"+generation(context)+"\n"+file.podcastCoverKey;
 }

 static Object playbackCover(Context context,LocalMedia file){
  var cached=lookup(context,file.podcastCoverKey,generation(context));
  return cached==null?null:cached.orElse(null);
 }

 static Optional<Object> lookup(Context context,String uri,long generation){
  File file=file(context,uri,generation);
  if(!file.isFile())return null;
  return file.length()==0?Optional.empty():Optional.of(file);
 }

 static Object store(Context context,String uri,long generation,Object model)throws Exception{
  if(model==null)return write(context,uri,generation,null);
  var manager=Glide.with(context.getApplicationContext());
  var target=manager.downloadOnly().load(model)
   .signature(new ObjectKey("original-podcast-cover:"+generation))
   .diskCacheStrategy(DiskCacheStrategy.DATA).skipMemoryCache(true).submit();
  try{return write(context,uri,generation,target.get(12,TimeUnit.SECONDS));}
  finally{manager.clear(target);}
 }

 private static synchronized Object write(Context context,String uri,long generation,File cover)throws IOException{
  if(generation!=generation(context))return null;
  File image=file(context,uri,generation);
  File directory=image.getParentFile();
  if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Cover cache unavailable");
  AtomicFile atomic=new AtomicFile(image);
  FileOutputStream output=atomic.startWrite();
  try{
   if(cover!=null)try(FileInputStream source=new FileInputStream(cover)){
    byte[] buffer=new byte[16384];
    int count;
    while((count=source.read(buffer))!=-1)output.write(buffer,0,count);
   }
   atomic.finishWrite(output);
  }catch(IOException|RuntimeException failure){
   atomic.failWrite(output);
   throw failure;
  }
  File[] files=directory.listFiles();
  if(files!=null){
   long bytes=0;
   for(File cached:files)bytes+=cached.length();
   if(files.length>MAX_ENTRIES||bytes>MAX_CACHE_BYTES){
    Arrays.sort(files,Comparator.comparingLong(File::lastModified));
    for(int i=0;i<files.length&&(files.length-i>MAX_ENTRIES||bytes>MAX_CACHE_BYTES);i++){
     long length=files[i].length();
     if(files[i].delete())bytes-=length;
    }
   }
  }
  return cover==null?null:image;
 }

 private static File file(Context context,String uri,long generation){
  String key=UUID.nameUUIDFromBytes(("original-v2\n"+generation+"\n"+uri).getBytes(StandardCharsets.UTF_8)).toString();
  return new File(new File(context.getCacheDir(),"podcast-folder-covers"),key+".cover");
 }

 static String favoriteSuffix(java.util.Set<String> exclusions){
  return exclusions.isEmpty()?"":"\nfavorites\n"+String.join("\n",new java.util.TreeSet<>(exclusions));
 }

 static List<LocalMedia> children(Context context,LocalMedia folder,PcloudAccount account,
     ArchiveAudio archive,DrLydCatalog catalog)throws Exception{
  List<LocalMedia> children;
  if (RssPodcasts.collection(folder.uri)) children=RssPodcasts.load(RssPodcasts.feedUrl(folder.uri)).episodes();
  else if (ArchiveAudio.isCollection(folder.uri)) children=archive.episodes(folder);
  else if (DrLydCatalog.isSeries(folder.uri)) children = catalog.episodes(folder);
  else if (PcloudDocument.is(folder.uri)) {
   if (account == null) throw new IOException("Cloud unavailable");
   WebDavClient client = new WebDavClient(account);
   try {
    children = new ArrayList<>();
    for (WebDavClient.Entry entry : client.listCached(PcloudDocument.url(account, folder.uri))) {
     LocalMedia file = entry.media(account);
     if (LocalMediaPage.includes("Podcast",file)) children.add(file);
    }
   } finally { client.cancel(); }
  } else {
   children = new ArrayList<>(LocalMedia.children(context, folder));
   children.removeIf(entry->!LocalMediaPage.includes("Podcast",entry));
  }
  if (!OnlinePodcast.collection(folder.uri)) children.sort(NaturalNameOrder.MEDIA);
  return children;
 }

 static Object firstFileCover(List<LocalMedia> children,java.util.Set<String> exclusions,ArchiveAudio archive,DrLydCatalog catalog)throws Exception{
  for(LocalMedia file:children)if(!file.folder&&!exclusions.contains(file.uri))return fileCover(file,archive,catalog);
  return null;
 }

 private static Object fileCover(LocalMedia file,ArchiveAudio archive,DrLydCatalog catalog)throws Exception{
  String known=ArchiveAudio.knownCover(file);
  if(!known.isEmpty())return known;
  if(ArchiveAudio.isEpisode(file.uri)){
   String cover=archive.resolveCover(file);
   return cover.isEmpty()?null:cover;
  }
  if(DrLydCatalog.isEpisode(file.uri)){
   String cover=catalog.resolveArtwork(file);
   return cover.isEmpty()?null:cover;
  }
  return PlaybackArtwork.audioFileModel(file);
 }

 private PodcastFolderCovers(){}
}
