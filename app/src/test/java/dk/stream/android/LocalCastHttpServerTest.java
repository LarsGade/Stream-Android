package dk.stream.android;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.junit.*;
import static org.junit.Assert.*;

public class LocalCastHttpServerTest {
 private LocalCastHttpServer server;private URL url;private int opens;
 @Before public void setup() throws Exception {server=new LocalCastHttpServer(InetAddress.getLoopbackAddress());url=new URL(server.add(()->{opens++;return new ByteArrayInputStream("0123456789".getBytes(StandardCharsets.US_ASCII));},10,"audio/mpeg"));}
 @After public void close(){server.close();}
 private String request(String method,String path,String extra) throws Exception {try(Socket socket=new Socket(url.getHost(),url.getPort())){socket.setSoTimeout(3000);socket.getOutputStream().write((method+" "+path+" HTTP/1.1\r\nHost: localhost\r\n"+extra+"\r\n").getBytes(StandardCharsets.US_ASCII));ByteArrayOutputStream result=new ByteArrayOutputStream();byte[] buffer=new byte[1024];int count;while((count=socket.getInputStream().read(buffer))!=-1)result.write(buffer,0,count);return result.toString("US-ASCII");}}
 @Test public void servesOnlyExplicitlyRegisteredUrls() throws Exception {String result=request("GET",url.getPath(),"");assertTrue(result.startsWith("HTTP/1.1 200"));assertTrue(result.endsWith("0123456789"));assertTrue(result.contains("Content-Length: 10"));assertTrue(result.contains("Access-Control-Allow-Origin: *"));}
 @Test public void unknownTokenDoesNotOpenAnyFile() throws Exception {assertTrue(request("GET","/wrong/media","").startsWith("HTTP/1.1 404"));assertEquals(0,opens);}
 @Test public void byteRangeSupportsReceiverSeeking() throws Exception {String result=request("GET",url.getPath(),"Range: bytes=3-6\r\n");assertTrue(result.startsWith("HTTP/1.1 206"));assertTrue(result.contains("Content-Range: bytes 3-6/10"));assertTrue(result.endsWith("3456"));}
 @Test public void suffixAndOpenEndedRangesWork() throws Exception {assertTrue(request("GET",url.getPath(),"Range: bytes=-3\r\n").endsWith("789"));assertTrue(request("GET",url.getPath(),"Range: bytes=8-\r\n").endsWith("89"));}
 @Test public void rejectsInvalidAndMultipleRanges() throws Exception {for(String range:new String[]{"bytes=10-","bytes=5-2","bytes=0-1,4-5","bytes=-0","garbage"})assertTrue(request("GET",url.getPath(),"Range: "+range+"\r\n").startsWith("HTTP/1.1 416"));assertEquals(0,opens);}
 @Test public void headAndCorsPreflightDoNotSendFileContents() throws Exception {String head=request("HEAD",url.getPath(),"");assertTrue(head.contains("Content-Length: 10"));assertTrue(head.endsWith("\r\n\r\n"));assertTrue(request("OPTIONS",url.getPath(),"").startsWith("HTTP/1.1 204"));}
 @Test public void slowCoverRequestsDoNotBlockAudioOrSeeking() throws Exception {
  java.util.concurrent.CountDownLatch entered=new java.util.concurrent.CountDownLatch(2),release=new java.util.concurrent.CountDownLatch(1);
  URL cover=new URL(server.add(()->{entered.countDown();try{if(!release.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new IOException("timeout");}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new IOException(interrupted);}return new ByteArrayInputStream(new byte[]{1});},1,"image/png"));
  try(Socket first=new Socket(url.getHost(),url.getPort());Socket second=new Socket(url.getHost(),url.getPort())){
   for(Socket socket:new Socket[]{first,second})socket.getOutputStream().write(("GET "+cover.getPath()+" HTTP/1.1\r\nHost: localhost\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
   assertTrue(entered.await(2,java.util.concurrent.TimeUnit.SECONDS));String audio=request("GET",url.getPath(),"Range: bytes=3-6\r\n");assertTrue(audio.startsWith("HTTP/1.1 206"));assertTrue(audio.endsWith("3456"));
  }finally{release.countDown();}
 }
 @Test public void receiverCanFetchBinaryChannelArtwork() throws Exception {
  byte[] png={(byte)137,80,78,71,13,10,26,10,0,(byte)255};url=new URL(server.add(()->new ByteArrayInputStream(png),png.length,"image/png"));
  HttpURLConnection connection=(HttpURLConnection)url.openConnection();connection.setConnectTimeout(3000);connection.setReadTimeout(3000);
  try{assertEquals(200,connection.getResponseCode());assertEquals("image/png",connection.getContentType());assertEquals(png.length,connection.getContentLength());try(InputStream input=connection.getInputStream()){assertArrayEquals(png,input.readAllBytes());}}finally{connection.disconnect();}
 }
 @Test public void hlsManifestAndDeferredSegmentsShareAPathAndHaveKnownLengths()throws Exception{
  byte[] manifest="#EXTM3U\nsegment-0.ts\n".getBytes(StandardCharsets.US_ASCII);
  URL playlist=new URL(server.addNamed("test","stream.m3u8",()->new ByteArrayInputStream(manifest),
   manifest.length,"application/vnd.apple.mpegurl"));
  int[] resolves={0};
  server.addNamedDeferred("test","segment-0.ts",()->{
   resolves[0]++;
   return new LocalCastHttpServer.Media(offset->new ByteArrayInputStream(new byte[]{'a','b','c'},(int)offset,3-(int)offset),3,"video/mp2t");
  });
  assertTrue(request("GET",playlist.getPath(),"").endsWith("segment-0.ts\n"));
  assertEquals(0,resolves[0]);
  URL segment=new URL(playlist,"segment-0.ts");
  String response=request("GET",segment.getPath(),"Range: bytes=1-\r\n");
  assertTrue(response.contains("Content-Length: 2"));
  assertTrue(response.endsWith("bc"));
  assertEquals(1,resolves[0]);
 }
 @Test public void stopsServingWhenClosed() throws Exception {server.close();try{String response=request("GET",url.getPath(),"");assertFalse(response.startsWith("HTTP/1.1 200"));assertFalse(response.contains("0123456789"));}catch(IOException expected){}}
 @Test public void cloudSeekingIsForwardedToTheRemoteOpener() throws Exception {
  long[] offset={-1};url=new URL(server.addRange(position->{offset[0]=position;return new ByteArrayInputStream("0123456789".substring((int)position).getBytes(StandardCharsets.US_ASCII));},10,"video/mp4"));String result=request("GET",url.getPath(),"Range: bytes=6-8\r\n");assertEquals(6,offset[0]);assertTrue(result.endsWith("678"));assertTrue(result.contains("Content-Range: bytes 6-8/10"));
 }

 @Test public void unavailableQueuedSongDoesNotBlockSelectedSong()throws Exception{int[] calls={0};URL bad=new URL(server.addDeferred(()->{calls[0]++;throw new IOException("Unavailable song");}));assertEquals(0,calls[0]);assertTrue(request("GET",url.getPath(),"").endsWith("0123456789"));assertEquals(0,calls[0]);assertTrue(request("GET",bad.getPath(),"").startsWith("HTTP/1.1 502"));assertTrue(request("GET",url.getPath(),"").endsWith("0123456789"));}
 @Test public void deferredSongResolvesOnlyWhenFetchedAndSupportsRanges()throws Exception{int[] resolutions={0},opened={0};URL song=new URL(server.addDeferred(()->{resolutions[0]++;return new LocalCastHttpServer.Media(offset->{opened[0]++;return new ByteArrayInputStream("abcdef".substring((int)offset).getBytes(StandardCharsets.US_ASCII));},6,"audio/mp4");}));assertEquals(0,resolutions[0]);assertTrue(request("OPTIONS",song.getPath(),"").startsWith("HTTP/1.1 204"));assertEquals(0,resolutions[0]);assertTrue(request("HEAD",song.getPath(),"").contains("Content-Length: 6"));assertEquals(0,opened[0]);String bytes=request("GET",song.getPath(),"Range: bytes=3-5\r\n");assertTrue(bytes.startsWith("HTTP/1.1 206"));assertTrue(bytes.endsWith("def"));assertEquals(2,resolutions[0]);assertEquals(1,opened[0]);}
}
