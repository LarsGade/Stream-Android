package dk.stream.android;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Presents on-demand video as seekable HLS with a Cast-compatible video and audio track. */
final class CastVideo implements AutoCloseable {
 // 6.4 seconds is an exact multiple of a 1024-sample AAC frame at 48 kHz.
 private static final long SEGMENT_MILLIS=6400;
 private static final int MAX_SEGMENTS=10000;
 private final File binaries;
 private final String source;
 private final Map<Integer,byte[]> cached=new LinkedHashMap<>(8,0.75f,true);
 private final Set<Process> processes=new HashSet<>();
 private volatile boolean closed;
 private long durationMillis;

 CastVideo(File binaries,String source){
  this.binaries=binaries;
  this.source=source;
 }

 private String probe()throws IOException{
  byte[] result=run("ffprobe",65536,"-v","error","-protocol_whitelist",protocols(),"-rw_timeout","8000000","-select_streams","V:0",
   "-show_entries","stream=codec_type,codec_name,pix_fmt,level,width,height:format=duration",
   "-of","default=noprint_wrappers=1",source);
  String info=new String(result,StandardCharsets.UTF_8);
  if(!info.contains("codec_type=video"))throw new IOException("No video track");
  return info;
 }

 static boolean directVideo(String mime,String probe){
  if(!"video/mp4".equals(mime))return false;
  Map<String,String> values=new HashMap<>();
  for(String line:probe.split("\\R")){
   int separator=line.indexOf('=');
   if(separator>0)values.put(line.substring(0,separator),line.substring(separator+1));
  }
  try{
   int width=Integer.parseInt(values.getOrDefault("width","0"));
   int height=Integer.parseInt(values.getOrDefault("height","0"));
   int level=Integer.parseInt(values.getOrDefault("level","0"));
   return "h264".equals(values.get("codec_name"))&&"yuv420p".equals(values.get("pix_fmt"))
    &&width>0&&height>0&&Math.max(width,height)<=1920&&Math.min(width,height)<=1080
    &&level>0&&level<=42;
  }catch(NumberFormatException malformed){return false;}
 }

 String publishIfNeeded(LocalCastHttpServer server,String mime)throws IOException{
  String info=probe();
  return directVideo(mime,info)?null:publish(server,info);
 }

 String publish(LocalCastHttpServer server)throws IOException{return publish(server,probe());}

 private String publish(LocalCastHttpServer server,String info)throws IOException{
  for(String line:info.split("\\R"))if(line.startsWith("duration=")){
   try{durationMillis=Math.round(Double.parseDouble(line.substring(9))*1000);}
   catch(NumberFormatException invalid){throw new IOException("Unknown video duration",invalid);}
  }
  if(durationMillis<=0||durationMillis>MAX_SEGMENTS*SEGMENT_MILLIS)throw new IOException("Unknown video duration");
  server.onClose(this);
  String group=UUID.randomUUID().toString();
  StringBuilder playlist=new StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-PLAYLIST-TYPE:VOD\n#EXT-X-TARGETDURATION:")
   .append((SEGMENT_MILLIS+999)/1000).append("\n#EXT-X-MEDIA-SEQUENCE:0\n");
  for(int index=0;index*SEGMENT_MILLIS<durationMillis;index++){
   int segment=index;
   String name="segment-"+index+".ts";
   long length=Math.min(SEGMENT_MILLIS,durationMillis-index*SEGMENT_MILLIS);
   playlist.append("#EXTINF:").append(seconds(length)).append(",\n").append(name).append('\n');
   server.addNamedDeferred(group,name,()->{
    byte[] data=segment(segment);
    return new LocalCastHttpServer.Media(offset->new ByteArrayInputStream(data,(int)offset,data.length-(int)offset),
     data.length,"video/mp2t");
   });
  }
  byte[] manifest=playlist.append("#EXT-X-ENDLIST\n").toString().getBytes(StandardCharsets.UTF_8);
  return server.addNamed(group,"stream.m3u8",()->new ByteArrayInputStream(manifest),manifest.length,"application/vnd.apple.mpegurl");
 }

 long duration(){return durationMillis;}

 private synchronized byte[] segment(int index)throws IOException{
  byte[] result=cached.get(index);
  if(result!=null)return result;
  long start=index*SEGMENT_MILLIS;
  long length=Math.min(SEGMENT_MILLIS,durationMillis-start);
  result=run("ffmpeg",8*1024*1024,"-v","error","-nostdin","-protocol_whitelist",protocols(),"-rw_timeout","8000000",
   "-ss",seconds(start),"-threads","2","-i",source,"-t",seconds(length),"-map","0:V:0","-map","0:a:0?",
   "-vf","scale=w='min(1280,iw)':h='min(720,ih)':force_original_aspect_ratio=decrease:force_divisible_by=2,format=yuv420p",
   "-fpsmax","30","-c:v","libopenh264","-profile:v","constrained_baseline","-b:v","2500k","-threads","2","-c:a","aac","-ac","2",
   "-ar","48000","-b:a","128k","-bsf:a","noise=drop=lt(pts\\,0)","-output_ts_offset",seconds(start),
   "-mpegts_flags","+initial_discontinuity","-f","mpegts","pipe:1");
  if(result.length==0)throw new IOException("Empty video segment");
  cached.put(index,result);
  if(cached.size()>4)cached.remove(cached.keySet().iterator().next());
  return result;
 }

 private byte[] run(String program,int limit,String... arguments)throws IOException{
  List<String> command=new ArrayList<>();
  command.add(new File(binaries,"libstream_"+program+".so").getAbsolutePath());
  Collections.addAll(command,arguments);
  Process process;
  synchronized(processes){
   if(closed)throw new IOException("Cast session closed");
   process=new ProcessBuilder(command).redirectError(new File("/dev/null")).start();
   processes.add(process);
  }
  Runnable timeout=()->process.destroyForcibly();
  java.util.concurrent.ScheduledFuture<?> deadline=KillTimer.INSTANCE.schedule(timeout,20,TimeUnit.SECONDS);
  try(InputStream input=process.getInputStream();ByteArrayOutputStream output=new ByteArrayOutputStream()){
   byte[] buffer=new byte[32768];
   for(int read;(read=input.read(buffer))!=-1;){
    if(output.size()+read>limit)throw new IOException("Cast segment too large");
    output.write(buffer,0,read);
   }
   if(process.waitFor()!=0)throw new IOException("Video conversion failed");
   return output.toByteArray();
  }catch(InterruptedException cancelled){
   Thread.currentThread().interrupt();
   throw new IOException("Video conversion interrupted",cancelled);
  }finally{
   deadline.cancel(false);
   process.destroyForcibly();
   synchronized(processes){processes.remove(process);}
  }
 }

 private String protocols(){
  return source.startsWith("https://")||source.startsWith("http://")?"http,https,tcp,tls":"file";
 }

 private static String seconds(long millis){return String.format(Locale.ROOT,"%.3f",millis/1000.0);}

 @Override public void close(){
  synchronized(processes){
   closed=true;
   for(Process process:processes)process.destroyForcibly();
  }
 }

 private static final class KillTimer{
  static final java.util.concurrent.ScheduledThreadPoolExecutor INSTANCE=
   new java.util.concurrent.ScheduledThreadPoolExecutor(1,task->{
    Thread thread=new Thread(task,"cast-video-timeout");
    thread.setDaemon(true);
    return thread;
   });
  static{INSTANCE.setRemoveOnCancelPolicy(true);}
 }
}
