package dk.stream.android;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class FolderBrowseHeading extends LinearLayout {
 private final TextView title;
 private final ImageView artwork;

 FolderBrowseHeading(Context context,Runnable goUp){
  this(context,goUp,false);
 }

 FolderBrowseHeading(Context context,Runnable goUp,boolean showArtwork){
  super(context);
  setGravity(Gravity.CENTER_VERTICAL);
  float density=getResources().getDisplayMetrics().density;
  int buttonSize=Math.round(48*density);
  ImageButton back=new ImageButton(context);
  back.setImageResource(R.drawable.ic_back);
  back.setBackgroundColor(Color.TRANSPARENT);
  back.setContentDescription(UiText.text("Tilbage"));
  back.setOnClickListener(view->goUp.run());
  addView(back,new LayoutParams(buttonSize,buttonSize));

  title=new androidx.appcompat.widget.AppCompatTextView(context);
  title.setTextColor(Color.WHITE);
  title.setTextSize(18);
  title.setTypeface(null,Typeface.BOLD);
  BrowsePath.fit(title,18);
  int iconSize=Math.round(24*density);
  if(showArtwork){
   artwork=new ImageView(context);
   artwork.setScaleType(ImageView.ScaleType.FIT_CENTER);
   artwork.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   LayoutParams params=new LayoutParams(iconSize,iconSize);
   params.setMarginEnd(MediaListStyle.iconGap(title));
   addView(artwork,params);
  }else{
   artwork=null;
   android.graphics.drawable.Drawable folder=context.getDrawable(R.drawable.ic_folder);
   folder.setBounds(0,0,iconSize,iconSize);
   title.setCompoundDrawablesRelative(folder,null,null,null);
   title.setCompoundDrawablePadding(MediaListStyle.iconGap(title));
  }
  androidx.core.view.ViewCompat.setAccessibilityHeading(title,true);
  addView(title,new LayoutParams(0,-2,1));
  setVisibility(GONE);
 }

 ImageButton addSortButton(Runnable reverseOrder){
  ImageButton sort=new ImageButton(getContext());
  sort.setImageResource(R.drawable.ic_sort_direction);
  sort.setBackgroundColor(Color.TRANSPARENT);
  sort.setContentDescription(getContext().getString(R.string.reverse_sort_order));
  PlaybackPressFeedback.apply(sort);
  int size=Math.round(48*getResources().getDisplayMetrics().density);
  addView(sort,new LayoutParams(size,size));
  sort.setOnClickListener(view->reverseOrder.run());
  return sort;
 }

 void show(java.util.List<String> parts,java.util.function.IntConsumer goTo,Object cover,int fallback){
  show(parts,goTo);
  setArtwork(parts.isEmpty()?null:cover,fallback);
 }

 void setArtwork(Object cover,int fallback){
  var glide=com.bumptech.glide.Glide.with(artwork);
  if(cover==null||"".equals(cover)){
   glide.clear(artwork);
   artwork.setImageResource(fallback);
  }else glide.load(cover).placeholder(fallback).error(fallback).fitCenter().dontAnimate().into(artwork);
 }

 void show(java.util.List<String> parts,java.util.function.IntConsumer goTo){
  BrowsePath.show(title,parts,goTo);
  setVisibility(parts.isEmpty()?GONE:VISIBLE);
 }
}
