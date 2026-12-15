package dk.stream.android;

import android.database.DataSetObserver;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ListAdapter;
import android.widget.ListView;
import java.util.function.Predicate;

/** Positions the playing row once per list visit, including when its data arrives asynchronously. */
final class PlayingRowScroll {
 private final ListView list;
 private final ListAdapter adapter;
 private final Predicate<Object> playing;
 private boolean pending;
 private int visit;

 PlayingRowScroll(ListView list,ListAdapter adapter,Predicate<Object> playing){
  this.list=list;
  this.adapter=adapter;
  this.playing=playing;
  adapter.registerDataSetObserver(new DataSetObserver(){
   @Override public void onChanged(){if(pending)list.post(PlayingRowScroll.this::find);}
  });
  list.setOnTouchListener((view,event)->{
   if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
    pending=false;
    visit++;
   }
   return false;
  });
 }

 void enter(){
  visit++;
  pending=true;
  list.post(this::find);
 }

 private void find(){
  if(!pending||!list.isShown())return;
  for(int position=0;position<adapter.getCount();position++){
   if(!playing.test(adapter.getItem(position)))continue;
   pending=false;
   list.setSelectionFromTop(position,0);
   alignAtCenter(position,visit);
   return;
  }
 }

 private void alignAtCenter(int position,int request){
  ViewTreeObserver observer=list.getViewTreeObserver();
  observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
   @Override public boolean onPreDraw(){
    if(observer.isAlive())observer.removeOnPreDrawListener(this);
    if(request!=visit||!list.isShown())return true;
    View target=list.getChildAt(position-list.getFirstVisiblePosition());
    if(target==null)return true;

    int contentHeight=list.getHeight()-list.getListPaddingTop()-list.getListPaddingBottom();
    int offset=Math.max(0,(contentHeight-target.getHeight())/2);
    // ListView clamps this offset to the available rows at the start and end.
    if(target.getTop()==list.getListPaddingTop()+offset)return true;
    list.setSelectionFromTop(position,offset);
    return false;
   }
  });
 }
}
