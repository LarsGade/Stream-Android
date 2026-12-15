package dk.stream.android;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextPaint;
import android.view.View;
import android.widget.RemoteViews;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;

final class RadioWidgetProgramme {
 private static final Handler main=new Handler(Looper.getMainLooper());
 private static Runnable refresh;
 private static long refreshAt;

 static void bind(Context context,RemoteViews widget,int id,RadioStation station){
  bind(context,widget,id,station,false,1f);
 }

 static String currentTitle(Context context,RadioStation station){
  if(station==null)return "";
  String title=RadioPlaybackService.displayProgramme(station);
  RadioStation casting=CastPlayback.radioStation(context);
  if(title.isEmpty()&&casting!=null&&station.id.equals(casting.id)&&!DrRadioGuide.programmeExpired(station))
   title=CastPlayback.radioProgramme(context);
  if(DrRadioGuide.isDr(station))schedule(context.getApplicationContext(),DrRadioGuide.widgetRefreshDelay());
  else if(RadioProgramme.metadataEndpoint(station)!=null)
   schedule(context.getApplicationContext(),IcyRadioGuide.refreshDelay(station));
  return title;
 }

 static void bind(Context context,RemoteViews widget,int id,RadioStation station,boolean fullCard,float scale){
  bind(context,widget,id,currentTitle(context,station),fullCard,scale);
 }

 static void bind(Context context,RemoteViews widget,int id,String title,boolean fullCard,float scale){
  widget.removeAllViews(R.id.widget_programme);
  widget.setViewVisibility(R.id.widget_programme,title.isEmpty()?View.GONE:View.VISIBLE);
  if(title.isEmpty())return;
  widget.setContentDescription(R.id.widget_programme,title);

  int width=AppWidgetManager.getInstance(context).getAppWidgetOptions(id)
   .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,250);
  if(width<=0)width=250;
  var metrics=context.getResources().getDisplayMetrics();
  TextPaint paint=new TextPaint();
  float textSize=fullCard?13*scale:12;
  paint.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,textSize,metrics));
  float availableWidth=Math.max(1,width-(fullCard?36+57.6f*scale:24))*metrics.density;
  if(paint.measureText(title)<=availableWidth){
   widget.addView(R.id.widget_programme,line(context,title,fullCard,textSize));
  }else if(android.os.Build.VERSION.SDK_INT>=31){
   RemoteViews scrolling=new RemoteViews(context.getPackageName(),R.layout.widget_programme_scroll);
   String repeated=repeatTitle(title);
   int textWidth=(int)Math.ceil(paint.measureText(repeated));
   RemoteViews line=line(context,repeated,fullCard,textSize);
   line.setViewLayoutWidth(R.id.widget_programme_text,textWidth,android.util.TypedValue.COMPLEX_UNIT_PX);
   scrolling.addView(R.id.widget_programme_scroll,line);
   scrolling.setDisplayedChild(R.id.widget_programme_scroll,0);
   widget.addView(R.id.widget_programme,scrolling);
  }else{
   RemoteViews scrolling=new RemoteViews(context.getPackageName(),R.layout.widget_programme_scroll_legacy);
   for(String frame:frames(title,paint,availableWidth))
    scrolling.addView(R.id.widget_programme_scroll,line(context,frame,fullCard,textSize));
   widget.addView(R.id.widget_programme,scrolling);
  }
 }

 private static RemoteViews line(Context context,String title,boolean fullCard,float textSize){
  RemoteViews line=new RemoteViews(context.getPackageName(),fullCard?R.layout.widget_card_programme_line:R.layout.widget_programme_line);
  line.setTextViewText(R.id.widget_programme_text,title);
  line.setTextViewTextSize(R.id.widget_programme_text,android.util.TypedValue.COMPLEX_UNIT_SP,textSize);
  return line;
 }

 static String repeatTitle(String title){
  String segment=title+"     ";
  return segment+segment;
 }

 private static void schedule(Context context,long delay){
  long next=android.os.SystemClock.uptimeMillis()+delay;
  if(refresh!=null&&refreshAt<=next)return;
  if(refresh!=null)main.removeCallbacks(refresh);
  refreshAt=next;
  refresh=()->{
   refresh=null;
   RadioQueueWidgetProvider.refresh(context);
   StreamWidgetProvider.refresh(context);
  };
  main.postAtTime(refresh,next);
 }

 static List<String> frames(String title,TextPaint paint,float width){
  if(paint.measureText(title)<=width)return List.of(title);
  List<String> frames=new ArrayList<>();
  BreakIterator characters=BreakIterator.getCharacterInstance();
  characters.setText(title);
  for(int start=characters.first();start!=BreakIterator.DONE&&start<title.length();){
   int length=paint.breakText(title,start,title.length(),true,width,null);
   int limit=start+length;
   int end=characters.isBoundary(limit)?limit:characters.preceding(limit);
   if(end<=start)end=characters.following(start);
   if(end==BreakIterator.DONE)break;
   frames.add(title.substring(start,end));
   if(end==title.length())break;
   start=characters.following(start);
  }
  return frames;
 }

 private RadioWidgetProgramme(){}
}
