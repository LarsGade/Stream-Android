package dk.stream.android;

final class LocalMediaPage {
 private LocalMediaPage(){}

 static boolean retired(String page){return "Videoer".equals(page)||"Billeder".equals(page);}

 static boolean hasSources(String page){return isTyped(page)||"Musik".equals(page)||"Podcast".equals(page);}

 static boolean isTyped(String page){return streamingKind(page)!=null;}

 static Playlist.Kind streamingKind(String page){
  if("TV".equals(page))return Playlist.Kind.TV;
  if("Film".equals(page))return Playlist.Kind.FILM;
  if("Serier".equals(page))return Playlist.Kind.SERIES;
  return null;
 }

 static boolean cloudAvailable(PcloudAccount account,LocalMedia entry){
  try{PcloudDocument.url(account,entry.uri);return true;}
  catch(IllegalArgumentException unavailable){return false;}
 }

 static boolean includes(String page,LocalMedia file){
  if("Podcast".equals(page)||"Musik".equals(page))return file.folder||file.audio();
  if(!isTyped(page)||file.folder)return true;
  return file.supported()&&!file.audio()&&!file.image();
 }
}
