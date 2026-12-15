package dk.stream.android;

import android.content.Context;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** TV favorites exposed as live audio, with source URLs resolved only for playback. */
final class CarTvCatalog {
 private static final String PREFIX="car-tv:";
 private final Context context;
 private final LibraryPersistence store;

 CarTvCatalog(Context context,LibraryPersistence store){
  this.context=context;
  this.store=store;
 }

 static boolean id(String id){return id.startsWith(PREFIX);}
 static boolean item(MediaItem item){return item!=null&&id(item.mediaId);}

 private static String id(Library.Entry entry){
  return PREFIX+UUID.nameUUIDFromBytes(FavoriteLists.of(entry).key().getBytes(StandardCharsets.UTF_8));
 }

 List<MediaItem> list(boolean playable)throws Exception{
  List<MediaItem> result=new ArrayList<>();
  for(Library.Entry entry:TvFavorites.list(store.load(),0)){
   try{result.add(channel(entry,playable));}
   catch(IllegalArgumentException unavailable){/* Skip channels with unsupported URLs. */}
  }
  return result;
 }

 MediaItem resolve(String id,boolean playable)throws Exception{
  for(Library.Entry entry:TvFavorites.list(store.load(),0))
   if(id.equals(id(entry)))return channel(entry,playable);
  throw new IllegalArgumentException("TV-kanalen findes ikke i favoritter.");
 }

 private MediaItem channel(Library.Entry entry,boolean playable){
  Playlist.Channel channel=entry.channel;
  var url=Playlist.httpUrl(channel.url);
  boolean bundled=PlaybackArtwork.bundled(context,channel.name);
  var metadata=new MediaMetadata.Builder().setTitle(channel.name).setDisplayTitle(channel.name)
   .setSubtitle(UiText.text("TV · Kun lyd")).setIsBrowsable(false).setIsPlayable(true)
   .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION).setExtras(CarRadioCatalog.liveExtras())
   .setArtworkUri(bundled?CarArtworkProvider.uri(context,channel.name):CarArtworkProvider.page(AndroidAutoPages.TV));
  var result=new MediaItem.Builder().setMediaId(id(entry));
  if(playable)result.setUri(url.toString());
  return result.setMediaMetadata(metadata.build()).build();
 }
}
