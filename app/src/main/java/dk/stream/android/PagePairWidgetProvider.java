package dk.stream.android;

import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

@androidx.media3.common.util.UnstableApi
public final class PagePairWidgetProvider extends AppWidgetProvider {
 static final String TOP="page_top_", BOTTOM="page_bottom_";
 private static SharedPreferences prefs(Context context){
  return context.getSharedPreferences("page_widgets",0);
 }
 static String page(Context context,int id,String slot){
  return prefs(context).getString(slot+id,"");
 }
 static boolean save(Context context,int id,String top,String bottom){
  if(!PageShortcut.valid(top)||!PageShortcut.valid(bottom))return false;
  return prefs(context).edit().putString(TOP+id,top).putString(BOTTOM+id,bottom).commit();
 }
 static RemoteViews views(Context context,int id){
  RemoteViews pair=new RemoteViews(context.getPackageName(),R.layout.page_pair_widget);
  WidgetBackground.bind(context,id,pair,R.id.page_pair_root,true);
  pair.removeAllViews(R.id.page_pair_top);
  pair.removeAllViews(R.id.page_pair_bottom);
  pair.addView(R.id.page_pair_top,PageWidgetProvider.row(context,id,page(context,id,TOP),true,"/top"));
  pair.addView(R.id.page_pair_bottom,PageWidgetProvider.row(context,id,page(context,id,BOTTOM),true,"/bottom"));
  return pair;
 }
 static void refresh(Context context){
  AppWidgetManager manager=AppWidgetManager.getInstance(context);
  for(int id:manager.getAppWidgetIds(new ComponentName(context,PagePairWidgetProvider.class)))
   manager.updateAppWidget(id,views(context,id));
 }
 @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){
  for(int id:ids)manager.updateAppWidget(id,views(context,id));
 }
 @Override public void onDeleted(Context context,int[] ids){
  WidgetBackground.remove(context,ids);
  var edit=prefs(context).edit();
  for(int id:ids)edit.remove(TOP+id).remove(BOTTOM+id);
  edit.apply();
 }
 @Override public void onRestored(Context context,int[] oldIds,int[] newIds){
  WidgetBackground.remap(context,oldIds,newIds);
  var edit=prefs(context).edit();
  for(int id:oldIds)edit.remove(TOP+id).remove(BOTTOM+id);
  for(int i=0;i<Math.min(oldIds.length,newIds.length);i++){
   for(String slot:new String[]{TOP,BOTTOM}){
    String value=page(context,oldIds[i],slot);
    if(PageShortcut.valid(value))edit.putString(slot+newIds[i],value);
   }
  }
  edit.apply();
 }
}
