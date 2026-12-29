package dk.stream.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.widget.RemoteViews;

@androidx.media3.common.util.UnstableApi
final class WidgetStationLogo {
 private WidgetStationLogo(){}
 static void bind(Context context,RemoteViews views,RadioStation station,Bitmap image,boolean failed){
  if(image!=null){
   views.setImageViewBitmap(R.id.widget_logo,image);
  }else if(station==null||failed||PlaybackArtwork.radioModel(context,station)==null){
   views.setImageViewResource(R.id.widget_logo,R.drawable.ic_channel);
  }else{
   // Clear the previous image when Android reuses a view while Glide is loading.
   views.setImageViewResource(R.id.widget_logo,0);
  }
 }
}
