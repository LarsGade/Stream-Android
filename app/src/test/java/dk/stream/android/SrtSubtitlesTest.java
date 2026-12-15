package dk.stream.android;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public class SrtSubtitlesTest {
 @Test public void resolvesOverlappingCuesAndDanishText()throws Exception{
  String srt="1\r\n00:00:01,000 --> 00:00:04,000\r\n<b>Ærø</b>\r\n\r\n"
   +"2\r\n00:00:02,000 --> 00:00:03,000\r\nØsterbro";
  SrtSubtitles subtitles=SrtSubtitles.read(new ByteArrayInputStream(srt.getBytes(Charset.forName("windows-1252"))));
  assertEquals("",subtitles.cueAt(999));
  assertEquals("Ærø\nØsterbro",subtitles.cueAt(2000));
  assertEquals("Ærø",subtitles.cueAt(3000));
  assertEquals("",subtitles.cueAt(4000));
 }

 @Test public void sendsOffsetAndEscapedCaptionsToCast()throws Exception{
  SrtSubtitles subtitles=SrtSubtitles.parse("1\n00:00:00,050 --> 00:00:01,000\nA & B");
  String early=new String(subtitles.webVtt(-1),StandardCharsets.UTF_8);
  String late=new String(subtitles.webVtt(1),StandardCharsets.UTF_8);
  assertEquals("WEBVTT\n\n00:00:00.000 --> 00:00:00.900\nA &amp; B\n\n",early);
  assertEquals("WEBVTT\n\n00:00:00.150 --> 00:00:01.100\nA &amp; B\n\n",late);
 }

 @Test(expected=IOException.class) public void rejectsNonSubtitleFiles()throws Exception{
  SrtSubtitles.parse("This file has no captions");
 }
}
