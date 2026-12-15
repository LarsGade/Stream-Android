package dk.stream.android;

import java.net.URI;

/** Documents shared with Stream by the Google Drive Android provider. */
final class DriveDocuments {
 static final String AUTHORITY="com.google.android.apps.docs.storage";

 static boolean is(String value){
  if(value==null)return false;
  try{
   URI uri=URI.create(value);
   return "content".equals(uri.getScheme())&&AUTHORITY.equals(uri.getAuthority());
  }catch(IllegalArgumentException invalid){return false;}
 }

 static boolean isCloud(String uri){return is(uri)||PcloudDocument.is(uri);}

 private DriveDocuments(){}
}
