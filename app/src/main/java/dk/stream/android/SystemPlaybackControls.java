package dk.stream.android;

import android.os.Build;
import android.os.Bundle;
import androidx.media3.common.Player;
import androidx.media3.session.CommandButton;
import androidx.media3.session.MediaSession;
import androidx.media3.session.SessionResult;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionCommands;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@androidx.media3.common.util.UnstableApi
final class SystemPlaybackControls {
 static final String BACK="stream.SEEK_BACK_10",FORWARD="stream.SEEK_FORWARD_10";
 static final String PREVIOUS="stream.SYSTEM_PREVIOUS",NEXT="stream.SYSTEM_NEXT";
 static final String STOP="stream.STOP_PLAYBACK",LIVE="stream.GO_LIVE";
 private static final String SHUFFLE="stream.SHUFFLE",REPEAT="stream.REPEAT";

 private static final AudioPrevious previous=new AudioPrevious();

 private SystemPlaybackControls(){}

 static MediaSession.Callback callback(Runnable stop,Runnable live,java.util.function.BooleanSupplier showPrevious){
  return new MediaSession.Callback(){
   @Override public MediaSession.ConnectionResult onConnect(MediaSession session,MediaSession.ControllerInfo controller){
    return connection(session,controller,sessionCommands(live!=null),showPrevious.getAsBoolean());
   }
   @Override public int onPlayerCommandRequest(MediaSession session,MediaSession.ControllerInfo controller,int command){
    if(command==Player.COMMAND_PLAY_PAUSE&&!session.getPlayer().getPlayWhenReady()
      &&AndroidAutoConnection.blockStart(session,controller))return androidx.media3.session.SessionError.ERROR_INVALID_STATE;
    return SessionResult.RESULT_SUCCESS;
   }
   @Override public ListenableFuture<SessionResult> onCustomCommand(MediaSession session,MediaSession.ControllerInfo controller,SessionCommand command,Bundle extras){
    String action=command.customAction;
    if(STOP.equals(action))stop.run();
    else if(LIVE.equals(action)&&live!=null)live.run();
    else if(!handleTrackCommand(session.getPlayer(),action)&&!seek(session.getPlayer(),action))return MediaSession.Callback.super.onCustomCommand(session,controller,command,extras);
    return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
   }
  };
 }

 private static SessionCommands sessionCommands(boolean live){
  SessionCommands.Builder commands=MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon();
  addSeekCommands(commands);
  if(live)commands.add(command(LIVE));
  return commands.build();
 }

