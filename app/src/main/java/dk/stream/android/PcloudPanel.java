package dk.stream.android;

import android.content.Context;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.HttpUrl;

@androidx.media3.common.util.UnstableApi
public final class PcloudPanel extends LinearLayout {
 public interface Actions {void signIn();default void folderSearchChanged(String query){}Library library();boolean save(Runnable mutation);void play(LocalMedia entry,List<LocalMedia> queue);void navigationChanged(boolean inside);default boolean playing(LocalMedia entry){return LocalAudioService.playing(entry.uri)||RadioPlaybackService.playingFile(entry.uri);}}
 private final RecursiveMediaSearch treeSearch;
 private final Actions actions;private final EditText search;private final TextView path,message,title;private final ImageButton up;private final Button signIn;private final ListView list;
 private final PlayingRowScroll playingRowScroll;
 void scrollToPlayingRow(){playingRowScroll.enter();}
 private final List<LocalMedia> entries=new ArrayList<>(),visible=new ArrayList<>();private final ArrayDeque<HttpUrl> parents=new ArrayDeque<>();private final ArrayDeque<String> parentQueries=new ArrayDeque<>();private final Adapter adapter=new Adapter();
 private final ExecutorService worker=Executors.newSingleThreadExecutor();private Future<?> task;private WebDavClient client;private int generation;private boolean closed;
 public PcloudPanel(Context context,Actions actions){
  super(context);this.actions=actions;treeSearch=new RecursiveMediaSearch(context,this::filter);setOrientation(VERTICAL);
  title=new TextView(context);title.setText(R.string.pcloud);title.setTextColor(Color.WHITE);title.setTextSize(20);title.setTypeface(null,android.graphics.Typeface.BOLD);addView(title);
  search=new ClearableSearchEditText(context);search.setSingleLine();search.setHint(R.string.search_hint);addView(search,new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence value,int start,int count,int after){}public void onTextChanged(CharSequence value,int start,int before,int count){filter();}public void afterTextChanged(android.text.Editable value){}});
  LinearLayout folderNavigation=new LinearLayout(context);folderNavigation.setGravity(Gravity.CENTER_VERTICAL);addView(folderNavigation,new LayoutParams(-1,-2));
  up=new ImageButton(context);up.setImageResource(R.drawable.ic_back);up.setBackgroundColor(Color.TRANSPARENT);up.setContentDescription(UiText.text("Tilbage"));int size=Math.round(48*getResources().getDisplayMetrics().density);LayoutParams back=new LayoutParams(size,size);back.gravity=Gravity.LEFT;folderNavigation.addView(up,back);up.setOnClickListener(view->back());
  path=new androidx.appcompat.widget.AppCompatTextView(context);path.setTextColor(Color.WHITE);path.setTextSize(18);path.setTypeface(null,android.graphics.Typeface.BOLD);android.graphics.drawable.Drawable folderIcon=context.getDrawable(R.drawable.ic_folder);int folderSize=Math.round(24*getResources().getDisplayMetrics().density);folderIcon.setBounds(0,0,folderSize,folderSize);path.setCompoundDrawables(folderIcon,null,null,null);path.setCompoundDrawablePadding(MediaListStyle.iconGap(path));BrowsePath.fit(path,18);folderNavigation.addView(path,new LayoutParams(0,-2,1));message=new TextView(context);message.setTextColor(Color.LTGRAY);message.setVisibility(GONE);addView(message);
  signIn=new Button(context);
  signIn.setText(R.string.pcloud_sign_in);
  signIn.setVisibility(GONE);
  signIn.setOnClickListener(view->actions.signIn());
  addView(signIn,new LayoutParams(-1,-2));
  list=new ListView(context);MediaListStyle.apply(list);list.setAdapter(adapter);playingRowScroll=new PlayingRowScroll(list,adapter,row->row instanceof LocalMedia file&&!file.folder&&actions.playing(file));addView(list,new LayoutParams(-1,0,1));list.setOnItemClickListener((parent,view,index,id)->{LocalMedia entry=visible.get(index);if(entry.folder){try{parents.add(PcloudDocument.url(actions.library().pcloud,entry.uri));parentQueries.addLast(search.getText().toString());search.setText("");actions.folderSearchChanged("");PlaybackKeyboard.hide(getContext());load();}catch(IllegalArgumentException error){showMessage(error.getMessage());}}else actions.play(entry,new ArrayList<>(visible));});
  list.setOnItemLongClickListener((parent,view,index,id)->{
   FavoriteLists.Item favorite=FavoriteLists.of(visible.get(index));
   PopupMenu menu=new StablePopupMenu(context,view);
   MediaDownloads.add(menu,getContext(),favorite);
   boolean saved=FavoriteLists.isInList(actions.library(),favorite,"Cloud");
   menu.getMenu().add(0,0,MediaMenuOrder.FAVORITE,FavoritePicker.actionLabel(context,saved,FavoriteLists.displayName("Cloud"))).setOnMenuItemClickListener(item->{
    if(actions.save(()->{if(saved)FavoriteLists.remove(actions.library(),favorite,"Cloud");else FavoriteLists.assign(actions.library(),favorite,"Cloud");}))adapter.notifyDataSetChanged();
    return true;
   });
   if(FavoriteLists.homeAllowed(favorite,"Musik"))
    menu.getMenu().add(0,0,MediaMenuOrder.CHOOSE_LIST,UiText.text("Vælg favoritliste")).setOnMenuItemClickListener(item->{
     FavoritePicker.show(context,actions.library(),actions::save,favorite,adapter::notifyDataSetChanged);
     return true;
    });
   MediaDetails.add(menu,context,favorite);
   menu.show();
   return true;
  });
 }
 List<HttpUrl> folderPath(){return new ArrayList<>(parents);}
 void restoreFolderPath(List<HttpUrl> folders){
  if(actions.library().pcloud==null||new ArrayList<>(parents).equals(folders))return;
  parents.clear();
  parentQueries.clear();
  parents.addAll(folders);
  if(parents.isEmpty())showRoots();else load();
 }
 public void setSearchQuery(String value){search.setText(value);}
 public void setHeadingManaged(boolean value){title.setVisibility(value?GONE:VISIBLE);search.setVisibility(value?GONE:VISIBLE);}
 public void open(){playingRowScroll.enter();cancel();parents.clear();parentQueries.clear();PcloudAccount account=actions.library().pcloud;boolean connected=account!=null;signIn.setVisibility(connected?GONE:VISIBLE);search.setVisibility(connected?VISIBLE:GONE);search.setText("");up.setVisibility(GONE);actions.navigationChanged(false);path.setText("");path.setVisibility(GONE);showMessage("");entries.clear();filter();if(connected){if(actions.library().pcloudFolders.isEmpty()){parents.add(HttpUrl.get(account.server));load();}else showRoots();}}
 void invalidateSources(){WebDavClient.clearFolderCache();LocalFileArtwork.clearCloudCovers();treeSearch.clear();}
 public void refresh(){if(actions.library().pcloud==null)return;invalidateSources();if(parents.isEmpty())open();else load();}
 public boolean back(){if(!canGoBack())return false;parents.removeLast();String previous=parentQueries.pollLast();search.setText(previous==null?"":previous);actions.folderSearchChanged(search.getText().toString());if(parents.isEmpty()){playingRowScroll.enter();showRoots();}else load();return true;}
 private void goToCloudFolder(List<HttpUrl> trail,int index){
  HttpUrl target=trail.get(index);
  String previous=null;
  if(parents.contains(target)){
   while(!target.equals(parents.peekLast())){
    parents.removeLast();
    previous=parentQueries.pollLast();
   }
  }else{
   parents.clear();
   parentQueries.clear();
   if(actions.library().pcloudFolders.isEmpty())parents.add(HttpUrl.get(actions.library().pcloud.server));
   parents.addAll(trail.subList(0,index+1));
  }
  search.setText(previous==null?"":previous);
  actions.folderSearchChanged(search.getText().toString());
  load();
 }
 private boolean canGoBack(){return parents.size()>1||!parents.isEmpty()&&!actions.library().pcloudFolders.isEmpty();}
 private void showRoots(){
  cancel();entries.clear();entries.addAll(actions.library().pcloudFolders);
  Collections.sort(entries,NaturalNameOrder.MEDIA);
  up.setVisibility(GONE);actions.navigationChanged(false);showMessage("");filter();
 }
 private void cancel(){generation++;if(task!=null)task.cancel(true);if(client!=null){client.cancel();client=null;}}
 private void load(){
  playingRowScroll.enter();
  PcloudAccount account=actions.library().pcloud;if(account==null||parents.isEmpty())return;cancel();int request=generation;HttpUrl folder=parents.peekLast();List<HttpUrl> trail=BrowsePath.cloudFolders(folder);BrowsePath.show(path,BrowsePath.cloudNames(trail),index->goToCloudFolder(trail,index));path.setVisibility("/".equals(folder.encodedPath())?GONE:VISIBLE);up.setVisibility(canGoBack()?VISIBLE:GONE);actions.navigationChanged(canGoBack());showMessage("");entries.clear();WebDavClient requestClient=new WebDavClient(account);client=requestClient;
  List<WebDavClient.Entry> cached=requestClient.cachedFolder(folder);
  if(cached!=null){
   for(WebDavClient.Entry entry:cached)entries.add(entry.media(account));
   filter();
   return;
  }
  filter();
  task=worker.submit(()->{try{List<WebDavClient.Entry> result=requestClient.listCached(folder);List<LocalMedia> files=new ArrayList<>();for(WebDavClient.Entry entry:result)files.add(entry.media(account));post(()->{if(closed||request!=generation)return;entries.addAll(files);filter();});}catch(Exception error){post(()->{if(closed||request!=generation)return;showMessage(error instanceof java.io.IOException?error.getMessage():"Pcloud kunne ikke åbnes.");});}});
 }
 private void filter(){String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);visible.clear();if(query.isEmpty()){treeSearch.clear();visible.addAll(entries);}else if(SearchQuery.ready(query)){PcloudAccount account=actions.library().pcloud;List<LocalMedia> roots=new ArrayList<>();if(account!=null&&!parents.isEmpty())roots.add(new LocalMedia(PcloudDocument.uri(account,parents.peekLast(),-1),"","vnd.android.document/directory",true));else if(!actions.library().pcloudFolders.isEmpty())roots.addAll(actions.library().pcloudFolders);else if(account!=null)roots.add(new LocalMedia(PcloudDocument.uri(account,HttpUrl.get(account.server),-1),"", "vnd.android.document/directory",true));for(LocalMedia entry:treeSearch.search(query,roots,account))if(!entry.name.isEmpty())visible.add(entry);}else treeSearch.clear();path.setVisibility(!parents.isEmpty()&&!"/".equals(parents.peekLast().encodedPath())?VISIBLE:GONE);adapter.notifyDataSetChanged();}
 private void showMessage(String value){message.setText(UiText.text(value));message.setVisibility(value==null||value.isEmpty()?GONE:VISIBLE);}
 public void playbackChanged(){adapter.notifyDataSetChanged();}
 public void close(){closed=true;treeSearch.close();cancel();worker.shutdownNow();}
 private final class Adapter extends BaseAdapter{
  public int getCount(){return visible.size();}public LocalMedia getItem(int index){return visible.get(index);}public long getItemId(int index){return index;}
  public View getView(int index,View recycled,ViewGroup parent){LocalMedia entry=getItem(index);LinearLayout row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER_VERTICAL);row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);int pad=Math.round(8*getResources().getDisplayMetrics().density);MediaListStyle.playableRow(row);
   String cover=entry.image()?null:LocalFileArtwork.asset(entry);int fallback=MediaFallback.icon(entry);ImageView icon=new ImageView(getContext());icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setImageResource(fallback);row.addView(icon,new LayoutParams(pad*5,pad*5));Object artwork=entry.image()?android.net.Uri.parse(entry.uri):SaavnMusic.is(entry.uri)?SaavnMusic.cover(entry.uri):entry.folder?null:entry;if(entry.image())PictureThumbnails.load(icon,entry.uri,144);else if(LocalMediaPage.includes("Film",entry)&&!entry.folder)PictureThumbnails.loadVideo(icon,entry,144);else if(artwork!=null)com.bumptech.glide.Glide.with(getContext()).load(artwork).override(144,144).fitCenter().placeholder(fallback).error(fallback).into(icon);
   TextView name=new TextView(getContext());name.setText(entry.displayName());name.setTextColor(Color.WHITE);name.setTextSize(16);name.setPadding(MediaListStyle.iconGap(name),0,0,0);
   boolean playing=!entry.folder&&!entry.image()&&(actions.playing(entry)||CastPlayback.playingLocal(getContext(),entry.uri));View indicator=NowPlayingIndicator.addTo(row);NowPlayingIndicator.show(indicator,playing);name.setTypeface(null,playing?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);
   name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER_VERTICAL);AudioFileDuration.addTitle(row,name,entry);
   if(SearchQuery.ready(search.getText()))SearchSourceIcon.CLOUD.appendTo(row);
   row.setLayoutParams(new AbsListView.LayoutParams(-1,MediaRowHeight.pixels(name)));
   return ProgressRows.wrap(row,entry.uri,!entry.folder&&!entry.image()&&!PlaybackHistory.music(entry));
  }
 }
}
