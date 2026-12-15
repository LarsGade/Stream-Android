package dk.stream.android;

import android.view.View;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class MusicPlaybackDockTest {
 @Test public void audioRowShowsKnownDurationWithoutPlayback(){
  var context=RuntimeEnvironment.getApplication();
  var labels=new android.widget.LinearLayout(context);
  var file=new LocalMedia("content://test/song","Song.mp3","audio/mpeg",false,"",false,"",251000);
  AudioFileDuration.addDuration(labels,file);
  assertEquals("4:11",((TextView)labels.getChildAt(0)).getText().toString());
  AudioFileDuration.addDuration(labels,new LocalMedia("content://test/folder","Folder","",true));
  assertEquals(1,labels.getChildCount());
 }

 @Test public void homeButtonOpensHomeFromTheHeading(){
  boolean[] opened={false};
  var button=HomeNavigationButton.create(RuntimeEnvironment.getApplication(),()->opened[0]=true);
  assertEquals(android.graphics.Color.WHITE,button.getImageTintList().getDefaultColor());
  button.performClick();
  org.junit.Assert.assertTrue(opened[0]);
 }
 @Test public void musicSearchShowsLocalAndCloudFilesBeforeOnlineSongs(){
  Shadows.shadowOf(RuntimeEnvironment.getApplication())
   .grantPermissions("dk.stream.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
  try(var controller=Robolectric.buildActivity(MusicActivity.class).setup()){
   MusicActivity activity=controller.get();
   Library library=ReflectionHelpers.getField(activity,"library");
   library.pcloud=new PcloudAccount(PcloudAccount.EU,"user@example.org","password");
   LocalMedia local=new LocalMedia("content://docs/track","Fuel local.flac","audio/flac",false);
   String url=PcloudDocument.uri(library.pcloud,okhttp3.HttpUrl.get(PcloudAccount.EU+"fuel.mp3"),20);
   LocalMedia cloud=new LocalMedia(url,"Fuel cloud.mp3","audio/mpeg",false);
   library.mediaSources.put("Musik",java.util.List.of(cloud,local));
   MusicSearchField search=ReflectionHelpers.getField(activity,"searchBox");
   search.setTextSilently("f");
   android.widget.BaseAdapter adapter=ReflectionHelpers.getField(activity,"adapter");
   adapter.notifyDataSetChanged();
   assertEquals(0,adapter.getCount());
   search.setTextSilently("fu");
   java.util.List<SaavnSong> tracks=ReflectionHelpers.getField(activity,"tracks");
   SaavnSong song=new SaavnSong("fuel","Fuel","Artist","","","",180);
   tracks.add(song);
   adapter.notifyDataSetChanged();
   assertEquals(3,adapter.getCount());
   assertEquals(local,adapter.getItem(0));
   assertEquals(cloud,adapter.getItem(1));
   assertEquals(song,adapter.getItem(2));
  }
 }
 @Test public void returningFromFavoritesPlacesCursorAfterTheQuery(){
  Shadows.shadowOf(RuntimeEnvironment.getApplication())
   .grantPermissions("dk.stream.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
  try(var controller=Robolectric.buildActivity(MusicActivity.class).setup()){
   MusicActivity activity=controller.get();
   MusicSearchField search=ReflectionHelpers.getField(activity,"searchBox");
   FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"favoriteTab");
   String query="justice for";
   search.setTextSilently(query);
   tabs.getChildAt(2).performClick();
   search.input.setSelection(0);
   tabs.getChildAt(0).performClick();
   assertEquals(query,search.input.getText().toString());
   assertEquals(query.length(),search.input.getSelectionStart());
   assertEquals(query.length(),search.input.getSelectionEnd());
  }
 }
 @Test public void musicAndPodcastsUseTheSharedPlaybackBar(){
  Shadows.shadowOf(RuntimeEnvironment.getApplication())
      .grantPermissions("dk.stream.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
  var service=Robolectric.buildService(LocalAudioService.class).create();
  try(var controller=Robolectric.buildActivity(MusicActivity.class).setup()){
   MusicActivity activity=controller.get();
   View search=ReflectionHelpers.getField(activity,"searchBox");
   View choices=ReflectionHelpers.getField(activity,"searchChoices");
   View favorites=ReflectionHelpers.getField(activity,"favoriteTab");
   android.view.ViewGroup page=(android.view.ViewGroup)search.getParent();
   assertEquals(page.indexOfChild(search)+1,page.indexOfChild(choices));
   assertEquals(page.indexOfChild(choices)+1,page.indexOfChild(favorites));
   RadioBar bar=ReflectionHelpers.getField(activity,"playbackBar");
   View shuffle=ReflectionHelpers.getField(bar,"shuffle");
   View repeat=ReflectionHelpers.getField(bar,"repeat");

   select(service.get(),new LocalMedia("content://test/podcast","Podcast.mp3","audio/mpeg",false));
   ReflectionHelpers.callInstanceMethod(activity,"refreshPlayer");
   bar.refresh();
   assertEquals(View.VISIBLE,bar.getVisibility());
   assertEquals(View.GONE,shuffle.getVisibility());
   assertEquals(View.GONE,repeat.getVisibility());
   java.util.ArrayList<View> stopButtons=new java.util.ArrayList<>();
   bar.findViewsWithText(stopButtons,"Stop",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
   org.junit.Assert.assertTrue(stopButtons.isEmpty());

   LocalMedia song=SaavnMusic.media(new SaavnSong("track","Song","Artist","","","",1));
   select(service.get(),song);
   ReflectionHelpers.callInstanceMethod(activity,"refreshPlayer");
   bar.refresh();
   assertEquals(View.VISIBLE,bar.getVisibility());
   assertEquals(View.VISIBLE,shuffle.getVisibility());
   assertEquals(View.VISIBLE,repeat.getVisibility());

   select(service.get(),null);
   bar.refresh();
   assertEquals(View.GONE,bar.getVisibility());
  }finally{
   service.destroy();
  }
 }

 @Test public void restoredPlaybackCardUsesTheControlsForItsContent()throws Exception{
  var context=RuntimeEnvironment.getApplication();
  var saved=context.getSharedPreferences("parked_playback",0);
  var bar=new RadioBar(new android.view.ContextThemeWrapper(context,R.style.AppTheme),()->{},new RadioBar.VideoActions(){
   public String title(){return "";}
   public boolean playing(){return false;}
   public void toggle(){}
   public void open(){}
  });
  View rewind=ReflectionHelpers.getField(bar,"rewind"),forward=ReflectionHelpers.getField(bar,"forward");
  View previous=ReflectionHelpers.getField(bar,"previous"),shuffle=ReflectionHelpers.getField(bar,"shuffle");
  var payloads=java.util.List.of(
   new org.json.JSONObject().put("radio",new RadioStation("r8dio","r8Dio","https://example.com/radio","").toJson()),
   new org.json.JSONObject().put("file",new LocalMedia("content://test/podcast","Episode.mp3","audio/mpeg",false).asPodcast().json()),
   new org.json.JSONObject().put("file",SaavnMusic.media(new SaavnSong("restored-song","Song","Artist","","","",1)).json()),
   new org.json.JSONObject().put("file",new LocalMedia("content://test/movie","Film.mp4","video/mp4",false).json()));
  int[] seekVisibility={View.GONE,View.VISIBLE,View.VISIBLE,View.VISIBLE};
  int[] queueVisibility={View.VISIBLE,View.VISIBLE,View.VISIBLE,View.GONE};
  for(int i=0;i<payloads.size();i++){
   saved.edit().putString("selection",payloads.get(i).toString()).apply();
   bar.refresh();
   assertEquals(View.VISIBLE,bar.getVisibility());
   assertEquals(seekVisibility[i],rewind.getVisibility());
   assertEquals(seekVisibility[i],forward.getVisibility());
   assertEquals(queueVisibility[i],previous.getVisibility());
   assertEquals(i==2?View.VISIBLE:View.GONE,shuffle.getVisibility());
  }
  ParkedPlayback.clear(context);
 }

 @Test public void changingParkedRadioOnlyStartsWhenPlayIsPressed(){
  var context=RuntimeEnvironment.getApplication();
  var first=new RadioStation("first","First","https://example.com/first","");
  var second=new RadioStation("second","Second","https://example.com/second","");
  var started=new java.util.ArrayList<String>();
  var bar=new RadioBar(new android.view.ContextThemeWrapper(context,R.style.AppTheme),()->{},new RadioBar.VideoActions(){
   public String title(){return "";}
   public boolean playing(){return false;}
   public void toggle(){}
   public void open(){}
   public RadioStation radioTarget(String id,int direction){return id.equals(first.id)?second:first;}
   public void resumeParked(ParkedPlayback choice){started.add(choice.radio.id);}
  });
  try{
   ParkedPlayback.selectRadio(context,first);
   bar.refresh();
   ReflectionHelpers.<View>getField(bar,"next").performClick();
   assertEquals(second.id,ParkedPlayback.read(context).radio.id);
   assertTrue(started.isEmpty());
   ReflectionHelpers.<View>getField(bar,"previous").performClick();
   assertEquals(first.id,ParkedPlayback.read(context).radio.id);
   assertTrue(started.isEmpty());
   ReflectionHelpers.<View>getField(bar,"toggle").performClick();
   assertEquals(java.util.List.of(first.id),started);
  }finally{ParkedPlayback.clear(context);}
 }

 @Test public void playbackCardTitleScrollsWithoutBeingResetByDuplicateUpdates(){
  var context=new android.view.ContextThemeWrapper(RuntimeEnvironment.getApplication(),R.style.AppTheme);
  RadioBar bar=new RadioBar(context,()->{});
  android.widget.TextView title=ReflectionHelpers.getField(bar,"name");
  assertEquals(android.text.TextUtils.TruncateAt.MARQUEE,title.getEllipsize());
  assertEquals(-1,title.getMarqueeRepeatLimit());
  assertTrue(title.isSelected());
  String longTitle="En meget lang titel, som ikke kan stå på én linje på afspilningskortet";
  PlaybackBarTitle.update(title,longTitle);
  CharSequence first=title.getText();
  PlaybackBarTitle.update(title,longTitle);
  assertSame(first,title.getText());
 }

 @Test public void previewPreservesTheVideoAspectRatio(){
  var context=new android.view.ContextThemeWrapper(RuntimeEnvironment.getApplication(),R.style.AppTheme);
  RadioBar bar=new RadioBar(context,()->{});
  View frame=ReflectionHelpers.getField(bar,"previewFrame");
  var sizeType=androidx.media3.common.VideoSize.class;
  ReflectionHelpers.callInstanceMethod(bar,"resizePreview",ReflectionHelpers.ClassParameter.from(sizeType,
   new androidx.media3.common.VideoSize(1080,1920)));
  var portrait=frame.getLayoutParams();
  assertEquals(1080f/1920,portrait.width/(float)portrait.height,0.025f);
  ReflectionHelpers.callInstanceMethod(bar,"resizePreview",ReflectionHelpers.ClassParameter.from(sizeType,
   new androidx.media3.common.VideoSize(1920,1080)));
  var landscape=frame.getLayoutParams();
  assertEquals(1920f/1080,landscape.width/(float)landscape.height,0.035f);
 }
 @Test public void fullPlayerWaitsForTheSelectedFile(){
  LocalMedia file=new LocalMedia("content://test/podcast","Podcast.mp3","audio/mpeg",false);
  var intent=AudioPlayerActivity.openingFile(RuntimeEnvironment.getApplication(),file,false);
  try(var controller=Robolectric.buildActivity(AudioPlayerActivity.class,intent).setup()){
   AudioPlayerActivity activity=controller.get();
   TextView title=ReflectionHelpers.getField(activity,"title");
   View controls=ReflectionHelpers.getField(activity,"controlBar");
   assertFalse(activity.isFinishing());
   assertEquals(file.displayName(),title.getText().toString());
   assertEquals(View.GONE,controls.getVisibility());
  }
 }

 @Test public void selectingRadioOpensFullPlayerWhileStationLoads(){
  Shadows.shadowOf(RuntimeEnvironment.getApplication())
      .grantPermissions("dk.stream.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
  RadioStation station=new RadioStation("station","Test Radio","https://example.com/radio","");
  try(var main=Robolectric.buildActivity(MainActivity.class).setup()){
   RadioPanel panel=ReflectionHelpers.getField(main.get(),"radioPanel");
   panel.play(station);
   var intent=Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
   assertEquals(AudioPlayerActivity.class.getName(),intent.getComponent().getClassName());
   try(var player=Robolectric.buildActivity(AudioPlayerActivity.class,intent).setup()){
    TextView title=ReflectionHelpers.getField(player.get(),"title");
    assertFalse(player.get().isFinishing());
    assertEquals(station.displayName(),title.getText().toString());
   }
  }
 }

 @Test public void dockOnlyReservesSpaceWhenThePlayerIsVisible(){
  var context=RuntimeEnvironment.getApplication();
  View player=new TextView(context);
  player.setMinimumHeight(60);
  var page=new android.widget.LinearLayout(context);
  page.setOrientation(android.widget.LinearLayout.VERTICAL);
  View list=new android.widget.ListView(context);
  page.addView(list,new android.widget.LinearLayout.LayoutParams(-1,0,1));
  PlaybackDock.placeBelowContent(page,player);
  View dock=page.getChildAt(1);
  int width=View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY);
  int height=View.MeasureSpec.makeMeasureSpec(900,View.MeasureSpec.EXACTLY);
  page.measure(width,height);
  page.layout(0,0,360,900);
  assertEquals(60,dock.getMeasuredHeight());
  assertEquals(840,list.getBottom());
  assertEquals(list.getBottom(),dock.getTop());
  player.setVisibility(View.GONE);
  page.measure(width,height);
  page.layout(0,0,360,900);
  assertEquals(0,dock.getMeasuredHeight());
  assertEquals(900,list.getBottom());
 }
 @Test public void homeUsesTheSameGapBelowAndBetweenButtons(){
  Shadows.shadowOf(RuntimeEnvironment.getApplication())
      .grantPermissions("dk.stream.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
  try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
   FavoriteHub hub=ReflectionHelpers.getField(controller.get(),"favoriteHub");
   android.widget.LinearLayout home=ReflectionHelpers.getField(hub,"home");
   home.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
       View.MeasureSpec.makeMeasureSpec(680,View.MeasureSpec.EXACTLY));
   home.layout(0,0,360,680);
   int gap=home.getChildAt(1).getTop()-home.getChildAt(0).getBottom();
   assertEquals(gap,home.getHeight()-home.getChildAt(home.getChildCount()-1).getBottom());
  }
 }

 @Test public void musicFavoritesDisplayLocalCloudAndOnlineFilesTogether(){
  try(var controller=Robolectric.buildActivity(MusicActivity.class).setup()){
   MusicActivity activity=controller.get();
   Library library=ReflectionHelpers.getField(activity,"library");
   library.pcloud=PcloudAccount.oauth("eapi.pcloud.com","user@example.org","test-token");
   var local=new LocalMedia("content://docs/a","A local.mp3","audio/mpeg",false);
   var cloud=new LocalMedia(PcloudDocument.uri(library.pcloud,okhttp3.HttpUrl.get(PcloudAccount.EU+"b.mp3"),10),
    "B cloud.mp3","audio/mpeg",false);
   var song=new SaavnSong("mixed-source-favorite","C online","Artist","","","",180);
   SaavnMusic.remember(activity,java.util.List.of(song));
   for(LocalMedia file:java.util.List.of(local,cloud,SaavnMusic.media(song)))
    FavoriteLists.assignHome(library,FavoriteLists.of(file),"Musik");

   ReflectionHelpers.setField(activity,"favorites",true);
   android.widget.BaseAdapter adapter=ReflectionHelpers.getField(activity,"adapter");
   adapter.notifyDataSetChanged();
   assertEquals(local,adapter.getItem(0));
   assertEquals(cloud,adapter.getItem(1));
   assertEquals(song,adapter.getItem(2));
   FavoriteLists.remove(library,FavoriteLists.of(cloud),"Musik");
   adapter.notifyDataSetChanged();
   assertEquals(2,adapter.getCount());
  }
 }

 @Test public void favoriteSongMenuContainsOnlySongActions(){
  try(var controller=Robolectric.buildActivity(MusicActivity.class).setup()){
   MusicActivity activity=controller.get();
   SaavnSong song=new SaavnSong("track","Song","Artist","Album","","",1,"album");
   Library library=ReflectionHelpers.getField(activity,"library");
   FavoriteLists.assignHome(library,FavoriteLists.of(SaavnMusic.media(song)),"Musik");
   var menu=new android.widget.PopupMenu(activity,activity.getWindow().getDecorView());
   ReflectionHelpers.callInstanceMethod(activity,"addSongActions",
       ReflectionHelpers.ClassParameter.from(android.widget.PopupMenu.class,menu),
       ReflectionHelpers.ClassParameter.from(SaavnSong.class,song));
   assertEquals(2,menu.getMenu().size());
   assertEquals("Fjern fra Musik-favoritliste",menu.getMenu().getItem(0).getTitle());
   assertEquals("Download",menu.getMenu().getItem(1).getTitle());
  }
 }

 @Test public void recentMusicAndPodcastsAreIndependentAndMusicHasNoSavedProgress(){
  var context=RuntimeEnvironment.getApplication();
  RecentPlayback.clear(context);
  for(int i=0;i<4;i++){
   RecentPlayback.remember(context,SaavnMusic.media(new SaavnSong("id"+i,"Sang "+i,"Artist","","","",1)));
   RecentPlayback.remember(context,new LocalMedia("content://test/"+i,"Episode "+i+".mp3","audio/mpeg",false).asPodcast());
  }
  var songs=RecentPlayback.read(context,true);
  var podcasts=RecentPlayback.read(context,false);
  assertEquals(3,songs.size());
  assertEquals(3,podcasts.size());
  assertEquals("id3",SaavnMusic.id(songs.get(0).uri));
  assertEquals("content://test/3",podcasts.get(0).uri);
  RecentPlayback.remember(context,songs.get(1));
  assertEquals("id2",SaavnMusic.id(RecentPlayback.read(context,true).get(0).uri));
  PlaybackHistory.record(context,songs.get(0).uri,1000,2000,false,true);
  assertEquals(0,PlaybackHistory.get(context,songs.get(0).uri).resume());
  RecentPlayback.clear(context);
 }
 @Test public void favoriteMenuKeepsUnavailableActionsVisible(){
  try(var controller=Robolectric.buildActivity(MusicActivity.class).setup()){
   MusicActivity activity=controller.get();
   var menu=new android.widget.PopupMenu(activity,activity.getWindow().getDecorView());
   var item=FavoriteLists.of(new RadioStation("radio","Radio","https://example.org/live",""));
   MediaDownloads.addFavorite(menu,activity,item);
   FavoritePicker.addReorderActions(menu,java.util.List.of(item),item,direction->{});
   FavoritePicker.addRename(menu,activity,item.name(),name->{});
   assertEquals(4,menu.getMenu().size());
   for(int index=0;index<3;index++)assertFalse(menu.getMenu().getItem(index).isEnabled());
   assertEquals("Omdøb",menu.getMenu().getItem(3).getTitle().toString());
  }
 }
 private static void select(LocalAudioService service,LocalMedia file){
  ReflectionHelpers.setField(service,"current",file);
 }
}
