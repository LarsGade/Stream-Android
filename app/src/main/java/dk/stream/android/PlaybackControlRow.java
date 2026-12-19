package dk.stream.android;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

class PlaybackControlRow extends LinearLayout {
 PlaybackControlRow(Context context){super(context);}

 @Override protected void onMeasure(int widthSpec,int heightSpec){
  super.onMeasure(widthSpec,heightSpec);
  int visible=0,fixedWidth=0;
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);
   if(child.getVisibility()==GONE)continue;
   visible++;
   if(((LayoutParams)child.getLayoutParams()).weight==0)
    fixedWidth=Math.max(fixedWidth,child.getMeasuredWidth());
  }
  if(visible<2)return;
  int evenSlot=getMeasuredWidth()/visible;
  int spacing=(getMeasuredWidth()-fixedWidth)/(visible-1);
  int slot=Math.max(0,Math.min(evenSlot,2*spacing-fixedWidth));
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);
   if(child.getVisibility()!=GONE&&((LayoutParams)child.getLayoutParams()).weight>0
     &&child.getMeasuredWidth()>slot)
    child.measure(MeasureSpec.makeMeasureSpec(slot,MeasureSpec.EXACTLY),
     MeasureSpec.makeMeasureSpec(child.getMeasuredHeight(),MeasureSpec.EXACTLY));
  }
 }

 @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
  int count=0,maxWidth=0;
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);
   if(child.getVisibility()==GONE)continue;
   count++;
   maxWidth=Math.max(maxWidth,child.getMeasuredWidth());
  }
  int width=right-left,height=bottom-top;
  float spacing=count>1?(width-maxWidth)/(float)(count-1):0;
  float center=(width-spacing*(count-1))/2f;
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
