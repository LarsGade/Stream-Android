package dk.stream.android;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.Pattern;

final class SrtSubtitles {
 private static final int LIMIT=2*1024*1024;
 private static final Pattern TIMING=Pattern.compile(
  "(\\d{1,6}:\\d{2}:\\d{2}[,.]\\d{3})\\s*-->\\s*(\\d{1,6}:\\d{2}:\\d{2}[,.]\\d{3})(?:\\s.*)?");
 record Line(long start,long end,String text){}
 private final List<Line> lines;
 private final long[] lastEnds;
 private SrtSubtitles(List<Line> lines){
  this.lines=lines;
  lastEnds=new long[lines.size()];
  long lastEnd=0;
  for(int i=0;i<lines.size();i++){
   lastEnd=Math.max(lastEnd,lines.get(i).end);
   lastEnds[i]=lastEnd;
  }
 }

 static SrtSubtitles read(InputStream source)throws IOException{
  if(source==null)throw new IOException("Missing subtitle file");
  byte[] bytes;
  try(InputStream input=source;ByteArrayOutputStream output=new ByteArrayOutputStream()){
   byte[] buffer=new byte[8192];
   for(int count;(count=input.read(buffer))!=-1;){
    if(output.size()+count>LIMIT)throw new IOException("Subtitle file too large");
    output.write(buffer,0,count);
   }
   bytes=output.toByteArray();
  }
  String text;
  if(bytes.length>=2&&((bytes[0]==(byte)0xff&&bytes[1]==(byte)0xfe)||(bytes[0]==(byte)0xfe&&bytes[1]==(byte)0xff)))
   text=new String(bytes,StandardCharsets.UTF_16);
  else try{text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();}
  catch(CharacterCodingException invalid){text=new String(bytes,Charset.forName("windows-1252"));}
  return parse(text);
 }

 static SrtSubtitles parse(String text)throws IOException{
  List<Line> lines=new ArrayList<>();
  text=text.replace("\r\n","\n").replace('\r','\n').replaceFirst("^\uFEFF","");
  for(String block:text.split("\n[ \\t]*\n+")){
   String[] rows=block.trim().split("\n");
   int index=rows[0].trim().matches("\\d+")?1:0;
   if(index+1>=rows.length)continue;
   var match=TIMING.matcher(rows[index].trim());
   if(!match.matches())continue;
   long start=millis(match.group(1)),end=millis(match.group(2));
   if(end<=start)continue;
   String caption=String.join("\n",Arrays.copyOfRange(rows,index+1,rows.length))
    .replaceAll("(?i)</?(?:i|b|u|font)(?:\\s[^>]*)?>","");
   lines.add(new Line(start,end,caption));
  }
  if(lines.isEmpty())throw new IOException("No SRT subtitles found");
  lines.sort(Comparator.comparingLong(Line::start));
  return new SrtSubtitles(lines);
 }

 String cueAt(long position){
  StringBuilder cue=new StringBuilder();
  int low=0,high=lastEnds.length;
  while(low<high){
   int middle=(low+high)>>>1;
   if(lastEnds[middle]<=position)low=middle+1;
   else high=middle;
  }
  for(int i=low;i<lines.size();i++){
   Line line=lines.get(i);
   if(line.start>position)break;
   if(line.end<=position)continue;
   if(cue.length()>0)cue.append('\n');
   cue.append(line.text);
  }
  return cue.toString();
 }

 byte[] webVtt(int tenths){
  long offset=tenths*100L;
  StringBuilder vtt=new StringBuilder("WEBVTT\n\n");
  for(Line line:lines){
   if(line.end+offset<=0)continue;
   vtt.append(timestamp(Math.max(0,line.start+offset))).append(" --> ").append(timestamp(line.end+offset))
    .append('\n').append(line.text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;"))
    .append("\n\n");
  }
  return vtt.toString().getBytes(StandardCharsets.UTF_8);
 }

 private static long millis(String value){
  String[] numbers=value.split("[:,.]");
  return Long.parseLong(numbers[0])*3600000+Long.parseLong(numbers[1])*60000
   +Long.parseLong(numbers[2])*1000+Long.parseLong(numbers[3]);
 }

 private static String timestamp(long millis){
  return String.format(Locale.ROOT,"%02d:%02d:%02d.%03d",millis/3600000,millis/60000%60,millis/1000%60,millis%1000);
 }
}
