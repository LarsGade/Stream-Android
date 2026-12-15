package dk.stream.android;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Gives the card its own opaque section below the available list area. */
@android.annotation.SuppressLint("ViewConstructor")
final class PlaybackDock extends FrameLayout {
 PlaybackDock(Context context,View player){
  super(context);
  setBackgroundColor(0xFF101010);
  setClipChildren(true);
  addView(player,new LayoutParams(-1,-2,Gravity.BOTTOM));
 }

 static void placeBelowContent(LinearLayout page,View player){
  page.setClipChildren(true);
  page.setClipToPadding(true);
  page.addView(new PlaybackDock(page.getContext(),player),new LinearLayout.LayoutParams(-1,-2));
 }
}
