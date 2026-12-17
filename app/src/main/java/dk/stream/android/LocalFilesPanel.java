package dk.stream.android;

import android.content.Context;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Linked document roots, folder navigation and independent local favorites. */
@android.annotation.SuppressLint("ViewConstructor")
@androidx.media3.common.util.UnstableApi
public final class LocalFilesPanel extends LinearLayout {
 public interface Actions {default void folderSearchChanged(String query){}Library library();boolean save(Runnable change);void pickFiles();void pickFolder();void play(LocalMedia entry);default boolean playing(LocalMedia entry) {return LocalAudioService.playing(entry.uri)||RadioPlaybackService.playingFile(entry.uri);}default void changeFolder(LocalMedia entry) {pickFolder();}default void navigationChanged(boolean inside) {}default List<Library.Entry> searchStreams(Playlist.Kind kind,String query,int limit){return Collections.emptyList();}default void playStream(Library.Entry entry){}
  default void playListedVideo(Playlist.Kind kind,FavoriteLists.Item item,List<FavoriteLists.Item> queue,boolean recent){
   if(item.stream!=null)playStream(item.stream);else play(item.file);
  }default boolean playingStream(Library.Entry entry){return false;}
  default String programme(Library.Entry entry){return "";}
  default List<Library.Entry> searchSeries(String query,int limit){return Collections.emptyList();}
  default List<Library.Entry> searchEpisodes(String query,int limit){return Collections.emptyList();}
  default boolean showStreamingGroupActions(View anchor,Playlist.Kind kind,String group){return false;}
  default List<String> streamingGroups(Playlist.Kind kind){return Collections.emptyList();}
  default List<Library.Entry> searchInGroup(Playlist.Kind kind,String group,String query,int limit){return Collections.emptyList();}
  default void openSeasons(Library.Entry series,java.util.function.Consumer<List<XtreamClient.Episode>> result){result.accept(Collections.emptyList());}}
 private final RecursiveMediaSearch treeSearch;
 private final Actions actions;
 private final EditText search;
 private final ArrayList<LocalMedia> entries=new ArrayList<>();

 private final ImageButton up;
 private final TextView title,path,message;
 private static final int VIDEO_BATCH_SIZE=20;
 private final ListView list;
 private final PlayingRowScroll playingRowScroll;
 void scrollToPlayingRow(){playingRowScroll.enter();}
 private final Button moreVideos;
 private int videoLimit=VIDEO_BATCH_SIZE;
 private boolean localHasMore;
 private final ArrayList<LocalMedia> visible=new ArrayList<>();
 private List<Object> streamingRows=Collections.emptyList();
 private boolean moreStreams;
 private Library.Entry openSeries;
 private List<XtreamClient.Episode> seriesEpisodes=Collections.emptyList();
 private Season openSeason;
 private enum SeriesHeading { SERIES, EPISODES }
 private record Season(String number){}
 private record StreamingGroup(String name){}
 private boolean groupSearch;
 private StreamingGroup openGroup;
 private String groupSearchQuery="";

