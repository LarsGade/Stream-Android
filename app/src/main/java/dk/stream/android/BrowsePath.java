package dk.stream.android;

import android.text.SpannableStringBuilder;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.util.TypedValue;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.TextViewCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import okhttp3.HttpUrl;

final class BrowsePath {
 private BrowsePath(){}

 static void fit(TextView view,int maxSize){
  view.setSingleLine(true);
  view.setHorizontallyScrolling(false);
  view.setEllipsize(TextUtils.TruncateAt.MIDDLE);
  TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(view,9,maxSize,1,TypedValue.COMPLEX_UNIT_SP);
 }

 static HorizontalScrollView scrollable(TextView view){
  view.setSingleLine(true);
  HorizontalScrollView scroller=new HorizontalScrollView(view.getContext());
  scroller.setHorizontalScrollBarEnabled(false);
  scroller.addView(view,new HorizontalScrollView.LayoutParams(
   HorizontalScrollView.LayoutParams.WRAP_CONTENT,HorizontalScrollView.LayoutParams.WRAP_CONTENT));
  return scroller;
 }

 static List<String> names(Iterable<LocalMedia> folders){
  List<String> result=new ArrayList<>();
  for(LocalMedia folder:folders)result.add(folder.displayName());
  return result;
 }

 static List<HttpUrl> cloudFolders(HttpUrl folder){
  List<HttpUrl> result=new ArrayList<>();
  String path=folder.encodedPath();
  for(int end=path.indexOf('/',1);end>=0;end=path.indexOf('/',end+1)){
   result.add(folder.newBuilder().encodedPath(path.substring(0,end+1)).build());
  }
  if(!path.endsWith("/"))result.add(folder);
  return result;
 }

 static List<String> cloudNames(List<HttpUrl> folders){
  List<String> result=new ArrayList<>();
  for(HttpUrl folder:folders){
   List<String> segments=folder.pathSegments();
   int last=segments.size()-1;
   result.add(segments.get(segments.get(last).isEmpty()?last-1:last));
  }
  return result;
 }

 static void show(TextView view,List<String> parts,IntConsumer goTo){
  boolean navigable=parts.size()>1;
  SpannableStringBuilder path=new SpannableStringBuilder();
  for(int i=0;i<parts.size();i++){
   if(navigable)path.append('/');
   int start=path.length();
   path.append(parts.get(i).replace('\n',' ').replace('\r',' '));
   if(i<parts.size()-1&&path.length()>start){
    int index=i;
    path.setSpan(new ClickableSpan(){
     @Override public void onClick(View clicked){goTo.accept(index);}
     @Override public void updateDrawState(TextPaint paint){paint.setUnderlineText(false);}
    },start,path.length(),0);
   }
  }
  if(navigable)path.append('/');
  if(!TextUtils.equals(view.getText(),path)&&view.getParent() instanceof HorizontalScrollView scroller)
   scroller.scrollTo(0,0);
  view.setText(path);
  view.setMovementMethod(navigable?LinkMovementMethod.getInstance():null);
  view.setOnLongClickListener(navigable?clicked->{
   String[] options=parts.subList(0,parts.size()-1).toArray(new String[0]);
   new AlertDialog.Builder(view.getContext()).setItems(options,(dialog,index)->goTo.accept(index)).show();
   return true;
  }:null);
  view.setLongClickable(navigable);
 }
}
