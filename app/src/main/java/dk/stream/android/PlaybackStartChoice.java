package dk.stream.android;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.Button;
import androidx.appcompat.app.AlertDialog;

final class PlaybackStartChoice {
 private PlaybackStartChoice(){}

 interface Start {void play(long position);}

 static void show(Activity activity,CharSequence title,long position,Start start){
  if(activity.isFinishing()||activity.isDestroyed())return;
  if(position<=0){
   start.play(0);
   return;
  }
  AlertDialog dialog=new AlertDialog.Builder(activity)
   .setTitle(title)
   .setPositiveButton(R.string.playback_continue,(ignored,which)->playIfOpen(activity,start,position))
   .setNegativeButton(R.string.playback_restart,(ignored,which)->playIfOpen(activity,start,0))
   .setNeutralButton(android.R.string.cancel,null)
   .show();
  styleButton(dialog.getButton(AlertDialog.BUTTON_NEGATIVE),0xFF203A55,0xFF7798BD);
  styleButton(dialog.getButton(AlertDialog.BUTTON_POSITIVE),0xFF255B9B,0xFF699CE1);
 }

 private static void styleButton(Button button,int fill,int outline){
  float density=button.getResources().getDisplayMetrics().density;
  GradientDrawable shape=new GradientDrawable();
  shape.setColor(fill);
  shape.setCornerRadius(6*density);
  shape.setStroke(Math.max(1,Math.round(density)),outline);
  RippleDrawable ripple=new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),shape,null);
  int margin=Math.round(3*density);
  button.setBackgroundTintList(null);
  button.setBackground(new InsetDrawable(ripple,margin,margin,margin,margin));
  button.setTextColor(Color.WHITE);
  int horizontalPadding=Math.round(9*density);
  button.setPaddingRelative(horizontalPadding,button.getPaddingTop(),horizontalPadding,button.getPaddingBottom());
 }

 private static void playIfOpen(Activity activity,Start start,long position){
  if(!activity.isFinishing()&&!activity.isDestroyed())start.play(position);
 }
}
