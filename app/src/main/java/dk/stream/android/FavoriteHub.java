package dk.stream.android;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

@android.annotation.SuppressLint("ViewConstructor")
@androidx.media3.common.util.UnstableApi
final class FavoriteHub extends LinearLayout {
 private static final int HOME_BUTTON_GAP_DP=8;
 interface Actions {default void folderSearchChanged(String query){}default void playRecent(LocalMedia item){}Library library();boolean save(Runnable change);void play(FavoriteLists.Item item,List<LocalMedia> queue);boolean playing(FavoriteLists.Item item);void navigation(boolean back);void openMenu();default void openMusic(){}default void home(){}default void openPage(String name){}default String programme(Library.Entry entry){return "";}}
 private final RecursiveMediaSearch treeSearch;
 private final ImageButton back;private final Actions actions;private final LinearLayout home,homeRecent,body,navigation;private final TextView title;private final SpacedRadioGroup kind;private final RadioButton[] kindOptions=new RadioButton[3];private int selectedKind;private final EditText search;private final ListView list;
 private final ArrayList<FavoriteLists.Item> visible=new ArrayList<>();private final ArrayDeque<String> parentQueries=new ArrayDeque<>();private final ArrayDeque<LocalMedia> folders=new ArrayDeque<>();private final List<LocalMedia> children=new ArrayList<>();
 private final ExecutorService worker=Executors.newSingleThreadExecutor();private final Adapter adapter=new Adapter();private String category="";private int generation;private boolean closed,headingManaged;
 private final PlayingRowScroll playingRowScroll;
 private String homeRecentSnapshot;
 private List<String> homeRecentKeys=List.of();
 void scrollToPlayingRow(){playingRowScroll.enter();}
 private final Runnable tick=new Runnable(){public void run(){if(!closed){if(isHome())refreshHomeRecents();else adapter.notifyDataSetChanged();postDelayed(this,1000);}}};
 FavoriteHub(Context context,Actions actions){super(context);this.actions=actions;treeSearch=new RecursiveMediaSearch(context,this::refresh);setOrientation(VERTICAL);
  home=new FavoriteHomeLayout(context);home.setPadding(0,dp(12),0,dp(HOME_BUTTON_GAP_DP));addView(home,new LayoutParams(-1,0,1));
  homeRecent=new LinearLayout(context);
  homeRecent.setOrientation(VERTICAL);
  homeRecent.setVisibility(GONE);
  addView(homeRecent,new LayoutParams(-1,-2));
  rebuildHome();
  body=new LinearLayout(context);body.setOrientation(VERTICAL);addView(body,new LayoutParams(-1,-1));back=new ImageButton(context);back.setImageResource(R.drawable.ic_back);back.setContentDescription(UiText.text("Tilbage"));back.setBackgroundColor(Color.TRANSPARENT);navigation=new LinearLayout(context);navigation.setGravity(Gravity.CENTER_VERTICAL);body.addView(navigation,new LayoutParams(-1,-2));navigation.addView(back,new LayoutParams(dp(48),dp(48)));back.setOnClickListener(view->{if(!folders.isEmpty())back();else actions.home();});
  title=new androidx.appcompat.widget.AppCompatTextView(context);title.setTextColor(Color.WHITE);title.setTextSize(28);title.setTypeface(null,Typeface.BOLD);title.setCompoundDrawablePadding(MediaListStyle.iconGap(title));BrowsePath.fit(title,28);navigation.addView(title,new LayoutParams(0,-2,1));
  navigation.addView(HomeNavigationButton.create(context,actions::home));
  kind=new SpacedRadioGroup(context);String[] kinds={"TV","Film","Serier"};for(int i=0;i<kinds.length;i++){RadioButton option=new RadioButton(context);option.setId(View.generateViewId());option.setText(UiText.text(kinds[i]));option.setTextColor(Color.WHITE);option.setTextSize(16);kindOptions[i]=option;kind.addChoice(option,ViewGroup.LayoutParams.WRAP_CONTENT);}kindOptions[0].setChecked(true);body.addView(kind,new LayoutParams(-1,-2));kind.setOnCheckedChangeListener((group,id)->{for(int i=0;i<kindOptions.length;i++)if(kindOptions[i].getId()==id)selectedKind=i;refresh();});
  search=new ClearableSearchEditText(context);search.setSingleLine();search.setHint(UiText.text("Søg"));body.addView(search,new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){refresh();}public void afterTextChanged(android.text.Editable s){}});
  list=new ListView(context);MediaListStyle.apply(list);list.setAdapter(adapter);playingRowScroll=new PlayingRowScroll(list,adapter,row->row instanceof FavoriteLists.Item item&&actions.playing(item));body.addView(list,new LayoutParams(-1,0,1));list.setOnItemClickListener((p,v,position,id)->{FavoriteLists.Item item=visible.get(position);if(item.file!=null&&item.file.folder){parentQueries.addLast(search.getText().toString());folders.add(item.file);search.setText("");actions.folderSearchChanged("");PlaybackKeyboard.hide(getContext());loadFolder();}else actions.play(item,queue());});
  list.setOnItemLongClickListener((p,v,position,id)->{FavoriteLists.Item item=visible.get(position);PopupMenu menu=new StablePopupMenu(context,v);if(category.equals("Podcast")){addPodcastActions(menu,item);addFavoriteActions(menu,item);MediaDetails.add(menu,context,item);menu.show();return true;}MediaDownloads.addFavorite(menu,getContext(),item);if(!category.equals("Cloud")&&!category.equals("Lokale filer"))FavoritePicker.podcast(context,menu,actions.library(),actions::save,item,this::refresh);int tv=tvListIndex();
   String page=category.equals("Streaming")?new String[]{"TV","Film","Serier"}[selectedKind]:category;
   String listName=tv>0?"TV Backupliste "+tv:FavoriteLists.displayName(page);
   boolean saved=item.file!=null?FavoriteLists.isInList(actions.library(),item,page)
    :tv>=0&&item.stream!=null?(TvFavorites.mask(actions.library(),item.stream)&(1<<tv))!=0
    :FavoriteLists.contains(actions.library(),item);
   menu.getMenu().add(0,0,MediaMenuOrder.FAVORITE,FavoritePicker.actionLabel(context,saved,listName)).setOnMenuItemClickListener(choice->{if(saved){actions.save(()->{if(tv>=0&&item.stream!=null&&item.stream.channel.kind==Playlist.Kind.TV)TvFavorites.remove(actions.library(),item.stream,tv);else if(item.file!=null)FavoriteLists.remove(actions.library(),item,page);else FavoriteLists.remove(actions.library(),item);});refresh();}else FavoritePicker.show(context,actions.library(),actions::save,item,this::refresh);return true;});if(saved)menu.getMenu().add(0,0,MediaMenuOrder.CHOOSE_LIST,UiText.text(item.stream!=null&&item.stream.channel.kind==Playlist.Kind.TV?"Vælg TV-favoritlister":"Vælg favoritliste")).setOnMenuItemClickListener(choice->{FavoritePicker.show(context,actions.library(),actions::save,item,this::refresh);return true;});if(saved)addFavoriteActions(menu,item);MediaDetails.add(menu,context,item);menu.show();return true;});showHome();
 }
 private String orderList(){
  int tv=tvListIndex();
  if(tv>=0)return "TV "+(tv+1);
  return category.equals("Streaming")?new String[]{"TV","Film","Serier"}[selectedKind]:category;
 }
 private void addFavoriteActions(PopupMenu menu,FavoriteLists.Item item){
  String listName=orderList();
  Library library=actions.library();
  List<FavoriteLists.Item> order=FavoriteLists.orderedItems(library,listName);
  if(order.stream().noneMatch(entry->entry.key().equals(item.key())))return;
  FavoritePicker.addReorderActions(menu,order,item,direction->{
   if(actions.save(()->FavoriteLists.move(library,listName,order,item,direction)))refresh();
  });
  if(item.radio==null)FavoritePicker.addRename(menu,getContext(),library,listName,item,actions::save,this::refresh);
  else FavoritePicker.addRename(menu,getContext(),item.name(),name->{
   if(actions.save(()->library.renameRadio(item.radio.id,name)))refresh();
  });
 }
 private String favoriteTitle(FavoriteLists.Item item){
  return FavoriteLists.name(actions.library(),orderList(),item,item.name());
 }
 private void addPodcastActions(PopupMenu menu,FavoriteLists.Item item){
  Library library=actions.library();
  if(FavoriteLists.isInList(library,item,"Podcast")){
   menu.getMenu().add(0,0,MediaMenuOrder.FAVORITE,FavoritePicker.actionLabel(getContext(),true,FavoriteLists.displayName("Podcast"))).setOnMenuItemClickListener(choice->{
    if(actions.save(()->FavoriteLists.remove(library,item,"Podcast")))refresh();
    return true;
   });
  }
  MediaDownloads.addFavorite(menu,getContext(),item);
 }
 void rebuildHome(){home.removeAllViews();for(String name:actions.library().favoriteHomeOrder){if(actions.library().hiddenHomeButtons.contains(name))continue;int icon=HomePageIcons.index(name);Button button=new FavoriteHomeButton(getContext(),name,icon);LayoutParams params=new LayoutParams(-1,0,1);params.topMargin=dp(HOME_BUTTON_GAP_DP);home.addView(button,params);button.setOnClickListener(view->actions.openPage(name));button.setOnLongClickListener(view->{int index=actions.library().favoriteHomeOrder.indexOf(name);PopupMenu menu=new StablePopupMenu(getContext(),view);menu.getMenu().add(0,0,MediaMenuOrder.MOVE_UP,UiText.text("Flyt op")).setEnabled(index>0).setOnMenuItemClickListener(item->{if(actions.save(()->actions.library().moveFavoriteHome(name,-1)))rebuildHome();return true;});menu.getMenu().add(0,0,MediaMenuOrder.MOVE_DOWN,UiText.text("Flyt ned")).setEnabled(index>=0&&index<actions.library().favoriteHomeOrder.size()-1).setOnMenuItemClickListener(item->{if(actions.save(()->actions.library().moveFavoriteHome(name,1)))rebuildHome();return true;});menu.show();return true;});}refreshHomeRecents();}
 private void refreshHomeRecents(){
  if(!isHome()||!actions.library().showHomeRecents){
   homeRecent.setVisibility(GONE);
   homeRecentSnapshot=null;
   return;
  }
  String snapshot=RecentPlayback.homeSnapshot(getContext());
  var items=RecentPlayback.unfinishedHome(getContext(),snapshot);
  List<String> keys=new ArrayList<>(items.size());
  for(LocalMedia file:items)keys.add(file.uri);
  if(snapshot.equals(homeRecentSnapshot)&&keys.equals(homeRecentKeys))return;
  homeRecentSnapshot=snapshot;
  homeRecentKeys=keys;
  homeRecent.removeAllViews();
  homeRecent.setVisibility(items.isEmpty()?GONE:VISIBLE);
  if(items.isEmpty())return;
  TextView heading=text(getContext().getString(R.string.recent_audio_heading),16);
  heading.setTypeface(null,Typeface.BOLD);
  homeRecent.addView(heading);
  for(LocalMedia entry:items){
   FavoriteLists.Item item=FavoriteLists.of(entry);
   View row=mediaRow(item,item.name(),true);
   row.setForeground(getContext().getDrawable(R.drawable.media_row_pressed));
   LayoutParams params=new LayoutParams(-1,row.getLayoutParams().height);
   params.topMargin=dp(6);
   homeRecent.addView(row,params);
   row.setOnClickListener(view->actions.playRecent(entry));
  }
 }

 private int dp(int size){return Math.round(size*getResources().getDisplayMetrics().density);}
 private TextView text(String label,int size){TextView view=new TextView(getContext());view.setText(label);view.setTextColor(Color.WHITE);view.setTextSize(size);return view;}
 void selectStreamingKind(int value){if(value>=0&&value<kindOptions.length)kind.check(kindOptions[value].getId());}
 void showHome(){treeSearch.clear();rebuildHome();generation++;category="";folders.clear();parentQueries.clear();home.setVisibility(VISIBLE);body.setVisibility(GONE);refreshHomeRecents();actions.navigation(false);}
 void showList(String name){playingRowScroll.enter();generation++;category=name;folders.clear();parentQueries.clear();home.setVisibility(GONE);refreshHomeRecents();body.setVisibility(VISIBLE);search.setText("");refresh();}
 int tvListIndex(){return category.matches("TV [234]")?Integer.parseInt(category.substring(3))-1:category.equals("Streaming")&&selectedKind==0?0:-1;}
 void showTvList(int index){selectStreamingKind(0);showList(index==0?"Streaming":"TV "+(index+1));}
 boolean canBack(){return !category.isEmpty();}
 boolean isHome(){return category.isEmpty();}
 void back(){if(!backFromFolder())showHome();}
 boolean backFromFolder(){
  if(folders.isEmpty())return false;
  goToFolderCount(folders.size()-1);
  return true;
 }
 private void goToFolderCount(int count){
  String previous=null;
  while(folders.size()>count){
   folders.removeLast();
   previous=parentQueries.pollLast();
  }
  search.setText(previous==null?"":previous);
  actions.folderSearchChanged(search.getText().toString());
  if(!folders.isEmpty())loadFolder();else{generation++;refresh();}
 }
 List<FavoriteLists.Item> videoQueue(){
  List<FavoriteLists.Item> queue=new ArrayList<>();
  for(FavoriteLists.Item item:visible){
   if(item.stream!=null?item.stream.channel.seriesId==null:
    item.file!=null&&!item.file.folder&&!item.file.audio()&&!item.file.image())queue.add(item);
  }
  return queue;
 }
 private List<LocalMedia> queue(){List<LocalMedia> queue=new ArrayList<>();for(FavoriteLists.Item item:visible)if(item.file!=null)queue.add(item.file);return queue;}
 private void loadFolder(){playingRowScroll.enter();int request=++generation;LocalMedia folder=folders.peekLast();children.clear();refresh();PcloudAccount account=actions.library().pcloud;worker.execute(()->{try{List<LocalMedia> result;if(PcloudDocument.is(folder.uri)){WebDavClient client=new WebDavClient(account);try{result=new ArrayList<>();for(WebDavClient.Entry entry:client.listCached(PcloudDocument.url(account,folder.uri)))result.add(entry.media(account));}finally{client.cancel();}}else result=LocalMedia.children(getContext(),folder);Collections.sort(result,NaturalNameOrder.MEDIA);post(()->{if(!closed&&request==generation){children.clear();children.addAll(result);refresh();}});}catch(Exception error){post(()->{if(!closed&&request==generation)UiText.toast(getContext(),"Mappen kunne ikke åbnes.",Toast.LENGTH_LONG).show();});}});}
 void refresh(){if(list==null||category.isEmpty())return;boolean folder=!folders.isEmpty();int verticalPadding=folder?dp(8):0;navigation.setPadding(0,verticalPadding,0,verticalPadding);navigation.setMinimumHeight(getResources().getDimensionPixelSize(R.dimen.page_heading_height)+verticalPadding*2);navigation.setVisibility(folder||!headingManaged?VISIBLE:GONE);back.setVisibility(folder?VISIBLE:GONE);if(folder){BrowsePath.show(title,BrowsePath.names(folders),index->goToFolderCount(index+1));}else{BrowsePath.show(title,Collections.emptyList(),index->{});title.setText(UiText.text(category.equals("Streaming")?new String[]{"TV","Film","Serier"}[selectedKind]:category.matches("TV [234]")?"TV Backupliste "+(Integer.parseInt(category.substring(3))-1):category));}if(folder)title.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_folder,0,0,0);
  else if(!headingManaged){
   String page=category.equals("Streaming")?new String[]{"TV","Film","Serier"}[selectedKind]:category.matches("TV [234]")?"TV":category;
   HomePageIcons.showInHeading(title,page);
  }
  kind.setVisibility(GONE);search.setVisibility(!headingManaged&&(folder||category.equals("Podcast")||category.equals("Musik"))?VISIBLE:GONE);String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);visible.clear();List<FavoriteLists.Item> entries=new ArrayList<>();if(folder){for(LocalMedia child:children)entries.add(FavoriteLists.of(child));}else if(category.equals("Streaming")&&selectedKind==0)entries=FavoriteLists.streamingItems(actions.library(),"TV");else entries=FavoriteLists.items(actions.library(),category);if(!folder&&category.equals("Podcast")&&SearchQuery.ready(query)){List<LocalMedia> roots=new ArrayList<>();for(FavoriteLists.Item item:FavoriteLists.items(actions.library(),category))if(item.file!=null)roots.add(item.file);entries.clear();for(LocalMedia file:treeSearch.search(query,roots,actions.library().pcloud))entries.add(FavoriteLists.of(file));}else treeSearch.clear();if(!SearchQuery.partial(query))for(FavoriteLists.Item item:entries){if(!folder&&category.equals("Streaming")&&item.file==null&&item.kind(actions.library()).ordinal()!=selectedKind)continue;if(SearchQuery.matches(favoriteTitle(item),query))visible.add(item);}if(!folder&&query.isEmpty())FavoriteLists.sort(actions.library(),orderList(),visible,FavoriteLists.Item::key);adapter.notifyDataSetChanged();actions.navigation(true);}
 void setSearchQuery(String value){search.setText(value);}
 void setHeadingManaged(boolean value){headingManaged=value;refresh();}
 void programmeChanged(){adapter.notifyDataSetChanged();}
 void close(){closed=true;treeSearch.close();generation++;worker.shutdownNow();removeCallbacks(tick);}
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();post(tick);}
 @Override protected void onDetachedFromWindow(){removeCallbacks(tick);super.onDetachedFromWindow();}
 private final class Adapter extends BaseAdapter {
  public int getCount(){return visible.size();}public FavoriteLists.Item getItem(int p){return visible.get(p);}public long getItemId(int p){return p;}
  public View getView(int p,View old,ViewGroup parent){
   FavoriteLists.Item item=getItem(p);
   return mediaRow(item,favoriteTitle(item),false);
  }
 }

 private View mediaRow(FavoriteLists.Item item,String title,boolean recent){
  LinearLayout row=new LinearLayout(getContext());
  row.setGravity(Gravity.CENTER_VERTICAL);
  MediaListStyle.playableRow(row);
  ImageView image=new ImageView(getContext());
  image.setScaleType(ImageView.ScaleType.FIT_CENTER);
  row.addView(image,new LayoutParams(dp(48),dp(48)));
  LocalMedia file=item.file;
  Object model=null;
  int fallback;
  if(file!=null){
   fallback=MediaFallback.icon(file);
   if(file.audio()&&!file.folder){
    if(!file.podcastCoverKey.isEmpty())model=PodcastFolderCovers.playbackCover(getContext(),file);
    else{
     model=PlaybackArtwork.audioFileModel(file);
     if(model==null&&!file.artwork.isEmpty())model=file.artwork;
    }
   }else if(!file.folder&&!file.image())model=file;
  }else if(item.radio!=null){
   fallback=R.drawable.ic_music_note;
   model=PlaybackArtwork.radioModel(getContext(),item.radio);
  }else{
   var channel=item.stream.channel;
   fallback=MediaFallback.streamIcon(channel);
   if(channel.seriesId==null){
    String bundled=LocalChannelLogos.load(getContext()).find(channel.name);
    Library.Source source=actions.library().findSource(item.stream.sourceId);
    model=bundled!=null?bundled:LogoRequests.model(channel.logoUrl,source==null?null:source.server);
   }
  }
  image.setImageResource(fallback);
  if(file!=null&&file.image())PictureThumbnails.load(image,file.uri,dp(96));
  else if(model!=null)com.bumptech.glide.Glide.with(this).load(model).placeholder(fallback)
   .error(fallback).override(dp(96),dp(96)).fitCenter().into(image);

  String programme=item.stream!=null&&item.kind(actions.library())==Playlist.Kind.TV?actions.programme(item.stream):"";
  LinearLayout labels=new LinearLayout(getContext());
  labels.setOrientation(VERTICAL);
  labels.setGravity(Gravity.CENTER_VERTICAL);
  labels.setPadding(MediaListStyle.iconGap(labels),0,0,0);
  row.addView(labels,new LayoutParams(0,-2,1));
  TextView label=text(title,16);
  label.setMaxLines(!recent&&programme.isEmpty()&&!AudioFileDuration.applies(file)?2:1);
  label.setEllipsize(android.text.TextUtils.TruncateAt.END);
  labels.addView(label,new LayoutParams(-1,-2));
  boolean playing=actions.playing(item);
  label.setTypeface(null,playing?Typeface.BOLD:Typeface.NORMAL);
  if(!programme.isEmpty()){
   label.setIncludeFontPadding(false);
   TextView details=text(programme,13);
   details.setTextColor(0xFFAAAAAA);
   details.setIncludeFontPadding(false);
   details.setMaxLines(recent?1:Integer.MAX_VALUE);
   details.setEllipsize(recent?android.text.TextUtils.TruncateAt.END:null);
   details.setTypeface(null,playing?Typeface.BOLD:Typeface.NORMAL);
   labels.addView(details,new LayoutParams(-1,-2));
  }
  AudioFileDuration.addDuration(labels,file);
  NowPlayingIndicator.show(NowPlayingIndicator.addTo(row),playing);
  int minimum=MediaRowHeight.pixels(label);
  row.setMinimumHeight(minimum);
  row.setLayoutParams(new AbsListView.LayoutParams(-1,recent||programme.isEmpty()?minimum:ViewGroup.LayoutParams.WRAP_CONTENT));
  String key=file!=null?file.uri:item.stream!=null?item.stream.channel.url:"";
  boolean eligible=file!=null?!file.folder&&!file.image()&&!file.historyDisabled&&!PlaybackHistory.music(file):
   item.stream!=null&&item.stream.channel.kind!=Playlist.Kind.TV&&item.stream.channel.seriesId==null;
  View wrapped=ProgressRows.wrap(row,key,eligible);
  if(recent)ProgressRows.bind(wrapped,key,eligible,()->actions.playing(item));
  return wrapped;
 }
}