 static Player.Commands playerCommands(boolean showPrevious){
  Player.Commands commands=MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon().remove(Player.COMMAND_STOP).build();
  return showPrevious?commands:commands.buildUpon()
      .removeAll(Player.COMMAND_SEEK_TO_PREVIOUS,Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
      .build();
 }

 static MediaSession.ConnectionResult connection(MediaSession session,MediaSession.ControllerInfo controller,
     SessionCommands custom,boolean showPrevious){
  MediaSession.ConnectionResult.AcceptedResultBuilder result=new MediaSession.ConnectionResult.AcceptedResultBuilder(session);
  if(systemController(session,controller)){
   List<CommandButton> layout=session.getMediaButtonPreferences();
   List<CommandButton> buttons=systemButtons(session.getPlayer(),layout,showPrevious);
   result.setCustomLayout(buttons).setMediaButtonPreferences(buttons);
   custom=systemCommands(custom);
   return result.setAvailableSessionCommands(custom)
       .setAvailablePlayerCommands(systemPlayerCommands(session.getPlayer(),showPrevious,!layout.isEmpty())).build();
  }
  return result.setAvailableSessionCommands(custom).setAvailablePlayerCommands(playerCommands(showPrevious)).build();
 }

 private static boolean systemController(MediaSession session,MediaSession.ControllerInfo controller){
  return Build.VERSION.SDK_INT>=33&&session.isMediaNotificationController(controller);
 }

 static SessionCommands carCommands(){
  SessionCommands.Builder commands=MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon();
  addSeekCommands(commands);
  return commands.build();
 }

 private static SessionCommands systemCommands(SessionCommands commands){
  return commands.buildUpon().add(command(PREVIOUS)).add(command(NEXT)).add(command(SHUFFLE)).add(command(REPEAT)).build();
 }

 private static Player.Commands systemPlayerCommands(Player player,boolean showPrevious,boolean customTransport){
  Player.Commands.Builder commands=playerCommands(showPrevious).buildUpon();
  if(customTransport||!showPrevious||!canMove(player,-1))
   commands.removeAll(Player.COMMAND_SEEK_TO_PREVIOUS,Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM);
  if(customTransport||!canMove(player,1))
   commands.removeAll(Player.COMMAND_SEEK_TO_NEXT,Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM);
  return commands.build();
 }

 static boolean canMove(Player player,int direction){
  if(player.getMediaMetadata().mediaType!=null&&player.getMediaMetadata().mediaType==androidx.media3.common.MediaMetadata.MEDIA_TYPE_RADIO_STATION)
   return RadioPlaybackService.systemStationTarget(player,direction)!=null;
  return direction<0?AudioPrevious.available(player):PlaybackNavigation.canMove(player,direction);
 }

 static void updatePrevious(MediaSession session,boolean showPrevious){
  for(MediaSession.ControllerInfo controller:session.getConnectedControllers()){
   boolean system=systemController(session,controller);
   session.setAvailableCommands(controller,system?systemCommands(sessionCommands(false)):sessionCommands(false),
       system?systemPlayerCommands(session.getPlayer(),showPrevious,!session.getMediaButtonPreferences().isEmpty()):playerCommands(showPrevious));
  }
 }

 static void update(MediaSession session,List<CommandButton> buttons){
  if(session==null)return;
  if(!session.getMediaButtonPreferences().equals(buttons)){
   session.setCustomLayout(buttons);
   session.setMediaButtonPreferences(buttons);
  }
 }

 static void updateAudio(MediaSession session,List<CommandButton> buttons,boolean local,boolean showPrevious){
  update(session,buttons);
  if(session==null)return;
  MediaSession.ControllerInfo controller=session.getMediaNotificationControllerInfo();
  if(controller==null||!systemController(session,controller))return;
  SessionCommands custom=local?sessionCommands(false):carCommands();
  session.setAvailableCommands(controller,systemCommands(custom),systemPlayerCommands(session.getPlayer(),showPrevious,!buttons.isEmpty()));
  List<CommandButton> layout=systemButtons(session.getPlayer(),buttons,showPrevious);
  session.setCustomLayout(controller,layout);
  session.setMediaButtonPreferences(controller,layout);
 }

 static void updateVideo(MediaSession session,List<CommandButton> buttons){
  update(session,buttons);
  if(session==null)return;
  MediaSession.ControllerInfo controller=session.getMediaNotificationControllerInfo();
  if(controller==null||!systemController(session,controller))return;
  session.setAvailableCommands(controller,sessionCommands(true),systemPlayerCommands(session.getPlayer(),false,true));
  session.setCustomLayout(controller,buttons);
  session.setMediaButtonPreferences(controller,buttons);
 }

 private static List<CommandButton> systemButtons(Player player,List<CommandButton> seek,boolean showPrevious){
  if(seek.isEmpty()&&!music(player))return seek;
  List<CommandButton> buttons=new ArrayList<>(seek);
  if(showPrevious&&canMove(player,-1))
   buttons.add(new CommandButton.Builder(CommandButton.ICON_PREVIOUS).setDisplayName(UiText.text("Forrige"))
       .setSessionCommand(command(PREVIOUS)).setSlots(CommandButton.SLOT_BACK_SECONDARY).build());
  if(showPrevious&&canMove(player,1))
   buttons.add(new CommandButton.Builder(CommandButton.ICON_NEXT).setDisplayName(UiText.text("Næste"))
       .setSessionCommand(command(NEXT)).setSlots(CommandButton.SLOT_FORWARD_SECONDARY).build());
  if(music(player)){
   if(player.isCommandAvailable(Player.COMMAND_SET_SHUFFLE_MODE))
    buttons.add(button(SHUFFLE,R.drawable.ic_music_shuffle,"Bland rækkefølgen"));
   if(player.isCommandAvailable(Player.COMMAND_SET_REPEAT_MODE))
    buttons.add(button(REPEAT,R.drawable.ic_transport_music_repeat,"Gentag"));
  }
  return buttons;
 }

 private static boolean music(Player player){return SaavnMusic.is(PlaybackTracker.key(player.getCurrentMediaItem()));}

 static boolean handleTrackCommand(Player player,String action){
  if(SHUFFLE.equals(action)&&music(player)&&player.isCommandAvailable(Player.COMMAND_SET_SHUFFLE_MODE)){
   MusicTransport.toggleShuffle(player);
   return true;
  }
  if(REPEAT.equals(action)&&music(player)&&player.isCommandAvailable(Player.COMMAND_SET_REPEAT_MODE)){
   MusicTransport.toggleRepeat(player);
   return true;
  }
  if(PREVIOUS.equals(action)){
   if(canMove(player,-1))previous.press(player);
   return true;
  }
  if(NEXT.equals(action)){
   if(player.hasNextMediaItem())player.seekToNextMediaItem();
   return true;
  }
  return false;
 }

 static boolean canSeek(Player player){
  return player.isCurrentMediaItemSeekable()&&!player.isCurrentMediaItemLive()&&player.getDuration()>0;
 }

 static List<CommandButton> seekButtons(Player player){
  if(!canSeek(player))return Collections.emptyList();
  return Arrays.asList(
      seekButton(BACK,CommandButton.ICON_SKIP_BACK_10,"10 sekunder tilbage",CommandButton.SLOT_BACK),
      seekButton(FORWARD,CommandButton.ICON_SKIP_FORWARD_10,"10 sekunder frem",CommandButton.SLOT_FORWARD));
 }

 private static CommandButton seekButton(String action,int icon,String label,int slot){
  return new CommandButton.Builder(icon).setDisplayName(UiText.text(label))
      .setSessionCommand(command(action)).setSlots(slot).build();
 }

 static CommandButton liveButton(){return button(LIVE,R.drawable.ic_live,"Live");}

 private static CommandButton button(String action,int icon,String label){
  return new CommandButton.Builder().setCustomIconResId(icon).setDisplayName(UiText.text(label))
      .setSessionCommand(command(action)).setSlots(CommandButton.SLOT_OVERFLOW).build();
 }

 static SessionCommand command(String action){return new SessionCommand(action,Bundle.EMPTY);}

 static void addSeekCommands(SessionCommands.Builder commands){
  commands.add(command(BACK)).add(command(FORWARD));
 }

 static boolean seek(Player player,String action){
  if(!BACK.equals(action)&&!FORWARD.equals(action))return false;
  if(canSeek(player))player.seekTo(AudioSeek.target(player.getCurrentPosition(),player.getDuration(),BACK.equals(action)?-1:1));
  return true;
 }
}
