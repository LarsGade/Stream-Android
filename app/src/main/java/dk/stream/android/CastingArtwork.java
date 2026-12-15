package dk.stream.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Scales the supplied casting design to fit the video surface. */
final class CastingArtwork extends View {
 private final Paint icon=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Paint lettering=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Path screen=new Path();
 private final Path signal=new Path();
 private final float textScale;

 CastingArtwork(Context context){
  super(context);
  setBackgroundColor(Color.BLACK);
  setContentDescription(context.getString(R.string.casting_status));
  icon.setShader(gradient(498,222,782,415));
  screen.moveTo(498,258);
  screen.lineTo(498,222);
  screen.quadTo(498,199,522,199);
  screen.lineTo(758,199);
  screen.quadTo(782,199,782,223);
  screen.lineTo(782,391);
  screen.quadTo(782,415,758,415);
  screen.lineTo(654,415);
  screen.lineTo(654,391);
  screen.lineTo(759,391);
  screen.lineTo(759,223);
  screen.lineTo(520,223);
  screen.lineTo(520,258);
  screen.close();
  wave(132,109);
  wave(85,62);
  wave(38,0);

  lettering.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
  lettering.setTextSize(122);
  lettering.setShader(gradient(415,482,862,548));
  textScale=445/lettering.measureText(context.getString(R.string.casting_status));
 }

 private static Shader gradient(float left,float top,float right,float bottom){
  return new LinearGradient(left,top,right,bottom,
   new int[]{Color.WHITE,0xFFE5F6FF,0xFF20A6FF,0xFF0065FF},
   new float[]{0f,0.36f,0.76f,1f},Shader.TileMode.CLAMP);
 }

 private void wave(int outer,int inner){
  float x=498,y=415;
  signal.moveTo(x,y-outer);
  signal.arcTo(x-outer,y-outer,x+outer,y+outer,-90,90,false);
  signal.lineTo(x+inner,y);
  if(inner>0)signal.arcTo(x-inner,y-inner,x+inner,y+inner,0,-90,false);
  signal.close();
 }

 @Override protected void onDraw(Canvas canvas){
  super.onDraw(canvas);
  float scale=Math.min(getWidth()/1280f,getHeight()/720f);
  canvas.save();
  canvas.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);
  canvas.scale(scale,scale);
  canvas.drawPath(screen,icon);
  canvas.drawPath(signal,icon);
  lettering.setTextScaleX(textScale);
  canvas.drawText(getResources().getString(R.string.casting_status),417,547,lettering);
  canvas.restore();
 }
}
