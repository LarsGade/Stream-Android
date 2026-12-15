package dk.stream.android;

import android.graphics.*;
import java.io.ByteArrayOutputStream;

/** Large, legible PNGs for car hosts; no emoji or font-dependent country flags. */
final class CarPageArtwork {
 private static final java.util.Map<String,byte[]> cache=new java.util.concurrent.ConcurrentHashMap<>();
 static byte[] png(String id){return png(id,false);}
 static byte[] pageIcon(String id){return png(id,true);}
 private static byte[] png(String id,boolean transparent){
  String page=AndroidAutoPages.menuPage(id);
  if(page!=null)id=page;
  if(id.endsWith("-all"))id=id.substring(0,id.length()-4);
  String key=transparent?"icon:"+id:id;
  byte[] cached=cache.get(key);
  if(cached!=null)return cached;
  Bitmap image=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(image);
  Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  if(!transparent){
   paint.setColor(0xFF182C45);
   canvas.drawRoundRect(16,16,496,496,72,72,paint);
  }

  if("radio-danish".equals(id)){paint.setColor(0xFFC8102E);canvas.drawRect(64,112,448,400,paint);paint.setColor(Color.WHITE);canvas.drawRect(176,112,224,400,paint);canvas.drawRect(64,232,448,280,paint);}
  else if("radio-england".equals(id)){paint.setColor(Color.WHITE);canvas.drawRect(64,112,448,400,paint);paint.setColor(0xFFCE1124);canvas.drawRect(232,112,280,400,paint);canvas.drawRect(64,232,448,280,paint);}
  else if("radio-usa".equals(id)){paint.setColor(Color.WHITE);canvas.drawRect(64,112,448,398,paint);paint.setColor(0xFFB22234);for(int i=0;i<13;i+=2)canvas.drawRect(64,112+i*22,448,134+i*22,paint);paint.setColor(0xFF3C3B6E);canvas.drawRect(64,112,248,266,paint);paint.setColor(Color.WHITE);for(int y=0;y<5;y++)for(int x=0;x<6;x++)canvas.drawCircle(80+x*29,128+y*29,5,paint);}
  else if(AndroidAutoPages.MUSIC.equals(id)){paint.setColor(0xFF3686FF);Path note=new Path();note.moveTo(196,332);note.lineTo(196,134);note.lineTo(378,96);note.lineTo(378,350);note.lineTo(342,350);note.lineTo(342,160);note.lineTo(232,182);note.lineTo(232,368);note.close();canvas.drawPath(note,paint);canvas.drawOval(110,324,232,410,paint);canvas.drawOval(256,306,378,392,paint);}
  else if("folder-placeholder".equals(id)){
   paint.setColor(0xFFFFC107);
   Path folder=new Path();
   folder.moveTo(84,166);folder.lineTo(220,166);folder.lineTo(256,210);
   folder.lineTo(428,210);folder.lineTo(428,386);folder.lineTo(84,386);folder.close();
   canvas.drawPath(folder,paint);
  }
  else if(AndroidAutoPages.PODCAST.equals(id)){paint.setColor(0xFF3686FF);canvas.drawRoundRect(204,88,308,306,48,48,paint);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(24);paint.setStrokeCap(Paint.Cap.ROUND);canvas.drawArc(148,160,364,366,0,180,false,paint);canvas.drawLine(256,366,256,426,paint);canvas.drawLine(210,426,302,426,paint);}
  else if(AndroidAutoPages.TV.equals(id)){
   canvas.save();
   canvas.translate(72,72);
   canvas.scale(368f/24,368f/24);
   HomePageIcons.draw(canvas,HomePageIcons.index("TV"),paint);
   canvas.restore();
  }
  else if(AndroidAutoPages.FAVORITES.equals(id)||AndroidAutoPages.COUNTRIES.equals(id)||"radio-placeholder".equals(id)){
   canvas.save();
   canvas.translate(72,72);
   canvas.scale(368f/24,368f/24);
   HomePageIcons.draw(canvas,HomePageIcons.index("Radio"),paint);
   canvas.restore();
  }
  else if(AndroidAutoPages.ROOT.equals(id)){
   paint.setShader(new LinearGradient(112,112,400,400,0xFFEAF4FF,0xFF3686FF,Shader.TileMode.CLAMP));
   for(int row=0;row<2;row++)for(int column=0;column<2;column++){
    int left=112+column*160,top=112+row*160;
    canvas.drawRoundRect(left,top,left+128,top+128,24,24,paint);
   }
  }
  else if(AndroidAutoPages.START.equals(id)){paint.setColor(0xFF3686FF);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(28);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);Path home=new Path();home.moveTo(96,230);home.lineTo(256,98);home.lineTo(416,230);home.moveTo(128,208);home.lineTo(128,408);home.lineTo(220,408);home.lineTo(220,302);home.lineTo(292,302);home.lineTo(292,408);home.lineTo(384,408);home.lineTo(384,208);canvas.drawPath(home,paint);}
  else{paint.setColor(0xFF3686FF);canvas.drawCircle(256,256,190,paint);paint.setColor(Color.WHITE);paint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));paint.setTextSize(100);paint.setTextAlign(Paint.Align.CENTER);canvas.drawText("Radio",256,256-(paint.ascent()+paint.descent())/2,paint);}
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();image.compress(Bitmap.CompressFormat.PNG,100,bytes);image.recycle();byte[] data=bytes.toByteArray();cache.put(key,data);return data;}
 private CarPageArtwork(){}
}
