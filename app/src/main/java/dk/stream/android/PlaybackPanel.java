package dk.stream.android;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import androidx.media3.common.Player;
import androidx.media3.ui.PlayerView;
import com.google.android.gms.cast.framework.CastSession;

/** One video viewport and one tap-to-reveal overlay in both windowed and fullscreen modes. */
@android.annotation.SuppressLint("ViewConstructor")
@androidx.media3.common.util.UnstableApi
public final class PlaybackPanel extends FrameLayout {
 public interface Actions {
  default void pickSubtitle(){}
  default String programme(){return "";}
  default Player player(){return null;}
  default ParkedPlayback parkedVideo(){return null;}
  default boolean landscape(){return false;}
  default void rotateFullscreen(){}
  default boolean audioModeAvailable(){return false;}
  default boolean audioOnly(){return false;}
  default void toggleVideoPicture(){}
  void togglePlayback();void toggleFullscreen();void volumeFailed();
  boolean playing();boolean fullscreen();CastSession castSession();default void openPlayingList(){}default boolean openPodcastList(String expectedKey){return false;}default FavoriteLists.Item downloadItem(){return null;}default boolean recordingAvailable(){return false;}default boolean recording(){return false;}default void toggleRecording(){}default boolean backupAvailable(){return false;}default void switchBackup(){}default boolean liveChannel(){return false;}default void goLive(){}default Object castCover(){return null;}default void chooseCast(){}default boolean pictureInPicture(){return false;}
 }
 public final PlayerView video;
 private final CastingArtwork castingArtwork;
 private final LinearLayout fullscreenCast;
 private final ImageView fullscreenCover;
 private final CastingStatus fullscreenCastingStatus;
 private String expectedCastMedia;
 private final PlaybackCoverState fullscreenCoverState=new PlaybackCoverState();
 private final androidx.media3.ui.SubtitleView externalCues;
 private SrtSubtitles externalSubtitle;
 private String subtitleKey="",renderedCue="";
 private int externalOffset;
 private String appliedCastUrl;
 private final Runnable castSubtitleUpdate=()->updateCastSubtitle();
 private final Runnable subtitleTick;
 private Runnable createSubtitleTick(){return new Runnable(){
  @Override public void run(){
   Player player=video.getPlayer();
   boolean local=player!=null&&actions.castSession()==null&&hasExternalSubtitle();
   if(video.getSubtitleView()!=null)video.getSubtitleView().setVisibility(local?INVISIBLE:VISIBLE);
   String cue=local?externalSubtitle.cueAt(player.getCurrentPosition()-externalOffset*100L):"";
   if(!cue.equals(renderedCue)){
    renderedCue=cue;
    externalCues.setCues(cue.isEmpty()?java.util.Collections.emptyList():
     java.util.Collections.singletonList(new androidx.media3.common.text.Cue.Builder().setText(cue).build()));
   }
   if(local)postDelayed(this,100);
  }
 };}
 private final Actions actions;
 private final ImageButton play,mute,fullscreen,settings,back,rotate,rewind,forward,audioMode;
 private final SeekBar timeline;
 private final TextView title,programme,time;
 private boolean liveWasPaused;private long liveBaseline=androidx.media3.common.C.TIME_UNSET;
 private final LinearLayout controls,outputs,buttons,progress;
 private final CastOutputButton castOutput;
 private boolean fullscreenMode,tracking;private int outputCutoutTop,outputCutoutRight;
 private final Runnable hideControls=()->hideControls();
 private final Runnable progressTick=new Runnable() {
  @Override public void run() {if(controls.getVisibility()==VISIBLE) {PlaybackMute.update(mute,actions.castSession());refreshProgress();postDelayed(this,500);}}
 };
 private ImageButton backup,record;
 public PlaybackPanel(Context context,Actions actions) {
  super(context);this.actions=actions;setBackgroundColor(Color.BLACK);
  video=new PlayerView(context);video.setUseController(false);video.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER);
  addView(video,new FrameLayout.LayoutParams(-1,-1));
  externalCues=new androidx.media3.ui.SubtitleView(context);
  externalCues.setUserDefaultStyle();externalCues.setUserDefaultTextSize();
  addView(externalCues,new FrameLayout.LayoutParams(-1,-1));
  subtitleTick=createSubtitleTick();
  castingArtwork=new CastingArtwork(context);
  castingArtwork.setVisibility(GONE);
  addView(castingArtwork,new FrameLayout.LayoutParams(-1,-1));
  fullscreenCast=new LinearLayout(context);
  fullscreenCast.setOrientation(LinearLayout.VERTICAL);
  fullscreenCast.setGravity(Gravity.CENTER);
  fullscreenCast.setBackgroundColor(Color.BLACK);
  fullscreenCast.setPadding(dp(48),dp(52),dp(48),dp(64));
  fullscreenCast.setVisibility(GONE);
  fullscreenCover=new ImageView(context);
  fullscreenCover.setScaleType(ImageView.ScaleType.FIT_CENTER);
  fullscreenCover.setOnClickListener(view->{if(!actions.openPodcastList(expectedCastMedia))toggleControls();});
  fullscreenCover.setOnLongClickListener(view->{actions.openPlayingList();return true;});
  fullscreenCast.addView(fullscreenCover,new LinearLayout.LayoutParams(-1,0,1));
  fullscreenCastingStatus=new CastingStatus(context);
  fullscreenCast.addView(fullscreenCastingStatus,new LinearLayout.LayoutParams(-1,-2));
  addView(fullscreenCast,new FrameLayout.LayoutParams(-1,-1));
  fullscreenCast.setOnClickListener(view->toggleControls());
  video.setOnClickListener(view->toggleControls());
  video.setOnTouchListener((view,event)->{if(event.getActionMasked()==MotionEvent.ACTION_UP) view.performClick();return true;});
  controls=new LinearLayout(context);controls.setOrientation(LinearLayout.VERTICAL);controls.setBackgroundColor(0xDD101010);
  title=new TextView(context);title.setTextColor(Color.WHITE);title.setTextSize(13);title.setSingleLine();title.setOnLongClickListener(view->{FavoriteLists.Item item=actions.downloadItem();if(!MediaDownloads.eligible(item))return false;MediaDownloads.show(title,getContext(),item);return true;});title.setPadding(dp(12),dp(4),dp(12),0);controls.addView(title);
  programme=new TextView(context);
  programme.setTextColor(0xFFAAAAAA);
  programme.setTextSize(13);
  programme.setPadding(dp(12),0,dp(12),0);
  PlaybackBarTitle.enable(programme);
  programme.setVisibility(GONE);
  controls.addView(programme);
  buttons=new LinearLayout(context);
  buttons.setGravity(Gravity.CENTER);
  controls.addView(buttons,new LinearLayout.LayoutParams(-1,dp(60)));
  mute=button(buttons,R.drawable.ic_volume,R.string.mute_action,this::toggleMute);
  backup=button(buttons,R.drawable.ic_tv_backup,R.string.tv_backup_next,actions::switchBackup);
  backup.setVisibility(GONE);
  record=button(buttons,R.drawable.ic_record,R.string.record_tv,actions::toggleRecording);
  record.setImageTintMode(android.graphics.PorterDuff.Mode.SRC_ATOP);
  record.setImageTintList(PlaybackPressFeedback.colors(Color.TRANSPARENT));
  record.setVisibility(GONE);
  rewind=button(buttons,R.drawable.ic_rewind_10,R.string.seek_back_10,()->skip(-1));
  play=button(buttons,R.drawable.ic_primary_play,R.string.play_action,actions::togglePlayback);
  play.setPadding(dp(14),dp(14),dp(14),dp(14));
  play.setImageTintList(android.content.res.ColorStateList.valueOf(Color.BLACK));
  play.setColorFilter(Color.BLACK,android.graphics.PorterDuff.Mode.SRC_IN);
  play.setBackground(getContext().getDrawable(R.drawable.widget_queue_play_background));
  play.setScaleX(0.95f);
  play.setScaleY(0.95f);
  forward=button(buttons,R.drawable.ic_forward_10,R.string.seek_forward_10,()->skip(1));
  fullscreen=button(buttons,R.drawable.ic_fullscreen,R.string.fullscreen_action,actions::toggleFullscreen);
  audioMode=button(buttons,R.drawable.ic_transport_video,R.string.video_audio_only,actions::toggleVideoPicture);
  audioMode.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
  audioMode.setVisibility(GONE);
  progress=new LinearLayout(context);progress.setGravity(Gravity.CENTER_VERTICAL);progress.setPadding(dp(8),0,dp(8),0);controls.addView(progress,new LinearLayout.LayoutParams(-1,dp(44)));
  time=new TextView(context);time.setTextColor(Color.LTGRAY);time.setTextSize(11);progress.addView(time);
  timeline=new SeekBar(context);timeline.setMax(1000);timeline.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF3686FF));timeline.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFF3686FF));timeline.setContentDescription(context.getString(R.string.seek_position));progress.addView(timeline,new LinearLayout.LayoutParams(0,-1,1));
  timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
   public void onProgressChanged(SeekBar bar,int value,boolean fromUser) {if(fromUser && duration()>0) seekTo(duration()*value/1000);}
   public void onStartTrackingTouch(SeekBar bar) {tracking=true;removeCallbacks(hideControls);}
   public void onStopTrackingTouch(SeekBar bar) {tracking=false;scheduleHide();}
  });
  settings=new ImageButton(context);settings.setImageResource(R.drawable.ic_settings);settings.setImageTintList(android.content.res.ColorStateList.valueOf(Color.LTGRAY));settings.setBackgroundColor(Color.TRANSPARENT);PlaybackPressFeedback.apply(settings);settings.setContentDescription(context.getString(R.string.player_settings));settings.setPadding(dp(8),dp(8),dp(8),dp(8));buttons.addView(settings,new LinearLayout.LayoutParams(0,dp(44)));settings.setOnClickListener(this::showSettings);
  addView(controls,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
  controls.addOnLayoutChangeListener((view,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->
   positionCastingStatus());
  back=new ImageButton(context);back.setImageResource(R.drawable.ic_expand_more);back.setContentDescription(UiText.text("Tilbage"));back.setImageTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));back.setBackgroundColor(Color.TRANSPARENT);PlaybackPressFeedback.apply(back);back.setPadding(dp(12),dp(12),dp(12),dp(12));FrameLayout.LayoutParams backPosition=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.START);backPosition.setMargins(dp(8),dp(8),dp(8),dp(8));addView(back,backPosition);back.setVisibility(GONE);back.setOnClickListener(view->{if(actions.fullscreen())actions.toggleFullscreen();});
  rotate=new ImageButton(context);
  rotate.setImageResource(R.drawable.ic_video_rotate);
  rotate.setImageTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
  rotate.setBackgroundColor(Color.TRANSPARENT);
  rotate.setPadding(dp(12),dp(12),dp(12),dp(12));
  PlaybackPressFeedback.apply(rotate);
  FrameLayout.LayoutParams rotatePosition=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.START);
  rotatePosition.setMarginStart(dp(56));
  rotatePosition.topMargin=dp(8);
  addView(rotate,rotatePosition);
  rotate.setOnClickListener(view->{actions.rotateFullscreen();showControls();});
  outputs=new LinearLayout(context);outputs.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);outputs.setBackgroundColor(Color.TRANSPARENT);outputs.addView(new AndroidAutoOutputButton(context),new LinearLayout.LayoutParams(dp(40),dp(48)));outputs.addView(new BluetoothOutputButton(context),new LinearLayout.LayoutParams(dp(40),dp(48)));
  castOutput=new CastOutputButton(context){@Override public boolean performClick(){if(android.os.Build.VERSION.SDK_INT>=37&&context instanceof android.app.Activity&&context.checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK")!=android.content.pm.PackageManager.PERMISSION_GRANTED){((android.app.Activity)context).requestPermissions(new String[]{"android.permission.ACCESS_LOCAL_NETWORK"},7301);return true;}return super.performClick();}};castOutput.setBackgroundColor(Color.TRANSPARENT);outputs.addView(castOutput,new LinearLayout.LayoutParams(dp(40),dp(48)));FrameLayout.LayoutParams outputPosition=new FrameLayout.LayoutParams(-2,dp(48),Gravity.TOP|Gravity.RIGHT);outputPosition.setMargins(0,0,0,0);addView(outputs,outputPosition);
  androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(this,(view,insets)->{
   androidx.core.graphics.Insets cutout=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.displayCutout()
    |androidx.core.view.WindowInsetsCompat.Type.systemBars());
   controls.setPadding(fullscreenMode?cutout.left:0,0,fullscreenMode?cutout.right:0,fullscreenMode?cutout.bottom:0);FrameLayout.LayoutParams position=(FrameLayout.LayoutParams)back.getLayoutParams();position.setMarginStart(dp(8)+cutout.left);position.topMargin=dp(8)+cutout.top;back.setLayoutParams(position);
   rotatePosition.setMarginStart(dp(56)+cutout.left);rotatePosition.topMargin=dp(8)+cutout.top;
   rotate.setLayoutParams(rotatePosition);outputCutoutTop=cutout.top;outputCutoutRight=cutout.right;positionOutputs();return insets;
  });
  hideControls();refresh();setVisibility(GONE);
 }
 @Override protected void onMeasure(int widthSpec,int heightSpec) {
  if(!fullscreenMode && MeasureSpec.getMode(heightSpec)!=MeasureSpec.EXACTLY) heightSpec=MeasureSpec.makeMeasureSpec(dp(210),MeasureSpec.EXACTLY);
  int available=Math.max(0,MeasureSpec.getSize(widthSpec)-controls.getPaddingLeft()-controls.getPaddingRight());
  int slotWidth=balancedSlots(buttons,play,available,dp(fullscreenMode?66:56));
  for(int index=0;index<buttons.getChildCount();index++){
   View button=buttons.getChildAt(index);
   LinearLayout.LayoutParams position=(LinearLayout.LayoutParams)button.getLayoutParams();
   int diameter=Math.min(dp(56),slotWidth);
   position.width=button==play?diameter:slotWidth;
   position.height=button==play?diameter:dp(44);
   // Reserve one equal-width slot for the round button, including its side margins.
   int extra=slotWidth-position.width;
   position.leftMargin=extra/2;
   position.rightMargin=extra-position.leftMargin;
  }
  super.onMeasure(widthSpec,heightSpec);
 }
 private java.util.List<ImageButton> videoButtons(){
  return java.util.List.of(mute,backup,record,rewind,play,forward,fullscreen,audioMode,settings);
 }
 private static void distributeButtons(LinearLayout row,java.util.List<ImageButton> order,ImageButton primary){
  var before=new java.util.ArrayList<ImageButton>();
  var after=new java.util.ArrayList<ImageButton>();
  var hidden=new java.util.ArrayList<ImageButton>();
  var side=before;
  for(ImageButton child:order){
   if(child==primary)side=after;
   else if(child.getVisibility()==GONE)hidden.add(child);
   else side.add(child);
  }
  while(before.size()>after.size()+1)after.add(before.remove(0));
  while(after.size()>before.size()+1)before.add(0,after.remove(after.size()-1));
  before.add(primary);
  before.addAll(after);
  before.addAll(hidden);
  for(int index=0;index<before.size();index++){
   if(row.getChildAt(index)==before.get(index))continue;
   for(ImageButton child:before)row.bringChildToFront(child);
   break;
  }
 }
 private static int balancedSlots(LinearLayout row,View primary,int available,int maxWidth){
  int before=0,after=0;
  boolean passedPrimary=false;
  for(int index=0;index<row.getChildCount();index++){
   View child=row.getChildAt(index);
   if(child==primary)passedPrimary=true;
   else if(child.getVisibility()!=GONE){
    if(passedPrimary)after++;
    else before++;
   }
  }
  int side=Math.max(before,after);
  int slot=Math.min(maxWidth,available/(side*2+1));
  row.setPaddingRelative((side-before)*slot,0,(side-after)*slot,0);
  return slot;
 }
 private int dp(int value) {return Math.round(value*getResources().getDisplayMetrics().density);}
 private ImageButton button(LinearLayout row,int icon,int label,Runnable click) {
  ImageButton button=new ImageButton(getContext());button.setImageResource(icon);button.setContentDescription(getContext().getString(label));button.setPadding(dp(8),dp(8),dp(8),dp(8));button.setBackgroundColor(Color.TRANSPARENT);PlaybackPressFeedback.apply(button);
  row.addView(button,new LinearLayout.LayoutParams(0,dp(44)));button.setOnClickListener(view->{click.run();if(controlsVisible()) scheduleHide();});return button;
 }
 public void setTitle(CharSequence name) {if(!android.text.TextUtils.equals(title.getText(),name)){liveWasPaused=false;liveBaseline=androidx.media3.common.C.TIME_UNSET;}title.setText(name);}
 public androidx.mediarouter.app.MediaRouteButton castButton(){return castOutput;}
 public boolean controlsVisible() {return controls.getVisibility()==VISIBLE;}
 private void toggleControls(){
  if(controlsVisible())hideControls();
  else showControls();
 }
 public void showControls() {controls.setVisibility(VISIBLE);refresh();removeCallbacks(progressTick);post(progressTick);scheduleHide();}
 public void hideControls() {removeCallbacks(hideControls);removeCallbacks(progressTick);controls.setVisibility(GONE);positionCastingStatus();back.setVisibility(GONE);rotate.setVisibility(GONE);video.hideController();}
 public void fullscreenLayout(boolean enabled) {
  fullscreenMode=enabled;outputs.setBackgroundColor(Color.TRANSPARENT);castOutput.setBackgroundColor(Color.TRANSPARENT);controls.setPadding(0,0,0,0);positionOutputs();
  video.setResizeMode(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);
  hideControls();requestLayout();refresh();
 }
 private void positionOutputs(){FrameLayout.LayoutParams position=(FrameLayout.LayoutParams)outputs.getLayoutParams();position.topMargin=fullscreenMode?dp(8)+outputCutoutTop:0;position.rightMargin=fullscreenMode?dp(8)+outputCutoutRight:0;outputs.setLayoutParams(position);}
 private void scheduleHide() {removeCallbacks(hideControls);if(!tracking && controlsVisible()&&(!fullscreenMode||actions.landscape())) postDelayed(hideControls,2500);}
 @Override public boolean dispatchTouchEvent(MotionEvent event) {
  if(event.getActionMasked()==MotionEvent.ACTION_DOWN) removeCallbacks(hideControls);
  boolean handled=super.dispatchTouchEvent(event);
  if(event.getActionMasked()==MotionEvent.ACTION_UP || event.getActionMasked()==MotionEvent.ACTION_CANCEL) scheduleHide();return handled;
 }
 @Override protected void onDetachedFromWindow() {removeCallbacks(hideControls);removeCallbacks(progressTick);removeCallbacks(subtitleTick);removeCallbacks(castSubtitleUpdate);super.onDetachedFromWindow();}
 private Player playbackPlayer(){
  Player player=actions.player();
  return player==null?video.getPlayer():player;
 }
 private void showSettings(View anchor) {
  Player player=playbackPlayer();boolean casting=actions.castSession()!=null;if(!casting&&player==null)return;
  removeCallbacks(hideControls);
  PopupMenu menu=new StablePopupMenu(getContext(),anchor);
  menu.getMenu().add(0,2,0,R.string.subtitles);
  if(!casting)menu.getMenu().add(0,3,1,R.string.audio_track);
  menu.setOnMenuItemClickListener(item->{
   int type=item.getItemId()==2?androidx.media3.common.C.TRACK_TYPE_TEXT:androidx.media3.common.C.TRACK_TYPE_AUDIO;
   if(type==androidx.media3.common.C.TRACK_TYPE_TEXT)showSubtitles(player);
   else new androidx.media3.ui.TrackSelectionDialogBuilder(getContext(),getContext().getString(R.string.audio_track),player,type).build().show();
   return true;
  });menu.setOnDismissListener(ignored->scheduleHide());menu.show();
 }
 private void showSubtitles(Player player){
  SubtitleTiming timing=SubtitleTiming.forPlayer(player);
  FolderSourceView form=new FolderSourceView(getContext());
  androidx.appcompat.app.AlertDialog dialog=new androidx.appcompat.app.AlertDialog.Builder(getContext())
   .setTitle(R.string.subtitles).setView(form).setPositiveButton(android.R.string.ok,null).create();
  form.button(form.content,R.string.subtitle_add_srt,()->{dialog.dismiss();actions.pickSubtitle();});
  if(hasExternalSubtitle())form.button(form.content,R.string.subtitle_remove_srt,()->{
   externalSubtitle=null;
   externalOffset=0;
   refreshExternalCues();
   updateCastSubtitle();
   dialog.dismiss();
  });
  if(player!=null&&actions.castSession()==null)form.button(form.content,R.string.subtitle_track,()->{
   dialog.dismiss();
   new androidx.media3.ui.TrackSelectionDialogBuilder(getContext(),getContext().getString(R.string.subtitles),
    player,androidx.media3.common.C.TRACK_TYPE_TEXT).setShowDisableOption(true).build().show();
  });
  if(timing!=null||hasExternalSubtitle()){
   TextView value=new TextView(getContext());
   value.setTextColor(Color.WHITE);
   value.setGravity(Gravity.CENTER);
   Runnable update=()->value.setText(getContext().getString(R.string.subtitle_offset,(hasExternalSubtitle()?externalOffset:timing==null?0:timing.offset())/10f));
   form.content.addView(value,new LinearLayout.LayoutParams(-1,dp(40)));
   LinearLayout adjustments=form.actions();
   form.button(adjustments,"−",()->{adjustSubtitle(player,timing,-1);update.run();});
   form.button(adjustments,"+",()->{adjustSubtitle(player,timing,1);update.run();});
   update.run();
  }
  dialog.show();
 }
 private boolean hasExternalSubtitle(){
  return externalSubtitle!=null&&subtitleKey.equals(currentSubtitleKey());
 }
 String currentSubtitleKey(){
  if(actions.castSession()!=null)return CastPlayback.historyKey(getContext());
  Player player=video.getPlayer();
  return player==null||player.getCurrentMediaItem()==null?"":player.getCurrentMediaItem().mediaId;
 }
 void setExternalSubtitle(String key,SrtSubtitles subtitles){
  if(key.isEmpty()||!key.equals(currentSubtitleKey()))return;
  if(!key.equals(subtitleKey))externalOffset=0;
  subtitleKey=key;
  externalSubtitle=subtitles;
  refreshExternalCues();
  updateCastSubtitle();
 }
 private void adjustSubtitle(Player player,SubtitleTiming timing,int direction){
  if(!hasExternalSubtitle()){
   if(timing!=null)timing.adjust(player,direction);
   return;
  }
  externalOffset+=direction;
  refreshExternalCues();
  removeCallbacks(castSubtitleUpdate);
  if(actions.castSession()!=null)postDelayed(castSubtitleUpdate,500);
 }
 private void refreshExternalCues(){
  removeCallbacks(subtitleTick);
  subtitleTick.run();
 }
 private void updateCastSubtitle(){
  var remote=CastPlayback.remote(getContext());
  if(actions.castSession()==null||remote==null||remote.getMediaInfo()==null)return;
  appliedCastUrl=remote.getMediaInfo().getContentId();
  CastSubtitles.apply(getContext(),hasExternalSubtitle()?externalSubtitle:null,externalOffset);
 }
 private long duration() {
  ParkedPlayback saved=actions.parkedVideo();
  if(saved!=null)return saved.duration;
  CastSession session=actions.castSession();
  if(session!=null && session.getRemoteMediaClient()!=null) return session.getRemoteMediaClient().getStreamDuration();
  Player player=playbackPlayer();return player==null?0:Math.max(0,player.getDuration());
 }
 private long position() {
  ParkedPlayback saved=actions.parkedVideo();
  if(saved!=null)return saved.position;
  CastSession session=actions.castSession();if(session!=null && session.getRemoteMediaClient()!=null) return session.getRemoteMediaClient().getApproximateStreamPosition();
  Player player=playbackPlayer();return player==null?0:Math.max(0,player.getCurrentPosition());
 }
 private boolean seekable() {
  if(actions.parkedVideo()!=null)return false;
  CastSession session=actions.castSession();
  if(session!=null && session.getRemoteMediaClient()!=null) return !session.getRemoteMediaClient().isLiveStream() && duration()>0;
  Player player=playbackPlayer();return player!=null && player.isCurrentMediaItemSeekable() && duration()>0;
 }
 private void skip(int direction) {
  seekTo(AudioSeek.target(position(),duration(),direction));
 }
 private void seekTo(long value) {
  if(!seekable()) return;long target=Math.max(0,Math.min(duration(),value));CastSession session=actions.castSession();
  if(session!=null && session.getRemoteMediaClient()!=null) session.getRemoteMediaClient().seek(target);
  else {Player player=playbackPlayer();if(player!=null)player.seekTo(target);}
 }
 private String clock(long ms) {long seconds=Math.max(0,ms/1000);return String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
 public boolean liveChannel(){CastSession session=actions.castSession();if(session!=null&&session.getRemoteMediaClient()!=null)return session.getRemoteMediaClient().getMediaInfo()==null?actions.liveChannel():session.getRemoteMediaClient().isLiveStream();Player player=video.getPlayer();return actions.liveChannel()||player!=null&&player.isCurrentMediaItemLive();}
 public boolean liveNow(){CastSession session=actions.castSession();if(session!=null&&session.getRemoteMediaClient()!=null)return session.getRemoteMediaClient().isLiveStream()&&session.getRemoteMediaClient().isPlaying()&&!needsLive();Player player=video.getPlayer();return liveChannel()&&player!=null&&player.isPlaying()&&!needsLive();}
 public void resetLive(){liveWasPaused=false;liveBaseline=androidx.media3.common.C.TIME_UNSET;}
 public boolean needsLive(){
  CastSession session=actions.castSession();if(session!=null)return LivePlayback.behind(session.getRemoteMediaClient());
  Player player=video.getPlayer();boolean channel=actions.liveChannel()||player!=null&&player.isCurrentMediaItemLive();if(!channel){liveWasPaused=false;return false;}
  if(player!=null&&!player.getPlayWhenReady()&&player.getPlaybackState()==Player.STATE_READY)liveWasPaused=true;
  long offset=player==null?androidx.media3.common.C.TIME_UNSET:player.getCurrentLiveOffset();long target=androidx.media3.common.C.TIME_UNSET;
  if(player!=null&&!player.getCurrentTimeline().isEmpty()){androidx.media3.common.Timeline.Window window=player.getCurrentTimeline().getWindow(player.getCurrentMediaItemIndex(),new androidx.media3.common.Timeline.Window());if(window.liveConfiguration!=null)target=window.liveConfiguration.targetOffsetMs;}
  if(target!=androidx.media3.common.C.TIME_UNSET)liveBaseline=target;else if(liveBaseline==androidx.media3.common.C.TIME_UNSET&&player!=null&&player.isPlaying()&&offset!=androidx.media3.common.C.TIME_UNSET)liveBaseline=offset;
  return liveWasPaused||offset!=androidx.media3.common.C.TIME_UNSET&&liveBaseline!=androidx.media3.common.C.TIME_UNSET&&offset>liveBaseline+5000;
 }
 private void refreshRecording(){boolean active=actions.recording();record.setVisibility(actions.recordingAvailable()?VISIBLE:GONE);record.setImageResource(active?R.drawable.ic_record_stop:R.drawable.ic_record);record.setContentDescription(getContext().getString(active?R.string.stop_recording:R.string.record_tv));play.setEnabled(!active);backup.setEnabled(!active);for(int index=0;index<outputs.getChildCount();index++)outputs.getChildAt(index).setEnabled(!active);}
 private void refreshProgress() {
  refreshRecording();
  boolean isLive=liveChannel();
  refreshSeekButtons(isLive);
  distributeButtons(buttons,videoButtons(),play);
  boolean enabled=!isLive&&seekable();
  progress.setVisibility(isLive?GONE:VISIBLE);
  if(isLive){time.setText("");return;}
  timeline.setEnabled(enabled);
  if(!tracking) timeline.setProgress(duration()>0?(int)Math.min(1000,position()*1000/duration()):0);
  time.setText(duration()>0?getContext().getString(R.string.playback_time,clock(position()),clock(duration())):"");
 }
 private void positionCastingStatus(){
  int bottom=controlsVisible()?Math.max(dp(64),controls.getHeight()+dp(12)):dp(64);
  if(fullscreenCast.getPaddingBottom()!=bottom)
   fullscreenCast.setPadding(dp(48),dp(52),dp(48),bottom);
 }
 void expectCastMedia(String key){
  expectedCastMedia=key;
  fullscreenCoverState.clear();
 }
 private void updateCastingArtwork(){
  CastSession session=actions.castSession();
  ParkedPlayback saved=actions.parkedVideo();
  boolean casting=session!=null&&saved==null;
  castingArtwork.setVisibility(casting&&!fullscreenMode?VISIBLE:GONE);
  fullscreenCast.setVisibility((casting||saved!=null)&&fullscreenMode?VISIBLE:GONE);
  fullscreenCastingStatus.show(casting&&fullscreenMode,casting&&fullscreenMode&&CastPlayback.audioOnlyVideo(getContext()));
  if((casting||saved!=null)&&fullscreenMode)positionCastingStatus();
  if(saved!=null&&fullscreenMode){
   Object cover=saved.file!=null?saved.file:LogoRequests.model(saved.video.logoUrl,saved.video.url);
   showFullscreenCover(saved.file!=null?saved.file.uri:saved.video.url,cover,R.drawable.ic_video);
   return;
  }
  if(!casting){
   expectedCastMedia=null;
   fullscreenCoverState.clear();
   return;
  }
  if(!fullscreenMode)return;
  String activeKey=CastPlayback.historyKey(getContext());
  if(expectedCastMedia!=null&&expectedCastMedia.equals(activeKey))expectedCastMedia=null;
  boolean waiting=expectedCastMedia!=null;
  var remote=waiting?null:session.getRemoteMediaClient();
  var media=remote==null?null:remote.getMediaInfo();
  var metadata=media==null?null:media.getMetadata();
  Object cover=waiting?null:CastPlayback.phoneArtwork(getContext());
  if(cover==null&&metadata!=null&&!metadata.getImages().isEmpty())cover=metadata.getImages().get(0).getUrl();
  if(cover==null)cover=actions.castCover();
  int fallback=R.drawable.ic_video;
  String key=waiting?expectedCastMedia:activeKey;
  FavoriteLists.Item item=waiting?null:CastPlayback.downloadItem(getContext());
  if(item!=null&&item.file!=null&&!item.file.podcastCoverKey.isEmpty()){
   cover=PodcastFolderCovers.playbackCover(getContext(),item.file);
   key=PodcastFolderCovers.playbackCoverIdentity(getContext(),item.file);
   fallback=R.drawable.ic_podcast_white;
  }
  showFullscreenCover(key,cover,fallback);
 }
 private void showFullscreenCover(String key,Object cover,int fallback){
  if(!fullscreenCoverState.update(key,cover,fallback))return;
  com.bumptech.glide.Glide.with(getContext()).load(fullscreenCoverState.model())
   .fallback(fallback).placeholder(fallback).error(fallback).fitCenter().into(fullscreenCover);
 }
 private void refreshButtons(){
  audioMode.setVisibility(actions.audioModeAvailable()?VISIBLE:GONE);
  audioMode.setContentDescription(getContext().getString(actions.audioOnly()?R.string.video_show_picture:R.string.video_audio_only));
  backup.setVisibility(actions.backupAvailable()?VISIBLE:GONE);
  record.setVisibility(actions.recordingAvailable()?VISIBLE:GONE);record.setImageResource(actions.recording()?R.drawable.ic_record_stop:R.drawable.ic_record);record.setContentDescription(getContext().getString(actions.recording()?R.string.stop_recording:R.string.record_tv));
  boolean playing=actions.playing();
  play.setImageResource(playing?R.drawable.ic_primary_pause:R.drawable.ic_primary_play);
  play.setContentDescription(getContext().getString(playing?R.string.pause_action:R.string.play_action));
  fullscreen.setEnabled(true);fullscreen.setImageResource(actions.fullscreen()?R.drawable.ic_fullscreen_exit:R.drawable.ic_fullscreen);fullscreen.setContentDescription(getContext().getString(actions.fullscreen()?R.string.exit_fullscreen:R.string.fullscreen_action));
  PlaybackMute.update(mute,actions.castSession());
  var remote=actions.castSession()==null?null:actions.castSession().getRemoteMediaClient();
  settings.setEnabled(playbackPlayer()!=null||remote!=null&&remote.getMediaInfo()!=null);
  refreshRecording();
  refreshSeekButtons(liveChannel());
  distributeButtons(buttons,videoButtons(),play);
 }
 private void refreshSeekButtons(boolean live){
  boolean seek=!live&&seekable();
  for(ImageButton button:new ImageButton[]{rewind,forward}){
   button.setVisibility(live?GONE:VISIBLE);
   button.setEnabled(seek);
   button.setAlpha(seek?1f:0.35f);
  }
 }

 final class CardControls extends LinearLayout {
  private final java.util.List<ImageButton> sources=videoButtons();
  private final java.util.List<ImageButton> copies=new java.util.ArrayList<>();
  private final android.graphics.drawable.Drawable[] originals=new android.graphics.drawable.Drawable[sources.size()];
  CardControls(Context context,Runnable openFullscreen,Runnable togglePlayback){
   super(context);
   setGravity(Gravity.CENTER);
   for(ImageButton source:sources){
    ImageButton copy=new ImageButton(context);
    copy.setScaleType(source==audioMode?ImageView.ScaleType.CENTER_INSIDE:ImageView.ScaleType.FIT_CENTER);
    copy.setBackground(source==play?context.getDrawable(R.drawable.widget_queue_play_background):null);
    PlaybackPressFeedback.apply(copy);
    copy.setOnClickListener(view->{
     if(source==settings)showSettings(view);
     else if(source==fullscreen)openFullscreen.run();
     else if(source==play)togglePlayback.run();
     else if(source==mute){toggleMute();PlaybackMute.update(copy,actions.castSession());}
     else source.performClick();
    });
    copies.add(copy);
    addView(copy,new LinearLayout.LayoutParams(0,dp(44)));
   }
  }
  void sync(boolean live){
   refreshButtons();
   for(int index=0;index<getChildCount();index++){
    ImageButton source=sources.get(index);
    ImageButton copy=copies.get(index);
    var drawable=source.getDrawable();
    if(source==mute)PlaybackMute.update(copy,actions.castSession());
    else if(source==rewind||source==forward){
     if(originals[index]!=drawable){
      originals[index]=drawable;
      copy.setImageResource(source==rewind?R.drawable.ic_transport_rewind_10:R.drawable.ic_transport_forward_10);
     }
    }else if(originals[index]!=drawable){
     originals[index]=drawable;
     if(drawable==null)copy.setImageDrawable(null);
     else if(drawable.getConstantState()!=null)
      copy.setImageDrawable(drawable.getConstantState().newDrawable(getResources()).mutate());
    }
    copy.setImageTintMode(source.getImageTintMode());
    copy.setImageTintList(source.getImageTintList());
    if(source==play)copy.setColorFilter(Color.BLACK,android.graphics.PorterDuff.Mode.SRC_IN);
    copy.setVisibility(live&&(source==rewind||source==forward)?GONE:source.getVisibility());
    copy.setEnabled(source.isEnabled());
    copy.setAlpha(source.getAlpha());
    copy.setContentDescription(source.getContentDescription());
   }
   distributeButtons(this,copies,copies.get(sources.indexOf(play)));
  }
  private int primaryIndex(){
   return indexOfChild(copies.get(sources.indexOf(play)));
  }
  private int visibleButtons(int from,int to){
   int count=0;
   for(int index=from;index<to;index++)if(getChildAt(index).getVisibility()!=GONE)count++;
   return count;
  }
  @Override protected void onMeasure(int widthSpec,int heightSpec){
   int primary=primaryIndex();
   int side=Math.max(visibleButtons(0,primary),visibleButtons(primary+1,getChildCount()));
   int size=Math.min(dp(44),MeasureSpec.getSize(widthSpec)/(side*2+1));
   for(int i=0;i<getChildCount();i++){
    View child=getChildAt(i);
    View source=sources.get(copies.indexOf(child));
    float padding=source==play?0.25f:source==rewind||source==forward?0.13f:0.20f;
    int pad=Math.round(size*padding);
    child.setPadding(pad,pad,pad,pad);
    LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)child.getLayoutParams();
    lp.width=size;lp.height=size;
   }
   super.onMeasure(widthSpec,heightSpec);
  }
  @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
   int primary=primaryIndex();
   int before=visibleButtons(0,primary),after=visibleButtons(primary+1,getChildCount());
   int width=right-left,height=bottom-top;
   float center=width/2f;
   float span=(width-getChildAt(primary).getMeasuredWidth())/2f;
   int remaining=before,next=0;
   for(int i=0;i<getChildCount();i++){
    View child=getChildAt(i);
    if(child.getVisibility()==GONE)continue;
    float x=center;
    // Spread each side independently while keeping the primary control centered.
    if(i<primary)x-=span*remaining--/before;
    else if(i>primary)x+=span*++next/after;
    if(getLayoutDirection()==LAYOUT_DIRECTION_RTL)x=width-x;
    int childWidth=child.getMeasuredWidth(),childHeight=child.getMeasuredHeight();
    int x0=Math.round(x-childWidth/2f),y0=(height-childHeight)/2;
    child.layout(x0,y0,x0+childWidth,y0+childHeight);
   }
  }
 }
 public void refresh() {
  String currentProgramme=actions.programme();
  PlaybackBarTitle.update(programme,currentProgramme);
  programme.setVisibility(currentProgramme.isEmpty()?GONE:VISIBLE);
  updateCastingArtwork();
  back.setVisibility(controlsVisible()&&fullscreenMode&&actions.fullscreen()&&!actions.pictureInPicture()?VISIBLE:GONE);
  rotate.setVisibility(back.getVisibility());
  rotate.setContentDescription(getContext().getString(actions.landscape()?R.string.video_orientation_portrait:R.string.video_orientation_landscape));
  refreshButtons();
  var remote=actions.castSession()==null?null:actions.castSession().getRemoteMediaClient();
  if(remote==null)appliedCastUrl=null;
  else if(hasExternalSubtitle()&&remote.getMediaInfo()!=null&&!java.util.Objects.equals(appliedCastUrl,remote.getMediaInfo().getContentId()))
   updateCastSubtitle();
  outputs.setVisibility(actions.pictureInPicture()?GONE:VISIBLE);
  refreshExternalCues();refreshProgress();
 }
 public void toggleMute() {
  PlaybackMute.toggle(getContext(),actions.castSession());
  PlaybackMute.update(mute,actions.castSession());
 }
}
