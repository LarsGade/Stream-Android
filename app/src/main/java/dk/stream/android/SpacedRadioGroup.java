package dk.stream.android;

import android.content.Context;
import android.view.ViewGroup;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Space;

/** Uses the natural width of each choice and shares the remaining width between choices with optional gaps at the edges. */
final class SpacedRadioGroup extends RadioGroup {
 private final boolean edgeGaps;
 SpacedRadioGroup(Context context){this(context,true);}
 SpacedRadioGroup(Context context,boolean edgeGaps){
  super(context);
  this.edgeGaps=edgeGaps;
  setOrientation(HORIZONTAL);
  if(edgeGaps)addGap();
 }

 void addChoice(RadioButton choice,int height){
  if(!edgeGaps&&getChildCount()>0)addGap();
  addView(choice,new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,height));
  if(edgeGaps)addGap();
 }

 private void addGap(){addView(new Space(getContext()),new LayoutParams(0,0,1));}
}
