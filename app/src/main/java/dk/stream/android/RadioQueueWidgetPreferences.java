package dk.stream.android;
import android.content.Context;
import java.util.*;
@androidx.media3.common.util.UnstableApi
final class RadioQueueWidgetPreferences {
 static List<String> ids(Context context,int widget){try{return RadioWidgetQueue.read(context.getSharedPreferences("radio_widgets",0).getString("queue_"+widget,"[]"));}catch(Exception invalid){return Collections.emptyList();}}
 static List<RadioStation> stations(Context context,Library library,int widget){return RadioWidgetQueue.available(library.radioFavorites,ids(context,widget));}
 static RadioStation current(Context context,List<RadioStation> stations,int widget){
  String selected=RadioWidgetProvider.favoriteId(context,widget);
  RadioStation playing=RadioWidgetProvider.playingStation(context,stations);
  if(playing==null)return RadioWidgetQueue.current(stations,selected);
  if(!playing.id.equals(selected))RadioWidgetProvider.bind(context,widget,playing.id);
  return playing;
 }
 static boolean showBorder(Context context,int widget){
  return context.getSharedPreferences("radio_widgets",0).getBoolean("border_"+widget,true);
 }
 static void bind(Context context,int widget,List<String> ids)throws Exception{bind(context,widget,ids,showBorder(context,widget));}
 static void bind(Context context,int widget,List<String> ids,boolean border)throws Exception{String previous=RadioWidgetProvider.favoriteId(context,widget);context.getSharedPreferences("radio_widgets",0).edit().putBoolean("border_"+widget,border).putString("queue_"+widget,RadioWidgetQueue.json(ids)).putString("station_"+widget,ids.contains(previous)?previous:ids.get(0)).apply();}
 private RadioQueueWidgetPreferences(){}
}
