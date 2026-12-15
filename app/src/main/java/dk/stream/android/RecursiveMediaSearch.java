package dk.stream.android;

import android.content.Context;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;

/** A page-scoped background index reused while the user edits the query. Main-thread API. */
final class RecursiveMediaSearch {
 private final Context context;private final Runnable changed;private final Handler main=new Handler(Looper.getMainLooper());
 private final ExecutorService worker=Executors.newSingleThreadExecutor();private final List<LocalMedia> index=new ArrayList<>();
 private Set<String> excluded=Collections.emptySet();
 private List<String> scope=Collections.emptyList();private PcloudAccount account;private Future<?> task;private boolean scanning;private Runnable pending;private volatile int generation;private volatile boolean closed;private volatile WebDavClient client;
 RecursiveMediaSearch(Context context,Runnable changed){this.context=context.getApplicationContext();this.changed=changed;}
 List<LocalMedia> search(String query,List<LocalMedia> roots,PcloudAccount account){
  prepare(roots,account);
  return MediaSearchIndex.matches(index,query);
 }
 List<LocalMedia> search(String query,List<LocalMedia> roots,PcloudAccount account,Set<String> excludedUris){
  prepare(roots,account,excludedUris);
  return MediaSearchIndex.matches(index,query);
 }
 List<LocalMedia> search(String query,List<LocalMedia> roots,PcloudAccount account,
  java.util.function.Predicate<LocalMedia> include,Comparator<LocalMedia> order,int limit){
  prepare(roots,account);
  return MediaSearchIndex.matches(index,query,include,order,limit);
 }
 void prepare(List<LocalMedia> roots,PcloudAccount account){
  prepare(roots,account,Collections.emptySet());
 }
 private void prepare(List<LocalMedia> roots,PcloudAccount account,Set<String> excludedUris){
  List<String> key=new ArrayList<>();
  for(LocalMedia root:roots)key.add(root.uri+"\n"+root.name);
  if(key.equals(scope)&&this.account==account&&excluded.equals(excludedUris))return;
  clear();
  scope=key;
  this.account=account;
  Set<String> ignored=new HashSet<>(excludedUris);
  excluded=ignored;
  List<LocalMedia> captured=new ArrayList<>(roots);
  captured.removeIf(root->ignored.contains(root.uri));
  index.addAll(captured);
  scanning=captured.stream().anyMatch(root->root.folder);
  if(!scanning)return;
  int request=generation;
  pending=()->{
   pending=null;
   if(closed||request!=generation)return;
   task=worker.submit(()->scan(captured,account,request,ignored));
  };
  main.postDelayed(pending,200);
 }
 private void scan(List<LocalMedia> roots,PcloudAccount account,int request,Set<String> ignored){
  WebDavClient cloud=account==null?null:new WebDavClient(account);client=cloud;
  try{
   MediaSearchIndex.scan(roots,folder->{
    if(OnlinePodcast.collection(folder.uri))return Collections.emptyList();
    List<LocalMedia> children;
    if(PcloudDocument.is(folder.uri)){
     if(cloud==null)return Collections.emptyList();
     children=new ArrayList<>();
     for(WebDavClient.Entry entry:cloud.listCached(PcloudDocument.url(account,folder.uri)))children.add(entry.media(account));
    }else children=new ArrayList<>(LocalMedia.children(context,folder));
    children.removeIf(entry->ignored.contains(entry.uri));
    return children;
   },()->closed||generation!=request||Thread.currentThread().isInterrupted(),
   snapshot->main.post(()->{if(!closed&&generation==request){index.clear();index.addAll(snapshot);changed.run();}}));
  }finally{if(cloud!=null)cloud.cancel();if(client==cloud)client=null;main.post(()->{if(!closed&&generation==request){scanning=false;changed.run();}});}
 }
 boolean scanning(){return scanning;}
 void clear(){generation++;scanning=false;if(pending!=null){main.removeCallbacks(pending);pending=null;}if(task!=null){task.cancel(true);task=null;}WebDavClient active=client;if(active!=null)active.cancel();scope=Collections.emptyList();account=null;index.clear();}
 void close(){closed=true;clear();worker.shutdownNow();}
}
