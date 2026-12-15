package dk.stream.android;

import android.text.TextUtils;
import android.widget.TextView;

final class PlaybackBarTitle {
 private PlaybackBarTitle(){}

 static void enable(TextView label){
  label.setSingleLine(true);
  label.setEllipsize(TextUtils.TruncateAt.MARQUEE);
  label.setMarqueeRepeatLimit(-1);
  label.setSelected(true);
 }

 static void update(TextView label,CharSequence title){
  // Periodic playback updates must not restart the scroll.
  if(!TextUtils.equals(label.getText(),title))label.setText(title);
 }
}
