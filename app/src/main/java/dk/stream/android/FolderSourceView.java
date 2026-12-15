package dk.stream.android;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class FolderSourceView extends ScrollView {
 private static final int BLUE=0xFF3686FF;
 final LinearLayout content;

 FolderSourceView(Context context){
  super(context);
  content=new LinearLayout(context);
  content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(dp(24),dp(8),dp(24),dp(16));
  addView(content);
 }

 void label(LinearLayout parent,CharSequence value){
  text(parent,value,16,Color.WHITE);
 }

 TextView section(CharSequence value){
  TextView title=text(content,value,15,Color.WHITE);
  title.setTypeface(null,Typeface.BOLD);
  androidx.core.view.ViewCompat.setAccessibilityHeading(title,true);
  return title;
 }

 private TextView text(LinearLayout parent,CharSequence value,int size,int color){
  TextView label=new androidx.appcompat.widget.AppCompatTextView(getContext());
  label.setText(value);
  label.setTextColor(color);
  label.setTextSize(size);
  label.setPadding(0,dp(8),0,dp(4));
  parent.addView(label,new LinearLayout.LayoutParams(-1,-2));
  return label;
 }

 void caption(CharSequence label,View control){
  if(control.getId()==View.NO_ID)control.setId(View.generateViewId());
  text(content,label,14,0xFFDEDEDE).setLabelFor(control.getId());
 }

 EditText field(CharSequence label,int type){
  EditText input=new EditText(getContext());
  input.setSingleLine();
  input.setInputType(type);
  input.setTextColor(Color.WHITE);
  input.setTextSize(16);
  caption(label,input);
  StateListDrawable background=new StateListDrawable();
  background.addState(new int[]{android.R.attr.state_focused},surface(0xFF252525,BLUE));
  background.addState(new int[]{},surface(0xFF252525,0xFF737373));
  input.setBackground(background);
  input.setPaddingRelative(dp(12),dp(8),dp(12),dp(8));
  input.setMinHeight(dp(48));
  content.addView(input,new LinearLayout.LayoutParams(-1,-2));
  return input;
 }

 LinearLayout actions(){
  LinearLayout row=new LinearLayout(getContext());
  row.setBaselineAligned(false);
  content.addView(row,new LinearLayout.LayoutParams(-1,-2));
  return row;
 }

 CheckBox checkbox(LinearLayout parent,CharSequence label,boolean checked,android.widget.CompoundButton.OnCheckedChangeListener listener){
  CheckBox box=new CheckBox(getContext());
  box.setText(label);
  box.setTextColor(Color.WHITE);
  box.setTextSize(16);
  box.setMinHeight(dp(48));
  box.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{BLUE,0xFFDDDDDD}));
  box.setChecked(checked);
  box.setOnCheckedChangeListener(listener);
  parent.addView(box,params(parent));
  return box;
 }

 void sourceButton(int label,SearchSourceIcon source,Runnable action){
  Button button=button(content,label,action);
  source.showBefore(button);
  button.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);
  button.setPaddingRelative(dp(14),button.getPaddingTop(),dp(14),button.getPaddingBottom());
 }

 Button button(LinearLayout parent,int label,Runnable action){
  return button(parent,getContext().getText(label),action);
 }

 Button button(LinearLayout parent,CharSequence label,Runnable action){
  Button button=new Button(getContext());
  button.setText(label);
  button.setAllCaps(false);
  button.setTextColor(Color.WHITE);
  button.setMinHeight(dp(48));
  button.setPaddingRelative(dp(8),dp(6),dp(8),dp(6));
  button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),surface(0xFF203A55,0xFF54799E),null));
  button.setOnClickListener(view->action.run());
  parent.addView(button,params(parent));
  return button;
 }

 private LinearLayout.LayoutParams params(LinearLayout parent){
  boolean horizontal=parent.getOrientation()==LinearLayout.HORIZONTAL;
  int width=horizontal?0:ViewGroup.LayoutParams.MATCH_PARENT;
  int height=horizontal?ViewGroup.LayoutParams.MATCH_PARENT:ViewGroup.LayoutParams.WRAP_CONTENT;
  LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(width,height,horizontal?1:0);
  params.topMargin=dp(4);
  params.bottomMargin=dp(4);
  if(horizontal&&parent.getChildCount()>0)params.setMarginStart(dp(8));
  return params;
 }

 private GradientDrawable surface(int fill,int border){
  GradientDrawable shape=new GradientDrawable();
  shape.setColor(fill);
  shape.setCornerRadius(dp(4));
  shape.setStroke(dp(1),border);
  return shape;
 }

 private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
