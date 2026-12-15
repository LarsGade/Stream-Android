package dk.stream.android;

import android.content.Intent;
import android.widget.ImageButton;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class ImageViewerNavigationTest {
 @Test public void backFinishesViewerAfterChangingPicture(){
  LocalMedia first=new LocalMedia("content://photos/first","first.jpg","image/jpeg",false);
  LocalMedia second=new LocalMedia("content://photos/second","second.jpg","image/jpeg",false);
  Intent intent=ImageViewerActivity.intent(RuntimeEnvironment.getApplication(),first,Arrays.asList(first,second));
  try(var controller=Robolectric.buildActivity(ImageViewerActivity.class,intent).setup()){
   ImageViewerActivity viewer=controller.get();
   ImageButton next=ReflectionHelpers.getField(viewer,"next");
   assertTrue(next.performClick());
   assertEquals(second.uri,ImageSession.current().uri);
   viewer.getOnBackPressedDispatcher().onBackPressed();
   assertTrue(viewer.isFinishing());
  }
  assertFalse(ImageSession.viewing());
 }
}
