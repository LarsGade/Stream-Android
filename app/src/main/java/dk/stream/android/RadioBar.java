package dk.stream.android;

import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;
import android.view.*;
import android.widget.*;

/** Shared playback card with controls for the active source. */
@androidx.media3.common.util.UnstableApi
public final class RadioBar extends SwipePlaybackBar {
 private ParkedPlayback parked;
 private long progressPosition,progressDuration;private int dismissedSelection=-1;
 public interface VideoActions {default PlaybackPanel panel(){return null;}default boolean audioOnly(){return false;}default void showVideo(){}default String programme(Playlist.Channel parkedChannel){return "";}default boolean openPlayingList(){return false;}default boolean stop(){return true;}default FavoriteLists.Item downloadItem(){return null;}default long position(){return 0;}default long duration(){return 0;}default Object artwork(){return null;}default Player player(){return null;}default boolean upperVideoVisible(){return false;}default RadioStation radioTarget(String id,int direction){return null;}String title();boolean playing();void toggle();void open();default void resumeParked(ParkedPlayback choice){}default boolean needsLive(){return false;}default void goLive(){}default boolean liveChannel(){return false;}default boolean liveNow(){return false;}}
 private final TextView name,programmeName;
 private final CastingStatus castingStatus;
 private final ImageView artwork;
 private final LinearLayout info;
 private final FrameLayout previewFrame;
 private TextureView preview;
 private Player previewPlayer;
 private final Player.Listener previewListener=new Player.Listener(){
  @Override public void onVideoSizeChanged(VideoSize size){resizePreview(size);}
 };
 private final PlaybackCoverState coverState=new PlaybackCoverState();
 private final ImageButton mute,toggle,previous,next,shuffle,repeat,rewind,forward,showVideo;
 private final SeekBar timeline;
 private final LinearLayout audioControls;
 private final Space muteSpacing;
 private final PlaybackPanel.CardControls videoControls;
 private final LinearLayout times;
 private final TextView elapsed,total;
 private final AudioPrevious audioPrevious=new AudioPrevious();
 private boolean tracking;
 private static final int BLUE=0xFF3686FF;
 private final VideoActions video;
 private final boolean fullPlayer;
 private final Runnable tick=new Runnable(){public void run(){refresh();postDelayed(this,500);}};
 public RadioBar(Context context,Runnable beforePlay){this(context,beforePlay,null);}
 public RadioBar(Context context,Runnable beforePlay,VideoActions video){
  this(context,beforePlay,video,null);
 }
 RadioBar(Context context,Runnable beforePlay,VideoActions video,Runnable closePlayer){
  super(context);
  this.video=video;
  fullPlayer=closePlayer!=null;
  setOrientation(VERTICAL);
  setPadding(dp(12),dp(10),dp(12),dp(8));
  GradientDrawable card=surface(0xFF121212,12);
  card.setStroke(dp(1),0xFF808080);
  setBackground(card);
  setTag("radio_bar");
  setVisibility(GONE);

  info=new LinearLayout(context);
  info.setGravity(Gravity.CENTER_VERTICAL);
  info.addOnLayoutChangeListener((view,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->{
   if(previewPlayer!=null&&right-left!=oldRight-oldLeft)resizePreview(previewPlayer.getVideoSize());
  });
  addView(info,new LayoutParams(-1,-2));
  artwork=new ImageView(context);
  artwork.setScaleType(ImageView.ScaleType.FIT_CENTER);
  artwork.setOnClickListener(view->openCover());
  artwork.setVisibility(GONE);
  LayoutParams artParams=new LayoutParams(dp(64),dp(64));
  artParams.setMarginEnd(dp(12));
  previewFrame=new FrameLayout(context);
  previewFrame.setBackgroundColor(Color.BLACK);
  previewFrame.setOnClickListener(view->openCover());
  previewFrame.setVisibility(GONE);
  LayoutParams previewParams=new LayoutParams(dp(114),dp(64));
  previewParams.setMarginEnd(dp(12));
  info.addView(previewFrame,previewParams);
  info.addView(artwork,artParams);
  LinearLayout labels=new LinearLayout(context);
  labels.setOrientation(VERTICAL);
  info.addView(labels,new LayoutParams(0,-2,1));
  name=new TextView(context);
  name.setTextColor(Color.WHITE);
  name.setTextSize(17);
  name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
  PlaybackBarTitle.enable(name);
  labels.addView(name,new LayoutParams(-1,-2));
  programmeName=new TextView(context);
  programmeName.setTextColor(0xFFB8C0CC);
  programmeName.setTextSize(13);
  PlaybackBarTitle.enable(programmeName);
  labels.addView(programmeName,new LayoutParams(-1,-2));
  castingStatus=new CastingStatus(context,true);
  labels.addView(castingStatus,new LayoutParams(-1,-2));

  showVideo=new ImageButton(context);
  showVideo.setImageResource(R.drawable.ic_video);
  showVideo.setContentDescription(context.getString(R.string.video_show_picture));
  showVideo.setBackgroundColor(Color.TRANSPARENT);
  showVideo.setScaleType(ImageView.ScaleType.FIT_CENTER);
  showVideo.setPadding(dp(9),dp(9),dp(9),dp(9));
  PlaybackPressFeedback.apply(showVideo);
  showVideo.setVisibility(GONE);
  showVideo.setOnClickListener(view->{if(video!=null)video.showVideo();});
  LayoutParams showVideoPosition=new LayoutParams(dp(40),dp(48));
  showVideoPosition.gravity=Gravity.TOP;
  info.addView(showVideo,showVideoPosition);
  if(fullPlayer){
   LinearLayout outputs=new LinearLayout(context);
   outputs.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
   outputs.addView(new AndroidAutoOutputButton(context),new LayoutParams(dp(40),dp(48)));
   outputs.addView(new BluetoothOutputButton(context),new LayoutParams(dp(40),dp(48)));
   CastOutputButton cast=new CastOutputButton(context){
    @Override public boolean performClick(){
     if(!CastPlayback.connected(context)&&(LocalAudioService.current()!=null||RadioPlaybackService.selectedFile()!=null)
      &&android.os.Build.VERSION.SDK_INT>=37&&context instanceof android.app.Activity activity
      &&activity.checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK")!=android.content.pm.PackageManager.PERMISSION_GRANTED){
      activity.requestPermissions(new String[]{"android.permission.ACCESS_LOCAL_NETWORK"},7301);
      return true;
     }
     return super.performClick();
    }
   };
   outputs.addView(cast,new LayoutParams(dp(40),dp(48)));

   LayoutParams outputPosition=new LayoutParams(-2,-2);
   outputPosition.gravity=Gravity.TOP|Gravity.RIGHT;
   info.addView(outputs,outputPosition);
  }

  timeline=new SeekBar(context);
  timeline.setMax(1000);
  timeline.setContentDescription(context.getString(R.string.seek_position));
  timeline.setProgressTintList(ColorStateList.valueOf(BLUE));
  timeline.setThumbTintList(ColorStateList.valueOf(BLUE));
  addView(timeline,new LayoutParams(-1,dp(28)));
  timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar bar){tracking=true;}
   public void onStopTrackingTouch(SeekBar bar){tracking=false;refresh();}
   public void onProgressChanged(SeekBar bar,int value,boolean user){if(user)seek(value);}
  });
  times=new LinearLayout(context);
  elapsed=clockLabel();
  total=clockLabel();
  times.addView(elapsed,new LayoutParams(0,-2,1));
  times.addView(total,new LayoutParams(-2,-2));
  addView(times,new LayoutParams(-1,-2));

  LinearLayout controls=new LinearLayout(context);
  controls.setGravity(Gravity.CENTER);
  addView(controls,new LayoutParams(-1,-2));
  mute=button(controls,R.drawable.ic_volume,context.getString(R.string.mute_action),
   ()->PlaybackMute.toggle(context,CastPlayback.session(context)),false);
  shuffle=button(controls,R.drawable.ic_music_shuffle,"Bland rækkefølgen",()->MusicTransport.toggleShuffle(localPlayer()),false);
  previous=button(controls,R.drawable.ic_transport_previous,"Forrige",()->move(-1),false);
  rewind=button(controls,R.drawable.ic_transport_rewind_10,getContext().getString(R.string.seek_back_10),()->skip(-1),false);
  toggle=button(controls,R.drawable.ic_primary_play,"Afspil",this::transport,true);
  forward=button(controls,R.drawable.ic_transport_forward_10,getContext().getString(R.string.seek_forward_10),()->skip(1),false);
  next=button(controls,R.drawable.ic_transport_next,"Næste",()->move(1),false);
  repeat=button(controls,R.drawable.ic_transport_music_repeat,"Gentag",()->MusicTransport.toggleRepeat(localPlayer()),false);
  muteSpacing=new Space(context);
  controls.addView(muteSpacing,new LayoutParams(0,1,1));
  audioControls=controls;
  PlaybackPanel panel=video==null?null:video.panel();
  videoControls=panel==null||fullPlayer?null:panel.new CardControls(context,this::open,this::transport);
  if(videoControls!=null){
   videoControls.setVisibility(GONE);
   addView(videoControls,new LayoutParams(-1,-2));
  }
  if(fullPlayer){
   setBackgroundColor(0xFF121212);
   setPadding(dp(20),dp(8),dp(20),dp(16));
   ImageButton back=new ImageButton(context);
   back.setImageResource(R.drawable.ic_expand_more);
   back.setContentDescription(UiText.text("Tilbage"));
   back.setBackgroundColor(Color.TRANSPARENT);
   PlaybackPressFeedback.apply(back);
   back.setOnClickListener(view->closePlayer.run());
   info.addView(back,0,new LayoutParams(dp(48),dp(48)));
   info.removeView(artwork);
   info.removeView(labels);
   info.addView(new android.widget.Space(context),1,new LayoutParams(0,1,1));
   artwork.setPadding(dp(12),dp(12),dp(12),dp(12));
   addView(artwork,1,new LayoutParams(-1,0,1));
   addView(labels,2,new LayoutParams(-1,-2));
   name.setTextSize(24);
   programmeName.setTextSize(16);
  }else{
   for(ImageButton transport:new ImageButton[]{previous,rewind,forward,next}){
    transport.setScaleX(0.81f);
    transport.setScaleY(0.81f);
   }
   setDismissAction(this::dismissPlayback);
   setOnClickListener(view->open());
  }
  setOnLongClickListener(view->{FavoriteLists.Item item=MediaDownloads.current(getContext());if(item==null&&video!=null)item=video.downloadItem();if(!MediaDownloads.eligible(item))return false;MediaDownloads.show(this,getContext(),item);return true;});refresh();
 }
 private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
 private GradientDrawable surface(int color,int radius){
  GradientDrawable background=new GradientDrawable();
  background.setColor(color);
  background.setCornerRadius(dp(radius));
  return background;
 }
 private TextView clockLabel(){
  TextView label=new TextView(getContext());
  label.setTextSize(11);
  label.setTextColor(0xFFAAAAAA);
  return label;
 }
 private ImageButton button(LinearLayout row,int icon,String description,Runnable action,boolean primary){
  ImageButton button=new ImageButton(getContext());
  button.setImageResource(icon);
  button.setContentDescription(UiText.text(description));
  button.setImageTintList(ColorStateList.valueOf(primary?Color.BLACK:Color.WHITE));
  button.setBackground(primary?getContext().getDrawable(R.drawable.widget_queue_play_background):null);
  if(primary){
   button.setScaleX(0.95f);
   button.setScaleY(0.95f);
  }else PlaybackPressFeedback.apply(button);
  button.setScaleType(ImageView.ScaleType.FIT_CENTER);
  int padding=dp(primary?14:7);
  button.setPadding(padding,padding,padding,padding);
  button.setOnClickListener(view->{action.run();refresh();});
  row.addView(button,new LayoutParams(primary?dp(56):0,dp(56),primary?0:1));
  return button;
 }
 void refresh(){
  if(video!=null&&video.upperVideoVisible()){
   setPreviewPlayer(null);
   setVisibility(GONE);
   return;
  }
  progressPosition=0;progressDuration=0;boolean running=false;String title="";boolean liveChannel=false;Object image=null;
  if(CastPlayback.hasMedia(getContext())){title=CastPlayback.title(getContext());liveChannel=CastPlayback.remote(getContext()).isLiveStream();image=CastPlayback.phoneArtwork(getContext());if(image==null&&video!=null&&title.equals(video.title()))image=video.artwork();if(image==null){com.google.android.gms.cast.MediaInfo info=CastPlayback.remote(getContext()).getMediaInfo();com.google.android.gms.cast.MediaMetadata metadata=info==null?null:info.getMetadata();if(metadata!=null&&!metadata.getImages().isEmpty())image=metadata.getImages().get(0).getUrl();}running=CastPlayback.remote(getContext()).isPlaying()||CastPlayback.remote(getContext()).isBuffering();if(!liveChannel&&!CastPlayback.image(getContext())){progressPosition=CastPlayback.remote(getContext()).getApproximateStreamPosition();progressDuration=CastPlayback.remote(getContext()).getStreamDuration();}}
  else if(LocalAudioService.current()!=null){LocalMedia file=LocalAudioService.current();title=file.displayName();running=LocalAudioService.playing(file.uri);androidx.media3.common.Player player=LocalAudioService.player();if(player!=null){androidx.media3.common.MediaMetadata metadata=player.getMediaMetadata();image=metadata.artworkData!=null&&metadata.artworkData.length>0?metadata.artworkData:metadata.artworkUri;if(!player.isCurrentMediaItemLive()){progressPosition=player.getCurrentPosition();progressDuration=player.getDuration();}}}
  else if(RadioPlaybackService.selectedFile()!=null){LocalMedia file=RadioPlaybackService.selectedFile();title=file.displayName();androidx.media3.common.Player player=RadioPlaybackService.audioPlayer();running=player!=null&&player.getPlayWhenReady()&&player.getPlaybackState()!=androidx.media3.common.Player.STATE_ENDED;if(player!=null){progressPosition=player.getCurrentPosition();progressDuration=player.getDuration();androidx.media3.common.MediaMetadata metadata=player.getMediaMetadata();image=metadata.artworkData!=null?metadata.artworkData:metadata.artworkUri;}String cover=LocalFileArtwork.asset(file);if(cover!=null)image=cover;}
  else if(video!=null&&!video.title().isEmpty()){title=video.title();running=video.playing();liveChannel=video.liveChannel();image=video.artwork();if(!liveChannel){progressPosition=video.position();progressDuration=video.duration();}}
  else {RadioStation station=RadioPlaybackService.selectedStation();if(station!=null){title=station.displayName();running=RadioPlaybackService.playing(station.id);liveChannel=true;image=PlaybackArtwork.radioModel(getContext(),station);}}

  int fallback=R.drawable.ic_music_note;if(CastPlayback.hasMedia(getContext()))fallback=CastPlayback.image(getContext())?R.drawable.ic_image:CastPlayback.audio(getContext())?R.drawable.ic_music_note:R.drawable.ic_video;else if(LocalAudioService.current()!=null)fallback=MediaFallback.icon(LocalAudioService.current());else if(RadioPlaybackService.selectedFile()!=null)fallback=MediaFallback.icon(RadioPlaybackService.selectedFile());else if(video!=null&&!video.title().isEmpty()&&RadioPlaybackService.selectedStation()==null)fallback=R.drawable.ic_video;
  String mediaKey=CastPlayback.hasMedia(getContext())?CastPlayback.historyKey(getContext()):LocalAudioService.current()!=null?LocalAudioService.current().uri:RadioPlaybackService.selectedFile()!=null?RadioPlaybackService.selectedFile().uri:RadioPlaybackService.selectedStation()!=null?"radio:"+RadioPlaybackService.selectedStation().id:title;if(image==null&&SaavnMusic.is(mediaKey))image=SaavnMusic.cover(mediaKey);
  FavoriteLists.Item castItem=CastPlayback.hasMedia(getContext())?CastPlayback.downloadItem(getContext()):null;
  LocalMedia podcastFile=CastPlayback.hasMedia(getContext())?(castItem==null?null:castItem.file)
   :LocalAudioService.current()!=null?LocalAudioService.current():RadioPlaybackService.selectedFile();
  boolean casting=CastPlayback.hasMedia(getContext());
  castingStatus.show(casting);
  boolean showingVideo=!casting&&podcastFile==null&&video!=null&&!video.title().isEmpty();
  if(showingVideo){
   fallback=R.drawable.ic_video;
   mediaKey=title;
  }
  if(image==null&&!casting&&podcastFile!=null&&!podcastFile.audio()&&video!=null)image=video.artwork();
  if(image==null)image=PlaybackArtwork.audioFileModel(podcastFile);
  parked=title.isEmpty()&&video!=null?ParkedPlayback.read(getContext()):null;
  if(parked!=null){
   parked=parked.withSavedTimeline(getContext());
   progressPosition=parked.position;
   progressDuration=parked.duration;
   if(parked.radio!=null){
    title=parked.radio.displayName();
    mediaKey="radio:"+parked.radio.id;
    liveChannel=true;
    image=PlaybackArtwork.radioModel(getContext(),parked.radio);
   }else if(parked.file!=null){
    podcastFile=parked.file;
    title=parked.file.displayName();
    mediaKey=parked.file.uri;
    image=PlaybackArtwork.audioFileModel(parked.file);
    fallback=MediaFallback.icon(parked.file);
   }else{
    title=parked.video.name;
    mediaKey=parked.video.url;
    liveChannel=parked.video.kind==Playlist.Kind.TV;
    image=LogoRequests.model(parked.video.logoUrl,parked.video.url);
    fallback=R.drawable.ic_video;
   }
  }
  if(image==null&&podcastFile!=null&&!podcastFile.audio()&&!podcastFile.image()
    &&PcloudDocument.is(podcastFile.uri))image=podcastFile;
  if(parked==null&&!liveChannel&&progressDuration<=0&&podcastFile!=null&&!podcastFile.image()){
   progressDuration=podcastFile.durationMs;
   if(progressDuration<=0&&!podcastFile.historyDisabled&&!PlaybackHistory.music(podcastFile))
    progressDuration=PlaybackHistory.get(getContext(),podcastFile.uri).duration;
  }
  boolean sharedPodcastCover=podcastFile!=null&&!podcastFile.podcastCoverKey.isEmpty();
  if(sharedPodcastCover)image=PodcastFolderCovers.playbackCover(getContext(),podcastFile);
  String artworkKey=sharedPodcastCover?PodcastFolderCovers.playbackCoverIdentity(getContext(),podcastFile):mediaKey;
  boolean podcast=sharedPodcastCover||OnlinePodcast.episode(mediaKey)||MediaFallback.podcast(podcastFile);
  if(podcast)fallback=R.drawable.ic_podcast_white;
  boolean audioOnly=!casting&&parked==null&&video!=null&&video.audioOnly();
  showVideo.setVisibility(audioOnly?VISIBLE:GONE);
  boolean shown=!title.isEmpty()&&(!casting||dismissedSelection!=CastPlayback.selection());
  setVisibility(shown?VISIBLE:GONE);
  setPreviewPlayer(shown&&!audioOnly&&!casting&&parked==null&&fallback==R.drawable.ic_video
   &&isAttachedToWindow()&&getWindowVisibility()==VISIBLE?localPlayer():null);
  boolean hasPreview=previewPlayer!=null;
  if(hasPreview&&image instanceof LocalMedia)image=null;
  sizeArtwork(hasPreview);
  updateArtwork(image,title,hasPreview?0:fallback,artworkKey);
  if(!shown)return;
  RadioStation station;
  if(parked!=null)station=parked.radio;
  else if(casting)station=CastPlayback.radioStation(getContext());
  else station=podcastFile==null&&!showingVideo?RadioPlaybackService.selectedStation():null;
  String programme=station!=null&&title.equals(station.displayName())?(casting?
   CastPlayback.radioProgramme(getContext()):RadioPlaybackService.displayProgramme(station)):"";
  if(video!=null&&(showingVideo||casting&&!CastPlayback.audio(getContext())&&!CastPlayback.image(getContext())||parked!=null&&parked.video!=null))
   programme=video.programme(parked==null?null:parked.video);
  SaavnSong song=SaavnMusic.is(mediaKey)?SaavnMusic.peek(SaavnMusic.id(mediaKey)):null;
  if(song!=null)programme=song.artist;
  PlaybackBarTitle.update(name,podcast?PodcastTitles.bar(podcastFile,mediaKey,title):title);
  PlaybackBarTitle.update(programmeName,programme);
  programmeName.setVisibility(!podcast&&!programme.isEmpty()?VISIBLE:GONE);

  boolean picture=CastPlayback.image(getContext());
  toggle.setImageResource(picture?R.drawable.ic_image:running?R.drawable.ic_primary_pause:R.drawable.ic_primary_play);
  toggle.setContentDescription(UiText.text(picture?"Vis billede":running?"Pause":"Afspil"));
  boolean music=SaavnMusic.is(mediaKey);
  boolean videoContent=!audioOnly&&fallback==R.drawable.ic_video;
  refreshTimeline();
  boolean useVideoControls=videoControls!=null&&videoContent;
  audioControls.setVisibility(useVideoControls?GONE:VISIBLE);
  if(videoControls!=null){
   videoControls.setVisibility(useVideoControls?VISIBLE:GONE);
   if(useVideoControls)videoControls.sync(liveChannel);
  }
  if(!useVideoControls)refreshTransport(station,music,picture,videoContent,liveChannel);
 }
 private void setPreviewPlayer(Player player){
  if(previewPlayer==player)return;
  if(previewPlayer!=null){
   previewPlayer.removeListener(previewListener);
   previewPlayer.clearVideoTextureView(preview);
  }
  previewPlayer=player;
  previewFrame.setVisibility(player==null?GONE:VISIBLE);
  if(player==null)return;
  if(preview==null){
   preview=new TextureView(getContext());
   preview.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
   previewFrame.addView(preview,new FrameLayout.LayoutParams(-1,-1));
  }
  resizePreview(player.getVideoSize());
  player.addListener(previewListener);
  player.setVideoTextureView(preview);
 }
 private void resizePreview(VideoSize size){
  float ratio=size.width>0&&size.height>0?size.width*size.pixelWidthHeightRatio/size.height:16f/9;
  int width=Math.max(1,Math.round(dp(64)*ratio));
  int available=info.getWidth()>0?info.getWidth():getResources().getDisplayMetrics().widthPixels;
  int maxWidth=Math.max(1,Math.min(dp(144),Math.round(available*0.45f)));
  width=Math.min(width,maxWidth);
  int height=Math.max(1,Math.min(dp(64),Math.round(width/ratio)));
  ViewGroup.LayoutParams params=previewFrame.getLayoutParams();
  if(params.width==width&&params.height==height)return;
  params.width=width;
  params.height=height;
  previewFrame.setLayoutParams(params);
 }
 private RemoteMediaClient remote(){
  return CastPlayback.hasMedia(getContext())?CastPlayback.remote(getContext()):null;
 }
 private Player localPlayer(){
  if(LocalAudioService.current()!=null)return LocalAudioService.player();
  if(RadioPlaybackService.selectedFile()!=null)return RadioPlaybackService.audioPlayer();
  return video!=null&&!video.title().isEmpty()?video.player():null;
 }
 private boolean seekable(){
  if(parked!=null||progressDuration<=0)return false;
  RemoteMediaClient remote=remote();
  if(remote!=null)return !remote.isLiveStream()&&!CastPlayback.image(getContext());
  Player player=localPlayer();
  return player!=null&&player.isCurrentMediaItemSeekable()&&!player.isCurrentMediaItemLive();
 }
 private void seek(int value){
  if(!seekable())return;
  long position=progressDuration*value/1000;
  RemoteMediaClient remote=remote();
  if(remote!=null)remote.seek(new com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition(position).build());
  else localPlayer().seekTo(position);
  elapsed.setText(clock(position));
 }
 private void refreshTimeline(){
  boolean hasDuration=progressDuration>0;
  timeline.setVisibility(hasDuration?VISIBLE:GONE);
  times.setVisibility(hasDuration?VISIBLE:GONE);
  timeline.setEnabled(seekable());
  if(hasDuration&&!tracking){
   timeline.setProgress((int)Math.min(1000,Math.max(0,progressPosition)*1000/progressDuration));
   elapsed.setText(clock(progressPosition));
   total.setText(clock(progressDuration));
  }
 }
 private String clock(long millis){
  long seconds=Math.max(0,millis/1000);
  return String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
 }
 private RadioStation adjacent(RadioStation station,int direction){
  return video==null||station==null?null:video.radioTarget(station.id,direction);
 }
 private void refreshTransport(RadioStation station,boolean music,boolean picture,boolean videoContent,boolean liveChannel){
  RemoteMediaClient remote=remote();
  Player player=remote==null?localPlayer():null;
  mute.setVisibility(picture?GONE:VISIBLE);
  muteSpacing.setVisibility(mute.getVisibility());
  if(!picture)PlaybackMute.update(mute,CastPlayback.session(getContext()));
  boolean showAudio=!videoContent&&!picture;
  boolean hasQueue=showAudio&&(station!=null||remote!=null||player!=null||parked!=null&&parked.file!=null);
  boolean file=!picture&&station==null&&!liveChannel;
  rewind.setVisibility(file?VISIBLE:GONE);
  forward.setVisibility(file?VISIBLE:GONE);
  enable(rewind,seekable());
  enable(forward,seekable());
  previous.setVisibility(hasQueue?VISIBLE:GONE);
  next.setVisibility(hasQueue?VISIBLE:GONE);
  boolean canPrevious=station!=null?adjacent(station,-1)!=null:remote!=null?AudioPrevious.available(remote):AudioPrevious.available(player);
  boolean canNext=station!=null?adjacent(station,1)!=null:remote!=null?PlaybackNavigation.canMove(remote,1):PlaybackNavigation.canMove(player,1);
  enable(previous,canPrevious);
  enable(next,canNext);
  MusicTransport.refresh(shuffle,repeat,music,player);
 }
 private void enable(ImageButton button,boolean enabled){button.setEnabled(enabled);button.setAlpha(enabled?1f:0.35f);}
 private void skip(int direction){
  if(!seekable())return;
  long target=AudioSeek.target(progressPosition,progressDuration,direction);
  RemoteMediaClient remote=remote();
  if(remote!=null)remote.seek(new com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition(target).build());
  else localPlayer().seekTo(target);
 }
 private boolean dismissPlayback(){
  if(video!=null&&!video.stop())return false;
  if(!PlaybackDismiss.stop(getContext()))return false;
  ParkedPlayback.clear(getContext());
  dismissedSelection=CastPlayback.selection();
  return true;
 }
 private void move(int direction){
  RemoteMediaClient remote=remote();
  RadioStation station=parked!=null?parked.radio:
   remote==null?RadioPlaybackService.selectedStation():CastPlayback.radioStation(getContext());
  if(station!=null){
   RadioStation target=adjacent(station,direction);
   if(target==null)return;
   if(remote!=null){
    CastPlayback.playRadio(getContext(),target,remote.isPlaying()||remote.isBuffering());
   }else if(parked!=null||!RadioPlaybackService.playing(station.id)){
    ParkedPlayback.selectRadio(getContext(),target);
    if(parked==null)RadioPlaybackService.stopForSourceSwitch(getContext());
   }else{
    getContext().startService(RadioPlaybackService.internalIntent(getContext(),direction<0?RadioPlaybackService.PREVIOUS:RadioPlaybackService.NEXT));
   }
  }else if(parked!=null){
   return;
  }else if(remote!=null){
   if(direction<0)audioPrevious.press(remote);
   else PlaybackNavigation.move(remote,direction);
  }else{
   Player player=localPlayer();
   if(direction<0)audioPrevious.press(player);
   else PlaybackNavigation.move(player,direction);
  }
 }
 private void sizeArtwork(boolean besidePreview){
  if(fullPlayer)return;
  LayoutParams position=(LayoutParams)artwork.getLayoutParams();
  int size=dp(besidePreview?36:64);
  if(position.width==size)return;
  position.width=size;
  position.height=size;
  position.setMarginEnd(dp(besidePreview?8:12));
  artwork.setLayoutParams(position);
 }

 private void updateArtwork(Object model,String title,int fallback,String mediaKey){
  artwork.setContentDescription(UiText.text("Billede til "+title));
  var manager=com.bumptech.glide.Glide.with(getContext().getApplicationContext());
  if(title.isEmpty()){
   manager.clear(artwork);
   artwork.setVisibility(GONE);
   coverState.clear();
   return;
  }
  if(!coverState.update(mediaKey,model,fallback))return;
  model=coverState.model();
  if(model==null){
   manager.clear(artwork);
   artwork.setImageResource(fallback);
   artwork.setVisibility(fallback==0?GONE:VISIBLE);
   return;
  }
  artwork.setVisibility(VISIBLE);
  if(fallback==R.drawable.ic_image){
   PictureThumbnails.load(artwork,model.toString(),160);
   return;
  }
  var request=manager.load(model).placeholder((android.graphics.drawable.Drawable)null).fitCenter().dontAnimate();
  if(fallback!=0)request.error(fallback);
  else request.listener(new com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable>(){
   public boolean onLoadFailed(com.bumptech.glide.load.engine.GlideException error,Object requested,
      com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target,boolean first){
    artwork.setVisibility(GONE);
    return false;
   }
   public boolean onResourceReady(android.graphics.drawable.Drawable resource,Object requested,
      com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target,
      com.bumptech.glide.load.DataSource source,boolean first){
    artwork.setVisibility(VISIBLE);
    return false;
   }
  });
  request.into(artwork);
 }
 private static boolean isCastRadio(com.google.android.gms.cast.framework.media.RemoteMediaClient remote){
  return remote!=null&&remote.isLiveStream()&&remote.getMediaInfo()!=null&&remote.getMediaInfo().getMetadata()!=null&&remote.getMediaInfo().getMetadata().getMediaType()==com.google.android.gms.cast.MediaMetadata.MEDIA_TYPE_MUSIC_TRACK;
 }
 private void transport(){
  if(parked!=null){video.resumeParked(parked);return;}
  if(CastPlayback.image(getContext())){open();return;}
  if(CastPlayback.hasMedia(getContext())&&video!=null&&!video.title().isEmpty()&&video.liveChannel()){video.toggle();return;}
  if(CastPlayback.hasMedia(getContext())){com.google.android.gms.cast.framework.media.RemoteMediaClient remote=CastPlayback.remote(getContext());if(isCastRadio(remote))CastPlayback.toggleRadio(remote,remote.getMediaInfo());else CastPlayback.toggle(getContext());return;}
  if(LocalAudioService.current()!=null){getContext().startService(LocalAudioService.command(getContext(),LocalAudioService.TOGGLE));return;}
  if(RadioPlaybackService.selectedFile()!=null){getContext().startService(RadioPlaybackService.internalIntent(getContext(),RadioPlaybackService.TRANSPORT_TOGGLE));return;}
  if(video!=null&&!video.title().isEmpty()){video.toggle();return;}
  RadioStation station=RadioPlaybackService.selectedStation();if(station==null)return;
  getContext().startService(RadioPlaybackService.internalIntent(getContext(),RadioPlaybackService.TRANSPORT_TOGGLE));post(this::refresh);
 }
 private void openCover(){
  if(parked!=null){open();return;}
  if(PlaybackListOrigin.open(getContext(),PlaybackListOrigin.activeKey(getContext())))return;
  if(video==null||!video.openPlayingList())open();
 }
 private void open(){
  if(parked!=null){
   if(fullPlayer)return;
   Context context=getContext();
   if(context instanceof MainActivity main)main.openFullscreenAudio();
   else context.startActivity(new Intent(context,MainActivity.class)
    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("openFullPlayer",true));
   return;
  }
  if(CastPlayback.image(getContext())){getContext().startActivity(ImageViewerActivity.reopenIntent(getContext()));return;}
  if(CastPlayback.hasMedia(getContext())){
   if(!CastPlayback.audio(getContext())&&video!=null)video.open();
   else getContext().startActivity(new Intent(getContext(),AudioPlayerActivity.class).putExtra("cast",true));
   return;
  }
  if(RadioPlaybackService.selectedFile()!=null){getContext().startActivity(new Intent(getContext(),AudioPlayerActivity.class));return;}
  LocalMedia file=LocalAudioService.current();
  if(file!=null&&!file.audio()||file==null&&video!=null&&!video.title().isEmpty()){if(video!=null)video.open();return;}
  getContext().startActivity(new Intent(getContext(),AudioPlayerActivity.class).putExtra("local",file!=null));
 }
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();removeCallbacks(tick);post(tick);}
 @Override protected void onWindowVisibilityChanged(int visibility){
  super.onWindowVisibilityChanged(visibility);
  if(previewFrame!=null){
   if(visibility==VISIBLE)refresh();
   else setPreviewPlayer(null);
  }
 }
 void releasePreview(){setPreviewPlayer(null);}
 @Override protected void onDetachedFromWindow(){removeCallbacks(tick);setPreviewPlayer(null);com.bumptech.glide.Glide.with(getContext().getApplicationContext()).clear(artwork);artwork.setImageDrawable(null);artwork.setVisibility(GONE);coverState.clear();super.onDetachedFromWindow();}
}
