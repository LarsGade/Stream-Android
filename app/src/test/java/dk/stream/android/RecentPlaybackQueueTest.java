package dk.stream.android;

import android.content.Context;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class RecentPlaybackQueueTest {
 private final Context context=RuntimeEnvironment.getApplication();
 private LocalMedia episode(String name){
  return new LocalMedia("content://test/"+name,name+".mp3","audio/mpeg",false).asPodcast();
 }

 @Test public void standaloneFilePlaybackDoesNotReuseProgressFromTheSamePodcastSource()throws Exception{
  PlaybackHistory.reload();
  LocalMedia source=episode("shared-source");
  LocalMedia standalone=source.withHistoryDisabled(true);
  PlaybackHistory.record(context,source.uri,25_000,100_000,false,true);
  assertEquals(0,PlaybackHistory.resume(context,standalone));
  assertEquals(25_000,PlaybackHistory.resume(context,source));
  assertEquals(false,LocalMedia.from(standalone.json()).historyDisabled);
  assertEquals(true,LocalMedia.from(standalone.playbackJson()).historyDisabled);
  assertEquals(true,new LocalQueue(List.of(source,episode("next")),standalone).entries.get(1).historyDisabled);
 }

 @Test public void oldMusicProgressIsIgnoredWhilePodcastProgressStillResumes(){
  PlaybackHistory.reload();
  LocalMedia song=new LocalMedia("content://test/song-with-history","Song.mp3","audio/mpeg",false);
  LocalMedia podcast=episode("episode-with-history");
  PlaybackHistory.record(context,song.uri,25_000,100_000,false,true);
  PlaybackHistory.record(context,podcast.uri,25_000,100_000,false,true);
  assertEquals(0,PlaybackHistory.resume(context,song));
  assertEquals(25_000,PlaybackHistory.resume(context,podcast));

  RecentPlayback.remember(context,song);
  PlaybackHistory.record(context,song.uri,100_000,100_000,true,true);
  assertEquals(List.of(song.uri),RecentPlayback.unfinishedHome(context,RecentPlayback.homeSnapshot(context))
   .stream().map(file->file.uri).collect(java.util.stream.Collectors.toList()));
 }

 @Test public void homeKeepsThreeAudioFilesWhenRadioAndVideoPlay()throws Exception{
  var station=new RadioStation("one","Radio","https://example.org/radio","");
  var film=FavoriteLists.of(new Library.Entry("source",
   new Playlist.Channel("Film","https://example.org/film","",Playlist.Kind.FILM,null)));
  var video=new LocalMedia("content://test/video","Video.mp4","video/mp4",false);
  var music=new LocalMedia("content://test/music","Music.mp3","audio/mpeg",false);
  RecentPlayback.remember(context,episode("old"));
  RecentPlayback.remember(context,music);
  RecentPlayback.remember(context,episode("latest"));
  RecentPlayback.remember(context,station);
  RecentPlayback.rememberVideo(context,Playlist.Kind.FILM,film);
  RecentPlayback.remember(context,video);

  String snapshot=RecentPlayback.homeSnapshot(context);
  RecentPlayback.validateBackup("home",snapshot);
  assertEquals(List.of("content://test/latest",music.uri,"content://test/old"),RecentPlayback.readHome(snapshot)
   .stream().map(file->file.uri).collect(java.util.stream.Collectors.toList()));

  var legacy=new org.json.JSONArray().put(new org.json.JSONObject().put("radio",station.toJson()))
   .put(new org.json.JSONObject().put("file",video.json()))
   .put(new org.json.JSONObject().put("file",music.json()));
  RecentPlayback.validateBackup("home",legacy.toString());
  assertEquals(music.uri,RecentPlayback.readHome(legacy.toString()).get(0).uri);
  assertEquals(1,RecentPlayback.readHome(legacy.toString()).size());
 }

 @Test public void finishedAudioDisappearsFromHomeWithoutChangingTheRecentsSnapshot(){
  PlaybackHistory.reload();
  LocalMedia finished=episode("completed-on-home"),unfinished=episode("started-on-home");
  RecentPlayback.remember(context,finished);
  RecentPlayback.remember(context,unfinished);
  String snapshot=RecentPlayback.homeSnapshot(context);

  PlaybackHistory.record(context,unfinished.uri,100,1000,false,true);
  PlaybackHistory.record(context,finished.uri,1000,1000,true,true);

  assertEquals(snapshot,RecentPlayback.homeSnapshot(context));
  assertEquals(List.of(unfinished.uri),RecentPlayback.unfinishedHome(context,snapshot)
   .stream().map(file->file.uri).collect(java.util.stream.Collectors.toList()));
  assertEquals(List.of(unfinished.uri),RecentPlayback.read(context,false).stream().map(file->file.uri).collect(java.util.stream.Collectors.toList()));
 }

 @Test public void finishedVideoIsFilteredWithoutLosingItsPlaybackQueue(){
  PlaybackHistory.reload();
  var kind=Playlist.Kind.FILM;
  var finished=FavoriteLists.of(new LocalMedia("content://test/completed-film","Completed.mp4","video/mp4",false));
  var next=FavoriteLists.of(new LocalMedia("content://test/next-film","Next.mp4","video/mp4",false));
  RecentPlayback.rememberVideo(context,kind,finished);
  RecentPlayback.rememberVideo(context,kind,next);
  RecentPlayback.rememberVideoQueue(context,kind,finished,List.of(finished,next));
  PlaybackHistory.record(context,finished.file.uri,1000,1000,true,true);
  assertEquals(next.file.uri,RecentPlayback.readVideo(context,kind).get(0).file.uri);
  assertEquals(1,RecentPlayback.readVideo(context,kind).size());
  assertEquals(2,RecentPlayback.videoQueue(context,kind,finished).size());
 }

 @Test public void podcastResumesInOriginalQueueEvenWhenRecentsHaveAnotherOrder(){
  LocalMedia first=episode("first"),selected=episode("selected"),next=episode("next");
  RecentPlayback.remember(context,selected);
  RecentPlayback.rememberFileQueue(context,selected,List.of(first,selected,next));
  RecentPlayback.remember(context,episode("unrelated"));
  assertEquals(List.of(first.uri,selected.uri,next.uri),
   RecentPlayback.audioQueue(context,selected,false).stream().map(file->file.uri).collect(java.util.stream.Collectors.toList()));
 }

 @Test public void ordinaryFilesResumeInTheirOriginalQueue()throws Exception{
  var first=new LocalMedia("content://test/first","First.mp4","video/mp4",false);
  var next=new LocalMedia("content://test/next","Next.mp4","video/mp4",false);
  RecentPlayback.rememberVideo(context,null,FavoriteLists.of(first));
  RecentPlayback.rememberFileQueue(context,first,List.of(first,next));
  assertEquals(List.of(first.uri,next.uri),RecentPlayback.fileQueue(context,first)
   .stream().map(file->file.uri).collect(java.util.stream.Collectors.toList()));
  RecentPlayback.validateBackup("queue_files",context.getSharedPreferences("recent_audio",0)
   .getString("queue_files","[]"));
 }

 @Test public void videoQueueKeepsFilesAndStreamsInOrderAndClearRemovesIt(){
  var kind=Playlist.Kind.FILM;
  var stream=FavoriteLists.of(new Library.Entry("id",new Playlist.Channel("Film","https://example.org/film","",kind,null)));
  var file=FavoriteLists.of(new LocalMedia("content://test/video","Video.mp4","video/mp4",false));
  RecentPlayback.rememberVideoQueue(context,kind,stream,List.of(stream,file));
  assertEquals(file.file.uri,RecentPlayback.videoQueue(context,kind,stream).get(1).file.uri);
  RecentPlayback.clear(context);
  assertEquals(1,RecentPlayback.videoQueue(context,kind,stream).size());
 }

 @Test public void removingRecentPodcastKeepsOtherEpisodeAndItsQueue(){
  LocalMedia removed=episode("removed"),kept=episode("kept");
  RecentPlayback.remember(context,removed);
  RecentPlayback.remember(context,kept);
  RecentPlayback.rememberFileQueue(context,removed,List.of(removed,kept));
  RecentPlayback.rememberFileQueue(context,kept,List.of(removed,kept));

  RecentPlayback.removeAudio(context,false,removed.uri);

  assertEquals(List.of(kept.uri),RecentPlayback.read(context,false).stream().map(file->file.uri).collect(java.util.stream.Collectors.toList()));
  assertEquals(1,RecentPlayback.audioQueue(context,removed,false).size());
  assertEquals(2,RecentPlayback.audioQueue(context,kept,false).size());
 }

 @Test public void removingRecentVideoWorksForFilesAndStreamsWithinOnePage(){
  var kind=Playlist.Kind.FILM;
  var stream=FavoriteLists.of(new Library.Entry("id",new Playlist.Channel("Film","https://example.org/film","",kind,null)));
  var file=FavoriteLists.of(new LocalMedia("content://test/video","Video.mp4","video/mp4",false));
  RecentPlayback.rememberVideo(context,kind,stream);
  RecentPlayback.rememberVideo(context,kind,file);
  RecentPlayback.rememberVideo(context,Playlist.Kind.SERIES,file);

  RecentPlayback.removeVideo(context,kind,file);
  assertEquals(stream.stream.channel.url,RecentPlayback.readVideo(context,kind).get(0).stream.channel.url);
  RecentPlayback.removeVideo(context,kind,stream);
  assertEquals(0,RecentPlayback.readVideo(context,kind).size());
  assertEquals(file.file.uri,RecentPlayback.readVideo(context,Playlist.Kind.SERIES).get(0).file.uri);
 }

 @Test public void musicRecentsKeepNewestReferenceAndDistinguishDifferentArtists()throws Exception{
  var first=new SaavnSong("recent-first","A Song","Artist","","","",0);
  var other=new SaavnSong("recent-other","A Song","Other Artist","","","",0);
  var duplicate=new SaavnSong("recent-duplicate","a   song","ARTIST","Another album","","",0);
  SaavnMusic.remember(context,List.of(first,other,duplicate));
  LocalMedia original=SaavnMusic.media(first),different=SaavnMusic.media(other),newest=SaavnMusic.media(duplicate);
  var saved=new org.json.JSONArray().put(newest.json()).put(original.json()).put(different.json());
  context.getSharedPreferences("recent_audio",0).edit().putString("music",saved.toString()).apply();
  assertEquals(List.of(newest.uri,different.uri),recentMusicUris());

  RecentPlayback.remember(context,original);
  assertEquals(List.of(original.uri,different.uri),recentMusicUris());

  context.getSharedPreferences("recent_audio",0).edit().putString("music",saved.toString()).apply();
  RecentPlayback.removeAudio(context,true,newest.uri);
  assertEquals(List.of(different.uri),recentMusicUris());
 }

 private List<String> recentMusicUris(){
  return RecentPlayback.read(context,true).stream().map(file->file.uri).collect(java.util.stream.Collectors.toList());
 }
}
