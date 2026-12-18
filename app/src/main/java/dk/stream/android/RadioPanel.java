package dk.stream.android;

import android.content.*;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.bumptech.glide.Glide;
import java.util.*;
import java.util.concurrent.*;


@android.annotation.SuppressLint("ViewConstructor")
@androidx.media3.common.util.UnstableApi
public final class RadioPanel extends LinearLayout {
 public interface LibrarySource {Library get();}
 public interface Save {boolean apply(Runnable mutation);}
 private final LibrarySource library;
 private final Save save;
 private final Runnable beforePlay;
 private final LocalChannelLogos logos;
 private final RadioBrowser browser;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Handler main=new Handler(Looper.getMainLooper());
 private final FavoriteListView list;
 private final TextView title,message,playbackError;
 private final PlayingRowScroll playingRowScroll;
 void scrollToPlayingRow(){playingRowScroll.enter();}
 private final EditText search;
 private final FolderBrowseHeading countryHeading;
 private Runnable clearPageQuery=()->{};
 private int countryIndex=-1;
 private static final String[] COUNTRY_NAMES={"Danmark","England","USA"};
 private final Adapter adapter=new Adapter();
 private List<RadioStation> stations=new ArrayList<>(),visible=new ArrayList<>();
 private boolean favorites,loading,loaded,closed,headingManaged;
 private String markedStation="";
 private static final String[] COUNTRIES={"DK","GB","US"};
 private final Runnable tick=new Runnable() {public void run() {if(closed || !isAttachedToWindow()) return;updatePlayback();postDelayed(this,1000);}};
 public RadioPanel(Context context,LibrarySource library,Save save,Runnable beforePlay) {this(context,library,save,beforePlay,null);}
 RadioPanel(Context context,LibrarySource library,Save save,Runnable beforePlay,RadioBrowser browser) {
  super(context);this.library=library;this.save=save;this.beforePlay=beforePlay;this.browser=browser;logos=LocalChannelLogos.load(context);setOrientation(VERTICAL);
  worker.execute(()->{List<RadioStation> cached=CarRadioCatalog.readCache(context);main.post(()->{if(closed||loading||loaded)return;stations=cached;loaded=true;filter();refreshIfStale();});});
  title=text("",20);title.setTypeface(null,android.graphics.Typeface.BOLD);addView(title);
  search=new ClearableSearchEditText(context);search.setSingleLine();search.setHint(R.string.search_hint);addView(search,new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
  search.addTextChangedListener(new android.text.TextWatcher() {public void beforeTextChanged(CharSequence s,int a,int c,int f) { }public void onTextChanged(CharSequence s,int a,int b,int c) {filter();}public void afterTextChanged(android.text.Editable e) { }});
  message=text("",13);message.setTextColor(Color.LTGRAY);addView(message);
  countryHeading=new FolderBrowseHeading(context,()->back());
  addView(countryHeading);
  list=new FavoriteListView(context);MediaListStyle.apply(list);addView(list,new LayoutParams(-1,0,1));list.setAdapter(adapter);
  playingRowScroll=new PlayingRowScroll(list,adapter,row->row instanceof RadioStation station&&station.id.equals(markedStation));
  list.setOnItemClickListener((parent,view,position,id)->{
   if(folderList()){
    countryIndex=position;
    playingRowScroll.enter();
    PlaybackKeyboard.hide(getContext());
    filter();
   }else play(visible.get(position),visible);
  });
  list.setFavoriteListener(new FavoriteListView.Listener() {
   public boolean enabled() {return folderList()||!visible.isEmpty();}
   public boolean canReorder(){return favorites&&search.getText().toString().trim().isEmpty();}
   public void showActions(int position,View anchor) {
    if(folderList()){
     if(position>=0&&position<COUNTRY_NAMES.length)MediaDetails.folder(context,anchor,UiText.text(COUNTRY_NAMES[position]));
     return;
    }
    if(position<0||position>=visible.size()) return;RadioStation station=visible.get(position);PopupMenu menu=new StablePopupMenu(context,anchor);
    boolean favorite=library.get().findRadio(station.id)!=null;
    if(favorites){
     FavoriteLists.Item entry=FavoriteLists.of(station);
     MediaDownloads.addFavorite(menu,getContext(),entry);
     List<FavoriteLists.Item> order=new ArrayList<>();
     for(RadioStation saved:library.get().radioFavorites)order.add(FavoriteLists.of(saved));
     FavoriteLists.sort(library.get(),"Radio",order,FavoriteLists.Item::key);
     FavoritePicker.addReorderActions(menu,order,entry,direction->{
      if(save.apply(()->FavoriteLists.move(library.get(),"Radio",order,entry,direction)))filter();
     });
    }
    if(favorite)menu.getMenu().add(0,1,MediaMenuOrder.RENAME,R.string.rename_radio).setOnMenuItemClickListener(item->{rename(station);return true;});
    menu.getMenu().add(0,0,MediaMenuOrder.FAVORITE,FavoritePicker.actionLabel(context,favorite,FavoriteLists.displayName("Radio")))
     .setOnMenuItemClickListener(item->{
      FavoriteLists.Item entry=FavoriteLists.of(station);
      if(save.apply(()->{
       if(favorite)FavoriteLists.remove(library.get(),entry);
       else FavoriteLists.assign(library.get(),entry,"Radio");
      }))filter();
      return true;
     });
    MediaDetails.add(menu,context,station);
    menu.show();
   }
   public void move(int from,int to) {RadioStation station=visible.remove(from);visible.add(to,station);adapter.notifyDataSetChanged();}
   public void commit() {List<RadioStation> order=new ArrayList<>(visible);save.apply(()->{library.get().reorderRadio(order);List<FavoriteLists.Item> items=new ArrayList<>();for(RadioStation entry:order)items.add(FavoriteLists.of(entry));FavoriteLists.saveOrder(library.get(),"Radio",items);});filter();}
   public void cancel() {filter();}
  });
  playbackError=text("",13);playbackError.setVisibility(GONE);addView(playbackError);
 }
 private int dp(int value) {return Math.round(value*getResources().getDisplayMetrics().density);}
 private TextView text(String value,int size) {TextView view=new TextView(getContext());view.setText(value);view.setTextSize(size);view.setTextColor(Color.WHITE);view.setPadding(dp(4),dp(6),dp(4),dp(6));return view;}
 public void open(boolean favorites) {playingRowScroll.enter();list.cancelFavoriteGesture();this.favorites=favorites;countryIndex=-1;search.setText("");filter();updatePlayback();refreshIfStale();}
 private static final long REFRESH_INTERVAL=java.util.concurrent.TimeUnit.HOURS.toMillis(6);
 private boolean refreshSucceeded;
 private long lastRefreshAttempt;
 private String attemptedSource="";
 private final List<java.util.concurrent.FutureTask<Boolean>> refreshRequests=new ArrayList<>();
 void refreshIfStale(){
  if(!loaded)return;
  String current=library.get().radioApiUrl;
  if(current.equals(attemptedSource)&&System.currentTimeMillis()-lastRefreshAttempt<java.util.concurrent.TimeUnit.MINUTES.toMillis(15))return;
  if(!current.equals(cachedSource())||stations.isEmpty()||CarRadioCatalog.cacheAge(getContext())>=REFRESH_INTERVAL)load();
 }
 private android.content.SharedPreferences cacheSettings(){return getContext().getSharedPreferences("radio_catalog",Context.MODE_PRIVATE);}
 private String cachedSource(){
  return cacheSettings().getString("source",RadioBrowser.DEFAULT);
 }
 void sourceChanged(){load();}
 java.util.concurrent.Future<Boolean> refreshStations(){
  java.util.concurrent.FutureTask<Boolean> result=new java.util.concurrent.FutureTask<>(()->refreshSucceeded);
  refreshRequests.add(result);
  load();
  return result;
 }
 void favoritesChanged(){filter();}
 private void load() {
  if(loading||closed)return;
  loading=true;
  lastRefreshAttempt=System.currentTimeMillis();
  filter();
  String source=library.get().radioApiUrl;
  attemptedSource=source;
  RadioBrowser activeBrowser=browser==null?new RadioBrowser(source):browser;
  List<RadioStation> previous=source.equals(cachedSource())?new ArrayList<>(stations):Collections.emptyList();
  worker.execute(()->{
   List<RadioStation> result=new ArrayList<>();
   int failures=0;
   for(String country:COUNTRIES){
    try{result.addAll(activeBrowser.loadCountry(country));}
    catch(Exception error){
     failures++;
     for(RadioStation station:previous)if(country.equals(station.country))result.add(station);
    }
   }
   int failed=failures;
   main.post(()->{
    loading=false;
    if(closed)return;
    if(!source.equals(library.get().radioApiUrl)){load();return;}
    if(failed<COUNTRIES.length){
     stations=result;
     loaded=true;
     CarRadioCatalog.writeCache(getContext(),result);
     cacheSettings().edit().putString("source",source).apply();
     RadioPlaybackService.refreshCarStartPage();
    }
    filter();
    if(failed==COUNTRIES.length&&!favorites)showMessage(getContext().getString(R.string.radio_failed));
    refreshSucceeded=failed==0;
    for(java.util.concurrent.FutureTask<Boolean> request:refreshRequests)request.run();
    refreshRequests.clear();
   });
  });
 }
 private void filter() {
  title.setVisibility(headingManaged||favorites?GONE:VISIBLE);
  title.setText(favorites?"":getContext().getString(R.string.radio));
  search.setVisibility(headingManaged?GONE:VISIBLE);
  visible=new ArrayList<>();
  String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
  Library settings=library.get();
  countryHeading.show(countryIndex<0?java.util.Collections.emptyList():
   java.util.Collections.singletonList(UiText.text(COUNTRY_NAMES[countryIndex])),index->{});
  if(!folderList()&&!SearchQuery.partial(query)){
   for(RadioStation station:favorites?settings.radioFavorites:stations){
    if(!favorites&&countryIndex>=0&&!COUNTRIES[countryIndex].equals(station.country))continue;
    if(SearchQuery.matches(station.displayName(),query))visible.add(station);
   }
  }
  if(favorites)FavoriteLists.sort(settings,"Radio",visible,entry->FavoriteLists.of(entry).key());
  showMessage("");
  adapter.notifyDataSetChanged();
 }
 void onClearPageQuery(Runnable clear){clearPageQuery=clear;}
 boolean back(){
  if(countryIndex<0)return false;
  playingRowScroll.enter();
  countryIndex=-1;
  clearPageQuery.run();
  search.setText("");
  filter();
  return true;
 }
 private boolean folderList(){return !favorites&&countryIndex<0&&search.getText().toString().trim().isEmpty();}

 private void showMessage(String text) {message.setText(text);message.setVisibility(text.isEmpty()?GONE:VISIBLE);}
 public void play(RadioStation station){play(station,RadioFavoriteNavigation.stations(library.get()));}
 void restoreCountry(int country){
  if(country>=0&&country<COUNTRIES.length){countryIndex=country;filter();}
 }
 private void play(RadioStation station,List<RadioStation> list) {
  RadioFavoriteNavigation.rememberList(list);
  var origin=new PlaybackListOrigin.MainList("Radio",favorites,search.getText().toString(),
   java.util.List.of(),java.util.List.of(),null,countryIndex,0);
  for(RadioStation entry:list)PlaybackListOrigin.remember(entry.url,origin);
  PlaybackListOrigin.remember(station.url,origin);
  Context context=getContext();
  PlaybackKeyboard.hide(context);
  beforePlay.run();
  boolean casting=CastPlayback.connected(context);
  if(casting){
   CastPlayback.playRadio(context,station);
   context.startActivity(AudioPlayerActivity.openingRadio(context,station,true));
  }else {
   androidx.core.content.ContextCompat.startForegroundService(context,RadioPlaybackService.playIntent(context,station));
   postDelayed(this::updatePlayback,300);
  }
 }
 private void updatePlayback(){
  RadioStation cast=CastPlayback.radioStation(getContext());
  String marker=cast==null?RadioPlaybackService.audibleStationId():cast.id;
  if(!marker.equals(markedStation)){
   markedStation=marker;
   adapter.notifyDataSetChanged();
  }
  for(int i=0;i<list.getChildCount();i++)
   if(list.getChildAt(i) instanceof StationRow row)row.updateProgramme(cast);
  String error=RadioPlaybackService.error();
  playbackError.setText(UiText.text(error));
  playbackError.setVisibility(error.isEmpty()?GONE:VISIBLE);
 }

 private final class StationRow extends LinearLayout {
  private final RadioStation station;
  private final TextView programme;
  private String programmeTitle="";

  StationRow(RadioStation station){
   super(RadioPanel.this.getContext());
   this.station=station;
   setGravity(Gravity.CENTER_VERTICAL);
   MediaListStyle.playableRow(this);
   ImageView logo=new ImageView(getContext());
   logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
   addView(logo,new LayoutParams(dp(48),dp(48)));
   String local=logos.find(station.name);
   if(local==null)local=logos.find(station.displayName());
   Glide.with(RadioPanel.this).load(local==null?station.logo:local)
    .signature(com.bumptech.glide.signature.ApplicationVersionSignature.obtain(getContext()))
    .placeholder(R.drawable.ic_music_note).error(R.drawable.ic_music_note)
    .override(dp(96),dp(96)).fitCenter().into(logo);

   LinearLayout labels=new LinearLayout(getContext());
   labels.setOrientation(VERTICAL);
   labels.setPadding(MediaListStyle.iconGap(labels),0,dp(6),0);
   TextView name=new TextView(getContext());
   name.setText(station.displayName());
   name.setTextSize(16);
   name.setTextColor(Color.WHITE);
   name.setSingleLine();
   name.setEllipsize(android.text.TextUtils.TruncateAt.END);
   labels.addView(name);
   programme=new TextView(getContext());
   programme.setTextSize(13);
   programme.setTextColor(0xFFAAAAAA);
   programme.setSingleLine();
   programme.setEllipsize(android.text.TextUtils.TruncateAt.END);
   programme.setVisibility(GONE);
   labels.addView(programme);
   addView(labels,new LayoutParams(0,-2,1));

   RadioStation cast=CastPlayback.radioStation(getContext());
   boolean playing=station.id.equals(RadioPlaybackService.audibleStationId())||cast!=null&&station.id.equals(cast.id);
   NowPlayingIndicator.show(NowPlayingIndicator.addTo(this),playing);
   name.setTypeface(null,playing?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);
   updateProgramme(cast);
  }

  void updateProgramme(RadioStation cast){
   String title=RadioPlaybackService.displayProgramme(station);
   if(title.isEmpty()&&cast!=null&&station.id.equals(cast.id)&&!DrRadioGuide.programmeExpired(station))
    title=CastPlayback.radioProgramme(getContext());
   if(programmeTitle.equals(title))return;
   programmeTitle=title;
   programme.setText(title);
   programme.setVisibility(title.isEmpty()?GONE:VISIBLE);
  }
 }

 private void rename(RadioStation station) {
  EditText name=new EditText(getContext());name.setSingleLine();name.setText(station.displayName());
  AlertDialog dialog=new AlertDialog.Builder(getContext()).setTitle(R.string.rename_radio).setView(name).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.save_source,null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(name.getText().toString().trim().isEmpty()) {name.setError(getContext().getString(R.string.rename_radio));return;}if(save.apply(()->library.get().renameRadio(station.id,name.getText().toString()))) {dialog.dismiss();filter();}}));dialog.show();
 }
 public void setSearchQuery(String value){search.setText(value);}
 public void setHeadingManaged(boolean value){headingManaged=value;title.setVisibility(value||favorites?GONE:VISIBLE);search.setVisibility(value?GONE:VISIBLE);}
 public void close() {closed=true;for(java.util.concurrent.FutureTask<Boolean> request:refreshRequests)request.cancel(false);refreshRequests.clear();worker.shutdownNow();removeCallbacks(tick);main.removeCallbacksAndMessages(null);}
 @Override protected void onAttachedToWindow() {super.onAttachedToWindow();removeCallbacks(tick);post(tick);}
 @Override protected void onWindowVisibilityChanged(int visibility){
  super.onWindowVisibilityChanged(visibility);
  if(visibility==VISIBLE&&list!=null&&!closed)updatePlayback();
 }
 @Override protected void onDetachedFromWindow() {removeCallbacks(tick);super.onDetachedFromWindow();}
 private final class Adapter extends BaseAdapter {
  public int getCount() {return folderList()?COUNTRIES.length:visible.size();}public Object getItem(int position) {return folderList()?COUNTRY_NAMES[position]:visible.get(position);}public long getItemId(int position) {return position;}
  private View countryRow(int position){
   LinearLayout row=new LinearLayout(getContext());
   row.setGravity(Gravity.CENTER_VERTICAL);
   MediaListStyle.playableRow(row);
   ImageView folder=new ImageView(getContext());
   folder.setImageResource(R.drawable.ic_folder);
   row.addView(folder,new LayoutParams(dp(40),dp(40)));
   TextView label=text(UiText.text(COUNTRY_NAMES[position]),16);
   label.setPadding(MediaListStyle.iconGap(label),label.getPaddingTop(),label.getPaddingRight(),label.getPaddingBottom());
   row.addView(label,new LayoutParams(0,-2,1));
   return row;
  }
  public View getView(int position,View recycled,ViewGroup parent) {
   if(folderList())return countryRow(position);
   StationRow row=new StationRow(visible.get(position));
   if(!favorites&&SearchQuery.ready(search.getText()))SearchSourceIcon.INTERNET.appendTo(row);
   row.setAlpha(list.isPicked(position)?0.6f:1f);return row;
  }
 }
}
