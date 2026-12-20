package dk.stream.android;

import androidx.media3.common.*;

/** Standard media transport, with foreground promotion before audio focus is requested. */
@androidx.media3.common.util.UnstableApi
public final class RadioSessionPlayer extends ForwardingPlayer {
 public interface PlayGate {boolean allowed();}
 private final java.util.function.IntConsumer switchStation;
 private final Runnable beforePlay,playAction;private final PlayGate allowPlay;
 public RadioSessionPlayer(Player player,Runnable beforePlay) {this(player,beforePlay,()->true);}
 public RadioSessionPlayer(Player player,Runnable beforePlay,PlayGate allowPlay){this(player,beforePlay,allowPlay,null);}
 public RadioSessionPlayer(Player player,Runnable beforePlay,PlayGate allowPlay,Runnable playAction){this(player,beforePlay,allowPlay,playAction,null);}
 RadioSessionPlayer(Player player,Runnable beforePlay,PlayGate allowPlay,Runnable playAction,java.util.function.IntConsumer switchStation){
  super(player);this.beforePlay=beforePlay;this.allowPlay=allowPlay;this.playAction=playAction;this.switchStation=switchStation;
 }
 private boolean radioItem(){return getCurrentMediaItem()!=null&&CarAudioCatalog.file(getCurrentMediaItem())==null;}
 @Override public boolean isCommandAvailable(int command){return getAvailableCommands().contains(command);}
 @Override public void seekToPrevious(){if(switchStation!=null&&radioItem())switchStation.accept(-1);else super.seekToPrevious();}
 @Override public void seekToNext(){if(switchStation!=null&&radioItem())switchStation.accept(1);else super.seekToNext();}
 @Override public void seekToPreviousMediaItem(){if(switchStation!=null&&radioItem())switchStation.accept(-1);else super.seekToPreviousMediaItem();}
 @Override public void seekToNextMediaItem(){if(switchStation!=null&&radioItem())switchStation.accept(1);else super.seekToNextMediaItem();}
 @Override public Player.Commands getAvailableCommands(){
  Player.Commands commands=super.getAvailableCommands();
  if(CarAudioCatalog.file(getCurrentMediaItem())!=null)return commands;
  Player.Commands.Builder radio=commands.buildUpon().remove(COMMAND_SEEK_BACK).remove(COMMAND_SEEK_FORWARD);
  if(getCurrentMediaItem()!=null&&getCurrentMediaItem().mediaId.startsWith(CarRadioCatalog.PREFIX))
   radio.remove(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM);
  int[] navigation={COMMAND_SEEK_TO_NEXT,COMMAND_SEEK_TO_PREVIOUS,COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM};
  if(switchStation!=null&&radioItem())radio.addAll(navigation);
  else radio.removeAll(navigation);
  return radio.build();
 }
 @Override public void play() {
  if(!allowPlay.allowed())return;beforePlay.run();
  if(playAction!=null){playAction.run();return;}
  if(getPlaybackState()==STATE_IDLE) super.prepare();
  super.play();
 }
 @Override public void setPlayWhenReady(boolean ready) {if(ready) play();else super.setPlayWhenReady(false);}
 @Override public void stop() {super.setPlayWhenReady(false);super.stop();}
}
