package dk.stream.android;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.widget.ImageButton;

final class HomeNavigationButton {
 static ImageButton create(Context context,Runnable home){
  ImageButton button=new ImageButton(context);
  button.setImageResource(R.drawable.ic_home);
  button.setContentDescription(UiText.text("Tilbage til forsiden"));
  button.setImageTintList(ColorStateList.valueOf(Color.WHITE));
  button.setBackgroundColor(Color.TRANSPARENT);
  int size=Math.round(48*context.getResources().getDisplayMetrics().density);
  int width=Math.round(40*context.getResources().getDisplayMetrics().density);
  int iconBox=Math.round(24*context.getResources().getDisplayMetrics().density);
  int verticalPadding=(size-iconBox)/2;
  button.setPaddingRelative(width-iconBox,verticalPadding,0,verticalPadding);
  button.setScaleType(android.widget.ImageView.ScaleType.FIT_END);
  button.setLayoutParams(new android.widget.LinearLayout.LayoutParams(width,size));
  button.setOnClickListener(view->home.run());
  return button;
 }
 static void openHome(android.app.Activity activity){
  PlaybackKeyboard.hide(activity);
  activity.startActivity(new android.content.Intent(activity,MainActivity.class)
   .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP|android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
   .putExtra("favoritesHome",true));
  activity.finish();
 }
 private HomeNavigationButton(){}
}