 private final ArrayDeque<LocalMedia> parents=new ArrayDeque<>();
 private final ArrayDeque<String> parentQueries=new ArrayDeque<>();
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Adapter adapter=new Adapter();
 private boolean favorites,closed,headingManaged;
 private String page="Lokale filer";
 boolean remembersProgress(){return !"Lokale filer".equals(page)&&!"Cloud".equals(page);}
 private int generation;
 private Future<?> folderTask;
 private String displayedQuery="";
 public LocalFilesPanel(Context context,Actions actions) {
  super(context);this.actions=actions;treeSearch=new RecursiveMediaSearch(context,this::filter);setOrientation(VERTICAL);
  title=new TextView(context);title.setText(R.string.local_files);title.setTextColor(Color.WHITE);title.setTextSize(20);title.setTypeface(null,android.graphics.Typeface.BOLD);addView(title);
  search=new ClearableSearchEditText(context);search.setSingleLine();search.setHint(R.string.search_hint);addView(search,new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
  search.addTextChangedListener(new android.text.TextWatcher() {public void beforeTextChanged(CharSequence value,int start,int count,int after) {}public void onTextChanged(CharSequence value,int start,int before,int count) {filter();}public void afterTextChanged(android.text.Editable value) {}});

  LinearLayout folderNavigation=new LinearLayout(context);folderNavigation.setGravity(Gravity.CENTER_VERTICAL);addView(folderNavigation,new LayoutParams(-1,-2));
  up=new ImageButton(context);up.setImageResource(R.drawable.ic_back);up.setContentDescription(UiText.text("Tilbage"));up.setBackgroundColor(Color.TRANSPARENT);int backSize=Math.round(48*getResources().getDisplayMetrics().density);LayoutParams backParams=new LayoutParams(backSize,backSize);backParams.gravity=Gravity.LEFT;folderNavigation.addView(up,backParams);up.setOnClickListener(v->back());
  path=new androidx.appcompat.widget.AppCompatTextView(context);path.setTextColor(Color.WHITE);path.setTextSize(18);path.setTypeface(null,android.graphics.Typeface.BOLD);android.graphics.drawable.Drawable folderIcon=context.getDrawable(R.drawable.ic_folder);int folderSize=Math.round(24*getResources().getDisplayMetrics().density);folderIcon.setBounds(0,0,folderSize,folderSize);path.setCompoundDrawables(folderIcon,null,null,null);path.setCompoundDrawablePadding(MediaListStyle.iconGap(path));BrowsePath.fit(path,18);folderNavigation.addView(path,new LayoutParams(0,-2,1));
  message=new TextView(context);message.setTextColor(Color.LTGRAY);message.setVisibility(GONE);addView(message);
  list=new ListView(context);MediaListStyle.apply(list);addView(list,new LayoutParams(-1,0,1));list.setAdapter(adapter);
  playingRowScroll=new PlayingRowScroll(list,adapter,row->row instanceof FavoriteLists.Item item&&
   (item.stream!=null?actions.playingStream(item.stream):item.file!=null&&!item.file.folder&&actions.playing(item.file)));
  moreVideos=new Button(context);
  moreVideos.setText(UiText.text("Vis flere"));
  moreVideos.setAllCaps(false);
  moreVideos.setVisibility(GONE);
  moreVideos.setOnClickListener(view->{
   videoLimit=adapter.getCount()+VIDEO_BATCH_SIZE;
   filter();
   adapter.notifyDataSetChanged();
  });
  addView(moreVideos,new LayoutParams(-1,-2));
  list.setOnItemClickListener((parent,row,position,id)->{
   Object rowItem=adapter.getItem(position);
   if(rowItem instanceof StreamingGroup group){openStreamingGroup(group);return;}
   if(rowItem instanceof Season season){openSeason=season;playingRowScroll.enter();showSeriesBrowse();return;}
   if(!(rowItem instanceof FavoriteLists.Item item))return;
   if(item.stream!=null){
    if(item.stream.channel.seriesId!=null)browseSeries(item.stream);
    else playListedVideo(item);
    return;
   }
   LocalMedia entry=item.file;
   if(entry.folder){
    parentQueries.addLast(search.getText().toString());
    parents.addLast(entry);
    playingRowScroll.enter();
    search.setText("");
    actions.folderSearchChanged("");
    PlaybackKeyboard.hide(getContext());
    loadFolder();
   }
   else if(streamingPage()&&!entry.audio()&&!entry.image())playListedVideo(item);
   else actions.play(entry);
  });
  list.setOnItemLongClickListener((parent,row,position,id)->{
   Object rowItem=adapter.getItem(position);
   if(rowItem instanceof StreamingGroup group){
    return actions.showStreamingGroupActions(row,LocalMediaPage.streamingKind(page),group.name);
   }
   if(rowItem instanceof Season season){
    MediaDetails.folder(context,row,getResources().getString(R.string.series_season,season.number));
    return true;
   }
   if(!(rowItem instanceof FavoriteLists.Item favorite))return false;
   PopupMenu menu=new StablePopupMenu(context,row);
   if(!favorites&&favorite.stream!=null&&favorite.stream.channel.seriesId!=null&&favorite.stream.channel.seriesId.startsWith("m3u:")){
    MediaDetails.add(menu,context,favorite);
    menu.show();
    return true;
   }
   if(favorites)MediaDownloads.addFavorite(menu,getContext(),favorite);else MediaDownloads.add(menu,getContext(),favorite);
   String source=page;
   boolean saved=FavoriteLists.pageFavorite(actions.library(),favorite,source);
   menu.getMenu().add(0,0,MediaMenuOrder.FAVORITE,FavoritePicker.actionLabel(context,saved,FavoriteLists.displayName(source))).setOnMenuItemClickListener(item->{
    if(actions.save(()->{
     if(saved)FavoriteLists.remove(actions.library(),favorite,favorite.stream!=null?"Streaming":source);
     else FavoriteLists.assignHome(actions.library(),favorite,source);
    })&&favorites)reload();
    return true;
   });
   if("Lokale filer".equals(source)&&FavoriteLists.homeAllowed(favorite,"Musik"))
    menu.getMenu().add(0,0,MediaMenuOrder.CHOOSE_LIST,UiText.text("Vælg favoritliste")).setOnMenuItemClickListener(item->{
     FavoritePicker.show(context,actions.library(),actions::save,favorite,this::reload);
     return true;
    });
   if(favorites&&saved){
    Library library=actions.library();
    List<FavoriteLists.Item> order=FavoriteLists.orderedItems(library,source);
    if(!streamingPage()){
     order.removeIf(item->item.file==null||source.equals("Cloud")&&DriveDocuments.is(item.file.uri));
     order.sort(java.util.Comparator.comparing(item->item.file,NaturalNameOrder.MEDIA));
     FavoriteLists.sort(library,source,order,FavoriteLists.Item::key);
    }
    FavoritePicker.addReorderActions(menu,order,favorite,direction->{
     if(actions.save(()->FavoriteLists.move(library,source,order,favorite,direction)))reload();
    });
    FavoritePicker.addRename(menu,getContext(),library,source,favorite,actions::save,()->{if(openSeries!=null)showSeriesBrowse();else reload();});
   }
   MediaDetails.add(menu,context,favorite);
   menu.show();
   return true;
  });
 }

 public void open(boolean favorites) {open(favorites,false);}
 public void open(boolean favorites,boolean cloudFavorites){open(favorites,FavoriteLists.sourceList(cloudFavorites));}
 public void open(boolean favorites,String page){
  playingRowScroll.enter();
  openSeries=null;openSeason=null;openGroup=null;groupSearch=false;
  this.page=page;
  this.favorites=favorites;
  parents.clear();
  parentQueries.clear();
  search.setText("");
  if(!favorites&&!videoSearchOnly()){List<LocalMedia> sources=roots();if(sources.size()==1&&sources.get(0).folder)parents.add(sources.get(0));}
  reload();
 }
 private List<LocalMedia> roots(){
  Library settings=actions.library();
  if(!favorites){
   if(LocalMediaPage.isTyped(page)){
    List<LocalMedia> sources=new ArrayList<>();
    for(LocalMedia entry:settings.mediaSources.getOrDefault(page,Collections.emptyList())){
     if(!PcloudDocument.is(entry.uri)||LocalMediaPage.cloudAvailable(settings.pcloud,entry))sources.add(entry);
    }
    return sources;
   }
   List<LocalMedia> folders=new ArrayList<>();
   for(LocalMedia entry:settings.localFiles)if(entry.folder)folders.add(entry);
   return folders;
  }
  List<LocalMedia> favorites=new ArrayList<>();
  if(LocalMediaPage.isTyped(page)){
   for(FavoriteLists.Item item:FavoriteLists.items(settings,page))if(item.file!=null)favorites.add(item.file);
  }else favorites.addAll(settings.sourceFavorites(page.equals("Cloud")));
  if(page.equals("Cloud"))favorites.removeIf(entry->DriveDocuments.is(entry.uri));
  return favorites;
 }
 private boolean videoSearchOnly(){return streamingPage()&&!favorites;}
 private boolean streamingPage(){return LocalMediaPage.streamingKind(page)!=null;}
 public boolean canGoBack(){
  if(openSeries!=null||openGroup!=null)return true;
  return favorites||videoSearchOnly()||roots().size()>1?!parents.isEmpty():parents.size()>1;
 }
 public boolean back() {
  if(openSeason!=null){openSeason=null;showSeriesBrowse();return true;}
  if(openSeries!=null){openSeries=null;up.setVisibility(GONE);actions.navigationChanged(false);filter();return true;}
  if(openGroup!=null){
   openGroup=null;
   videoLimit=VIDEO_BATCH_SIZE;
   setSearchQuery(groupSearchQuery);
   actions.folderSearchChanged(groupSearchQuery);
   filter();
   return true;
  }
  if(!canGoBack())return false;
  goToFolderCount(parents.size()-1);
  return true;
 }
 private void goToFolderCount(int count){
  playingRowScroll.enter();
  String previous=null;
  while(parents.size()>count){
   parents.removeLast();
   previous=parentQueries.pollLast();
  }
  search.setText(previous==null?"":previous);
  actions.folderSearchChanged(search.getText().toString());
  reload();
 }
 private void playListedVideo(FavoriteLists.Item item){
  List<FavoriteLists.Item> queue=new ArrayList<>();
  for(Object row:streamingRows){
   if(row instanceof FavoriteLists.Item candidate&&
    (candidate.stream!=null?candidate.stream.channel.seriesId==null:
     candidate.file!=null&&!candidate.file.folder&&!candidate.file.audio()&&!candidate.file.image()))queue.add(candidate);
  }
  actions.playListedVideo(LocalMediaPage.streamingKind(page),item,queue,false);
 }
 public List<LocalMedia> playbackEntries(){
  List<LocalMedia> queue=new ArrayList<>();
  for(int i=0;i<adapter.getCount();i++)if(adapter.getItem(i) instanceof FavoriteLists.Item item&&item.file!=null)queue.add(item.file);
  return queue;
 }
 public void playbackChanged() {adapter.notifyDataSetChanged();}
 public void sourceChanged() {open(false);}
 public void reload() {title.setVisibility(headingManaged||favorites?GONE:VISIBLE);actions.navigationChanged(canGoBack());up.setVisibility(canGoBack()?VISIBLE:GONE);if(parents.isEmpty()) {if(folderTask!=null) folderTask.cancel(true);generation++;path.setText("");path.setVisibility(GONE);show(roots());showMessage("");}else loadFolder();}
 private void showMessage(String text) {message.setText(UiText.text(text));message.setVisibility(text.isEmpty()?GONE:VISIBLE);}
 private void show(List<LocalMedia> result) {entries.clear();entries.addAll(result);Collections.sort(entries,NaturalNameOrder.MEDIA);if(favorites&&parents.isEmpty())FavoriteLists.sort(actions.library(),page,entries,file->FavoriteLists.of(file).key());filter();}
 private List<LocalMedia> searchRoots(){
  if(!parents.isEmpty())return Collections.singletonList(parents.peekLast());
  Library library=actions.library();
  List<LocalMedia> sources=new ArrayList<>(favorites||LocalMediaPage.isTyped(page)?roots():library.localFiles);
  return sources;
 }
 void setGroupSearch(boolean enabled){
  if(groupSearch==enabled)return;
  groupSearch=enabled;
  openGroup=null;openSeries=null;openSeason=null;
  parents.clear();parentQueries.clear();
  videoLimit=VIDEO_BATCH_SIZE;
  filter();
 }

 private void openStreamingGroup(StreamingGroup group){
  playingRowScroll.enter();
  groupSearchQuery=search.getText().toString();
  openGroup=group;
  videoLimit=VIDEO_BATCH_SIZE;
  setSearchQuery("");
  actions.folderSearchChanged("");
  PlaybackKeyboard.hide(getContext());
  filter();
 }

 private void filterStreamingGroups(String query){
  treeSearch.clear();
  localHasMore=false;
  moreStreams=false;
  List<Object> rows=new ArrayList<>();
  Playlist.Kind kind=LocalMediaPage.streamingKind(page);
  if(openGroup==null){
   if(SearchQuery.ready(query)){
    List<String> groups=new ArrayList<>(actions.streamingGroups(kind));
    groups.sort(NaturalNameOrder::compare);
    for(String name:groups)if(SearchQuery.matches(name,query)){
     if(rows.size()==videoLimit){moreStreams=true;break;}
     rows.add(new StreamingGroup(name));
    }
   }
  }else if(!SearchQuery.partial(query)){
   List<Library.Entry> items=actions.searchInGroup(kind,openGroup.name,query,videoLimit+1);
   moreStreams=items.size()>videoLimit;
   for(int i=0;i<Math.min(items.size(),videoLimit);i++)rows.add(FavoriteLists.of(items.get(i)));
  }
  streamingRows=rows;
  path.setVisibility(openGroup==null?GONE:VISIBLE);
  up.setVisibility(path.getVisibility());
  if(openGroup!=null)BrowsePath.show(path,Collections.singletonList(openGroup.name),index->{});
  actions.navigationChanged(openGroup!=null);
  moreVideos.setVisibility(moreStreams?VISIBLE:GONE);
  moreVideos.setEnabled(true);
  adapter.notifyDataSetChanged();
 }
 private void filter(){
  if(openSeries!=null)return;
  List<LocalMedia> previous=new ArrayList<>(visible);
  visible.clear();
  String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
  if(!query.equals(displayedQuery))videoLimit=VIDEO_BATCH_SIZE;
  if(groupSearch&&streamingPage()&&!favorites){displayedQuery=query;filterStreamingGroups(query);return;}
  localHasMore=false;
  boolean streaming=streamingPage();
  if(query.isEmpty()){
   treeSearch.clear();
   if(!videoSearchOnly()||!parents.isEmpty())visible.addAll(entries);
  }
  else if(SearchQuery.ready(query)){
   List<LocalMedia> roots=searchRoots();
   if(limitingVideoResults()){
    List<LocalMedia> matches=treeSearch.search(query,roots,actions.library().pcloud,
     entry->LocalMediaPage.includes(page,entry)&&!entry.name.isEmpty(),
     Comparator.comparing((LocalMedia entry)->streaming==PcloudDocument.is(entry.uri)).thenComparing(entry->!entry.folder).thenComparing(NaturalNameOrder.MEDIA),
     videoLimit+1);
    localHasMore=matches.size()>videoLimit;
    visible.addAll(matches.subList(0,Math.min(matches.size(),videoLimit)));
   }else visible.addAll(treeSearch.search(query,roots,actions.library().pcloud));
  }
  else treeSearch.clear();
  LocalMedia folder=parents.peekLast();
  visible.removeIf(entry->!LocalMediaPage.includes(page,entry)||entry.name.isEmpty()
   ||folder!=null&&folder.uri.equals(entry.uri));
  if(streaming)updateStreamingRows(query);
  else streamingRows=Collections.emptyList();
  refreshVideoSearchControls();
  path.setVisibility(parents.size()>folderPathOffset()?VISIBLE:GONE);
  up.setVisibility(canGoBack()?VISIBLE:GONE);
  if(streaming||!query.equals(displayedQuery)||!visible.equals(previous)){
   displayedQuery=query;
   adapter.notifyDataSetChanged();
  }
 }
 void refreshStreamingResults(){if(streamingPage())filter();}
 private void updateStreamingRows(String query){
  moreStreams=false;
  if(!parents.isEmpty()){
   List<Object> folderRows=new ArrayList<>();
   for(LocalMedia file:visible)folderRows.add(FavoriteLists.of(file));
   streamingRows=folderRows;
   return;
  }
  if(favorites){
   List<Object> rows=new ArrayList<>();
   for(FavoriteLists.Item item:FavoriteLists.streamingItems(actions.library(),page))
    if(!SearchQuery.partial(query)&&SearchQuery.matches(favoriteTitle(item,item.name()),query))rows.add(item);
   streamingRows=rows;
   return;
  }
  if(page.equals("Serier")&&SearchQuery.ready(query)){
   updateSeriesSearchRows(query);
   return;
  }
  List<Object> rows=new ArrayList<>();
  for(LocalMedia file:visible)rows.add(FavoriteLists.of(file));
  if(SearchQuery.ready(query)){
   int remaining=videoLimit-rows.size();
   List<Library.Entry> streams=actions.searchStreams(LocalMediaPage.streamingKind(page),query,remaining+1);
   moreStreams=streams.size()>remaining;
   for(int i=0;i<Math.min(streams.size(),remaining);i++)rows.add(FavoriteLists.of(streams.get(i)));
  }
  streamingRows=rows;
 }
 private void updateSeriesSearchRows(String query){
  List<FavoriteLists.Item> titles=new ArrayList<>(),episodes=new ArrayList<>();
  for(LocalMedia file:visible)(file.folder?titles:episodes).add(FavoriteLists.of(file));
  int titleSlots=videoLimit-titles.size();
  int episodeSlots=videoLimit-episodes.size();
  List<Library.Entry> matchingTitles=actions.searchSeries(query,titleSlots+1);
  List<Library.Entry> matchingEpisodes=actions.searchEpisodes(query,episodeSlots+1);
  moreStreams=matchingTitles.size()>titleSlots||matchingEpisodes.size()>episodeSlots;
  for(int i=0;i<Math.min(titleSlots,matchingTitles.size());i++)titles.add(FavoriteLists.of(matchingTitles.get(i)));
  for(int i=0;i<Math.min(episodeSlots,matchingEpisodes.size());i++)episodes.add(FavoriteLists.of(matchingEpisodes.get(i)));
  List<Object> rows=new ArrayList<>();
  if(!titles.isEmpty()){
   rows.add(SeriesHeading.SERIES);
   rows.addAll(titles);
  }
  if(!episodes.isEmpty()){
   rows.add(SeriesHeading.EPISODES);
   rows.addAll(episodes);
  }
  streamingRows=rows;
 }

 record StreamingLocation(boolean groups,String group,String groupQuery,Library.Entry series,String season){}
 StreamingLocation streamingLocation(){
  return new StreamingLocation(groupSearch,openGroup==null?null:openGroup.name,groupSearchQuery,
   openSeries,openSeason==null?null:openSeason.number);
 }
 void restoreStreamingLocation(StreamingLocation location){
  if(location==null)return;
  groupSearch=location.groups;
  openGroup=location.group==null?null:new StreamingGroup(location.group);
  groupSearchQuery=location.groupQuery;
  if(location.series==null){filter();return;}
  browseSeries(location.series);
  if(location.season!=null){openSeason=new Season(location.season);showSeriesBrowse();}
 }

 void browseSeries(Library.Entry entry){
  PlaybackKeyboard.hide(getContext());
  openSeries=entry;
  openSeason=null;
  seriesEpisodes=Collections.emptyList();
  showSeriesBrowse();
  actions.openSeasons(entry,episodes->{
   if(closed||openSeries!=entry)return;
   seriesEpisodes=episodes;
   showSeriesBrowse();
  });
 }
 private void showSeriesBrowse(){
  List<Object> rows=new ArrayList<>();
  if(openSeason==null){
   Set<String> seasons=new TreeSet<>(NaturalNameOrder::compare);
   for(XtreamClient.Episode episode:seriesEpisodes)seasons.add(episode.season());
   for(String season:seasons)rows.add(new Season(season));
  }else for(XtreamClient.Episode episode:seriesEpisodes)
   if(openSeason.number.equals(episode.season()))rows.add(FavoriteLists.of(new Library.Entry(openSeries.sourceId,episode.channel())));
  streamingRows=rows;
  List<String> trail=new ArrayList<>();
  if(openGroup!=null)trail.add(openGroup.name);
  trail.add(openSeries.channel.name);
  if(openSeason!=null)trail.add(getResources().getString(R.string.series_season,openSeason.number));
  BrowsePath.show(path,trail,index->{
   if(openGroup!=null&&index==0){
    openSeries=null;
    openSeason=null;
    filter();
   }else back();
  });
  path.setVisibility(VISIBLE);
  up.setVisibility(VISIBLE);
  actions.navigationChanged(true);
  moreVideos.setVisibility(GONE);
  adapter.notifyDataSetChanged();
 }
 void invalidateSources(){treeSearch.clear();adapter.notifyDataSetChanged();}
 private boolean limitingVideoResults(){return (streamingPage()&&!favorites)&&SearchQuery.ready(search.getText());}
 private void refreshVideoSearchControls(){
  boolean limited=limitingVideoResults();
  moreVideos.setVisibility(limited&&(localHasMore||moreStreams)?VISIBLE:GONE);
  moreVideos.setEnabled(!treeSearch.scanning());
 }
 private int folderPathOffset(){
  LocalMedia first=parents.peekFirst();
  if(first!=null&&!favorites&&page.equals("Lokale filer")){
   for(LocalMedia source:actions.library().localFiles){
    if(source.folder&&source.uri.equals(first.uri))return 1;
   }
  }
  return 0;
 }
 private void loadFolder() {
  actions.navigationChanged(canGoBack());
  int request=++generation;
  LocalMedia folder=parents.peekLast();
  List<String> names=BrowsePath.names(parents);
  int offset=folderPathOffset();
  BrowsePath.show(path,names.subList(offset,names.size()),index->goToFolderCount(index+offset+1));
  up.setVisibility(canGoBack()?VISIBLE:GONE);
  showMessage("");
  show(Collections.emptyList());
  if(folderTask!=null) folderTask.cancel(true);folderTask=worker.submit(()->{try {List<LocalMedia> entries;
   if(PcloudDocument.is(folder.uri)){PcloudAccount account=actions.library().pcloud;WebDavClient client=new WebDavClient(account);try{entries=new ArrayList<>();for(WebDavClient.Entry entry:client.listCached(PcloudDocument.url(account,folder.uri)))entries.add(entry.media(account));}finally{client.cancel();}}else entries=LocalMedia.children(getContext(),folder);post(()->{if(closed||generation!=request)return;show(entries);});}
   catch(Exception failure) {post(()->{if(!closed&&generation==request) showMessage("Kan ikke åbne mappen. Tilføj den igen, hvis den er flyttet, slettet eller adgangen er fjernet.");});}});
 }
 String searchQuery(){return search.getText().toString();}
 List<LocalMedia> folderPath(){return new ArrayList<>(parents);}
 void restoreFolderPath(List<LocalMedia> folders){
  if(new ArrayList<>(parents).equals(folders))return;
  parents.clear();
  parentQueries.clear();
  parents.addAll(folders);
  reload();
 }
 public void setSearchQuery(String value){
  if(value.contentEquals(search.getText()))return;
  if(openSeries!=null){openSeries=null;openSeason=null;up.setVisibility(GONE);}
  search.setText(value);
 }
 public void setHeadingManaged(boolean value){headingManaged=value;title.setVisibility(value||favorites?GONE:VISIBLE);search.setVisibility(value?GONE:VISIBLE);}
 public void close() {closed=true;treeSearch.close();if(folderTask!=null) folderTask.cancel(true);generation++;worker.shutdownNow();}
 private String favoriteTitle(FavoriteLists.Item item,String fallback){
  return favorites?FavoriteLists.name(actions.library(),page,item,fallback):fallback;
 }
 private final class Adapter extends BaseAdapter {
  public int getCount(){
   if(streamingPage())return streamingRows.size();
   return limitingVideoResults()?Math.min(videoLimit,visible.size()):visible.size();
  }
  public Object getItem(int p){
   if(streamingPage())return streamingRows.get(p);
   return FavoriteLists.of(visible.get(p));
  }
  public long getItemId(int p){return p;}
  @Override public boolean areAllItemsEnabled(){return false;}
  @Override public boolean isEnabled(int position){return !(getItem(position) instanceof SeriesHeading);}
  @Override public int getViewTypeCount(){return 2;}
  @Override public int getItemViewType(int position){return getItem(position) instanceof SeriesHeading?1:0;}

  public View getView(int p,View recycled,ViewGroup parent) {
   Object rowItem=getItem(p);
   if(rowItem instanceof SeriesHeading heading){
    TextView label=recycled instanceof TextView?(TextView)recycled:new TextView(getContext());
    label.setText(heading==SeriesHeading.SERIES?R.string.series:R.string.series_episodes);
    label.setTextColor(Color.WHITE);
    label.setTextSize(16);
    label.setTypeface(null,android.graphics.Typeface.BOLD);
    int inset=Math.round(8*getResources().getDisplayMetrics().density);
    label.setPadding(inset,inset,inset,inset);
    androidx.core.view.ViewCompat.setAccessibilityHeading(label,true);
    return label;
   }
   if(rowItem instanceof StreamingGroup group)return folderRow(group.name);
   if(rowItem instanceof Season season)return folderRow(getResources().getString(R.string.series_season,season.number));
   FavoriteLists.Item item=(FavoriteLists.Item)rowItem;
   if(item.stream!=null)return streamRow(item.stream);
   LocalMedia entry=item.file;
   LinearLayout row=new LinearLayout(getContext());row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);row.setGravity(Gravity.CENTER_VERTICAL);int pad=Math.round(8*getResources().getDisplayMetrics().density);MediaListStyle.playableRow(row);
   int fallback=MediaFallback.icon(entry);
   ImageView icon=new ImageView(getContext());
   icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
   icon.setImageResource(fallback);
   row.addView(icon,new LayoutParams(pad*5,pad*5));
   if(entry.image())PictureThumbnails.load(icon,entry.uri,144);
   else if(LocalMediaPage.includes("Film",entry)&&!entry.folder)PictureThumbnails.loadVideo(icon,entry,144);
   else {
    Object artwork=null;
    if(SaavnMusic.is(entry.uri))artwork=SaavnMusic.cover(entry.uri);
    else if(!entry.folder)artwork=entry;
    else if(page.equals("Serier")&&!entry.artwork.isEmpty())artwork=entry.artwork;
    if(artwork!=null)com.bumptech.glide.Glide.with(getContext()).load(artwork)
     .override(144,144).fitCenter().placeholder(fallback).error(fallback).into(icon);
   }
   TextView name=new TextView(getContext());name.setText(favoriteTitle(item,search.getText().toString().trim().isEmpty()?entry.displayName():entry.displayFileName()));name.setTextColor(Color.WHITE);name.setTextSize(16);name.setPadding(MediaListStyle.iconGap(name),0,pad,0);
   name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER_VERTICAL);AudioFileDuration.addTitle(row,name,entry);
   SearchSourceIcon sourceIcon=showSearchSource()?SearchSourceIcon.forUri(entry.uri):null;
   boolean playable=!entry.folder&&!entry.image();
   boolean playing=playable&&(actions.playing(entry)||CastPlayback.playingLocal(getContext(),entry.uri));
   return finishRow(row,name,entry.uri,playable&&remembersProgress()&&!PlaybackHistory.music(entry),playing,sourceIcon);
  }
  private View folderRow(String title){
   TextView label=new TextView(getContext());
   label.setText(title);
   label.setTextColor(Color.WHITE);
   label.setTextSize(16);
   label.setGravity(Gravity.CENTER_VERTICAL);
   MediaListStyle.playableRow(label);
   android.graphics.drawable.Drawable folder=getContext().getDrawable(R.drawable.ic_folder);
   int size=Math.round(40*getResources().getDisplayMetrics().density);
   folder.setBounds(0,0,size,size);
   label.setCompoundDrawablesRelative(folder,null,null,null);
   label.setCompoundDrawablePadding(MediaListStyle.iconGap(label));
   label.setLayoutParams(new AbsListView.LayoutParams(-1,MediaRowHeight.pixels(label)));
   return label;
  }
  private View streamRow(Library.Entry entry){
   LinearLayout row=new LinearLayout(getContext());
   row.setGravity(Gravity.CENTER_VERTICAL);
   MediaListStyle.playableRow(row);
   int size=Math.round(40*getResources().getDisplayMetrics().density);
   ImageView thumbnail=new ImageView(getContext());
   row.addView(thumbnail,new LayoutParams(size,size));
   Library.Source source=actions.library().findSource(entry.sourceId);
   int fallback=MediaFallback.streamIcon(entry.channel);
   com.bumptech.glide.Glide.with(thumbnail).load(LogoRequests.model(entry.channel.logoUrl,source==null?null:source.server))
    .override(size,size).fitCenter().dontAnimate().placeholder(fallback).error(fallback).into(thumbnail);
   TextView name=new TextView(getContext());
   String programme=entry.channel.kind==Playlist.Kind.TV?actions.programme(entry):"";
   String title=favoriteTitle(FavoriteLists.of(entry),entry.channel.name);
   name.setText(programme.isEmpty()?title:title+"\n"+programme);
   name.setTextColor(Color.WHITE);
   name.setTextSize(16);
   name.setMaxLines(2);
   name.setEllipsize(android.text.TextUtils.TruncateAt.END);
   name.setPadding(MediaListStyle.iconGap(name),0,0,0);
   row.addView(name,new LayoutParams(0,-2,1));
   return finishRow(row,name,entry.channel.url,entry.channel.kind!=Playlist.Kind.TV&&entry.channel.seriesId==null,actions.playingStream(entry),
    showSearchSource()?SearchSourceIcon.INTERNET:null);
  }
  private View finishRow(LinearLayout row,TextView name,String key,boolean playable,boolean playing,SearchSourceIcon sourceIcon){
   NowPlayingIndicator.show(NowPlayingIndicator.addTo(row),playing);
   name.setTypeface(null,playing?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);
   if(sourceIcon!=null)sourceIcon.appendTo(row);
   row.setLayoutParams(new AbsListView.LayoutParams(-1,MediaRowHeight.pixels(name)));
   return ProgressRows.wrap(row,key,playable);
  }
  private boolean showSearchSource(){
   return !favorites&&openSeries==null&&SearchQuery.ready(search.getText());
  }

 }
}
