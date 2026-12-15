package dk.stream.android;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okio.Buffer;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class CloudAudioArtworkTest {
 private final byte[] cover={1,2,3,4};

 @Test public void mp3CoverUsesAnAuthenticatedPrefixRequest()throws Exception{
  ByteArrayOutputStream buffer=new ByteArrayOutputStream();
  try(DataOutputStream tag=new DataOutputStream(buffer)){
   byte[] pictureHeader={0,'i','m','a','g','e','/','j','p','e','g',0,3,0};
   int frameLength=pictureHeader.length+cover.length;
   tag.write(new byte[]{'I','D','3',3,0,0,0,0,0,(byte)(10+frameLength)});
   tag.writeBytes("APIC");
   tag.writeInt(frameLength);
   tag.writeShort(0);
   tag.write(pictureHeader);
   tag.write(cover);
  }
  try(MockWebServer server=new MockWebServer()){
   byte[] prefix=buffer.toByteArray();
   server.enqueue(new MockResponse().setResponseCode(206)
    .setHeader("Content-Range","bytes 0-"+(prefix.length-1)+"/"+prefix.length)
    .setBody(new Buffer().write(prefix)));
   var client=new WebDavClient(server.url("/"),"user","password").streamClient();
   assertArrayEquals(cover,CloudAudioArtwork.read(client,server.url("/song.mp3")));
   var request=server.takeRequest();
   assertEquals("bytes=0-"+(CloudAudioArtwork.MAX_BYTES-1),request.getHeader("Range"));
   assertEquals(okhttp3.Credentials.basic("user","password"),request.getHeader("Authorization"));
  }
 }

 @Test public void flacCoverCanBeReadWhenServerIgnoresTheRange()throws Exception{
  ByteArrayOutputStream buffer=new ByteArrayOutputStream();
  try(DataOutputStream data=new DataOutputStream(buffer)){
   data.writeBytes("fLaC");
   data.writeInt(0x86000000|32+10+cover.length);
   data.writeInt(3);
   data.writeInt(10);
   data.writeBytes("image/jpeg");
   data.writeInt(0);
   data.writeInt(1);
   data.writeInt(1);
   data.writeInt(24);
   data.writeInt(0);
   data.writeInt(cover.length);
   data.write(cover);
  }
  try(MockWebServer server=new MockWebServer()){
   server.enqueue(new MockResponse().setBody(new Buffer().write(buffer.toByteArray())));
   var client=new WebDavClient(server.url("/"),"user","password").streamClient();
   assertArrayEquals(cover,CloudAudioArtwork.read(client,server.url("/song.flac")));
  }
 }
}
