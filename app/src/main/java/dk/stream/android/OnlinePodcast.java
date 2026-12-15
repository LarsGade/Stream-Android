package dk.stream.android;

import android.net.Uri;
import java.io.IOException;

final class OnlinePodcast {
 static boolean episode(String uri){return DrLydCatalog.isEpisode(uri)||ArchiveAudio.isEpisode(uri)||RssPodcasts.episode(uri);}
 static boolean collection(String uri){return DrLydCatalog.isSeries(uri)||ArchiveAudio.isCollection(uri)||RssPodcasts.collection(uri);}
 static String audioUrl(Uri uri)throws IOException{
  if(RssPodcasts.episode(uri.toString()))return RssPodcasts.audioUrl(uri);
  return ArchiveAudio.isEpisode(uri.toString())?ArchiveAudio.audioUrl(uri):DrLydCatalog.audioUrl(uri);
 }
 private OnlinePodcast(){}
}
