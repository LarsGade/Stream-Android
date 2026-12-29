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

/** A separate 2 by 1 widget. Its persistent transport button starts or fully stops playback. */
@androidx.media3.common.util.UnstableApi
public final class RadioWideWidgetProvider extends AppWidgetProvider {
 private static final android.util.LruCache<String,Bitmap> images=new android.util.LruCache<String,Bitmap>(2*1024*1024){protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}};
 private static final Map<Integer,CustomTarget<Bitmap>> requests=new HashMap<>();
 private static final Map<Integer,String> requestKeys=new HashMap<>();
 private static final Map<String,Long> retryAfter=new HashMap<>();
 static boolean owns(Context context,int id){AppWidgetProviderInfo info=AppWidgetManager.getInstance(context).getAppWidgetInfo(id);return info!=null&&new ComponentName(context,RadioWideWidgetProvider.class).equals(info.provider);}
 private static String imageKey(RadioStation station){return station.id+"|"+station.name+"|"+station.logo;}
 static void refresh(Context context){AppWidgetManager manager=AppWidgetManager.getInstance(context);for(int id:manager.getAppWidgetIds(new ComponentName(context,RadioWideWidgetProvider.class)))safeUpdate(context,manager,id);}
 static void safeUpdate(Context context,AppWidgetManager manager,int id){try{update(context,manager,id);}catch(RuntimeException ignored){}}
 static void update(Context context,AppWidgetManager manager,int id){
  RadioStation station=null;try{station=new LibraryStore(context).load().findRadio(RadioWidgetProvider.favoriteId(context,id));}catch(Exception ignored){}
  Bitmap image=station==null?null:images.get(imageKey(station));manager.updateAppWidget(id,views(context,id,station,image));
  if(station==null){clearRequest(context,id);return;}String key=imageKey(station);if(requests.containsKey(id)&&!key.equals(requestKeys.get(id)))clearRequest(context,id);if(image!=null||requests.containsKey(id))return;
  Long retry=retryAfter.get(key);if(retry!=null&&android.os.SystemClock.elapsedRealtime()<retry)return;
  Object model=PlaybackArtwork.radioModel(context,station);if(model==null)return;
  final String stationId=station.id;Context app=context.getApplicationContext();
  int pixels=Math.min(384,context.getResources().getDimensionPixelSize(R.dimen.widget_tile_logo_size));
  CustomTarget<Bitmap> target=new CustomTarget<Bitmap>(pixels,pixels){
   public void onResourceReady(Bitmap resource,Transition<? super Bitmap> transition){
    Bitmap copy=resource.copy(Bitmap.Config.ARGB_8888,false);if(copy!=null)images.put(key,copy);retryAfter.remove(key);
    if(copy!=null&&requests.get(id)==this&&owns(app,id)&&stationId.equals(RadioWidgetProvider.favoriteId(app,id))){RemoteViews patch=new RemoteViews(app.getPackageName(),R.layout.radio_widget_wide);patch.setImageViewBitmap(R.id.widget_logo,copy);try{AppWidgetManager.getInstance(app).partiallyUpdateAppWidget(id,patch);}catch(RuntimeException ignored){}}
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
 static RemoteViews views(Context context,int id,RadioStation station,Bitmap image){
  RemoteViews views=new RemoteViews(context.getPackageName(),R.layout.radio_widget_wide);
  WidgetBackground.bind(context,id,views,R.id.widget_root,true);
  WidgetStationLogo.bind(context,views,station,image,station!=null&&
   retryAfter.getOrDefault(imageKey(station),0L)>android.os.SystemClock.elapsedRealtime());
  boolean playing=station!=null&&RadioPlaybackService.widgetPlaying(context,station.id);views.setImageViewResource(R.id.widget_play,playing?R.drawable.ic_widget_pause:R.drawable.ic_widget_play);
  views.setContentDescription(R.id.widget_logo,station==null?context.getString(R.string.radio_favorites_empty):station.displayName());views.setContentDescription(R.id.widget_play,context.getString(playing?R.string.pause_action:R.string.play_action));
  PendingIntent action=null;
  if(station!=null){Intent toggle=RadioPlaybackService.internalIntent(context,RadioPlaybackService.WIDE_WIDGET_TOGGLE).setData(Uri.parse("stream://radio-wide/play/"+id)).putExtra("favoriteId",station.id).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);action=android.os.Build.VERSION.SDK_INT>=26?PendingIntent.getForegroundService(context,id,toggle,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE):PendingIntent.getService(context,id,toggle,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
  views.setOnClickPendingIntent(R.id.widget_root,action);views.setOnClickPendingIntent(R.id.widget_logo,action);views.setOnClickPendingIntent(R.id.widget_play,action);views.setBoolean(R.id.widget_play,"setEnabled",station!=null);
  return views;
 }
 @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){for(int id:ids)safeUpdate(context,manager,id);}
 @Override public void onDeleted(Context context,int[] ids){WidgetBackground.remove(context,ids);for(int id:ids)clearRequest(context,id);android.content.SharedPreferences.Editor edit=context.getSharedPreferences("radio_widgets",0).edit();for(int id:ids)edit.remove("station_"+id);edit.apply();}
 @Override public void onRestored(Context context,int[] oldIds,int[] newIds){
  RadioWidgetProvider.restoreStations(context,oldIds,newIds);
 }
}
