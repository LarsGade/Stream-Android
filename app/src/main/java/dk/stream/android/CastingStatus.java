package dk.stream.android;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class CastingStatus extends LinearLayout {
 private final ImageView icon;
 private final TextView label;
 private int statusLabel;
 CastingStatus(Context context){this(context,false);}

 CastingStatus(Context context,boolean compact){
  super(context);
  setGravity(compact?Gravity.START|Gravity.CENTER_VERTICAL:Gravity.CENTER);
  setVisibility(GONE);
  float density=getResources().getDisplayMetrics().density;
  int blue=context.getColor(R.color.stream_blue);
  int size=Math.round((compact?16:20)*density);
  icon=new ImageView(context);
  icon.setImageResource(R.drawable.ic_cast_output);
  icon.setColorFilter(blue);
  icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  addView(icon,new LayoutParams(size,size));

  label=new TextView(context);
  label.setText(R.string.casting_status);
  label.setTextColor(blue);
  label.setTextSize(compact?13:16);
  LayoutParams space=new LayoutParams(-2,-2);
  space.setMarginStart(Math.round(6*density));
  addView(label,space);
 }

 void show(boolean casting,boolean audioOnly){
  setVisibility(casting||audioOnly?VISIBLE:GONE);
  if(!casting&&!audioOnly)return;
  int next=casting?(audioOnly?R.string.casting_audio_only_status:R.string.casting_status)
   :R.string.audio_only_status;
  if(statusLabel==next)return;
  statusLabel=next;
  icon.setImageResource(casting?R.drawable.ic_cast_output:R.drawable.ic_video_audio_only);
  label.setText(next);
 }
}
