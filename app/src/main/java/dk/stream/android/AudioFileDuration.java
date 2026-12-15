package dk.stream.android;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.util.LruCache;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/** Reads file durations once for list rows without starting playback. */
final class AudioFileDuration {
 private static final Handler MAIN=new Handler(Looper.getMainLooper());
 private static final java.util.concurrent.ExecutorService WORKER=Executors.newFixedThreadPool(2);
 private static final LruCache<String,Long> DURATIONS=new LruCache<>(1024);
 private static final Map<String,List<WeakReference<TextView>>> PENDING=new HashMap<>();

 static boolean applies(LocalMedia file){return file!=null&&!file.folder&&file.audio();}

 static void addTitle(LinearLayout row,TextView title,LocalMedia file){
  if(!applies(file)){
   row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
   return;
  }
  var labels=new LinearLayout(row.getContext());
  labels.setOrientation(LinearLayout.VERTICAL);
  title.setMaxLines(1);
  labels.setPadding(title.getPaddingLeft(),0,title.getPaddingRight(),0);
  title.setPadding(0,0,0,0);
  labels.addView(title,new LinearLayout.LayoutParams(-1,-2));
  addDuration(labels,file);
  row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
 }

 static void addDuration(LinearLayout labels,LocalMedia file){
  if(!applies(file))return;
  var detail=new TextView(labels.getContext());
  detail.setTextColor(0xFFAAAAAA);
  detail.setTextSize(13);
  detail.setSingleLine();
  show(detail,"",0);
  labels.addView(detail,new LinearLayout.LayoutParams(-1,-2));
  bind(detail,"",file);
 }

 static void bind(TextView view,String description,LocalMedia file){
  long known=file.durationMs;
  if(known<=0&&SaavnMusic.is(file.uri)){
   SaavnSong song=SaavnMusic.peek(SaavnMusic.id(file.uri));
   if(song!=null)known=song.duration*1000;
  }
  if(known<=0)known=PlaybackHistory.get(view.getContext(),file.uri).duration;
  Long saved=DURATIONS.get(file.uri);
  show(view,description,known>0?known:saved==null?0:saved);
  if(known>0||saved!=null)return;
  String key=file.uri;
  // A fresh row owns its label. Keep only a weak reference while metadata is loading.
  view.setTag(description);
  List<WeakReference<TextView>> waiting=PENDING.get(key);
  if(waiting!=null){
   waiting.add(new WeakReference<>(view));
   return;
  }
  var rows=new ArrayList<WeakReference<TextView>>();
  rows.add(new WeakReference<>(view));
  PENDING.put(key,rows);
  Context context=view.getContext().getApplicationContext();
  WORKER.execute(()->{
   long duration=PodcastDuration.read(context,file);
   MAIN.post(()->{
    DURATIONS.put(key,duration);
    for(var reference:PENDING.remove(key)){
     TextView label=reference.get();
     if(label!=null)show(label,(String)label.getTag(),duration);
    }
   });
  });
 }

 private static void show(TextView view,String description,long millis){
  String duration=millis>0?DateUtils.formatElapsedTime(millis/1000):"";
  if(duration.startsWith("0"))duration=duration.substring(1);
  String text=duration.isEmpty()?description:description.isEmpty()?duration:description+" · "+duration;
  view.setText(text);
  view.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
 }

 private AudioFileDuration(){}
}
