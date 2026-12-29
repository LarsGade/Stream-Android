package dk.stream.android;

import android.widget.FrameLayout;
import android.widget.LinearLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class StreamWidgetLayoutTest {
 @Test
 @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
 public void longProgrammeTitlesAdvanceAcrossTheWidget(){
  var paint=new android.text.TextPaint();
  paint.setTextSize(16);
  String title="Morgen på P1 med dagens nyheder";
  var frames=RadioWidgetProgramme.frames(title,paint,paint.measureText("Morgen på P1 "));
  assertTrue(frames.size()>1);
  assertTrue(title.startsWith(frames.get(0)));
  assertTrue(title.endsWith(frames.get(frames.size()-1)));
  assertEquals(java.util.List.of("P1"),RadioWidgetProgramme.frames("P1",paint,100));
 }
 @Test public void marqueeRepeatsTheWholeTitleAtBothEndsOfTheAnimation(){
  String half="Morgen på P1     ";
  assertEquals(half+half,RadioWidgetProgramme.repeatTitle("Morgen på P1"));
 }
 @Test public void radioCardScalesWithAvailableSpace(){
  assertEquals(1f,RadioQueueWidgetProvider.cardScale(250,140),0.02f);
  assertEquals(1.5f,RadioQueueWidgetProvider.cardScale(360,205),0.01f);
  assertEquals(1f,RadioQueueWidgetProvider.cardScale(0,0),0f);
 }
 @Test public void standaloneRadioCardShowsStationAndKeepsItsOwnBorderSetting()throws Exception{
  var context=RuntimeEnvironment.getApplication();
  var station=new RadioStation("card-station","Radio Test","https://example.com/radio","");
  int id=86;
  RadioQueueWidgetPreferences.bind(context,id,java.util.List.of(station.id),false);
  assertFalse(RadioQueueWidgetPreferences.showBorder(context,id));
  var widget=RadioQueueWidgetProvider.views(context,id,station,null,1).apply(context,new FrameLayout(context));
  assertEquals("Radio Test",((android.widget.TextView)widget.findViewById(R.id.widget_station_name)).getText().toString());
  assertNotNull(widget.findViewById(R.id.widget_play));
  assertEquals(android.view.View.GONE,widget.findViewById(R.id.widget_programme).getVisibility());
  RadioQueueWidgetPreferences.bind(context,id,java.util.List.of(station.id),true);
  assertTrue(RadioQueueWidgetPreferences.showBorder(context,id));
 }

 @Test public void mixedTilesKeepTheirIndependentWidthsAfterSaving() throws Exception {
  StreamWidgetLayout layout=new StreamWidgetLayout();
  layout.put(0,new StreamWidgetLayout.Tile(StreamWidgetLayout.Kind.PAGE,"Podcast",Collections.emptyList()));
  layout.put(2,new StreamWidgetLayout.Tile(StreamWidgetLayout.Kind.STATION,"",Collections.singletonList("p1")));
  layout.put(4,new StreamWidgetLayout.Tile(StreamWidgetLayout.Kind.QUEUE,"",Arrays.asList("p1","p2")));
  assertFalse(layout.fits(1,StreamWidgetLayout.Kind.STATION));
  assertFalse(layout.fits(3,StreamWidgetLayout.Kind.PLAYER));
  assertFalse(layout.fits(6,StreamWidgetLayout.Kind.STATION));

  StreamWidgetLayout restored=StreamWidgetLayout.read(layout.json());
  assertEquals("Podcast",restored.at(0).page);
  assertEquals(Collections.singletonList("p1"),restored.at(2).stations);
  assertEquals(Arrays.asList("p1","p2"),restored.at(4).stations);

  var context=RuntimeEnvironment.getApplication();
  var widget=StreamWidgetProvider.views(context,42,restored,new Library())
   .apply(context,new FrameLayout(context));
  int margin=context.getResources().getDimensionPixelSize(R.dimen.stream_widget_side_padding);

  LinearLayout top=widget.findViewById(R.id.stream_widget_top);
  LinearLayout bottom=widget.findViewById(R.id.stream_widget_bottom);
  assertEquals(margin,top.getPaddingLeft());
  assertEquals(margin,top.getPaddingRight());
  assertEquals(3,top.getChildCount());
  assertEquals(1,bottom.getChildCount());
  assertEquals(2f,((LinearLayout.LayoutParams)top.getChildAt(0).getLayoutParams()).weight,0f);
  assertEquals(1f,((LinearLayout.LayoutParams)top.getChildAt(1).getLayoutParams()).weight,0f);
  assertEquals(2f,((LinearLayout.LayoutParams)bottom.getLayoutParams()).weight,0f);
  assertNotNull(bottom.findViewById(R.id.widget_station_name));
  assertNotNull(top.getChildAt(0).findViewById(R.id.page_widget_name));
 }
 @Test public void lowerTwoRowsMatchStandaloneRadioPlayer()throws Exception{
  var context=RuntimeEnvironment.getApplication();
  var layout=new StreamWidgetLayout();
  var library=new Library();
  var station=new RadioStation("p1","P1","https://example.com/p1","");
  library.addRadio(station);
  layout.put(4,new StreamWidgetLayout.Tile(StreamWidgetLayout.Kind.QUEUE,"",java.util.List.of("p1")));
  var composite=StreamWidgetProvider.views(context,21,layout,library).apply(context,new FrameLayout(context));
  var standalone=RadioQueueWidgetProvider.views(context,22,station,null,1).apply(context,new FrameLayout(context));
  int exact=android.view.View.MeasureSpec.EXACTLY;
  int width=android.view.View.MeasureSpec.makeMeasureSpec(360,exact);
  composite.measure(width,android.view.View.MeasureSpec.makeMeasureSpec(240,exact));
  standalone.measure(width,android.view.View.MeasureSpec.makeMeasureSpec(160,exact));
  composite.layout(0,0,360,240);
  standalone.layout(0,0,360,160);
  android.view.View bottom=composite.findViewById(R.id.stream_widget_bottom);
  assertEquals(80,bottom.getTop());
  assertEquals(160,bottom.getHeight());
  assertEquals("P1",((android.widget.TextView)bottom.findViewById(R.id.widget_station_name)).getText().toString());
  for(int id:new int[]{R.id.widget_logo,R.id.widget_station_name,R.id.widget_previous,R.id.widget_play,R.id.widget_next}){
   android.view.View a=standalone.findViewById(id),b=bottom.findViewById(id);
   assertEquals(a.getWidth(),b.getWidth());
   assertEquals(a.getHeight(),b.getHeight());
   var first=new android.graphics.Rect();
   var second=new android.graphics.Rect();
   a.getDrawingRect(first);b.getDrawingRect(second);
   ((android.view.ViewGroup)standalone).offsetDescendantRectToMyCoords(a,first);
   ((android.view.ViewGroup)bottom).offsetDescendantRectToMyCoords(b,second);
   assertEquals(first,second);
  }
 }
 @Test public void legacyBottomTilesBecomeOneQueueWithoutLosingTopShortcuts()throws Exception{
  var layout=new StreamWidgetLayout();
  layout.put(0,new StreamWidgetLayout.Tile(StreamWidgetLayout.Kind.PAGE,"Podcast",Collections.emptyList()));
  layout.put(4,new StreamWidgetLayout.Tile(StreamWidgetLayout.Kind.PLAYER,"",java.util.List.of("p1")));
  layout.put(6,new StreamWidgetLayout.Tile(StreamWidgetLayout.Kind.STATION,"",java.util.List.of("p2")));
  var restored=StreamWidgetLayout.read(layout.json());
  assertEquals("Podcast",restored.at(0).page);
  assertEquals(StreamWidgetLayout.Kind.QUEUE,restored.at(4).kind);
  assertEquals(java.util.List.of("p1","p2"),restored.at(4).stations);
  assertNull(restored.at(6));
 }
 @Test public void logosShareTheSameSizeAndLeadingEdge(){
  var context=RuntimeEnvironment.getApplication();
  var inflater=android.view.LayoutInflater.from(context);
  int[] layouts={R.layout.stream_widget_station,R.layout.stream_widget_player,R.layout.stream_widget_queue,R.layout.stream_widget_page};
  int[] widths={1,2,4,2};
  for(int i=0;i<layouts.length;i++){
   android.view.View tile=inflater.inflate(layouts[i],null);
   int width=80*widths[i], height=80;
   tile.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),
    android.view.View.MeasureSpec.makeMeasureSpec(height,android.view.View.MeasureSpec.EXACTLY));
   tile.layout(0,0,width,height);
   android.view.View logo=tile.findViewById(i==3?R.id.page_widget_icon:R.id.widget_logo);
   int left=0,top=0;
   for(android.view.View part=logo;part!=tile;part=(android.view.View)part.getParent()){
    left+=part.getLeft();
    top+=part.getTop();
   }
   assertEquals(0,left);
   assertEquals(context.getResources().getDimensionPixelSize(R.dimen.widget_tile_logo_size),logo.getWidth());
   assertEquals(40,top+logo.getHeight()/2f,1f);
  }
 }
 @Test public void backgroundsAreIndependentAndFollowRestoredIds(){
  var context=RuntimeEnvironment.getApplication();
  assertFalse(WidgetBackground.option(context,70,null,false).isChecked());
  assertTrue(WidgetBackground.option(context,71,null,true).isChecked());
  WidgetBackground.save(context,71,false);
  assertEquals(android.R.color.transparent,WidgetBackground.card(context,71,false));
  assertEquals(R.drawable.widget_border_only,WidgetBackground.card(context,71,true));
  assertEquals(R.drawable.radio_queue_bordered_background,WidgetBackground.card(context,72,true));
  WidgetBackground.remap(context,new int[]{71},new int[]{73});
  assertTrue(WidgetBackground.shown(context,71,true));
  assertFalse(WidgetBackground.shown(context,73,true));
  WidgetBackground.remove(context,new int[]{73});
  assertTrue(WidgetBackground.shown(context,73,true));
 }
 @Test public void transparentCompositeClearsBothLayers()throws Exception{
  var context=RuntimeEnvironment.getApplication();
  WidgetBackground.save(context,74,false);
  var widget=StreamWidgetProvider.views(context,74,new StreamWidgetLayout(),new Library())
   .apply(context,new FrameLayout(context));
  assertEquals(0,widget.getBackground().getAlpha());
  var bottom=(LinearLayout)widget.findViewById(R.id.stream_widget_bottom);
  assertEquals(R.drawable.widget_border_only,WidgetBackground.card(context,74,true));
  assertTrue(bottom.getChildAt(0).getBackground() instanceof android.graphics.drawable.GradientDrawable);
  var shape=(android.graphics.drawable.GradientDrawable)bottom.getChildAt(0).getBackground();
  assertEquals(android.graphics.Color.TRANSPARENT,shape.getColor().getDefaultColor());
 }
 @Test public void pairedButtonsOpenSeparatePagesAndRestoreTogether(){
  var context=RuntimeEnvironment.getApplication();
  assertTrue(PagePairWidgetProvider.save(context,90,"Musik","Podcast"));
  WidgetBackground.save(context,90,false);
  var provider=new PagePairWidgetProvider();
  provider.onRestored(context,new int[]{90},new int[]{91});
  var pair=PagePairWidgetProvider.views(context,91).apply(context,new FrameLayout(context));
  assertEquals(0,pair.getBackground().getAlpha());
  for(int slot:new int[]{R.id.page_pair_top,R.id.page_pair_bottom}){
   var row=pair.findViewById(slot).findViewById(R.id.page_widget_root);
   assertEquals(0,row.getBackground().getAlpha());
   assertTrue(row.performClick());
   var opened=org.robolectric.Shadows.shadowOf(context).getNextStartedActivity();
   assertEquals(slot==R.id.page_pair_top?"Musik":"Podcast",opened.getStringExtra(PageShortcut.EXTRA));
  }
  provider.onDeleted(context,new int[]{91});
  assertEquals("",PagePairWidgetProvider.page(context,91,PagePairWidgetProvider.TOP));
  assertEquals("",PagePairWidgetProvider.page(context,91,PagePairWidgetProvider.BOTTOM));
 }
 @Test public void pairedButtonsShareOneContinuousBackground(){
  var context=RuntimeEnvironment.getApplication();
  PagePairWidgetProvider.save(context,92,"Musik","Podcast");
  var pair=PagePairWidgetProvider.views(context,92).apply(context,new FrameLayout(context));
  assertTrue(pair.getBackground() instanceof android.graphics.drawable.GradientDrawable);
  int size=android.view.View.MeasureSpec.makeMeasureSpec(200,android.view.View.MeasureSpec.EXACTLY);
  pair.measure(size,size);
  pair.layout(0,0,200,200);
  var top=pair.findViewById(R.id.page_pair_top);
  var bottom=pair.findViewById(R.id.page_pair_bottom);
  assertEquals(100,top.getBottom());
  assertEquals(top.getBottom(),bottom.getTop());
  assertEquals(0,top.findViewById(R.id.page_widget_root).getBackground().getAlpha());
  assertEquals(0,bottom.findViewById(R.id.page_widget_root).getBackground().getAlpha());
 }
 @Test public void changingStationNeverFlashesGenericLogo()throws Exception{
  var context=RuntimeEnvironment.getApplication();
  var station=new RadioStation("logo","Logo test","https://example.com/live","https://example.com/logo.png");
  var parent=new FrameLayout(context);
  var image=android.graphics.Bitmap.createBitmap(20,20,android.graphics.Bitmap.Config.ARGB_8888);
  var card=RadioQueueWidgetProvider.views(context,85,station,image,2).apply(context,parent);
  android.widget.ImageView logo=card.findViewById(R.id.widget_logo);
  assertNotNull(logo.getDrawable());
  RadioQueueWidgetProvider.views(context,85,station,null,2).reapply(context,card);
  assertNull(logo.getDrawable());
  RadioQueueWidgetProvider.views(context,85,station,image,2).reapply(context,card);
  assertNotNull(logo.getDrawable());
  var wide=RadioWideWidgetProvider.views(context,86,station,null).apply(context,parent);
  assertNull(((android.widget.ImageView)wide.findViewById(R.id.widget_logo)).getDrawable());
 }
}
