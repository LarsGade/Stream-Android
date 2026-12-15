package dk.stream.android;
final class MediaFallback {
 static boolean podcast(LocalMedia file){return file!=null&&(file.podcast||OnlinePodcast.episode(file.uri));}
 static int icon(LocalMedia file){if(podcast(file)&&file.audio())return R.drawable.ic_podcast_white;return file!=null&&file.folder?R.drawable.ic_folder:file!=null&&file.image()?R.drawable.ic_image:file!=null&&!file.audio()?R.drawable.ic_video:R.drawable.ic_music_note;}
 static int streamIcon(Playlist.Channel channel){return channel.seriesId==null?R.drawable.ic_video:R.drawable.ic_folder;}
 private MediaFallback(){}
}
