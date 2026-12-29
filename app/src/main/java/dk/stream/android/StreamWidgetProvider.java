package dk.stream.android;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.widget.RemoteViews;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@androidx.media3.common.util.UnstableApi
public final class StreamWidgetProvider extends AppWidgetProvider {
 static final String TOGGLE="dk.stream.android.COMPOSITE_RADIO_TOGGLE";
 static final String PREVIOUS="dk.stream.android.COMPOSITE_RADIO_PREVIOUS";
 static final String NEXT="dk.stream.android.COMPOSITE_RADIO_NEXT";
 static final String CELL="widgetCell";
 private static final int[] FRAMES={0,R.layout.stream_widget_cell_one,R.layout.stream_widget_cell_two,0,R.layout.stream_widget_cell_four};
 private static final android.util.LruCache<String,Bitmap> images=new android.util.LruCache<String,Bitmap>(2*1024*1024){
  @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
 };
 private static final Map<String,CustomTarget<Bitmap>> loading=new HashMap<>();
 private static final Map<String,Long> retryAfter=new HashMap<>();

 static boolean owns(Context context,int widget){
  AppWidgetProviderInfo info=AppWidgetManager.getInstance(context).getAppWidgetInfo(widget);
  return info!=null&&new ComponentName(context,StreamWidgetProvider.class).equals(info.provider);
 }

 private static SharedPreferences prefs(Context context){return context.getSharedPreferences("stream_composite_widgets",0);}
 private static String selectionKey(int widget,int cell){return "station_"+widget+"_"+cell;}

 static StreamWidgetLayout read(Context context,int id){
  try{return StreamWidgetLayout.read(prefs(context).getString("layout_"+id,"[]"));}
  catch(Exception invalid){return new StreamWidgetLayout();}
 }

 static boolean showBorder(Context context,int id){return prefs(context).getBoolean("border_"+id,true);}

 static boolean save(Context context,int id,StreamWidgetLayout layout,boolean border)throws Exception{
  SharedPreferences store=prefs(context);
  SharedPreferences.Editor edit=store.edit().putBoolean("border_"+id,border).putString("layout_"+id,layout.json());
  for(int i=0;i<8;i++){
   StreamWidgetLayout.Tile tile=layout.at(i);
   String key=selectionKey(id,i);
   if(tile==null||!tile.stations.contains(store.getString(key,"")))edit.remove(key);
  }
  return edit.commit();
 }

 record RadioSelection(RadioStation station,boolean playOnChange){}

 private static RadioStation currentStation(Context context,List<RadioStation> stations,String key){
  String selected=prefs(context).getString(key,"");
  RadioStation playing=RadioWidgetProvider.playingStation(context,stations);
  if(playing==null)return RadioWidgetQueue.current(stations,selected);
  if(!playing.id.equals(selected))prefs(context).edit().putString(key,playing.id).apply();
  return playing;
 }

