package dk.stream.android;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class PcloudApi {
 private final String host,token;
 private final OkHttpClient client;

 PcloudApi(String host,String token,OkHttpClient client){
  if(!validHost(host))throw new IllegalArgumentException("Ugyldig pCloud-region.");
  this.host=host;
  this.token=token;
  this.client=client.newBuilder().followRedirects(false).build();
 }

 static boolean validHost(String host){
  return "api.pcloud.com".equals(host)||"eapi.pcloud.com".equals(host);
 }

 String email() throws IOException {
  String email=call("userinfo",null).optString("email").trim();
  if(email.isEmpty())throw new IOException("pCloud returnerede ingen e-mailadresse.");
  return email;
 }

 List<WebDavClient.Entry> list(HttpUrl folder,boolean includeOther) throws IOException {
  JSONObject metadata=call("listfolder",path(folder)).optJSONObject("metadata");
  JSONArray contents=metadata==null?null:metadata.optJSONArray("contents");
  if(contents==null)throw new IOException("pCloud returnerede ingen mappeliste.");
  List<WebDavClient.Entry> entries=new ArrayList<>();
  for(int index=0;index<contents.length();index++){
   JSONObject item=contents.optJSONObject(index);
   if(item==null)continue;
   String name=item.optString("name");
   if(name.isEmpty()||name.equals(".")||name.equals("..")||name.contains("/"))continue;
   boolean directory=item.optBoolean("isfolder");
   String mime=item.optString("contenttype","");
   var link=folder.newBuilder().query(null);
   if(folder.encodedPath().endsWith("/"))link.setPathSegment(folder.pathSize()-1,name);
   else link.addPathSegment(name);
   if(directory)link.addPathSegment("");
   if(includeOther||new LocalMedia("content://classification/file",name,mime,directory).supported())
    entries.add(new WebDavClient.Entry(link.build(),name,mime,directory,item.optLong("size",-1)));
  }
  entries.sort((a,b)->a.folder!=b.folder?(a.folder?-1:1):NaturalNameOrder.compare(a.name,b.name));
  return entries;
 }

 HttpUrl fileLink(HttpUrl file) throws IOException {
  JSONObject response=call("getfilelink",path(file));
  JSONArray hosts=response.optJSONArray("hosts");
  String path=response.optString("path");
  if(hosts==null||!path.startsWith("/"))throw new IOException("pCloud returnerede intet fillink.");
  for(int index=0;index<hosts.length();index++){
   HttpUrl url=HttpUrl.parse("https://"+hosts.optString(index)+path);
   if(url!=null&&url.username().isEmpty()&&url.password().isEmpty()&&url.port()==443
     &&url.host().endsWith(".pcloud.com"))return url;
  }
  throw new IOException("pCloud returnerede ingen gyldig filserver.");
 }

 private static String path(HttpUrl item){
  String path="/"+String.join("/",item.pathSegments());
  return path.length()>1&&path.endsWith("/")?path.substring(0,path.length()-1):path;
 }

 private JSONObject call(String method,String path) throws IOException {
  var url=new HttpUrl.Builder().scheme("https").host(host).addPathSegment(method);
  if(path!=null)url.addQueryParameter("path",path);
  Request request=new Request.Builder().url(url.build()).header("Authorization","Bearer "+token).build();
  try(Response response=client.newCall(request).execute()){
   if(!response.isSuccessful()||response.body()==null)throw WebDavClient.failure(response.code());
   JSONObject body=new JSONObject(response.body().string());
   int result=body.optInt("result",-1);
   if(result==2000||result==2094)throw new IOException("Log på pCloud igen.");
   if(result!=0)throw new IOException("pCloud svarede med fejl "+result+".");
   return body;
  }catch(JSONException invalid){throw new IOException("Ugyldigt svar fra pCloud.",invalid);}
 }
}
