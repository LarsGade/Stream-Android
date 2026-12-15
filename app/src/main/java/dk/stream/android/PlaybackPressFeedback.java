package dk.stream.android;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.widget.ImageView;

final class PlaybackPressFeedback {
 private static final int[][] STATES={
  {android.R.attr.state_enabled,android.R.attr.state_pressed},
  {}
 };

 static ColorStateList colors(int normal){
  return new ColorStateList(STATES,new int[]{0xFF888888,normal});
 }

 static void apply(ImageView button){
  ColorStateList tint=button.getImageTintList();
  button.setImageTintList(colors(tint==null?Color.WHITE:tint.getDefaultColor()));
 }

 private PlaybackPressFeedback(){}
}
