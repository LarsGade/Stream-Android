package dk.stream.android;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.widget.RemoteViews;

@androidx.media3.common.util.UnstableApi
public final class RadioWidgetProvider extends AppWidgetProvider {
 private static final android.os.Handler feedbackHandler=new android.os.Handler(android.os.Looper.getMainLooper());
 private static final java.util.Map<Integer,Feedback> feedback=new java.util.HashMap<>();
 private static final class Feedback {final boolean play;final long until;Feedback(boolean play) {this.play=play;until=android.os.SystemClock.elapsedRealtime()+650;}}
 static void showFeedback(Context context,int widgetId,boolean play) {
  if(widgetId==AppWidgetManager.INVALID_APPWIDGET_ID) return;
  boolean alreadyShowing=feedbackVisible(widgetId);Feedback state=new Feedback(play);feedback.put(widgetId,state);Context app=context.getApplicationContext();
  RemoteViews pulse=new RemoteViews(app.getPackageName(),R.layout.radio_widget);pulse.setImageViewResource(R.id.widget_play,play?R.drawable.ic_play:R.drawable.ic_pause);
  if(!alreadyShowing) pulse.setDisplayedChild(R.id.widget_feedback,1);
  partialUpdate(app,widgetId,pulse);
  feedbackHandler.postDelayed(()->{
   if(feedback.get(widgetId)!=state) return;
   RemoteViews hide=new RemoteViews(app.getPackageName(),R.layout.radio_widget);hide.setDisplayedChild(R.id.widget_feedback,0);partialUpdate(app,widgetId,hide);
   // Wait for fade-out before replacing the full layout or reloading logo bitmaps.
   feedbackHandler.postDelayed(()->{if(feedback.get(widgetId)==state) {feedback.remove(widgetId);safeUpdate(app,widgetId);}},180);
  },650);
 }
 private static void partialUpdate(Context context,int widgetId,RemoteViews views) {try {AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(widgetId,views);} catch(RuntimeException ignored) { }}
 // A removed or unavailable launcher widget must never interrupt audio playback.
 private static void safeUpdate(Context context,int widgetId) {try {update(context,AppWidgetManager.getInstance(context),widgetId);} catch(RuntimeException ignored) { }}
 static boolean feedbackVisible(int widgetId) {Feedback state=feedback.get(widgetId);return state!=null && android.os.SystemClock.elapsedRealtime()<state.until;}
 static String favoriteId(Context context,int widgetId) {return context.getSharedPreferences("radio_widgets",0).getString("station_"+widgetId,"");}
 static void bind(Context context,int widgetId,String id) {context.getSharedPreferences("radio_widgets",0).edit().putString("station_"+widgetId,id).apply();}
 static RadioStation playingStation(Context context,java.util.List<RadioStation> stations){
  RadioStation active=CastPlayback.radioStation(context);
  if(active==null)active=RadioPlaybackService.selectedStation();
  if(active==null||!RadioPlaybackService.widgetPlaying(context,active.id))return null;
  for(RadioStation station:stations){
   if(station.id.equals(active.id))return station;
  }
  return null;
 }

