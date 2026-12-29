package dk.stream.android;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.widget.RemoteViews;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import java.util.*;

/** A 4 by 2 widget with a private selection of favorite radio stations. */
@androidx.media3.common.util.UnstableApi
public final class RadioQueueWidgetProvider extends AppWidgetProvider {
 private static final android.util.LruCache<String,Bitmap> images=new android.util.LruCache<String,Bitmap>(2*1024*1024){protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}};
 private static final Map<Integer,CustomTarget<Bitmap>> requests=new HashMap<>();
 private static final Map<Integer,String> requestKeys=new HashMap<>();
 private static final Map<String,Long> retryAfter=new HashMap<>();
 private record WidgetState(String station,String programme,boolean playing,boolean canNavigate){}
 private static final Map<Integer,WidgetState> rendered=new HashMap<>();
 static boolean owns(Context context,int id){AppWidgetProviderInfo info=AppWidgetManager.getInstance(context).getAppWidgetInfo(id);return info!=null&&new ComponentName(context,RadioQueueWidgetProvider.class).equals(info.provider);}
 private static String imageKey(RadioStation station){return station.id+"|"+station.name+"|"+station.alias+"|"+station.logo;}
 static void refresh(Context context){AppWidgetManager manager=AppWidgetManager.getInstance(context);for(int id:manager.getAppWidgetIds(new ComponentName(context,RadioQueueWidgetProvider.class)))try{update(context,manager,id,false);}catch(RuntimeException ignored){}}
 static void safeUpdate(Context context,AppWidgetManager manager,int id){try{update(context,manager,id);}catch(RuntimeException ignored){}}
 static void update(Context context,AppWidgetManager manager,int id){update(context,manager,id,true);}
 private static void update(Context context,AppWidgetManager manager,int id,boolean force){
  RadioStation station=null;List<RadioStation> stations=Collections.emptyList();try{stations=RadioQueueWidgetPreferences.stations(context,new LibraryStore(context).load(),id);station=RadioQueueWidgetPreferences.current(context,stations,id);}catch(Exception ignored){}
  Bitmap image=station==null?null:images.get(imageKey(station));
  boolean playing=station!=null&&RadioPlaybackService.widgetPlaying(context,station.id);
  String title=playing?RadioWidgetProgramme.currentTitle(context,station):"";
  var state=new WidgetState(station==null?"":imageKey(station),title,playing,stations.size()>1);
  WidgetState previous=rendered.get(id);
  if(force||!state.equals(previous)){
   if(!force&&previous!=null&&state.station.equals(previous.station)&&state.canNavigate==previous.canNavigate){
    RemoteViews patch=new RemoteViews(context.getPackageName(),R.layout.radio_widget_queue);
    if(!state.programme.equals(previous.programme)){
     var options=manager.getAppWidgetOptions(id);
     float scale=android.os.Build.VERSION.SDK_INT<31?1f:cardScale(
      options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT));
     RadioWidgetProgramme.bind(context,patch,id,title,true,scale);
    }
    if(state.playing!=previous.playing)bindPlayButton(context,patch,playing);
    manager.partiallyUpdateAppWidget(id,patch);
   }else manager.updateAppWidget(id,views(context,id,station,image,stations.size(),title,playing));
   rendered.put(id,state);
  }
  if(station==null){clearRequest(context,id);return;}String key=imageKey(station);if(requests.containsKey(id)&&!key.equals(requestKeys.get(id)))clearRequest(context,id);if(image!=null||requests.containsKey(id))return;
  Long retry=retryAfter.get(key);if(retry!=null&&android.os.SystemClock.elapsedRealtime()<retry)return;
  Object model=PlaybackArtwork.radioModel(context,station);if(model==null)return;
  final String stationId=station.id;Context app=context.getApplicationContext();
  int pixels=Math.min(384,Math.round(96*context.getResources().getDisplayMetrics().density));
  CustomTarget<Bitmap> target=new CustomTarget<Bitmap>(pixels,pixels){
   public void onResourceReady(Bitmap resource,Transition<? super Bitmap> transition){
    Bitmap copy=resource.copy(Bitmap.Config.ARGB_8888,false);if(copy!=null)images.put(key,copy);retryAfter.remove(key);
    if(copy!=null&&requests.get(id)==this&&owns(app,id)&&stationId.equals(currentId(app,id))){RemoteViews patch=new RemoteViews(app.getPackageName(),R.layout.radio_widget_queue);patch.setImageViewBitmap(R.id.widget_logo,copy);try{AppWidgetManager.getInstance(app).partiallyUpdateAppWidget(id,patch);}catch(RuntimeException ignored){}}
    finishRequest();
   }
   public void onLoadFailed(android.graphics.drawable.Drawable error){
    if(requests.get(id)==this){
     retryAfter.put(key,android.os.SystemClock.elapsedRealtime()+60000);
     new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
      if(owns(app,id))safeUpdate(app,AppWidgetManager.getInstance(app),id);
     });
    }
    finishRequest();
   }
   public void onLoadCleared(android.graphics.drawable.Drawable placeholder){if(requests.get(id)==this){requests.remove(id);requestKeys.remove(id);}}
   private void finishRequest(){if(requests.get(id)==this){requests.remove(id);requestKeys.remove(id);}new android.os.Handler(android.os.Looper.getMainLooper()).post(()->Glide.with(app).clear(this));}
  };
  requests.put(id,target);requestKeys.put(id,key);Glide.with(app).asBitmap().load(model).fitCenter().into(target);
 }
 private static void clearRequest(Context context,int id){CustomTarget<Bitmap> target=requests.remove(id);requestKeys.remove(id);if(target!=null)Glide.with(context.getApplicationContext()).clear(target);}
 private static String currentId(Context context,int id){try{List<RadioStation> stations=RadioQueueWidgetPreferences.stations(context,new LibraryStore(context).load(),id);RadioStation current=RadioQueueWidgetPreferences.current(context,stations,id);return current==null?"":current.id;}catch(Exception ignored){return "";}}
 private static PendingIntent command(Context context,int widget,String action){Intent intent=RadioPlaybackService.internalIntent(context,action).setData(Uri.parse("stream://radio-queue/"+widget+"/"+action)).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widget);return android.os.Build.VERSION.SDK_INT>=26?PendingIntent.getForegroundService(context,widget,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE):PendingIntent.getService(context,widget,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static RemoteViews views(Context context,int id,RadioStation station,Bitmap image,int count){
  boolean playing=station!=null&&RadioPlaybackService.widgetPlaying(context,station.id);
  return views(context,id,station,image,count,playing?RadioWidgetProgramme.currentTitle(context,station):"",playing);
 }
 private static RemoteViews views(Context context,int id,RadioStation station,Bitmap image,int count,String title,boolean playing){
  PendingIntent toggle,previous=null,next=null;if(station==null){Intent configure=new Intent(context,RadioQueueWidgetConfigureActivity.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).setData(Uri.parse("stream://radio-queue/config/"+id));toggle=PendingIntent.getActivity(context,id,configure,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}else{toggle=command(context,id,RadioPlaybackService.QUEUE_WIDGET_TOGGLE);if(count>1){previous=command(context,id,RadioPlaybackService.QUEUE_WIDGET_PREVIOUS);next=command(context,id,RadioPlaybackService.QUEUE_WIDGET_NEXT);}}
  return card(context,id,station,image,count,title,playing,false,RadioQueueWidgetPreferences.showBorder(context,id),toggle,previous,next);
 }

 static RemoteViews embedded(Context context,int id,RadioStation station,Bitmap image,int count,boolean border,
   PendingIntent toggle,PendingIntent previous,PendingIntent next){
  boolean playing=station!=null&&RadioPlaybackService.widgetPlaying(context,station.id);
  String title=playing?RadioWidgetProgramme.currentTitle(context,station):"";
  return card(context,id,station,image,count,title,playing,true,border,toggle,previous,next);
 }

 private static RemoteViews card(Context context,int id,RadioStation station,Bitmap image,int count,String title,
   boolean playing,boolean embedded,boolean border,PendingIntent toggle,PendingIntent previous,PendingIntent next){
  RemoteViews views=new RemoteViews(context.getPackageName(),R.layout.radio_widget_queue);
  WidgetStationLogo.bind(context,views,station,image,station!=null&&
   (embedded?StreamWidgetProvider.logoFailed(station,true):retryAfter.getOrDefault(imageKey(station),0L)>android.os.SystemClock.elapsedRealtime()));
  views.setContentDescription(R.id.widget_logo,station==null
   ?context.getString(R.string.radio_widget_queue_choose):station.displayName());
  bindPlayButton(context,views,playing);
  views.setInt(R.id.widget_root,"setBackgroundResource",WidgetBackground.card(context,id,border));
  views.setTextViewText(R.id.widget_station_name,station==null
   ?context.getString(R.string.radio_widget_queue_choose):station.displayName());
  float scale=applyCardSize(context,views,id,embedded);
  RadioWidgetProgramme.bind(context,views,id,title,true,scale);
  views.setOnClickPendingIntent(R.id.widget_root,toggle);views.setOnClickPendingIntent(R.id.widget_logo,toggle);views.setOnClickPendingIntent(R.id.widget_play,toggle);views.setOnClickPendingIntent(R.id.widget_play_area,toggle);views.setOnClickPendingIntent(R.id.widget_previous,previous);views.setOnClickPendingIntent(R.id.widget_previous_area,previous);views.setOnClickPendingIntent(R.id.widget_next,next);views.setOnClickPendingIntent(R.id.widget_next_area,next);views.setBoolean(R.id.widget_previous_area,"setEnabled",count>1);views.setBoolean(R.id.widget_next_area,"setEnabled",count>1);views.setInt(R.id.widget_previous,"setImageAlpha",count>1?255:90);views.setInt(R.id.widget_next,"setImageAlpha",count>1?255:90);return views;
 }
 private static void bindPlayButton(Context context,RemoteViews views,boolean playing){
  views.setImageViewResource(R.id.widget_play,playing?R.drawable.ic_primary_pause:R.drawable.ic_primary_play);
  views.setContentDescription(R.id.widget_play,context.getString(playing?R.string.pause_action:R.string.play_action));
 }
 private static float applyCardSize(Context context,RemoteViews views,int id,boolean embedded){
  if(android.os.Build.VERSION.SDK_INT<31)return 1f;
  var options=AppWidgetManager.getInstance(context).getAppWidgetOptions(id);
  int height=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT);
  float scale=cardScale(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),embedded?Math.round(height*2f/3):height);
  int dp=android.util.TypedValue.COMPLEX_UNIT_DIP;
  views.setViewLayoutHeight(R.id.widget_radio_info,64*scale,dp);
  views.setViewLayoutWidth(R.id.widget_logo,57.6f*scale,dp);
  views.setViewLayoutHeight(R.id.widget_logo,57.6f*scale,dp);
  views.setViewLayoutHeight(R.id.widget_radio_controls,56*scale,dp);
  views.setViewLayoutWidth(R.id.widget_play_area,56*scale,dp);
  views.setViewLayoutWidth(R.id.widget_play,50.4f*scale,dp);
  views.setViewLayoutHeight(R.id.widget_play,50.4f*scale,dp);
  views.setTextViewTextSize(R.id.widget_station_name,android.util.TypedValue.COMPLEX_UNIT_SP,17*scale);
  float density=context.getResources().getDisplayMetrics().density;
  for(int target:new int[]{R.id.widget_previous,R.id.widget_play,R.id.widget_next}){
   int padding=Math.round((target==R.id.widget_play?12.6f:9.1f)*scale*density);
   views.setViewPadding(target,padding,padding,padding,padding);
  }
  return scale;
 }

 static float cardScale(int width,int height){
  if(width<=0||height<=0)return 1f;
  return Math.max(1f,Math.min(1.5f,Math.min((height-18)/120f,width/250f+0.25f)));
 }

 @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){for(int id:ids)safeUpdate(context,manager,id);}
 @Override public void onAppWidgetOptionsChanged(Context context,AppWidgetManager manager,int id,android.os.Bundle options){safeUpdate(context,manager,id);}
 @Override public void onRestored(Context context,int[] oldIds,int[] newIds){
  WidgetBackground.remap(context,oldIds,newIds);
  android.content.SharedPreferences prefs=context.getSharedPreferences("radio_widgets",0);android.content.SharedPreferences.Editor edit=prefs.edit();for(int old:oldIds)edit.remove("queue_"+old).remove("station_"+old).remove("border_"+old);for(int i=0;i<Math.min(oldIds.length,newIds.length);i++){String queue=prefs.getString("queue_"+oldIds[i],null),station=prefs.getString("station_"+oldIds[i],null);if(queue!=null)edit.putString("queue_"+newIds[i],queue);if(station!=null)edit.putString("station_"+newIds[i],station);if(prefs.contains("border_"+oldIds[i]))edit.putBoolean("border_"+newIds[i],prefs.getBoolean("border_"+oldIds[i],true));}edit.apply();onUpdate(context,AppWidgetManager.getInstance(context),newIds);}
 @Override public void onDeleted(Context context,int[] ids){WidgetBackground.remove(context,ids);for(int id:ids){clearRequest(context,id);rendered.remove(id);}android.content.SharedPreferences.Editor edit=context.getSharedPreferences("radio_widgets",0).edit();for(int id:ids)edit.remove("station_"+id).remove("queue_"+id).remove("border_"+id);edit.apply();}
}
