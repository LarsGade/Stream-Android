package dk.stream.android;

import android.net.Uri;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

enum SearchSourceIcon {
 INTERNET(R.drawable.ic_video_source_globe,R.string.internet_source),
 LOCAL(R.drawable.ic_folder,R.string.local_files),
 CLOUD(R.drawable.ic_video_source_cloud,R.string.pcloud);

 private final int image;
 private final int label;

 SearchSourceIcon(int image,int label){
  this.image=image;
  this.label=label;
 }

 static SearchSourceIcon forUri(String uri){
  if(DriveDocuments.isCloud(uri))return CLOUD;
  if(SaavnMusic.is(uri)||OnlinePodcast.episode(uri)||RssPodcasts.collection(uri)
    ||DrLydCatalog.isSeries(uri)||ArchiveAudio.isCollection(uri))return INTERNET;
  String scheme=Uri.parse(uri).getScheme();
  return scheme==null||"content".equalsIgnoreCase(scheme)||"file".equalsIgnoreCase(scheme)
    ?LOCAL:INTERNET;
 }

 static ImageView addTo(LinearLayout row){
  ImageView icon=createView(row.getContext());
  int size=Math.round(24*row.getResources().getDisplayMetrics().density);
  LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(size,size);
  params.setMarginStart(MediaListStyle.iconGap(row));
  row.addView(icon,params);
  icon.setVisibility(View.GONE);
  return icon;
 }

 private static ImageView createView(android.content.Context context){
  ImageView icon=new ImageView(context);
  icon.setColorFilter(0xFFAAAAAA);
  return icon;
 }

 ImageView legendIcon(android.content.Context context){
  ImageView icon=createView(context);
  bind(icon,this);
  icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  return icon;
 }

 void showBefore(android.widget.TextView text){
  var drawable=text.getContext().getDrawable(image).mutate();
  drawable.setTint(0xFFAAAAAA);
  int size=Math.round(24*text.getResources().getDisplayMetrics().density);
  drawable.setBounds(0,0,size,size);
  text.setCompoundDrawablesRelative(drawable,null,null,null);
  text.setCompoundDrawablePadding(MediaListStyle.iconGap(text));
 }

 static void bind(ImageView icon,SearchSourceIcon source){
  icon.setVisibility(source==null?View.GONE:View.VISIBLE);
  if(source!=null){
   icon.setImageResource(source.image);
   icon.setContentDescription(icon.getResources().getString(source.label));
  }
 }

 void appendTo(LinearLayout row){
  bind(addTo(row),this);
 }
}
