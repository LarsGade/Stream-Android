package dk.stream.android;

import java.nio.charset.StandardCharsets;
import java.util.*;
import okhttp3.HttpUrl;
import org.json.*;

/** Saved only inside LibraryStore's encrypted payload. */
public final class PcloudAccount {
 public static final String EU="https://ewebdav.pcloud.com/",US="https://webdav.pcloud.com/";
 public final String server,email,password,id;
 final String apiHost,accessToken;
 public PcloudAccount(String server,String email,String password) {
  this(server,email,password,null,null);
 }
 static PcloudAccount oauth(String host,String email,String token){
  if(!PcloudApi.validHost(host)||token==null||token.isEmpty())throw new IllegalArgumentException("Ugyldigt pCloud-login.");
  return new PcloudAccount("eapi.pcloud.com".equals(host)?EU:US,email,"",host,token);
 }
 private PcloudAccount(String server,String email,String password,String host,String token){
  HttpUrl url=HttpUrl.parse(server);
  if(url==null||!url.isHttps()||url.port()!=443||!Arrays.asList("ewebdav.pcloud.com","webdav.pcloud.com").contains(url.host())||!url.username().isEmpty()||!url.password().isEmpty()||url.query()!=null||url.fragment()!=null||!url.encodedPath().equals("/"))throw new IllegalArgumentException("Vælg pCloud-region EU eller USA.");
  if(email==null||email.trim().isEmpty()||(token==null&&(password==null||password.isEmpty())))throw new IllegalArgumentException("Angiv e-mail og adgangskode.");
  this.server=url.toString();this.email=email.trim();this.password=password;apiHost=host;accessToken=token;
  id=UUID.nameUUIDFromBytes((this.server+"\n"+this.email.toLowerCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8)).toString();
 }
 public JSONObject json() throws JSONException{
  JSONObject account=new JSONObject().put("server",server).put("email",email);
  return accessToken==null?account.put("password",password):
   account.put("apiHost",apiHost).put("accessToken",accessToken);
 }
 public static PcloudAccount from(JSONObject value) throws JSONException{
  if(value.has("accessToken"))return oauth(value.getString("apiHost"),value.getString("email"),value.getString("accessToken"));
  return new PcloudAccount(value.getString("server"),value.getString("email"),value.getString("password"));
 }
}
