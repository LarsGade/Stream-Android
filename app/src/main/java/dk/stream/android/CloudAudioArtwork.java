package dk.stream.android;

import androidx.media3.common.Metadata;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.extractor.metadata.id3.ApicFrame;
import androidx.media3.extractor.metadata.id3.Id3Decoder;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

@UnstableApi
final class CloudAudioArtwork {
 static final int MAX_BYTES=8*1024*1024;

 static byte[] read(OkHttpClient client,HttpUrl url)throws IOException{
  Request request=new Request.Builder().url(url)
   .header("Range","bytes=0-"+(MAX_BYTES-1)).build();
  try(Response response=client.newBuilder().callTimeout(5,TimeUnit.SECONDS).build().newCall(request).execute()){
   if(!response.isSuccessful()||response.body()==null)return null;
   if(response.code()==206)DownloadRange.validate(response.header("Content-Range"),0);
   DataInputStream data=new DataInputStream(response.body().byteStream());
   int signature=data.readInt();
   if(signature>>>8==Id3Decoder.ID3_TAG)return id3(data,signature);
   if(signature==0x664C6143)return flac(data);
   return null;
  }
 }

 private static byte[] id3(DataInputStream data,int signature)throws IOException{
  byte[] header=new byte[Id3Decoder.ID3_HEADER_LENGTH];
  header[0]='I';header[1]='D';header[2]='3';header[3]=(byte)signature;
  data.readFully(header,4,header.length-4);
  int length=0;
  for(int i=6;i<header.length;i++){
   if(header[i]<0)return null;
   length=(length<<7)|header[i];
  }
  if(length>MAX_BYTES-header.length)return null;
  byte[] tag=new byte[header.length+length];
  System.arraycopy(header,0,tag,0,header.length);
  data.readFully(tag,header.length,length);
  Metadata metadata=new Id3Decoder((version,a,b,c,d)->a=='A'&&b=='P'&&c=='I'&&d=='C'
   ||version==2&&a=='P'&&b=='I'&&c=='C').decode(tag,tag.length);
  if(metadata==null)return null;
  byte[] cover=null;
  for(int i=0;i<metadata.length();i++)if(metadata.get(i) instanceof ApicFrame picture&&picture.pictureData.length>0){
   if(picture.pictureType==3)return picture.pictureData;
   if(cover==null)cover=picture.pictureData;
  }
  return cover;
 }

 private static byte[] flac(DataInputStream data)throws IOException{
  int remaining=MAX_BYTES-4;
  byte[] cover=null;
  while(remaining>=4){
   int block=data.readInt();
   int length=block&0xFFFFFF;
   remaining-=4;
   if(length>remaining)return cover;
   if((block>>>24&0x7F)==6){
    byte[] bytes=new byte[length];
    data.readFully(bytes);
    ByteBuffer picture=ByteBuffer.wrap(bytes);
    if(picture.remaining()>=32){
     int type=picture.getInt();
     if(skipField(picture)&&skipField(picture)&&picture.remaining()>=20){
      picture.position(picture.position()+16);
      int imageLength=picture.getInt();
      if(imageLength>0&&imageLength<=picture.remaining()&&(type==3||cover==null)){
       cover=new byte[imageLength];
       picture.get(cover);
       if(type==3)return cover;
      }
     }
    }
   }else if(length>0){
    int skipped=data.skipBytes(length);
    if(skipped!=length)return cover;
   }
   remaining-=length;
   if(block<0)break;
  }
  return cover;
 }

 private static boolean skipField(ByteBuffer data){
  if(data.remaining()<4)return false;
  int size=data.getInt();
  if(size<0||size>data.remaining())return false;
  data.position(data.position()+size);
  return true;
 }

 private CloudAudioArtwork(){}
}
