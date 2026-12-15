package dk.stream.android;

import android.os.Handler;
import android.os.Looper;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Indexes episode titles exposed separately by Xtream and supplies season browsing. */
final class SeriesIndex implements AutoCloseable {
 private final Handler main=new Handler(Looper.getMainLooper());
 private final ExecutorService indexWorker=Executors.newSingleThreadExecutor();
 private final ExecutorService priorityWorker=Executors.newSingleThreadExecutor();
 private final ExecutorService browseWorker=Executors.newSingleThreadExecutor();
 private static final long EPISODE_FRESH_MS=TimeUnit.MINUTES.toMillis(15);
 private final Map<String,CachedEpisodes> episodes=new ConcurrentHashMap<>();
 private record CachedEpisodes(List<XtreamClient.Episode> items,long loadedAt){}
 private final Set<Fetch> fetching=ConcurrentHashMap.newKeySet();
 private record Fetch(int generation,String key){}
 private final Runnable changed;
 private boolean refreshPending;
 private final Runnable refresh=this::dispatchChange;
 private volatile int generation;
 private Future<?> indexTask,priorityTask;
 private volatile String priorityQuery;
 private List<Library.Entry> streams=Collections.emptyList(),seriesTitles=Collections.emptyList();
 private Map<String,List<XtreamClient.Episode>> playlistGroups=Collections.emptyMap();
 private static final java.util.regex.Pattern EPISODE_NAME=java.util.regex.Pattern.compile(
  "^(.+?)\\s*[-–·:]?\\s+S(\\d{1,3})[ ._-]*E(\\d{1,4})(?:\\s*[-–·:]?\\s*(.*))?$",
  java.util.regex.Pattern.CASE_INSENSITIVE);
 private Map<String,Library.Source> sources=Collections.emptyMap();

 SeriesIndex(Runnable changed){this.changed=changed;}

 void configure(CombinedCatalog catalog,List<Library.Source> configured){
  generation++;
  if(indexTask!=null)indexTask.cancel(true);
  indexTask=null;
  if(priorityTask!=null)priorityTask.cancel(true);
  priorityTask=null;
  priorityQuery=null;
  main.removeCallbacksAndMessages(null);
  fetching.clear();
  refreshPending=false;
  Map<String,Library.Source> previousSources=sources;
  streams=catalog.filter(Playlist.Kind.SERIES,null,"");
  sources=new HashMap<>();
  for(Library.Source source:configured)if(source.xtream&&source.includes(Playlist.Kind.SERIES))sources.put(source.id,source);
  seriesTitles=new ArrayList<>();
  playlistGroups=new LinkedHashMap<>();
  for(Library.Entry entry:streams){
   if(entry.channel.seriesId!=null){seriesTitles.add(entry);continue;}
   var match=EPISODE_NAME.matcher(entry.channel.name);
   if(!match.matches())continue;
   String title=match.group(1).trim();
   String id="m3u:"+title.toLowerCase(Locale.ROOT);
   var series=new Library.Entry(entry.sourceId,new Playlist.Channel(
    title,"",entry.channel.group,Playlist.Kind.SERIES,id,entry.channel.logoUrl));
   String key=key(series);
   if(!playlistGroups.containsKey(key))seriesTitles.add(series);
   String episodeTitle=match.group(4);
   playlistGroups.computeIfAbsent(key,ignored->new ArrayList<>()).add(new XtreamClient.Episode(
    String.valueOf(Integer.parseInt(match.group(2))),episodeTitle==null||episodeTitle.isBlank()?entry.channel.name:episodeTitle,entry.channel));
  }
  Set<String> retained=new HashSet<>();
  for(Library.Entry entry:seriesTitles){
   Library.Source current=sources.get(entry.sourceId);
   if(current!=null&&CombinedCatalog.sameConnection(current,previousSources.get(entry.sourceId)))retained.add(key(entry));
  }
  episodes.keySet().retainAll(retained);
 }

 private String key(Library.Entry entry){return entry.sourceId+":"+entry.channel.seriesId;}
 private List<XtreamClient.Episode> fetch(Library.Entry entry,Library.Source source)throws Exception{
  return new XtreamClient(source.server,source.username,source.password).seriesEpisodes(entry.channel);
 }
 void warmUp(){
  if(indexTask!=null||sources.isEmpty())return;
  indexTask=loadEpisodes(seriesTitles,indexWorker,null);
 }