 public static void refresh(Context context) {
  AppWidgetManager manager=AppWidgetManager.getInstance(context);int[] ids=manager.getAppWidgetIds(new ComponentName(context,RadioWidgetProvider.class));
  for(int id:ids) safeUpdate(context,id);RadioWideWidgetProvider.refresh(context);RadioQueueWidgetProvider.refresh(context);StreamWidgetProvider.refresh(context);
 }
 static void update(Context context,AppWidgetManager manager,int widgetId) {
  if(feedback.containsKey(widgetId)) return; // Player events must not restart a running animation.
  RadioStation station=null;try {station=new LibraryStore(context).load().findRadio(favoriteId(context,widgetId));} catch(Exception ignored) { }
  manager.updateAppWidget(widgetId,views(context,widgetId,station));
 }
 static RemoteViews views(Context context,int widgetId,RadioStation station) {
  RemoteViews views=new RemoteViews(context.getPackageName(),R.layout.radio_widget);
  WidgetBackground.bind(context,widgetId,views,R.id.widget_root,false);
  views.setContentDescription(R.id.widget_logo,station==null?context.getString(R.string.radio_widget_choose):station.displayName());
  views.setImageViewResource(R.id.widget_logo,R.drawable.ic_channel);
  if(station!=null) {
   String local=LocalChannelLogos.load(context).find(PlaybackArtwork.logoName(context,station));
   if(local!=null) try(java.io.InputStream in=context.getAssets().open(local.substring("file:///android_asset/".length()))) {
    BitmapFactory.Options options=new BitmapFactory.Options();
    options.inSampleSize=2;
    android.graphics.Bitmap logo=BitmapFactory.decodeStream(in,null,options);
    if(logo!=null)views.setImageViewBitmap(R.id.widget_logo,logo);
   } catch(java.io.IOException ignored) { }
  }
  Intent configure=new Intent(context,RadioWidgetConfigureActivity.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widgetId).setData(Uri.parse("stream://radio-widget/config/"+widgetId));
  PendingIntent config=PendingIntent.getActivity(context,widgetId,configure,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  if(station!=null) {
   boolean playing=RadioPlaybackService.widgetPlaying(context,station.id);Feedback pulse=feedback.get(widgetId);boolean show=feedbackVisible(widgetId);views.setDisplayedChild(R.id.widget_feedback,show||playing?1:0);views.setImageViewResource(R.id.widget_play,(show?!pulse.play:playing)?R.drawable.ic_pause:R.drawable.ic_play);views.setContentDescription(R.id.widget_play,context.getString(playing?R.string.pause_action:R.string.radio_start));
   Intent toggle=RadioPlaybackService.internalIntent(context,RadioPlaybackService.WIDGET_TOGGLE).setData(Uri.parse("stream://radio-widget/play/"+widgetId)).putExtra("favoriteId",station.id).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widgetId);
   PendingIntent action=android.os.Build.VERSION.SDK_INT>=26?PendingIntent.getForegroundService(context,widgetId,toggle,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE):PendingIntent.getService(context,widgetId,toggle,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
   views.setOnClickPendingIntent(R.id.widget_root,action);views.setOnClickPendingIntent(R.id.widget_logo,action);views.setOnClickPendingIntent(R.id.widget_play,action);
  } else {views.setDisplayedChild(R.id.widget_feedback,0);views.setImageViewResource(R.id.widget_play,R.drawable.ic_play);views.setContentDescription(R.id.widget_play,context.getString(R.string.radio_widget_choose));views.setOnClickPendingIntent(R.id.widget_root,config);views.setOnClickPendingIntent(R.id.widget_logo,config);views.setOnClickPendingIntent(R.id.widget_play,config);}
  return views;
 }
 @Override public void onReceive(Context context,Intent intent) {
  super.onReceive(context,intent);
  if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))refresh(context);
 }
 @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids) {for(int id:ids) update(context,manager,id);}
 @Override public void onDeleted(Context context,int[] ids) {WidgetBackground.remove(context,ids);android.content.SharedPreferences.Editor edit=context.getSharedPreferences("radio_widgets",0).edit();for(int id:ids) {edit.remove("station_"+id);feedback.remove(id);}edit.apply();}
 @Override public void onRestored(Context context,int[] oldIds,int[] newIds){
  restoreStations(context,oldIds,newIds);
 }
 static void restoreStations(Context context,int[] oldIds,int[] newIds){
  WidgetBackground.remap(context,oldIds,newIds);
  var prefs=context.getSharedPreferences("radio_widgets",0);
  var edit=prefs.edit();
  for(int id:oldIds)edit.remove("station_"+id);
  for(int i=0;i<Math.min(oldIds.length,newIds.length);i++){
   String station=prefs.getString("station_"+oldIds[i],null);
   if(station!=null)edit.putString("station_"+newIds[i],station);
  }
  edit.apply();
 }
}
