package dk.stream.android;

import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ClickableSpan;
import android.view.View.MeasureSpec;
import androidx.appcompat.widget.AppCompatTextView;
import java.util.List;
import okhttp3.HttpUrl;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class BrowsePathTest {
 @Test public void showsTheFirstFolderWithoutSlashes(){
  AppCompatTextView label=new AppCompatTextView(RuntimeEnvironment.getApplication());
  BrowsePath.show(label,List.of("Danmark"),index->fail("The current folder is not a link"));
  assertEquals("Danmark",label.getText().toString());
  assertNull(label.getMovementMethod());
 }

 @Test public void showsTheSeasonInASingleLineAndLinksBackToTheSeries(){
  AppCompatTextView label=new AppCompatTextView(RuntimeEnvironment.getApplication());
  label.setTextSize(18);
  var scroller=BrowsePath.scrollable(label);
  int[] destination={-1};
  BrowsePath.show(label,List.of("The King of Queens","Sæson 1"),index->destination[0]=index);
  assertEquals(1,label.getMaxLines());
  assertEquals(18f,label.getTextSize(),0.01f);
  scroller.measure(MeasureSpec.makeMeasureSpec(16,MeasureSpec.EXACTLY),
   MeasureSpec.makeMeasureSpec(100,MeasureSpec.AT_MOST));
  scroller.layout(0,0,scroller.getMeasuredWidth(),scroller.getMeasuredHeight());
  assertTrue(label.getWidth()>scroller.getWidth());
  scroller.scrollTo(label.getWidth(),0);
  assertTrue(scroller.getScrollX()>0);
  Spanned text=(Spanned)label.getText();
  assertEquals("/The King of Queens/Sæson 1/",text.toString());
  ClickableSpan[] links=text.getSpans(0,text.length(),ClickableSpan.class);
  assertEquals(1,links.length);
  TextPaint paint=new TextPaint();
  paint.setUnderlineText(true);
  links[0].updateDrawState(paint);
  assertFalse(paint.isUnderlineText());
  links[0].onClick(label);
  assertEquals(0,destination[0]);
 }

 @Test public void cloudPathKeepsDecodedNamesAndEncodedNavigationTargets(){
  HttpUrl folder=HttpUrl.get("https://webdav.example.org/Videoer/Koncerter%20og%20Musik/");
  List<HttpUrl> trail=BrowsePath.cloudFolders(folder);
  assertEquals(List.of("Videoer","Koncerter og Musik"),BrowsePath.cloudNames(trail));
  assertEquals("/Videoer/",trail.get(0).encodedPath());
  assertEquals(folder,trail.get(1));
 }
}
