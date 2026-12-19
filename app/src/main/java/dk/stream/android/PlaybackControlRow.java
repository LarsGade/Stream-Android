package dk.stream.android;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

class PlaybackControlRow extends LinearLayout {
 private View primary;

 PlaybackControlRow(Context context){super(context);}

 void setPrimary(View view){primary=view;}

 private int slotsOnEachSide(){
  int before=0,after=0;
  boolean passedPrimary=false;
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);
   if(child==primary)passedPrimary=true;
   else if(child.getVisibility()!=GONE){
    if(passedPrimary)after++;
    else before++;
   }
  }
  return Math.max(before,after);
 }

 private float spacing(int width){
  int slots=slotsOnEachSide();
  return slots==0?0:Math.max(0,width-primary.getMeasuredWidth())/(2f*slots);
 }

 @Override protected void onMeasure(int widthSpec,int heightSpec){
  super.onMeasure(widthSpec,heightSpec);
  float spacing=spacing(getMeasuredWidth());
  int slot=Math.max(0,(int)Math.min(spacing,2*spacing-primary.getMeasuredWidth()));
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);
   if(child.getVisibility()!=GONE&&((LayoutParams)child.getLayoutParams()).weight>0
     &&child.getMeasuredWidth()>slot)
    child.measure(MeasureSpec.makeMeasureSpec(slot,MeasureSpec.EXACTLY),
     MeasureSpec.makeMeasureSpec(child.getMeasuredHeight(),MeasureSpec.EXACTLY));
  }
 }

 @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
  int width=right-left,height=bottom-top;
  float spacing=spacing(width);
  float center=width/2f;
  for(int i=0;i<indexOfChild(primary);i++)
   if(getChildAt(i).getVisibility()!=GONE)center-=spacing;
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);
   if(child.getVisibility()==GONE)continue;
   float x=getLayoutDirection()==LAYOUT_DIRECTION_RTL?width-center:center;
   int childWidth=child.getMeasuredWidth(),childHeight=child.getMeasuredHeight();
   int x0=Math.round(x-childWidth/2f),y0=(height-childHeight)/2;
   child.layout(x0,y0,x0+childWidth,y0+childHeight);
   center+=spacing;
  }
 }
}
