package dk.stream.android;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
/** Two persistent, equally sized choices directly below each destination's search field. */
final class FavoriteViewSwitch extends LinearLayout {
 interface Listener{void selected(boolean favorites);}
 private final Button all,favorite;private boolean favorites;
 FavoriteViewSwitch(Context context,Listener listener){super(context);setOrientation(HORIZONTAL);all=create("Alle",false,listener);favorite=create("Favoritter",true,listener);addView(all,new LayoutParams(0,-1,1));View divider=new View(context);divider.setBackgroundColor(0xFF101010);addView(divider,new LayoutParams(dp(1),-1));addView(favorite,new LayoutParams(0,-1,1));setFavorites(false);}
 private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
 private Button create(String title,boolean target,Listener listener){
  Button button=new Button(getContext());
  String label=UiText.text(title);
  Drawable icon=getContext().getDrawable(target?R.drawable.ic_tab_favorites:R.drawable.ic_tab_all).mutate();
  int size=dp(20);
  icon.setBounds(0,0,size,size);
  SpannableString text=new SpannableString("\uFFFC"+label);
  text.setSpan(new ReplacementSpan(){
   @Override public int getSize(Paint paint,CharSequence text,int start,int end,Paint.FontMetricsInt metrics){
    return size+dp(7);
   }
   @Override public void draw(Canvas canvas,CharSequence text,int start,int end,float x,int top,int y,int bottom,Paint paint){
    int saved=canvas.save();
    canvas.translate(x,y+(paint.ascent()+paint.descent()-size)/2f);
    icon.setTint(paint.getColor());
    icon.draw(canvas);
    canvas.restoreToCount(saved);
   }
  },0,1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  button.setText(text);
  button.setContentDescription(label);
  button.setAllCaps(false);
  button.setTextSize(16);
  button.setMinimumWidth(0);
  button.setMinWidth(0);
  button.setMinHeight(0);
  button.setMinimumHeight(0);
  button.setPadding(dp(6),0,dp(6),0);
  button.setStateListAnimator(null);
  button.setOnClickListener(view->{if(target||target!=favorites)listener.selected(target);});
  return button;
 }
 boolean favoritesSelected(){return favorites;}
 void setFavorites(boolean selected){favorites=selected;style(all,!selected);style(favorite,selected);}
 private void style(Button button,boolean selected){
  button.setSelected(selected);
  button.setTextColor(selected?Color.WHITE:0xFFAAAAAA);
  ColorDrawable background=new ColorDrawable(selected?0xFF253850:0xFF333333);
  button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),background,null));
 }
}
