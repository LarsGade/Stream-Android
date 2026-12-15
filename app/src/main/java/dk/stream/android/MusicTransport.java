package dk.stream.android;

import android.graphics.Color;
import android.view.View;
import android.widget.ImageButton;
import androidx.media3.common.Player;

final class MusicTransport {
 private static final int BLUE=0xFF3686FF;

 static void toggleShuffle(Player player){
  if(player!=null)player.setShuffleModeEnabled(!player.getShuffleModeEnabled());
 }

 static void toggleRepeat(Player player){
  if(player==null)return;
  int mode=player.getRepeatMode();
  player.setRepeatMode(mode==Player.REPEAT_MODE_OFF?Player.REPEAT_MODE_ALL:
   mode==Player.REPEAT_MODE_ALL?Player.REPEAT_MODE_ONE:Player.REPEAT_MODE_OFF);
 }

 static void refresh(ImageButton shuffle,ImageButton repeat,boolean music,Player player){
  int visibility=music?View.VISIBLE:View.GONE;
  shuffle.setVisibility(visibility);
  repeat.setVisibility(visibility);
  for(ImageButton button:new ImageButton[]{shuffle,repeat}){
   button.setEnabled(player!=null);
   button.setAlpha(player!=null?1f:0.35f);
  }
  int mode=player==null?Player.REPEAT_MODE_OFF:player.getRepeatMode();
  shuffle.setImageTintList(PlaybackPressFeedback.colors(player!=null&&player.getShuffleModeEnabled()?BLUE:Color.WHITE));
  repeat.setImageTintList(PlaybackPressFeedback.colors(mode!=Player.REPEAT_MODE_OFF?BLUE:Color.WHITE));
  repeat.setContentDescription(UiText.text(mode==Player.REPEAT_MODE_ONE?"Gentag sangen":"Gentag køen"));
 }

 private MusicTransport(){}
}
