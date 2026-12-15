package dk.stream.android;

import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class FolderSourceViewTest {
 @Test public void actionsAlignWithAHandWrappedLabel(){
  FolderSourceView view=new FolderSourceView(RuntimeEnvironment.getApplication());
  var row=view.actions();
  var first=view.button(row,"Tilføj filer",()->{});
  var second=view.button(row,"Tilføj\nkildemappe",()->{});
  row.measure(View.MeasureSpec.makeMeasureSpec(280,View.MeasureSpec.EXACTLY),
   View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
  row.layout(0,0,row.getMeasuredWidth(),row.getMeasuredHeight());
  assertEquals(2,second.getLineCount());
  assertEquals(first.getTop(),second.getTop());
  assertEquals(first.getBottom(),second.getBottom());
  assertEquals(first.getWidth(),second.getWidth());
 }
}
