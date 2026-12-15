package dk.stream.android;

import java.util.ArrayList;
import java.util.List;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class PcloudApiTest {
 @Test public void oauthRetainsReferencesCreatedWithWebDav() throws Exception {
  PcloudAccount previous=new PcloudAccount(PcloudAccount.EU,"User@example.com","old-password");
  PcloudAccount oauth=PcloudAccount.oauth("eapi.pcloud.com","user@example.com","test-token");
  HttpUrl file=HttpUrl.get(previous.server).resolve("Folder/file.mp3");
  String reference=PcloudDocument.uri(previous,file,12);
  PcloudAccount restored=PcloudAccount.from(oauth.json());

  assertEquals(file,PcloudDocument.url(restored,reference));
  assertEquals("test-token",restored.accessToken);
  assertFalse(oauth.json().has("password"));
 }

 @Test public void apiListsFolderAndResolvesSignedFileLink() throws Exception {
  List<Request> requests=new ArrayList<>();
  OkHttpClient transport=new OkHttpClient.Builder().addInterceptor(chain->{
   Request request=chain.request();
   requests.add(request);
   String body=switch(request.url().encodedPath()){
    case "/listfolder" -> "{\"result\":0,\"metadata\":{\"contents\":[{\"name\":\"Song #1.mp3\",\"size\":18},{\"name\":\"Album\",\"isfolder\":true},{\"name\":\"note.txt\"}]}}";
    case "/getfilelink" -> "{\"result\":0,\"hosts\":[\"c1.pcloud.com\"],\"path\":\"/signed/file.mp3\"}";
    default -> "{\"result\":0,\"email\":\"user@example.com\"}";
   };
   return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
    .body(ResponseBody.create(body,MediaType.get("application/json"))).build();
  }).build();
  PcloudApi api=new PcloudApi("eapi.pcloud.com","test-token",transport);
  assertEquals("user@example.com",api.email());
  var entries=api.list(HttpUrl.get(PcloudAccount.EU).resolve("Music/"),false);
  assertEquals(2,entries.size());
  assertTrue(entries.get(0).folder);
  assertEquals("/Music/Album/",entries.get(0).url.encodedPath());
  assertEquals("https://c1.pcloud.com/signed/file.mp3",api.fileLink(entries.get(1).url).toString());
  assertEquals("/Music",requests.get(1).url().queryParameter("path"));
  assertEquals("/Music/Song #1.mp3",requests.get(2).url().queryParameter("path"));
  for(Request request:requests){
   assertEquals("eapi.pcloud.com",request.url().host());
   assertEquals("Bearer test-token",request.header("Authorization"));
  }
 }
}
