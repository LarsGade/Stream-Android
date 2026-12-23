package dk.stream.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.CheckBox;
import android.widget.RemoteViews;

final class WidgetBackground {
 private static SharedPreferences prefs(Context context){
  // Android assigns widget IDs across all providers.
  return context.getSharedPreferences("radio_widgets",0);
 }
 static boolean shown(Context context,int id,boolean fallback){
  return prefs(context).getBoolean("background_"+id,fallback);
 }
 static CheckBox option(Context context,int id,Bundle state,boolean fallback){
  CheckBox box=new CheckBox(context);
  box.setText(R.string.widget_background);
  boolean saved=shown(context,id,fallback);
  box.setChecked(state==null?saved:state.getBoolean("background",saved));
  return box;
 }
 static void save(Context context,int id,boolean visible){
  prefs(context).edit().putBoolean("background_"+id,visible).apply();
 }
 static void bind(Context context,int id,RemoteViews views,int root,boolean fallback){
  views.setInt(root,"setBackgroundResource",shown(context,id,fallback)
   ?R.drawable.radio_widget_wide_background:android.R.color.transparent);
 }
 static int card(Context context,int id,boolean border){
  if(shown(context,id,true))return border?R.drawable.radio_queue_bordered_background:R.drawable.radio_queue_background;
  return border?R.drawable.widget_border_only:android.R.color.transparent;
 }
 static void remove(Context context,int[] ids){
  remap(context,ids,new int[0]);
 }
 static void remap(Context context,int[] oldIds,int[] newIds){
  SharedPreferences prefs=prefs(context);
  SharedPreferences.Editor edit=prefs.edit();
  for(int id:oldIds)edit.remove("background_"+id);
  for(int i=0;i<Math.min(oldIds.length,newIds.length);i++){
   String key="background_"+oldIds[i];
   if(prefs.contains(key))edit.putBoolean("background_"+newIds[i],prefs.getBoolean(key,true));
  }
  edit.apply();
 }
}
