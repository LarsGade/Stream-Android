package dk.stream.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.widget.ImageButton;

final class PlaybackControlIcon extends ImageButton {
 private static final int SAMPLE_SIZE=96;
 private final int iconSize;
 private Drawable sampled;
 private final RectF ink=new RectF(-0.5f,-0.5f,0.5f,0.5f);

 PlaybackControlIcon(Context context){
  super(context);
  iconSize=Math.round(30*getResources().getDisplayMetrics().density);
  setScaleType(ScaleType.FIT_CENTER);
 }

 @Override public void setImageResource(int resource){
  Drawable previous=getDrawable();
  super.setImageResource(resource);
  if(previous!=getDrawable())requestLayout();
 }

 @Override public void setImageDrawable(Drawable drawable){
  Drawable previous=getDrawable();
  super.setImageDrawable(drawable);
  if(previous!=getDrawable())requestLayout();
 }

 @Override protected boolean setFrame(int left,int top,int right,int bottom){
  int horizontal=Math.max(0,right-left-iconSize);
  int vertical=Math.max(0,bottom-top-iconSize);
  int paddingLeft=horizontal/2,paddingTop=vertical/2;
  int paddingRight=horizontal-paddingLeft,paddingBottom=vertical-paddingTop;
  if(getPaddingLeft()!=paddingLeft||getPaddingTop()!=paddingTop
    ||getPaddingRight()!=paddingRight||getPaddingBottom()!=paddingBottom)
   setPadding(paddingLeft,paddingTop,paddingRight,paddingBottom);
  return super.setFrame(left,top,right,bottom);
 }

 float inkEdge(boolean right){
  Drawable drawable=getDrawable();
  if(sampled!=drawable){
   sampled=drawable;
   sampleInk(drawable);
  }
  int size=Math.min(iconSize,Math.min(getMeasuredWidth(),getMeasuredHeight()));
  return (right?ink.right:ink.left)*size;
 }

 private void sampleInk(Drawable drawable){
  ink.set(-0.5f,-0.5f,0.5f,0.5f);
  if(drawable==null||drawable.getConstantState()==null)return;
  Drawable sample=drawable.getConstantState().newDrawable(getResources()).mutate();
  int width=Math.max(1,sample.getIntrinsicWidth()),height=Math.max(1,sample.getIntrinsicHeight());
  float scale=SAMPLE_SIZE/(float)Math.max(width,height);
  int w=Math.round(width*scale),h=Math.round(height*scale);
  int x=(SAMPLE_SIZE-w)/2,y=(SAMPLE_SIZE-h)/2;
  sample.setBounds(x,y,x+w,y+h);
  Bitmap bitmap=Bitmap.createBitmap(SAMPLE_SIZE,SAMPLE_SIZE,Bitmap.Config.ARGB_8888);
  sample.draw(new Canvas(bitmap));
  int[] pixels=new int[SAMPLE_SIZE*SAMPLE_SIZE];
  bitmap.getPixels(pixels,0,SAMPLE_SIZE,0,0,SAMPLE_SIZE,SAMPLE_SIZE);
  bitmap.recycle();
  int first=SAMPLE_SIZE,last=-1;
  for(int i=0;i<pixels.length;i++){
   if((pixels[i]>>>24)<64)continue;
   int column=i%SAMPLE_SIZE;
   first=Math.min(first,column);
   last=Math.max(last,column);
  }
  if(last>=first){
   ink.left=first/(float)SAMPLE_SIZE-0.5f;
   ink.right=(last+1)/(float)SAMPLE_SIZE-0.5f;
  }
 }
}
