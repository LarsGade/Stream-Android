package dk.stream.android;

import android.content.Context;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

final class PlaybackTimes extends LinearLayout {
 private final TextView elapsed,total;

 PlaybackTimes(Context context){
  super(context);
  elapsed=label();
  total=label();
  addView(elapsed,new LayoutParams(0,-2,1));
  addView(total,new LayoutParams(-2,-2));
 }

 void update(long position,long duration){
  setElapsed(position);
  total.setText(duration>0?format(duration):"");
 }

 void setElapsed(long position){elapsed.setText(format(position));}

 private TextView label(){
  TextView view=new TextView(getContext());
  view.setTextSize(11);
  view.setTextColor(0xFFAAAAAA);
  return view;
 }

 static String format(long millis){
  long seconds=Math.max(0,millis/1000);
  return String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
 }
}