 private Future<?> loadEpisodes(List<Library.Entry> series,ExecutorService worker,String query){
  int request=generation;
  Map<String,Library.Source> providers=sources;
  return worker.submit(()->{
   for(Library.Entry entry:series){
    if(request!=generation||Thread.currentThread().isInterrupted()||worker==priorityWorker&&!Objects.equals(query,priorityQuery))return;
    Library.Source source=providers.get(entry.sourceId);
    String key=key(entry);
    if(source==null||hasFreshEpisodes(key))continue;
    Fetch task=new Fetch(request,key);
    if(!fetching.add(task))continue;
    try{
     List<XtreamClient.Episode> loaded=fetch(entry,source);
     main.post(()->{
      accept(request,entry,loaded);
      fetching.remove(task);
     });
    }catch(Exception unavailable){
     fetching.remove(task);
    }
   }
  });
 }

 private boolean hasFreshEpisodes(String key){
  CachedEpisodes cached=episodes.get(key);
  return cached!=null&&android.os.SystemClock.elapsedRealtime()-cached.loadedAt()<EPISODE_FRESH_MS;
 }

 private void prioritize(String query){
  if(sources.isEmpty()||query.equals(priorityQuery))return;
  priorityQuery=query;
  if(priorityTask!=null)priorityTask.cancel(false);
  List<Library.Entry> matching=new ArrayList<>();
  for(Library.Entry entry:seriesTitles){
   if(sources.containsKey(entry.sourceId)&&SearchQuery.matches(entry.channel.name,query)&&!hasFreshEpisodes(key(entry)))
    matching.add(entry);
   if(matching.size()==20)break;
  }
  if(!matching.isEmpty())priorityTask=loadEpisodes(matching,priorityWorker,query);
 }

 private void accept(int request,Library.Entry entry,List<XtreamClient.Episode> loaded){
  if(request!=generation)return;
  episodes.put(key(entry),new CachedEpisodes(loaded,android.os.SystemClock.elapsedRealtime()));
  if(!refreshPending){refreshPending=true;main.postDelayed(refresh,50);}
 }
 private void dispatchChange(){
  refreshPending=false;
  changed.run();
 }
 List<Library.Entry> searchSeries(String query,int limit){return searchSeries(null,query,limit);}
 List<Library.Entry> searchSeries(String group,String query,int limit){
  List<Library.Entry> result=new ArrayList<>();
  for(Library.Entry entry:seriesTitles)if((group==null||group.equals(entry.channel.group))&&SearchQuery.matches(entry.channel.name,query)){
   result.add(entry);
   if(result.size()==limit)break;
  }
  return result;
 }
 List<Library.Entry> searchEpisodes(String query,int limit){
  prioritize(query);
  warmUp();
  List<Library.Entry> result=new ArrayList<>();
  Set<String> seen=new HashSet<>();
  for(Library.Entry entry:streams){
   if(entry.channel.seriesId==null){
    var match=EPISODE_NAME.matcher(entry.channel.name);
    String episodeTitle=match.matches()?match.group(4):null;
    if((SearchQuery.matches(entry.channel.name,query)||episodeTitle!=null&&SearchQuery.matches(episodeTitle,query))
     &&seen.add(entry.channel.url))result.add(entry);
   }else for(XtreamClient.Episode episode:cachedEpisodes(entry)){
    if((SearchQuery.matches(episode.title(),entry.channel.name+" "+episode.channel().name,query)
      ||SearchQuery.matches(episode.channel().name,query))&&seen.add(episode.channel().url))result.add(new Library.Entry(entry.sourceId,episode.channel()));
    if(result.size()==limit)return result;
   }
   if(result.size()==limit)return result;
  }
  return result;
 }
 private List<XtreamClient.Episode> cachedEpisodes(Library.Entry entry){
  CachedEpisodes cached=episodes.get(key(entry));
  return cached==null?Collections.emptyList():cached.items();
 }
 void open(Library.Entry entry,Consumer<List<XtreamClient.Episode>> callback){
  List<XtreamClient.Episode> cached=playlistGroups.get(key(entry));
  if(cached==null&&episodes.containsKey(key(entry)))cached=cachedEpisodes(entry);
  if(cached!=null){callback.accept(cached);return;}
  Library.Source source=sources.get(entry.sourceId);
  if(source==null){callback.accept(Collections.emptyList());return;}
  int request=generation;
  browseWorker.execute(()->{
   List<XtreamClient.Episode> loaded;
   try{loaded=fetch(entry,source);}catch(Exception unavailable){loaded=Collections.emptyList();}
   List<XtreamClient.Episode> result=loaded;
   main.post(()->{
    if(request!=generation){callback.accept(Collections.emptyList());return;}
    if(!result.isEmpty())accept(request,entry,result);
    callback.accept(result);
   });
  });
 }
 @Override public void close(){
  generation++;
  main.removeCallbacksAndMessages(null);
  indexWorker.shutdownNow();
  priorityWorker.shutdownNow();
  browseWorker.shutdownNow();
 }
}
