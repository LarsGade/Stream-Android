package dk.stream.android;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

final class PlaybackKeyboard {
 static void hide(Context context){
  while(context instanceof ContextWrapper&&!(context instanceof Activity))
   context=((ContextWrapper)context).getBaseContext();
  if(!(context instanceof Activity))return;
  Activity activity=(Activity)context;
  View focus=activity.getCurrentFocus();
  hideInput(focus!=null?focus:activity.getWindow().getDecorView());
  if(focus!=null)focus.clearFocus();
 }

 static void focusPage(View page){
  page.requestFocus();
  hideInput(page);
 }

 static void hideIfNoEditor(View view){
  if(!view.isAttachedToWindow()||!view.hasWindowFocus())return;
  View root=view.getRootView();
  View focus=root.findFocus();
  if(focus==null||!focus.onCheckIsTextEditor())hideInput(root);
 }

 static void hideInput(View view){
  WindowInsetsControllerCompat controller=ViewCompat.getWindowInsetsController(view);
  if(controller!=null)controller.hide(WindowInsetsCompat.Type.ime());
  InputMethodManager input=view.getContext().getSystemService(InputMethodManager.class);
  if(input!=null&&view.getWindowToken()!=null)input.hideSoftInputFromWindow(view.getWindowToken(),0);
 }

 private PlaybackKeyboard(){}
}
