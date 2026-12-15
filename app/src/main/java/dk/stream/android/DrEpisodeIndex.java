package dk.stream.android;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.OkHttpClient;

/** Loads episode titles once per open Podcast page and publishes batches as they arrive. */
final class DrEpisodeIndex {
 interface Listener {void changed(boolean running,boolean incomplete);}
 private static final int WORKERS=3;
 private final Handler main=new Handler(Looper.getMainLooper());
 private final ExecutorService worker=Executors.newFixedThreadPool(WORKERS);
 private final OkHttpClient http=DrLydCatalog.client();
 private final DrLydCatalog catalog;
 private final Listener listener;
 private final Map<String,List<LocalMedia>> indexed=new LinkedHashMap<>();
 private final Runnable publish=()->publish();
 private volatile boolean closed;
 private boolean queued,incomplete;
 private int remaining;

 DrEpisodeIndex(String address,Listener listener){
  catalog=new DrLydCatalog(http,address);
  this.listener=listener;
 }

 void start(List<DrLydCatalog.Series> series,String query){
  if(closed||remaining!=0)return;
  List<DrLydCatalog.Series> pending=new ArrayList<>();
  for(DrLydCatalog.Series entry:series)if(!indexed.containsKey(entry.id))pending.add(entry);
  String preferred=SearchQuery.term(query.trim()).toLowerCase(Locale.ROOT);
  java.util.Collections.sort(pending,(a,b)->Boolean.compare(
   b.title.toLowerCase(Locale.ROOT).contains(preferred),a.title.toLowerCase(Locale.ROOT).contains(preferred)));
  incomplete=false;
  remaining=pending.size();
  if(remaining==0){publish();return;}
  AtomicInteger next=new AtomicInteger();
  for(int thread=0;thread<Math.min(WORKERS,pending.size());thread++){
   worker.execute(()->{
    for(int i=next.getAndIncrement();i<pending.size()&&!closed;i=next.getAndIncrement()){
     DrLydCatalog.Series entry=pending.get(i);
     List<LocalMedia> episodes=null;
     try{episodes=catalog.episodes(entry);}catch(Exception unavailable){}
     List<LocalMedia> result=episodes;
     main.post(()->accept(entry.id,result));
    }
   });
  }
 }

 private void accept(String id,List<LocalMedia> episodes){
  if(closed)return;
  if(episodes==null)incomplete=true;
  else indexed.put(id,episodes);
  if(--remaining==0){
   main.removeCallbacks(publish);
   publish();
  }else if(!queued){
   queued=true;
   main.postDelayed(publish,350);
  }
 }

 private void publish(){
  queued=false;
  if(!closed)listener.changed(remaining>0,incomplete);
 }

 List<LocalMedia> search(String query,String[] terms){
  List<LocalMedia> results=new ArrayList<>();
  Set<String> ids=new HashSet<>();
  for(List<LocalMedia> episodes:indexed.values()){
   for(LocalMedia episode:episodes){
    if(matches(episode.displayName(),query,terms)&&ids.add(Uri.parse(episode.uri).getLastPathSegment()))results.add(episode);
   }
  }
  return results;
 }

 static boolean matches(String title,String query,String[] terms){
  return SearchQuery.exact(query)?SearchQuery.matches(title,query):matches(title,terms);
 }

 static boolean matches(String title,String[] terms){
  String lower=title.toLowerCase(Locale.ROOT);
  for(String term:terms)if(!lower.contains(term))return false;
  return true;
 }

 void close(){
  closed=true;
  main.removeCallbacksAndMessages(null);
  worker.shutdownNow();
  http.dispatcher().cancelAll();
 }
}
