package dk.stream.android;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.View;
import androidx.appcompat.widget.AppCompatImageView;

@android.annotation.SuppressLint("ViewConstructor")
final class AndroidAutoOutputButton extends AppCompatImageView {
 private final Runnable tick=new Runnable(){
  @Override public void run(){refresh();postDelayed(this,500);}
 };

 AndroidAutoOutputButton(Context context){
  super(context);
  setBackgroundColor(Color.TRANSPARENT);
  setPadding(0,0,0,0);
  setImageResource(R.drawable.ic_android_auto_car);
  setScaleType(ScaleType.CENTER);
  setImageTintList(ColorStateList.valueOf(0xFF3686FF));
  setContentDescription(context.getString(R.string.car_output_connected));
  refresh();
 }

 private void refresh(){
  setVisibility(AndroidAutoConnection.available()?View.VISIBLE:View.GONE);
 }

 @Override protected void onAttachedToWindow(){
  super.onAttachedToWindow();
  AndroidAutoConnection.attach(getContext());
  post(tick);
 }

 @Override protected void onDetachedFromWindow(){
  removeCallbacks(tick);
  AndroidAutoConnection.detach();
  super.onDetachedFromWindow();
 }
}
