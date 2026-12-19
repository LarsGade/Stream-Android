package dk.stream.android;

import android.widget.ImageButton;
import android.widget.ImageView;

final class PlaybackControlIcon {
 private PlaybackControlIcon(){}

 static void apply(ImageButton button){
  int iconSize=Math.round(24*button.getResources().getDisplayMetrics().density);
  button.setScaleType(ImageView.ScaleType.FIT_CENTER);
  button.addOnLayoutChangeListener((view,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->{
   int horizontal=Math.max(0,right-left-iconSize);
   int vertical=Math.max(0,bottom-top-iconSize);
   view.setPadding(horizontal/2,vertical/2,horizontal-horizontal/2,vertical-vertical/2);
  });
 }
}
