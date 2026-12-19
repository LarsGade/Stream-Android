package dk.stream.android;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

class PlaybackControlRow extends LinearLayout {
 private View primary;

 PlaybackControlRow(Context context){super(context);}

 void setPrimary(View view){primary=view;}

 int visibleButtons(int from,int to){
  int count=0;
  for(int i=from;i<to;i++)if(getChildAt(i).getVisibility()!=GONE)count++;
  return count;
 }

 int slotsOnEachSide(){
  int index=indexOfChild(primary);
  return Math.max(visibleButtons(0,index),visibleButtons(index+1,getChildCount()));
 }

 @Override protected void onMeasure(int widthSpec,int heightSpec){
  super.onMeasure(widthSpec,heightSpec);
  int slot=getMeasuredWidth()/(2*slotsOnEachSide()+1);
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);
   if(child.getVisibility()!=GONE&&((LayoutParams)child.getLayoutParams()).weight>0
     &&child.getMeasuredWidth()>slot)
    child.measure(MeasureSpec.makeMeasureSpec(slot,MeasureSpec.EXACTLY),
     MeasureSpec.makeMeasureSpec(child.getMeasuredHeight(),MeasureSpec.EXACTLY));
  }
 }

 private float inkEdge(View child,boolean right){
  boolean rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;
  if(child instanceof PlaybackControlIcon icon)return rtl?-icon.inkEdge(!right):icon.inkEdge(right);
  return (right?0.5f:-0.5f)*child.getMeasuredWidth()*child.getScaleX();
 }

 private float availableGap(int index,int direction,int width){
  float inset=12*getResources().getDisplayMetrics().density;
  float remaining=width/2f-inset-direction*inkEdge(primary,direction>0);
  int count=0;
  for(int i=index+direction;i>=0&&i<getChildCount();i+=direction){
   View child=getChildAt(i);
   if(child.getVisibility()==GONE)continue;
   remaining-=inkEdge(child,true)-inkEdge(child,false);
   count++;
  }
  return count==0?Float.POSITIVE_INFINITY:remaining/count;
 }

 @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
  int width=right-left,height=bottom-top,index=indexOfChild(primary);
  float gap=Math.max(0,Math.min(availableGap(index,-1,width),availableGap(index,1,width)));
  layoutButton(primary,width/2f,width,height);
  layoutSide(index,-1,gap,width,height);
  layoutSide(index,1,gap,width,height);
 }

 private void layoutSide(int index,int direction,float gap,int width,int height){
  float outerEdge=width/2f+inkEdge(primary,direction>0);
  for(int i=index+direction;i>=0&&i<getChildCount();i+=direction){
   View child=getChildAt(i);
   if(child.getVisibility()==GONE)continue;
   float center=outerEdge+direction*gap-inkEdge(child,direction<0);
   layoutButton(child,center,width,height);
   outerEdge=center+inkEdge(child,direction>0);
  }
 }

 private void layoutButton(View child,float center,int width,int height){
  if(getLayoutDirection()==LAYOUT_DIRECTION_RTL)center=width-center;
  int childWidth=child.getMeasuredWidth(),childHeight=child.getMeasuredHeight();
  int x=Math.round(center-childWidth/2f),y=(height-childHeight)/2;
  child.layout(x,y,x+childWidth,y+childHeight);
 }
}
