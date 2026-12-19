package dk.stream.android;

import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.widget.ListView;

final class MediaListStyle {
 static void applyPagePadding(View page, androidx.core.graphics.Insets bars){
  float density=page.getResources().getDisplayMetrics().density;
  int horizontal=Math.round(12*density),vertical=Math.round(8*density);
  page.setPadding(bars.left+horizontal,bars.top+vertical,bars.right+horizontal,bars.bottom+vertical);
 }
 static int iconGap(View view){return Math.round(12*view.getResources().getDisplayMetrics().density);}
 static void apply(ListView list){
  list.setDivider(new ColorDrawable(0xFF303030));
  list.setDividerHeight(Math.round(6*list.getResources().getDisplayMetrics().density));
  list.setSelector(R.drawable.media_row_pressed);
  list.setDrawSelectorOnTop(true);
 }
 static void playableRow(View view){
  float density=view.getResources().getDisplayMetrics().density;
  int inset=Math.round(8*density);
  view.setPadding(inset,inset,Math.round(4*density),inset);
  row(view);
 }
 static void row(View view){view.setBackgroundColor(0xFF1D1D1D);}
 private MediaListStyle(){}
}
