package dk.stream.android;

import android.view.View;
import android.widget.ListView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class SearchLayoutTest {
 @Test public void podcastFolderSortButtonReversesDisplayedEpisodes(){
  var intent=new android.content.Intent(RuntimeEnvironment.getApplication(),DrPodcastsActivity.class)
   .putExtra("startupFavorites",true);
  try(var controller=Robolectric.buildActivity(DrPodcastsActivity.class,intent).setup()){
   var activity=controller.get();
   java.util.Deque<LocalMedia> folders=ReflectionHelpers.getField(activity,"folders");
   folders.add(new LocalMedia("content://test/folder","Podcast","",true));
   var first=new LocalMedia("content://test/first","First.mp3","audio/mpeg",false);
   var second=new LocalMedia("content://test/second","Second.mp3","audio/mpeg",false);
   ReflectionHelpers.setField(activity,"folderItems",java.util.List.of(first,second));
   ReflectionHelpers.callInstanceMethod(activity,"filter");
   View sort=ReflectionHelpers.getField(activity,"sortEpisodes");
   android.widget.ArrayAdapter<?> results=ReflectionHelpers.getField(activity,"results");
   assertEquals(first,results.getItem(0));
   sort.performClick();
   assertEquals(second,results.getItem(0));
   sort.performClick();
   assertEquals(first,results.getItem(0));
  }
 }

 @Test public void playingRowIsCenteredOnceWhenAsyncListArrives(){
  var context=RuntimeEnvironment.getApplication();
  var requested=new java.util.ArrayList<Integer>();
  var offsets=new java.util.ArrayList<Integer>();
  View target=new View(context);
  target.layout(0,8,200,58);
  ListView list=new ListView(context){
   @Override public boolean isShown(){return true;}
   @Override public boolean post(Runnable action){action.run();return true;}
   @Override public int getFirstVisiblePosition(){return 1;}
   @Override public View getChildAt(int index){return index==0?target:null;}
   @Override public int getListPaddingTop(){return 8;}
   @Override public int getListPaddingBottom(){return 12;}
   @Override public void setSelectionFromTop(int position,int offset){
    requested.add(position);
    offsets.add(offset);
   }
  };
  var adapter=new android.widget.ArrayAdapter<String>(context,android.R.layout.simple_list_item_1);
  list.setAdapter(adapter);
  list.layout(0,0,200,300);
  var scroll=new PlayingRowScroll(list,adapter,"Aktiv"::equals);
  scroll.enter();
  assertTrue(requested.isEmpty());
  adapter.addAll("Første","Aktiv","Sidste");
  adapter.notifyDataSetChanged();
  assertEquals(java.util.List.of(1),requested);
  list.getViewTreeObserver().dispatchOnPreDraw();
  assertEquals(java.util.List.of(1,1),requested);
  assertEquals(java.util.List.of(0,115),offsets);
  adapter.notifyDataSetChanged();
  list.getViewTreeObserver().dispatchOnPreDraw();
  assertEquals(java.util.List.of(0,115),offsets);
 }

 @Test public void centeredPlayingRowUsesAvailableRowsAtBothEnds(){
  assertPlayingRowPosition(20,0,0);
  assertPlayingRowPosition(20,10,75);
  assertPlayingRowPosition(20,19,150);
  assertPlayingRowPosition(3,1,50);
 }

 private static void assertPlayingRowPosition(int count,int active,int expectedTop){
  var context=RuntimeEnvironment.getApplication();
  ListView list=new ListView(context){
   @Override public boolean isShown(){return true;}
   @Override public boolean post(Runnable action){action.run();return true;}
  };
  list.setDivider(null);
  list.setPadding(0,0,0,0);
  var adapter=new android.widget.BaseAdapter(){
   public int getCount(){return count;}
   public Integer getItem(int position){return position;}
   public long getItemId(int position){return position;}
   public View getView(int position,View reusable,android.view.ViewGroup parent){
    View row=new View(context);
    row.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1,50));
    return row;
   }
  };
  list.setAdapter(adapter);
  new PlayingRowScroll(list,adapter,row->Integer.valueOf(active).equals(row)).enter();
  int width=View.MeasureSpec.makeMeasureSpec(200,View.MeasureSpec.EXACTLY);
  list.measure(width,width);
  list.layout(0,0,200,200);
  list.getViewTreeObserver().dispatchOnPreDraw();
  list.forceLayout();
  list.measure(width,width);
  list.layout(0,0,200,200);
  assertEquals(expectedTop,list.getChildAt(active-list.getFirstVisiblePosition()).getTop());
 }

 @Test public void destinationSearchAndTabsAlignWithLists() {
  Shadows.shadowOf(RuntimeEnvironment.getApplication())
      .grantPermissions("dk.stream.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
  try (var controller=Robolectric.buildActivity(MainActivity.class).setup()) {
   MainActivity activity=controller.get();
   checkDestination(activity,"TV",false,activity);
   checkDestination(activity,"Film",false,activity);
   checkDestination(activity,"Serier",false,activity);
   Object favorites=ReflectionHelpers.getField(activity,"favoriteHub");
   checkDestination(activity,"TV",true,favorites);
   checkDestination(activity,"Film",true,favorites);
   checkDestination(activity,"Serier",true,favorites);
   checkDestination(activity,"Podcast",false,favorites);
   Object radio=ReflectionHelpers.getField(activity,"radioPanel");
   checkDestination(activity,"Radio",false,radio);
   checkDestination(activity,"Radio",true,radio);
   Object local=ReflectionHelpers.getField(activity,"localPanel");
   checkDestination(activity,"Lokale filer",false,local);
   checkDestination(activity,"Lokale filer",true,local);
   checkDestination(activity,"Cloud",false,ReflectionHelpers.getField(activity,"pcloudPanel"));
   checkDestination(activity,"Cloud",true,local);
  }
 }

 private static void checkDestination(MainActivity activity,String page,boolean favorites,Object panel) {
  ReflectionHelpers.callInstanceMethod(activity,"openDestination",
      ReflectionHelpers.ClassParameter.from(String.class,page),
      ReflectionHelpers.ClassParameter.from(Boolean.class,favorites));
  View search=ReflectionHelpers.getField(activity,"destinationSearch");
  boolean hidden=favorites&&(page.equals("Radio")||page.equals("TV")||page.equals("Film"));
  assertEquals(hidden?View.GONE:View.VISIBLE,search.getVisibility());
  assertAligned(activity.getWindow().getDecorView(),
      search,
      ReflectionHelpers.getField(activity,"destinationFavorites"),
      ReflectionHelpers.getField(panel,"list"));
 }

 @Test public void musicSearchAlignsWithFavoriteTabs() {
  try (var controller=Robolectric.buildActivity(MusicActivity.class).setup()) {
   MusicActivity activity=controller.get();
   assertAligned(activity.getWindow().getDecorView(),
       ReflectionHelpers.getField(activity,"searchBox"),
       ReflectionHelpers.getField(activity,"favoriteTab"),
       ReflectionHelpers.getField(activity,"results"));
  }
 }

 @Test public void musicSearchChoicesAreHiddenInFavoritesAndRestoredInAll(){
  var context=RuntimeEnvironment.getApplication();
  var intent=new android.content.Intent(context,MusicActivity.class).putExtra("startupFavorites",true);
  try(var controller=Robolectric.buildActivity(MusicActivity.class,intent).setup()){
   MusicActivity activity=controller.get();
   View choices=ReflectionHelpers.getField(activity,"searchChoices");
   assertEquals(View.GONE,choices.getVisibility());
   ReflectionHelpers.callInstanceMethod(activity,"leaveFavorites");
   assertEquals(View.VISIBLE,choices.getVisibility());
   ReflectionHelpers.callInstanceMethod(activity,"showFavorites");
   assertEquals(View.GONE,choices.getVisibility());
  }
 }

 @Test public void tappingAnAudioFileInPodcastFavoritesUsesItsSavedPosition()throws Exception{
  var context=RuntimeEnvironment.getApplication();
  var episode=new LocalMedia("content://test/favorite-podcast-episode","Episode.mp3","audio/mpeg",false);
  var library=new Library();
  FavoriteLists.assignHome(library,FavoriteLists.of(episode),"Podcast");
  PlaybackHistory.record(context,episode.uri,32000,120000,false,true);
  var intent=new android.content.Intent(context,DrPodcastsActivity.class).putExtra("startupFavorites",true);
  try(var controller=Robolectric.buildActivity(DrPodcastsActivity.class,intent).setup()){
   DrPodcastsActivity activity=controller.get();
   ReflectionHelpers.callInstanceMethod(activity,"readFavorites",ReflectionHelpers.ClassParameter.from(Library.class,library));
   ReflectionHelpers.callInstanceMethod(activity,"filter");
   android.view.ViewGroup content=activity.findViewById(android.R.id.content);
   android.view.ViewGroup page=(android.view.ViewGroup)content.getChildAt(0);
   ListView list=null;
   for(int index=0;index<page.getChildCount();index++){
    if(page.getChildAt(index) instanceof ListView episodes)list=episodes;
   }
   assertNotNull(list);
   int row=-1;
   for(int index=0;index<list.getAdapter().getCount();index++){
    if(list.getAdapter().getItem(index) instanceof LocalMedia file&&episode.uri.equals(file.uri)){
     row=index;
     break;
    }
   }
   assertTrue("Episode must be in the podcast list",row>=0);
   list.performItemClick(null,row,list.getAdapter().getItemId(row));
   var dialog=(androidx.appcompat.app.AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
   assertNotNull("Selecting an episode with progress must show a dialog",dialog);
   dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   var service=org.robolectric.Shadows.shadowOf(activity.getApplication()).getNextStartedService();
   assertNotNull(service);
   assertEquals(32000L,service.getLongExtra("position",-1));
  }
 }

 @Test public void musicAndPodcastFavoritesOpenWithoutSearchFocus(){
  var context=RuntimeEnvironment.getApplication();
  var musicIntent=new android.content.Intent(context,MusicActivity.class).putExtra("startupFavorites",true);
  try(var controller=Robolectric.buildActivity(MusicActivity.class,musicIntent).setup()){
   MusicActivity activity=controller.get();
   MusicSearchField search=ReflectionHelpers.getField(activity,"searchBox");
   FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"favoriteTab");
   assertFavoriteSearchFocus(search,tabs);
  }
  var podcastIntent=new android.content.Intent(context,DrPodcastsActivity.class).putExtra("startupFavorites",true);
  try(var controller=Robolectric.buildActivity(DrPodcastsActivity.class,podcastIntent).setup()){
   DrPodcastsActivity activity=controller.get();
   MusicSearchField search=ReflectionHelpers.getField(activity,"search");
   FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"tabs");
   assertFavoriteSearchFocus(search,tabs);
  }
 }

 private void assertFavoriteSearchFocus(MusicSearchField search,FavoriteViewSwitch tabs){
  assertTrue(tabs.favoritesSelected());
  assertFalse(search.input.hasFocus());
  assertTrue(search.input.requestFocus());
  tabs.getChildAt(0).performClick();
  assertTrue(search.input.hasFocus());
  tabs.getChildAt(2).performClick();
  assertFalse(search.input.hasFocus());
 }

 @Test public void musicBackFromFavoritesIgnoresThePreviousCollection(){
  var context=RuntimeEnvironment.getApplication();
  var intent=new android.content.Intent(context,MusicActivity.class).putExtra("startupFavorites",false);
  try(var controller=Robolectric.buildActivity(MusicActivity.class,intent).setup()){
   MusicActivity activity=controller.get();
   FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"favoriteTab");
   ReflectionHelpers.setField(activity,"selectedEntity",new OpenSpotSaavnApi.Entity(1,"album","Album","",""));
   tabs.getChildAt(2).performClick();
   activity.getOnBackPressedDispatcher().onBackPressed();
   assertTrue(tabs.favoritesSelected());
   assertTrue(Shadows.shadowOf(activity).getNextStartedActivity().getBooleanExtra("favoritesHome",false));
  }
 }

 @Test public void podcastFolderCoverUsesFirstEpisodeStillInFavorites()throws Exception{
  LocalMedia folder=new LocalMedia("content://test/folder","Folder","",true);
  LocalMedia first=new LocalMedia("content://test/first","First.mp3","audio/mpeg",false);
  LocalMedia second=new LocalMedia("content://test/second","Second.mp3","audio/mpeg",false);
  var children=java.util.List.of(folder,first,second);
  assertEquals(first,PodcastFolderCovers.firstFileCover(children,java.util.Set.of(),null,null));
  assertEquals(second,PodcastFolderCovers.firstFileCover(children,java.util.Set.of(first.uri),null,null));
  assertNull(PodcastFolderCovers.firstFileCover(children,java.util.Set.of(first.uri,second.uri),null,null));
 }

 @Test public void podcastFolderCoverSurvivesEpisodeSerialization()throws Exception{
  var context=RuntimeEnvironment.getApplication();
  var first=new LocalMedia("content://test/episode1","Episode 1.mp3","audio/mpeg",false).asPodcast().withPodcastCover("cover-folder");
  var second=new LocalMedia("content://test/episode2","Episode 2.mp3","audio/mpeg",false).asPodcast().withPodcastCover("cover-folder");
  LocalMedia restored=LocalMedia.from(first.json());
  assertEquals(PodcastFolderCovers.playbackCoverIdentity(context,second),PodcastFolderCovers.playbackCoverIdentity(context,restored));
  assertNull(PodcastFolderCovers.playbackCover(context,restored));
 }

 @Test public void podcastFolderCoverCacheKeepsItsEntryUntilInvalidated()throws Exception{
  var context=RuntimeEnvironment.getApplication();
  long generation=PodcastFolderCovers.generation(context);
  String uri="content://test/cover-cache";
  assertNull(PodcastFolderCovers.lookup(context,uri,generation));
  PodcastFolderCovers.store(context,uri,generation,null);
  assertEquals(java.util.Optional.empty(),PodcastFolderCovers.lookup(context,uri,generation));

  PodcastFolderCovers.invalidate(context);
  long updated=PodcastFolderCovers.generation(context);
  assertTrue(updated>generation);
  assertNull(PodcastFolderCovers.lookup(context,uri,updated));
  PodcastFolderCovers.store(context,"content://test/stale-cover",generation,null);
  assertNull(PodcastFolderCovers.lookup(context,"content://test/stale-cover",generation));
 }

 @Test public void podcastBackFromFavoriteFolderGoesUpBeforeGoingHome(){
  var context=RuntimeEnvironment.getApplication();
  var intent=new android.content.Intent(context,DrPodcastsActivity.class).putExtra("startupFavorites",false);
  try(var controller=Robolectric.buildActivity(DrPodcastsActivity.class,intent).setup()){
   DrPodcastsActivity activity=controller.get();
   FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"tabs");
   tabs.getChildAt(2).performClick();
   java.util.ArrayDeque<LocalMedia> folders=ReflectionHelpers.getField(activity,"folders");
   folders.add(new LocalMedia("content://test/podcasts","Episodes","",true));

   activity.getOnBackPressedDispatcher().onBackPressed();
   assertTrue(folders.isEmpty());
   assertTrue(tabs.favoritesSelected());
   assertFalse(activity.isFinishing());

   activity.getOnBackPressedDispatcher().onBackPressed();
   assertTrue(tabs.favoritesSelected());
   assertTrue(Shadows.shadowOf(activity).getNextStartedActivity().getBooleanExtra("favoritesHome",false));
  }
 }

 @Test public void musicChoiceEdgesAlignWithTheFavoriteTabs(){
  var intent=new android.content.Intent(RuntimeEnvironment.getApplication(),MusicActivity.class)
      .putExtra("startupFavorites",false);
  try(var controller=Robolectric.buildActivity(MusicActivity.class,intent).setup()){
   MusicActivity activity=controller.get();
   SpacedRadioGroup group=ReflectionHelpers.getField(activity,"searchChoices");
   View tabs=ReflectionHelpers.getField(activity,"favoriteTab");
   View search=ReflectionHelpers.getField(activity,"searchBox");
   View first=group.getChildAt(0),middle=group.getChildAt(2),last=group.getChildAt(4);
   View decor=activity.getWindow().getDecorView();
   for(int width:new int[]{360,720}){
    decor.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(900,View.MeasureSpec.EXACTLY));
    decor.layout(0,0,width,900);
    assertEquals(group.getTop()+first.getTop()-search.getBottom(),
      tabs.getTop()-(group.getTop()+first.getBottom()));
    assertEquals(tabs.getLeft(),group.getLeft()+first.getLeft());
    assertEquals(tabs.getRight(),group.getLeft()+last.getRight());
    assertTrue(Math.abs((middle.getLeft()-first.getRight())-(last.getLeft()-middle.getRight()))<=1);
   }
  }
 }

 @Test public void choiceGapsAreEqualEvenWhenLabelsHaveDifferentWidths(){
  try(var controller=Robolectric.buildActivity(MusicActivity.class).setup()){
   SpacedRadioGroup group=new SpacedRadioGroup(controller.get());
   android.widget.RadioButton[] buttons=new android.widget.RadioButton[3];
   String[] labels={"Sang","Kunstner","Album"};
   for(int i=0;i<buttons.length;i++){
    buttons[i]=new android.widget.RadioButton(controller.get());
    buttons[i].setText(labels[i]);
    group.addChoice(buttons[i],48);
   }
   for(int width:new int[]{360,720}){
    group.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(48,View.MeasureSpec.EXACTLY));
    group.layout(0,0,width,48);
    int firstGap=buttons[1].getLeft()-buttons[0].getRight();
    int secondGap=buttons[2].getLeft()-buttons[1].getRight();
    assertTrue(firstGap>0);
    assertTrue(Math.abs(firstGap-secondGap)<=1);
    assertTrue(Math.abs(firstGap-buttons[0].getLeft())<=1);
    assertTrue(Math.abs(firstGap-(width-buttons[2].getRight()))<=1);
    assertTrue(buttons[1].getWidth()>buttons[0].getWidth());
   }
  }
 }

 @Test public void drawerButtonLabelsStayCenteredWithSideIcons(){
  Shadows.shadowOf(RuntimeEnvironment.getApplication())
      .grantPermissions("dk.stream.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");
  try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
   MainActivity activity=controller.get();
   android.widget.Button settings=ReflectionHelpers.getField(activity,"settingsToggle");
   android.widget.LinearLayout entries=ReflectionHelpers.getField(activity,"settingsContent");
   android.widget.Button sources=null,auto=null;
   for(int i=0;i<entries.getChildCount();i++){
    if(entries.getChildAt(i) instanceof android.widget.Button button){
     if(UiText.text("Kilder").contentEquals(button.getText()))sources=button;
     if(activity.getString(R.string.android_auto).contentEquals(button.getText()))auto=button;
    }
   }
   org.junit.Assert.assertNotNull(sources);
   org.junit.Assert.assertNotNull(auto);
   for(android.widget.Button button:new android.widget.Button[]{settings,sources,auto}){
    assertEquals(button.getCompoundPaddingLeft(),button.getCompoundPaddingRight());
    assertEquals(android.view.Gravity.CENTER_HORIZONTAL,button.getGravity()&android.view.Gravity.HORIZONTAL_GRAVITY_MASK);
   }
   settings.performClick();
   sources.performClick();
   assertEquals(settings.getCompoundPaddingLeft(),settings.getCompoundPaddingRight());
   assertEquals(sources.getCompoundPaddingLeft(),sources.getCompoundPaddingRight());
  }
 }

 private static void assertAligned(View decor,View search,View tabs,ListView list) {
  for(int width:new int[]{360,720}) {
   decor.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
       View.MeasureSpec.makeMeasureSpec(900,View.MeasureSpec.EXACTLY));
   decor.layout(0,0,width,900);

   int[] listPosition=new int[2];
   list.getLocationOnScreen(listPosition);
   int left=listPosition[0]+list.getListPaddingLeft();
   int right=listPosition[0]+list.getWidth()-list.getListPaddingRight();
   if(search.isShown()){
    assertTrue(search.getWidth()>0);
    assertEdges(search,left,right);
   }
   if(tabs.isShown())assertEdges(tabs,left,right);
  }
 }

 private static void assertEdges(View view,int left,int right) {
  int[] position=new int[2];
  view.getLocationOnScreen(position);
  assertEquals(left,position[0]);
  assertEquals(right,position[0]+view.getWidth());
 }
 @Test public void tappingActivePodcastFavoritesReturnsToRoot(){
  var intent=new android.content.Intent(RuntimeEnvironment.getApplication(),DrPodcastsActivity.class).putExtra("startupFavorites",true);
  try(var controller=Robolectric.buildActivity(DrPodcastsActivity.class,intent).setup()){
   var activity=controller.get();
   FavoriteViewSwitch tabs=ReflectionHelpers.getField(activity,"tabs");
   java.util.ArrayDeque<LocalMedia> folders=ReflectionHelpers.getField(activity,"folders");
   folders.add(new LocalMedia("content://test/podcasts","Episodes","",true));
   assertTrue(tabs.favoritesSelected());
   tabs.getChildAt(2).performClick();
   assertTrue(folders.isEmpty());
   assertTrue(tabs.favoritesSelected());
  }
 }
}