 static RadioSelection stationForAction(Context context,Intent intent,Library library){
  int id=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);
  int cell=intent.getIntExtra(CELL,-1);
  if(!owns(context,id))return null;
  StreamWidgetLayout.Tile tile=read(context,id).at(cell);
  if(tile==null||tile.kind==StreamWidgetLayout.Kind.PAGE)return null;
  List<RadioStation> stations=RadioWidgetQueue.available(library.radioFavorites,tile.stations);
  String key=selectionKey(id,cell);
  RadioStation selected=currentStation(context,stations,key);
  if(selected==null)return null;
  if(TOGGLE.equals(intent.getAction()))return new RadioSelection(selected,true);
  if(tile.kind!=StreamWidgetLayout.Kind.QUEUE||stations.size()<2)return null;
  boolean wasPlaying=RadioPlaybackService.widgetPlaying(context,selected.id);
  RadioStation target=RadioWidgetQueue.adjacent(stations,selected.id,PREVIOUS.equals(intent.getAction())?-1:1);
  prefs(context).edit().putString(key,target.id).apply();
  return new RadioSelection(target,wasPlaying);
 }

 static void refresh(Context context){
  AppWidgetManager manager=AppWidgetManager.getInstance(context);
  for(int id:manager.getAppWidgetIds(new ComponentName(context,StreamWidgetProvider.class)))update(context,manager,id);
 }

 static void update(Context context,AppWidgetManager manager,int id){
  Library library;
  try{library=new LibraryStore(context).load();}catch(Exception unavailable){library=new Library();}
  manager.updateAppWidget(id,views(context,id,read(context,id),library));
 }

 static RemoteViews views(Context context,int id,StreamWidgetLayout layout,Library library){
  String pkg=context.getPackageName();
  RemoteViews result=new RemoteViews(pkg,R.layout.stream_widget);
  WidgetBackground.bind(context,id,result,R.id.stream_widget_root,true);
  result.removeAllViews(R.id.stream_widget_top);
  boolean pairedPages=isPage(layout.at(0))&&isPage(layout.at(2));
  for(int cell=0;cell<StreamWidgetLayout.RADIO;){
   StreamWidgetLayout.Tile tile=layout.at(cell);
   int width=tile==null?1:tile.kind.width;
   RemoteViews frame=new RemoteViews(pkg,FRAMES[width]);
   frame.addView(R.id.stream_widget_cell,render(context,id,cell,tile,library,pairedPages));
   result.addView(R.id.stream_widget_top,frame);
   cell+=width;
  }
  int cell=StreamWidgetLayout.RADIO;
  var queue=layout.at(cell);
  List<RadioStation> stations=queue==null?java.util.Collections.emptyList():RadioWidgetQueue.available(library.radioFavorites,queue.stations);
  RadioStation station=currentStation(context,stations,selectionKey(id,cell));
  PendingIntent toggle=station==null?configure(context,id,cell):radio(context,id,cell,TOGGLE);
  RemoteViews card=RadioQueueWidgetProvider.embedded(context,id,station,station==null?null:logo(context,station,true),
   stations.size(),showBorder(context,id),toggle,stations.size()>1?radio(context,id,cell,PREVIOUS):null,
   stations.size()>1?radio(context,id,cell,NEXT):null);
  result.removeAllViews(R.id.stream_widget_bottom);
  result.addView(R.id.stream_widget_bottom,card);
  return result;
 }

 private static boolean isPage(StreamWidgetLayout.Tile tile){
  return tile!=null&&tile.kind==StreamWidgetLayout.Kind.PAGE;
 }

 private static RemoteViews render(Context context,int id,int cell,StreamWidgetLayout.Tile tile,Library library,boolean pairedPages){
  if(tile==null)return empty(context,id,cell);
  if(tile.kind==StreamWidgetLayout.Kind.PAGE){
   int pageLayout=R.layout.stream_widget_page;
   if(pairedPages)pageLayout=cell%4==0?R.layout.stream_widget_page_start:R.layout.stream_widget_page_end;
   RemoteViews view=new RemoteViews(context.getPackageName(),pageLayout);
   view.setTextViewText(R.id.page_widget_name,UiText.text(tile.page));
   view.setContentDescription(R.id.page_widget_root,UiText.text(tile.page));
   int pixels=context.getResources().getDimensionPixelSize(R.dimen.widget_tile_logo_size);
   view.setImageViewBitmap(R.id.page_widget_icon,HomePageIcons.circle(tile.page,pixels));
   Intent open=new Intent(context,MainActivity.class).putExtra(PageShortcut.EXTRA,tile.page)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   open.setData(Uri.parse("stream://composite/page/"+id+"/"+cell));
   view.setOnClickPendingIntent(R.id.page_widget_root,PendingIntent.getActivity(context,id,open,flags()));
   return view;
  }
  List<RadioStation> stations=RadioWidgetQueue.available(library.radioFavorites,tile.stations);
  RadioStation station=currentStation(context,stations,selectionKey(id,cell));
  if(station==null)return empty(context,id,cell);
  int resource=tile.kind==StreamWidgetLayout.Kind.QUEUE?R.layout.stream_widget_queue
   :tile.kind==StreamWidgetLayout.Kind.PLAYER?R.layout.stream_widget_player:R.layout.stream_widget_station;
  RemoteViews view=new RemoteViews(context.getPackageName(),resource);
  Bitmap logo=logo(context,station,false);
  WidgetStationLogo.bind(context,view,station,logo,logoFailed(station,false));
  boolean playing=RadioPlaybackService.widgetPlaying(context,station.id);
  if(tile.kind==StreamWidgetLayout.Kind.QUEUE)
   view.setImageViewResource(R.id.widget_play,playing?R.drawable.ic_primary_pause:R.drawable.ic_primary_play);
  else view.setImageViewResource(R.id.widget_play,playing?R.drawable.ic_widget_pause:R.drawable.ic_widget_play);
  view.setContentDescription(R.id.widget_logo,station.displayName());
  view.setContentDescription(R.id.widget_play,context.getString(playing?R.string.pause_action:R.string.play_action));
  PendingIntent toggle=radio(context,id,cell,TOGGLE);
  for(int target:new int[]{R.id.widget_root,R.id.widget_logo,R.id.widget_play})view.setOnClickPendingIntent(target,toggle);
  if(tile.kind==StreamWidgetLayout.Kind.QUEUE){
   RadioWidgetProgramme.bind(context,view,id,playing?station:null);
   view.setOnClickPendingIntent(R.id.widget_play_area,toggle);
   for(int direction:new int[]{-1,1}){
    int area=direction<0?R.id.widget_previous_area:R.id.widget_next_area;
    int icon=direction<0?R.id.widget_previous:R.id.widget_next;
    PendingIntent action=stations.size()>1?radio(context,id,cell,direction<0?PREVIOUS:NEXT):null;
    view.setOnClickPendingIntent(area,action);
    view.setOnClickPendingIntent(icon,action);
    view.setBoolean(area,"setEnabled",action!=null);
    view.setInt(icon,"setImageAlpha",action==null?90:255);
   }
  }
  return view;
 }

 private static RemoteViews empty(Context context,int id,int cell){
  RemoteViews view=new RemoteViews(context.getPackageName(),R.layout.stream_widget_empty);
  view.setOnClickPendingIntent(R.id.stream_widget_add,configure(context,id,cell));
  return view;
 }

 private static PendingIntent configure(Context context,int id,int cell){
  Intent edit=new Intent(context,StreamWidgetConfigureActivity.class)
   .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).putExtra(CELL,cell)
   .setData(Uri.parse("stream://composite/config/"+id+"/"+cell));
  return PendingIntent.getActivity(context,id,edit,flags());
 }

 private static PendingIntent radio(Context context,int id,int cell,String action){
  Intent intent=RadioPlaybackService.internalIntent(context,action)
   .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).putExtra(CELL,cell)
   .setData(Uri.parse("stream://composite/radio/"+id+"/"+cell+"/"+action));
  return android.os.Build.VERSION.SDK_INT>=26?PendingIntent.getForegroundService(context,id,intent,flags())
   :PendingIntent.getService(context,id,intent,flags());
 }

 private static int flags(){return PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;}

 private static String logoKey(RadioStation station,boolean fullCard){
  return fullCard+"|"+station.id+"|"+station.name+"|"+station.alias+"|"+station.logo;
 }
 static boolean logoFailed(RadioStation station,boolean fullCard){
  return retryAfter.getOrDefault(logoKey(station,fullCard),0L)>android.os.SystemClock.elapsedRealtime();
 }
 private static Bitmap logo(Context context,RadioStation station,boolean fullCard){
  String key=logoKey(station,fullCard);
  Bitmap cached=images.get(key);
  Long retry=retryAfter.get(key);
  if(cached!=null||loading.containsKey(key)||retry!=null&&retry>android.os.SystemClock.elapsedRealtime())return cached;
  Object model=PlaybackArtwork.radioModel(context,station);
  if(model==null)return null;
  Context app=context.getApplicationContext();
  int pixels=fullCard?Math.min(384,Math.round(96*context.getResources().getDisplayMetrics().density)):Math.min(160,context.getResources().getDimensionPixelSize(R.dimen.widget_tile_logo_size));
  CustomTarget<Bitmap> target=new CustomTarget<Bitmap>(pixels,pixels){
   @Override public void onResourceReady(Bitmap image,Transition<? super Bitmap> transition){
    Bitmap copy=fullCard?image.copy(Bitmap.Config.ARGB_8888,false):withoutTransparentEdges(image);
    if(copy!=null){images.put(key,copy);retryAfter.remove(key);
     new android.os.Handler(android.os.Looper.getMainLooper()).post(()->refresh(app));}
    else retryAfter.put(key,android.os.SystemClock.elapsedRealtime()+60000);
    finish();
   }
   @Override public void onLoadFailed(android.graphics.drawable.Drawable error){
    retryAfter.put(key,android.os.SystemClock.elapsedRealtime()+60000);finish();
    new android.os.Handler(android.os.Looper.getMainLooper()).post(()->refresh(app));
   }
   @Override public void onLoadCleared(android.graphics.drawable.Drawable placeholder){loading.remove(key,this);}
   private void finish(){
    loading.remove(key,this);
    new android.os.Handler(android.os.Looper.getMainLooper()).post(()->Glide.with(app).clear(this));
   }
  };
  loading.put(key,target);
  Glide.with(app).asBitmap().load(model).fitCenter().into(target);
  return images.get(key);
 }

 private static Bitmap withoutTransparentEdges(Bitmap source){
  Bitmap copy=source.copy(Bitmap.Config.ARGB_8888,false);
  if(copy==null||!copy.hasAlpha())return copy;
  int width=copy.getWidth(),height=copy.getHeight();
  int left=width,top=height,right=-1,bottom=-1;
  int[] row=new int[width];
  for(int y=0;y<height;y++){
   copy.getPixels(row,0,width,0,y,width,1);
   for(int x=0;x<width;x++){
    if((row[x]>>>24)==0)continue;
    left=Math.min(left,x);right=Math.max(right,x);
    top=Math.min(top,y);bottom=y;
   }
  }
  if(right<left)return null;
  return Bitmap.createBitmap(copy,left,top,right-left+1,bottom-top+1);
 }

 @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){
  for(int id:ids)update(context,manager,id);
 }
 @Override public void onAppWidgetOptionsChanged(Context context,AppWidgetManager manager,int id,android.os.Bundle options){
  update(context,manager,id);
 }
 @Override public void onRestored(Context context,int[] oldIds,int[] newIds){
  WidgetBackground.remap(context,oldIds,newIds);

  SharedPreferences store=prefs(context);
  SharedPreferences.Editor edit=store.edit();
  for(int id:oldIds)remove(edit,id);
  for(int i=0;i<Math.min(oldIds.length,newIds.length);i++){
   edit.putBoolean("border_"+newIds[i],store.getBoolean("border_"+oldIds[i],true));
   String layout=store.getString("layout_"+oldIds[i],null);
   if(layout!=null)edit.putString("layout_"+newIds[i],layout);
   for(int cell=0;cell<8;cell++){
    String station=store.getString(selectionKey(oldIds[i],cell),null);
    if(station!=null)edit.putString(selectionKey(newIds[i],cell),station);
   }
  }
  edit.apply();
  onUpdate(context,AppWidgetManager.getInstance(context),newIds);
 }
 @Override public void onDeleted(Context context,int[] ids){WidgetBackground.remove(context,ids);
  SharedPreferences.Editor edit=prefs(context).edit();
  for(int id:ids)remove(edit,id);
  edit.apply();
 }
 private static void remove(SharedPreferences.Editor edit,int id){
  edit.remove("layout_"+id).remove("border_"+id);
  for(int i=0;i<8;i++)edit.remove(selectionKey(id,i));
 }
}
