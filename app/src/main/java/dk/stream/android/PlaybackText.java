package dk.stream.android;

import androidx.media3.common.MediaMetadata;
final class PlaybackText {
 static final String SOURCE="Afspilles via Stream";
 static androidx.media3.common.MediaMetadata.Builder metadata(String title){return new androidx.media3.common.MediaMetadata.Builder().setTitle(title).setDisplayTitle(title).setArtist(UiText.text(SOURCE)).setSubtitle(UiText.text(SOURCE)).setAlbumTitle(shortTitle(title)).setAlbumArtist(shortTitle(title));}
 static MediaMetadata.Builder audioMetadata(MediaMetadata.Builder metadata,String title,String secondary){
  return metadata.setTitle(title).setDisplayTitle(title).setArtist(secondary).setSubtitle(secondary);
 }
 static MediaMetadata radioMetadata(MediaMetadata metadata,String station,String programme){
  String source=UiText.text(SOURCE);
  return metadata.buildUpon().setTitle(station).setDisplayTitle(station)
      .setArtist(programme).setSubtitle(programme)
      .setAlbumTitle(programme.isEmpty()?null:source).setAlbumArtist(null).build();
 }
 private static final java.util.regex.Pattern EPISODE=java.util.regex.Pattern.compile("(?iu)\\b(?:S\\s*\\d+\\s*(?:[·._:/–—-]\\s*)?E\\s*\\d+|\\d+\\s*x\\s*\\d+|(?:sæson|season|episode|afsnit|ep\\.?)\\s*\\d+)\\b");
 static String shortTitle(String title){if(title==null||title.trim().isEmpty())return title;String value=title.trim();java.util.regex.Matcher match=EPISODE.matcher(value);if(!match.find())return title;if(match.start()>0){String base=trimSeparators(value.substring(0,match.start()));if(!base.isEmpty())return base;}else{String rest=trimSeparators(value.substring(match.end()));while(!rest.isEmpty()){java.util.regex.Matcher next=EPISODE.matcher(rest);if(!next.find()||next.start()!=0)break;rest=trimSeparators(rest.substring(next.end()));}if(!rest.isEmpty())return rest;}return title;}
 private static String trimSeparators(String value){return value.replaceAll("^[\\s·._:/–—()\\[\\]-]+|[\\s·._:/–—()\\[\\]-]+$","").trim();}
 private PlaybackText(){}
}
