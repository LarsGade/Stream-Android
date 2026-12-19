package dk.stream.android;

import android.content.DialogInterface;
import androidx.appcompat.app.AlertDialog;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class PlaybackStartChoiceTest {
 public static class Host extends androidx.appcompat.app.AppCompatActivity {
  @Override protected void onCreate(android.os.Bundle state){
   setTheme(R.style.AppTheme);
   super.onCreate(state);
  }
 }

 @Test public void showsResumeAndRestartForSavedProgress(){
  try(var controller=Robolectric.buildActivity(Host.class).setup()){
   var position=new AtomicLong(-1);
   PlaybackStartChoice.show(controller.get(),"Episode",32000,position::set);
   assertEquals(-1,position.get());
   ((AlertDialog)ShadowDialog.getLatestDialog()).getButton(DialogInterface.BUTTON_POSITIVE).performClick();
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   assertEquals(32000,position.get());

   PlaybackStartChoice.show(controller.get(),"Episode",32000,position::set);
   ((AlertDialog)ShadowDialog.getLatestDialog()).getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   assertEquals(0,position.get());
  }
 }

 @Test public void noSavedProgressStartsImmediately(){
  try(var controller=Robolectric.buildActivity(Host.class).setup()){
   var position=new AtomicLong(-1);
   PlaybackStartChoice.show(controller.get(),"Episode",0,position::set);
   assertEquals(0,position.get());
   assertNull(ShadowDialog.getLatestDialog());
  }
 }
}
