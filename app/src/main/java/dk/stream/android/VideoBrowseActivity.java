package dk.stream.android;

import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.util.Rational;
import android.view.View;
import android.widget.FrameLayout;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.ui.PlayerView;

/** Presents the shared video when a browsing page enters Android picture-in-picture. */
@UnstableApi
abstract class VideoBrowseActivity extends AppCompatActivity {
 private boolean openingPage;
 private View page;
 private PlayerView miniView;
 private Player miniPlayer;

 @Override public void startActivity(Intent intent,Bundle options){
  openingPage=true;
  try{super.startActivity(intent,options);}
  catch(RuntimeException failure){openingPage=false;throw failure;}
 }

 @Override protected void onResume(){
  super.onResume();
  openingPage=false;
  if(Build.VERSION.SDK_INT>=26&&!isInPictureInPictureMode())miniPlayer=null;
 }

 @Override protected void onUserLeaveHint(){
  super.onUserLeaveHint();
  if(Build.VERSION.SDK_INT<26||openingPage||isInPictureInPictureMode())return;
  MainActivity host=MusicActivity.videoHost();
  if(host==null||host.isDestroyed())return;
  Player source=host.miniPlayerSource();
  if(source==null)return;
  miniPlayer=source;
  try{
   var params=new PictureInPictureParams.Builder().setAspectRatio(new Rational(16,9)).build();
   if(!enterPictureInPictureMode(params))miniPlayer=null;
  }catch(IllegalStateException|IllegalArgumentException|SecurityException unavailable){
   miniPlayer=null;
  }
 }

 @Override public void onPictureInPictureModeChanged(boolean inPip,Configuration config){
  super.onPictureInPictureModeChanged(inPip,config);
  if(!inPip){removeMiniView();return;}
  if(miniPlayer==null||miniView!=null)return;
  FrameLayout content=findViewById(android.R.id.content);
  page=content.getChildAt(0);
  page.setVisibility(View.INVISIBLE);
  miniView=new PlayerView(this);
  miniView.setUseController(false);
  miniView.setPlayer(miniPlayer);
  content.addView(miniView,new FrameLayout.LayoutParams(-1,-1));
 }

 private void removeMiniView(){
  if(miniView==null)return;
  miniView.setPlayer(null);
  ((FrameLayout)miniView.getParent()).removeView(miniView);
  miniView=null;
  page.setVisibility(View.VISIBLE);
  page=null;
 }

 @Override protected void onDestroy(){
  removeMiniView();
  if(isFinishing()&&miniPlayer!=null)miniPlayer.pause();
  miniPlayer=null;
  super.onDestroy();
 }
}
