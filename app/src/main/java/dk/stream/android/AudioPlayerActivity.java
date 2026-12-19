package dk.stream.android;

import android.content.Intent;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.*;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;

/** Full controls for local audio, radio and the current Cast receiver. */
@androidx.media3.common.util.UnstableApi
public final class AudioPlayerActivity extends AppCompatActivity {
 @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){return CastPlayback.volumeKey(this,event)||super.dispatchKeyEvent(event);}
 private TextView title,artist,publicationDate,time;private View podcastIndicator;
 private CastingStatus castingStatus;
 private ImageView artwork;private final PlaybackCoverState coverState=new PlaybackCoverState();
 private SeekBar progress;
 private ImageButton mute,toggle,previous,next,rewind,forward,shuffle,repeat;
 private RadioStation radioStation;private final AudioPrevious audioPrevious=new AudioPrevious();
 private com.google.android.gms.cast.MediaInfo radioCastInfo;
 private Library navigationLibrary=new Library();
 private androidx.mediarouter.app.MediaRouteButton castButton;
 private boolean local,tracking;
 private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 private final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,500);}};
 private boolean filePlayback(){return local||RadioPlaybackService.selectedFile()!=null;}
 private Player player(){return local?LocalAudioService.player():RadioPlaybackService.audioPlayer();}
 private FrameLayout controlBar;
 static android.content.Intent openingFile(android.content.Context context,LocalMedia file,boolean casting){
  return opening(context,file.uri,file.displayName()).putExtra("local",!casting);
 }
 static android.content.Intent openingRadio(android.content.Context context,RadioStation station,boolean casting){
  android.content.Intent intent=opening(context,station.url,station.displayName());
  if(!casting)intent.putExtra("openingRadioId",station.id);
  return intent;
 }
 private static android.content.Intent opening(android.content.Context context,String uri,String title){
  return new android.content.Intent(context,AudioPlayerActivity.class)
      .putExtra("openingUri",uri)
      .putExtra("openingTitle",title)
      .putExtra("openingDeadline",android.os.SystemClock.elapsedRealtime()+30000);
 }
 private boolean waitingForSelection(RemoteMediaClient remote,Player player){
  String uri=getIntent().getStringExtra("openingUri");
  if(uri==null)return false;
  String radioId=getIntent().getStringExtra("openingRadioId");
  boolean ready;
  if(radioId!=null){
   RadioStation station=RadioPlaybackService.selectedStation();
   ready=station!=null&&radioId.equals(station.id);
  }else if(local){
   LocalMedia file=LocalAudioService.current();
   ready=file!=null&&uri.equals(file.uri)&&player!=null&&player.getPlaybackState()!=Player.STATE_IDLE;
  }else ready=remote!=null&&uri.equals(CastPlayback.historyKey(this));
  if(ready){getIntent().removeExtra("openingUri");return false;}
  if(android.os.SystemClock.elapsedRealtime()>=getIntent().getLongExtra("openingDeadline",0)){
   UiText.toast(this,"Afspilningen kunne ikke startes.",android.widget.Toast.LENGTH_LONG).show();
   finish();
   return true;
  }
  title.setText(getIntent().getStringExtra("openingTitle"));
  artwork.setVisibility(View.GONE);
  artist.setVisibility(View.GONE);
  publicationDate.setVisibility(View.GONE);
  progress.setVisibility(View.GONE);
  podcastIndicator.setVisibility(View.GONE);
  controlBar.setVisibility(View.GONE);
  time.setText(UiText.text("Åbner …"));
  return true;
 }
 private RemoteMediaClient remote(){return CastPlayback.hasMedia(this)||radioCastInfo!=null?CastPlayback.remote(this):null;}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){public void handleOnBackPressed(){if(isTaskRoot())startActivity(new android.content.Intent(AudioPlayerActivity.this,MainActivity.class).putExtra("favoritesHome",true));finish();}});try{navigationLibrary=new LibraryStore(this).load();}catch(Exception ignored){}CastPlayback.init(this);local=getIntent().getBooleanExtra("local",false);setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.CENTER);root.setPadding(24,24,24,24);root.setBackgroundColor(0xFF101010);setContentView(root);
  androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{androidx.core.graphics.Insets bars=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()|androidx.core.view.WindowInsetsCompat.Type.displayCutout());view.setPadding(bars.left+24,bars.top+24,bars.right+24,bars.bottom+24);return insets;});
  LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top,new LinearLayout.LayoutParams(-1,-2));ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_expand_more);back.setContentDescription(UiText.text("Tilbage"));back.setBackgroundColor(Color.TRANSPARENT);PlaybackPressFeedback.apply(back);int backSize=Math.round(48*getResources().getDisplayMetrics().density);top.addView(back,new LinearLayout.LayoutParams(backSize,backSize));top.addView(new Space(this),new LinearLayout.LayoutParams(0,backSize,1));back.setOnClickListener(view->finish());
  LinearLayout outputs=new LinearLayout(this);outputs.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);outputs.addView(new AndroidAutoOutputButton(this),new LinearLayout.LayoutParams(Math.round(40*getResources().getDisplayMetrics().density),backSize));outputs.addView(new BluetoothOutputButton(this),new LinearLayout.LayoutParams(Math.round(40*getResources().getDisplayMetrics().density),backSize));
  androidx.mediarouter.app.MediaRouteButton cast=new CastOutputButton(this){@Override public boolean performClick(){if(local&&android.os.Build.VERSION.SDK_INT>=37&&checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK")!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{"android.permission.ACCESS_LOCAL_NETWORK"},7301);return true;}return super.performClick();}};castButton=cast;LinearLayout.LayoutParams castParams=new LinearLayout.LayoutParams(Math.round(40*getResources().getDisplayMetrics().density),backSize);outputs.addView(cast,castParams);top.addView(outputs,new LinearLayout.LayoutParams(-2,backSize));try{com.google.android.gms.cast.framework.CastButtonFactory.setUpMediaRouteButton(this,cast);}catch(RuntimeException ignored){}
  artwork=new ImageView(this);artwork.setScaleType(ImageView.ScaleType.FIT_CENTER);artwork.setAdjustViewBounds(true);artwork.setOnClickListener(view->PlaybackListOrigin.open(this,PlaybackListOrigin.activeKey(this)));artwork.setPadding(16,16,16,16);artwork.setVisibility(android.view.View.GONE);root.addView(artwork,new LinearLayout.LayoutParams(-1,0,2));
  castingStatus=new CastingStatus(this);
  root.addView(castingStatus,new LinearLayout.LayoutParams(-1,-2));
  title=new TextView(this);title.setTextColor(Color.WHITE);title.setTextSize(24);title.setGravity(Gravity.CENTER);title.setOnLongClickListener(view->{FavoriteLists.Item item=MediaDownloads.current(this);if(!MediaDownloads.eligible(item))return false;MediaDownloads.show(title,this,item);return true;});LinearLayout trackInfo=new LinearLayout(this);trackInfo.setOrientation(LinearLayout.VERTICAL);trackInfo.setGravity(Gravity.CENTER);trackInfo.addView(title,new LinearLayout.LayoutParams(-1,-2));artist=new TextView(this);artist.setTextColor(Color.LTGRAY);artist.setTextSize(16);artist.setGravity(Gravity.CENTER);artist.setMaxLines(2);artist.setEllipsize(android.text.TextUtils.TruncateAt.END);artist.setPadding(0,8,0,0);artist.setVisibility(android.view.View.GONE);trackInfo.addView(artist,new LinearLayout.LayoutParams(-1,-2));
  publicationDate=new TextView(this);publicationDate.setTextColor(0xFFAAAAAA);publicationDate.setTextSize(14);
  publicationDate.setGravity(Gravity.CENTER);publicationDate.setVisibility(View.GONE);
  trackInfo.addView(publicationDate,new LinearLayout.LayoutParams(-1,-2));
  root.addView(trackInfo,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout timeline=new LinearLayout(this);
  timeline.setGravity(Gravity.CENTER);
  time=new TextView(this);time.setTextColor(Color.LTGRAY);
  timeline.addView(time,new LinearLayout.LayoutParams(-2,-2));
  podcastIndicator=NowPlayingIndicator.addTo(timeline);
  podcastIndicator.setVisibility(View.GONE);
  root.addView(timeline,new LinearLayout.LayoutParams(-1,-2));
  progress=new SeekBar(this);progress.setMax(1000);progress.setContentDescription(getString(R.string.seek_position));root.addView(progress,new LinearLayout.LayoutParams(-1,-2));
  progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar bar,int value,boolean user){if(!user)return;RemoteMediaClient remote=remote();if(remote!=null){long duration=remote.getStreamDuration();if(duration>0)remote.seek(new com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition(duration*value/1000).build());}else {Player player=player();if(player!=null&&player.getDuration()>0&&player.isCurrentMediaItemSeekable())player.seekTo(player.getDuration()*value/1000);}}
   public void onStartTrackingTouch(SeekBar bar){tracking=true;}public void onStopTrackingTouch(SeekBar bar){tracking=false;}
  });
  controlBar=new FrameLayout(this);int controlHeight=Math.round(64*getResources().getDisplayMetrics().density);root.addView(controlBar,new LinearLayout.LayoutParams(-1,controlHeight));
  LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER);controlBar.addView(controls,new FrameLayout.LayoutParams(-2,-1,Gravity.CENTER));
  mute=icon(controls,R.drawable.ic_volume,getString(R.string.mute_action));
  mute.setOnClickListener(view->{PlaybackMute.toggle(this,CastPlayback.session(this));refresh();});
  shuffle=icon(controls,R.drawable.ic_music_shuffle,"Bland rækkefølgen");shuffle.setOnClickListener(view->{MusicTransport.toggleShuffle(player());refresh();});
  previous=icon(controls,R.drawable.ic_transport_previous,"Forrige");previous.setOnClickListener(view->move(-1));rewind=icon(controls,R.drawable.ic_transport_rewind_10,getString(R.string.seek_back_10));rewind.setOnClickListener(view->seekTen(-1));
  toggle=icon(controls,R.drawable.ic_primary_play,"Afspil");toggle.setOnClickListener(view->{RemoteMediaClient remote=remote();if(remote!=null){if(castRadio(remote)||radioCastInfo!=null){CastPlayback.toggleRadio(remote,radioCastInfo!=null?radioCastInfo:remote.getMediaInfo());}else CastPlayback.toggle(this);}else if(!filePlayback()){if(RadioPlaybackService.selectedStation()!=null)startService(RadioPlaybackService.internalIntent(this,RadioPlaybackService.TRANSPORT_TOGGLE));else if(radioStation!=null)startService(RadioPlaybackService.playIntent(this,radioStation));}else {Player player=player();if(player!=null){if(player.getPlaybackState()==Player.STATE_ENDED){player.seekTo(0);player.play();}else if(player.getPlayWhenReady())player.pause();else {if(player.getPlaybackState()==Player.STATE_IDLE)player.prepare();player.play();}}}refresh();});
  forward=icon(controls,R.drawable.ic_transport_forward_10,getString(R.string.seek_forward_10));forward.setOnClickListener(view->seekTen(1));next=icon(controls,R.drawable.ic_transport_next,"Næste");next.setOnClickListener(view->move(1));
  repeat=icon(controls,R.drawable.ic_transport_music_repeat,"Gentag");
  repeat.setOnClickListener(view->{MusicTransport.toggleRepeat(player());refresh();});
  controls.addView(new Space(this));
  controls.setGravity(Gravity.CENTER_VERTICAL);
  int diameter=Math.round(56*getResources().getDisplayMetrics().density);
  int padding=diameter/4;
  toggle.setBackground(getDrawable(R.drawable.widget_queue_play_background));
  toggle.setScaleX(0.95f);
  toggle.setScaleY(0.95f);
  toggle.setImageTintList(android.content.res.ColorStateList.valueOf(Color.BLACK));
  toggle.setPadding(padding,padding,padding,padding);
  for(int index=0;index<controls.getChildCount();index++){
   View button=controls.getChildAt(index);
   button.setLayoutParams(button==toggle?new LinearLayout.LayoutParams(diameter,diameter):
    new LinearLayout.LayoutParams(0,diameter,1));
  }
  controls.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));
  refresh();
 }
 private ImageButton icon(LinearLayout parent,int resource,String description){
  ImageButton button=new ImageButton(this);
  button.setImageResource(resource);
  button.setContentDescription(UiText.text(description));
  button.setBackgroundColor(Color.TRANSPARENT);
  PlaybackPressFeedback.apply(button);
  int padding=Math.round(7*getResources().getDisplayMetrics().density);
  button.setPadding(padding,padding,padding,padding);
  button.setScaleType(ImageView.ScaleType.FIT_CENTER);
  parent.addView(button);
  return button;
 }
 private RadioStation radioTarget(int direction){RemoteMediaClient remote=remote();RadioStation current=RadioPlaybackService.selectedStation();String id=current==null?"":current.id;if(remote!=null){RadioStation casting=CastPlayback.radioStation(this);if(casting!=null)return RadioFavoriteNavigation.adjacent(navigationLibrary,casting.id,direction);id="";String name=CastPlayback.title(this);for(RadioStation station:RadioFavoriteNavigation.stations(navigationLibrary))if(station.displayName().equals(name)){id=station.id;break;}}return RadioFavoriteNavigation.adjacent(navigationLibrary,id,direction);}
 private boolean castRadio(RemoteMediaClient remote){return remote!=null&&remote.isLiveStream()&&remote.getMediaInfo()!=null&&remote.getMediaInfo().getMetadata()!=null&&remote.getMediaInfo().getMetadata().getMediaType()==com.google.android.gms.cast.MediaMetadata.MEDIA_TYPE_MUSIC_TRACK;}
 private boolean canMove(int direction){RemoteMediaClient remote=remote();if(direction<0&&(remote!=null?!castRadio(remote)&&radioCastInfo==null:filePlayback()))return remote!=null?AudioPrevious.available(remote):AudioPrevious.available(player());if(remote!=null)return castRadio(remote)?radioTarget(direction)!=null:PlaybackNavigation.canMove(remote,direction);return filePlayback()?PlaybackNavigation.canMove(player(),direction):radioTarget(direction)!=null;}
 private void move(int direction){if(!canMove(direction))return;RemoteMediaClient remote=remote();if(remote!=null){if(castRadio(remote))CastPlayback.playRadio(this,radioTarget(direction));else if(direction<0)audioPrevious.press(remote);else PlaybackNavigation.move(remote,direction);}else if(filePlayback()){if(direction<0)audioPrevious.press(player());else PlaybackNavigation.move(player(),direction);}else startService(RadioPlaybackService.internalIntent(this,direction<0?RadioPlaybackService.PREVIOUS:RadioPlaybackService.NEXT));refresh();}
 private void seekTen(int direction){if(!progress.isEnabled())return;RemoteMediaClient remote=remote();if(remote!=null){if(!remote.isLiveStream()&&remote.getStreamDuration()>0)remote.seek(new com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition(AudioSeek.target(remote.getApproximateStreamPosition(),remote.getStreamDuration(),direction)).build());}else{Player current=player();if(current!=null&&current.isCurrentMediaItemSeekable()&&!current.isCurrentMediaItemLive()&&current.getDuration()>0)current.seekTo(AudioSeek.target(current.getCurrentPosition(),current.getDuration(),direction));}refresh();}
 private String format(long ms){long seconds=Math.max(0,ms/1000);return String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
 private void refresh(){
  RemoteMediaClient remote=remote();Player player=player();castingStatus.show(CastPlayback.connected(this)&&(remote!=null||getIntent().hasExtra("openingUri")),remote!=null&&CastPlayback.audioOnlyVideo(this));if(waitingForSelection(remote,player))return;PlaybackMute.update(mute,CastPlayback.session(this));controlBar.setVisibility(View.VISIBLE);long duration,position;boolean seekable,running;
  if(remote!=null){if(castRadio(remote))radioCastInfo=remote.getMediaInfo();if(radioCastInfo==null||remote.getMediaInfo()!=null)title.setText(CastPlayback.title(this));duration=remote.getStreamDuration();position=remote.getApproximateStreamPosition();seekable=duration>0&&remote.getMediaInfo()!=null&&remote.getMediaInfo().getStreamType()!=com.google.android.gms.cast.MediaInfo.STREAM_TYPE_LIVE;running=remote.isPlaying()||remote.isBuffering();}
  else {RadioStation selected=RadioPlaybackService.selectedStation();if(!local&&selected!=null)radioStation=selected;if((player==null||player.getPlaybackState()==Player.STATE_IDLE&&(local||!RadioPlaybackService.recovering()))&&(local||radioStation==null)){finish();return;}LocalMedia file=local?LocalAudioService.current():RadioPlaybackService.selectedFile();RadioStation station=filePlayback()?null:radioStation;CharSequence name=file!=null?file.displayName():station!=null?station.displayName():"";title.setText(name);duration=player==null?0:player.getDuration();position=player==null?0:player.getCurrentPosition();seekable=player!=null&&duration>0&&duration!=C.TIME_UNSET&&player.isCurrentMediaItemSeekable();running=player!=null&&player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED;}
  String artistName="";String musicUri=remote!=null?CastPlayback.historyKey(this):local&&LocalAudioService.current()!=null?LocalAudioService.current().uri:RadioPlaybackService.selectedFile()!=null?RadioPlaybackService.selectedFile().uri:"";SaavnSong song=SaavnMusic.is(musicUri)?SaavnMusic.peek(SaavnMusic.id(musicUri)):null;if(song!=null){title.setText(song.title);artistName=song.artist;}else if(remote!=null&&remote.getMediaInfo()!=null&&remote.getMediaInfo().getMetadata()!=null){String value=remote.getMediaInfo().getMetadata().getString(com.google.android.gms.cast.MediaMetadata.KEY_ARTIST);if(value!=null&&!value.equals(PlaybackText.SOURCE)&&!value.equals(UiText.text(PlaybackText.SOURCE)))artistName=value;}if(remote==null&&!filePlayback()){
   artistName=RadioPlaybackService.displayProgramme(RadioPlaybackService.selectedStation());
  }else if(remote!=null&&castRadio(remote)){
   artistName=CastPlayback.radioProgramme(this);
  }
  artist.setText(artistName);artist.setVisibility(artistName.isEmpty()?View.GONE:View.VISIBLE);
  boolean artistLink=SaavnMusic.is(musicUri)&&!artistName.isEmpty();
  if(OnlinePodcast.episode(musicUri)){
   artist.setOnClickListener(view->openPodcastSeries(musicUri));
  }else if(artistLink){
   artist.setOnClickListener(view->startActivity(new Intent(this,MusicActivity.class).putExtra("artistSong",musicUri)));
  }else{
   artist.setOnClickListener(null);
   artist.setClickable(false);
  }
  artist.setFocusable(artistLink||OnlinePodcast.episode(musicUri));
  boolean liveChannel=remote!=null?remote.isLiveStream()||radioCastInfo!=null:!filePlayback()&&radioStation!=null;boolean liveContent=liveChannel||player!=null&&player.isCurrentMediaItemLive();
  boolean hideProgress=liveContent;progress.setVisibility(hideProgress?android.view.View.GONE:android.view.View.VISIBLE);time.setVisibility(hideProgress?android.view.View.GONE:android.view.View.VISIBLE);seekable=seekable&&!liveContent;boolean showSeekButtons=!liveContent&&(remote==null||CastPlayback.audio(this));rewind.setVisibility(showSeekButtons?android.view.View.VISIBLE:android.view.View.GONE);forward.setVisibility(showSeekButtons?android.view.View.VISIBLE:android.view.View.GONE);rewind.setEnabled(seekable);forward.setEnabled(seekable);rewind.setAlpha(seekable?1f:0.35f);forward.setAlpha(seekable?1f:0.35f);
  previous.setVisibility(View.VISIBLE);next.setVisibility(View.VISIBLE);
  previous.setEnabled(canMove(-1));previous.setAlpha(previous.isEnabled()?1f:0.35f);next.setEnabled(canMove(1));next.setAlpha(next.isEnabled()?1f:0.35f);
  FavoriteLists.Item castItem=remote==null?null:CastPlayback.downloadItem(this);
  LocalMedia file=remote!=null?(castItem==null?null:castItem.file):local?LocalAudioService.current():RadioPlaybackService.selectedFile();
  MusicTransport.refresh(shuffle,repeat,SaavnMusic.is(musicUri),remote==null?player:null);
  boolean seriesLink=OnlinePodcast.episode(musicUri);
  title.setOnClickListener(seriesLink?view->openPodcastSeries(musicUri):null);
  title.setClickable(seriesLink);
  title.setFocusable(seriesLink);
  boolean podcast=seriesLink||MediaFallback.podcast(file);
  if(podcast){
   String series=PodcastTitles.series(musicUri);
   if(!series.isEmpty()){
    CharSequence episode=file==null?title.getText():file.displayName();
    title.setText(series);
    artist.setText(episode);
    artist.setVisibility(View.VISIBLE);
   }
  }
  String date=podcast&&file!=null?file.publicationDate:"";
  publicationDate.setText(date.isEmpty()?"":"("+date+")");
  publicationDate.setVisibility(date.isEmpty()?View.GONE:View.VISIBLE);
  updatePodcastStatus(podcast&&(file==null||!file.historyDisabled)&&!CastPlayback.historyDisabled(this),musicUri,running);
  updateArtwork(remote,player);
  progress.setEnabled(seekable);if(!tracking)progress.setProgress(seekable?(int)Math.min(1000,position*1000/duration):0);time.setText(liveContent?"":format(position)+(duration>0?" / "+format(duration):""));toggle.setImageResource(running?R.drawable.ic_primary_pause:R.drawable.ic_primary_play);toggle.setContentDescription(UiText.text(running?"Pause":"Afspil"));
 }
 private void openPodcastSeries(String uri){
  startActivity(new Intent(this,DrPodcastsActivity.class).putExtra(DrPodcastsActivity.OPEN_EPISODE,uri));
 }
 private void updatePodcastStatus(boolean podcast,String key,boolean playing){
  title.setTypeface(null,podcast&&playing?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);
  if(!podcast||playing){podcastIndicator.setVisibility(View.GONE);return;}
  NowPlayingIndicator.history(podcastIndicator,PlaybackHistory.get(this,key));
 }
 private void updateArtwork(RemoteMediaClient remote,Player player){
  Object model=null;
  if(remote!=null){
   com.google.android.gms.cast.MediaInfo info=remote.getMediaInfo();com.google.android.gms.cast.MediaMetadata metadata=info==null?null:info.getMetadata();
   model=CastPlayback.phoneArtwork(this);
   if(model==null&&metadata!=null&&!metadata.getImages().isEmpty())model=metadata.getImages().get(0).getUrl();
  }else if(filePlayback()&&player!=null){MediaMetadata metadata=player.getMediaMetadata();if(metadata.artworkData!=null&&metadata.artworkData.length>0)model=metadata.artworkData;else if(metadata.artworkUri!=null)model=metadata.artworkUri;}
  else {RadioStation station=radioStation;if(station!=null)model=PlaybackArtwork.radioModel(this,station);}
  LocalMedia file=local?LocalAudioService.current():RadioPlaybackService.selectedFile();
  if(remote==null&&model==null)model=PlaybackArtwork.audioFileModel(file);
  String mediaKey=remote!=null?CastPlayback.historyKey(this):local&&LocalAudioService.current()!=null?LocalAudioService.current().uri:RadioPlaybackService.selectedFile()!=null?RadioPlaybackService.selectedFile().uri:radioStation!=null?"radio:"+radioStation.id:"";if(model==null&&SaavnMusic.is(mediaKey))model=SaavnMusic.cover(mediaKey);
  int fallback=remote!=null?(CastPlayback.image(this)?R.drawable.ic_image:CastPlayback.audio(this)?R.drawable.ic_music_note:R.drawable.ic_video):MediaFallback.icon(local?LocalAudioService.current():RadioPlaybackService.selectedFile());
  FavoriteLists.Item castItem=remote==null?null:CastPlayback.downloadItem(this);
  if(model==null&&castItem!=null)model=PlaybackArtwork.audioFileModel(castItem.file);
  if(OnlinePodcast.episode(mediaKey)||castItem!=null&&MediaFallback.podcast(castItem.file))fallback=R.drawable.ic_podcast_white;
  LocalMedia coverFile=remote==null?file:castItem==null?null:castItem.file;
  if(coverFile!=null&&!coverFile.podcastCoverKey.isEmpty()){
   model=PodcastFolderCovers.playbackCover(this,coverFile);
   mediaKey=PodcastFolderCovers.playbackCoverIdentity(this,coverFile);
   fallback=R.drawable.ic_podcast_white;
  }
  artwork.setContentDescription(UiText.text("Billede til "+title.getText()));
  if(!coverState.update(mediaKey,model,fallback))return;
  model=coverState.model();artwork.setVisibility(android.view.View.VISIBLE);if(model==null){com.bumptech.glide.Glide.with(this).clear(artwork);artwork.setImageResource(fallback);return;}
  com.bumptech.glide.Glide.with(this).load(model).placeholder((android.graphics.drawable.Drawable)null).error(fallback).fitCenter().dontAnimate().listener(new com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable>(){
   public boolean onLoadFailed(com.bumptech.glide.load.engine.GlideException failure,Object requested,com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target,boolean first){artwork.setVisibility(android.view.View.VISIBLE);return false;}
   public boolean onResourceReady(android.graphics.drawable.Drawable image,Object requested,com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target,com.bumptech.glide.load.DataSource source,boolean first){artwork.setVisibility(android.view.View.VISIBLE);return false;}
  }).into(artwork);
 }
 @Override protected void onNewIntent(android.content.Intent intent){super.onNewIntent(intent);setIntent(intent);radioStation=null;radioCastInfo=null;local=intent.getBooleanExtra("local",false);if(artwork!=null){com.bumptech.glide.Glide.with(this).clear(artwork);artwork.setImageDrawable(null);artwork.setVisibility(android.view.View.GONE);}coverState.clear();refresh();}
 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==7301&&results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)castButton.performClick();}
 @Override protected void onStart(){super.onStart();try{navigationLibrary=new LibraryStore(this).load();}catch(Exception ignored){}FullscreenScreenAwake.apply(getWindow(),navigationLibrary.keepScreenOnFullscreen);coverState.clear();handler.post(tick);}
 @Override protected void onPause(){
  ParkedPlayback.capture(this,null,null);
  super.onPause();
 }
 @Override protected void onStop(){FullscreenScreenAwake.apply(getWindow(),false);handler.removeCallbacks(tick);if(artwork!=null){com.bumptech.glide.Glide.with(this).clear(artwork);artwork.setImageDrawable(null);artwork.setVisibility(android.view.View.GONE);}coverState.clear();super.onStop();}
}
