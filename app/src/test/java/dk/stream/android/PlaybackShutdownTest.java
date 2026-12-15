package dk.stream.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class PlaybackShutdownTest {
 @Test public void closingTheAppClearsPhoneNotificationsAndKeepsCasting() {
  Context context=RuntimeEnvironment.getApplication();
  NotificationManager notifications=context.getSystemService(NotificationManager.class);
  notifications.createNotificationChannel(new NotificationChannel("test","Test",NotificationManager.IMPORTANCE_LOW));
  for(int id:new int[]{2001,2002,2003,2004}){
   notifications.notify(id,new Notification.Builder(context,"test")
    .setSmallIcon(android.R.drawable.ic_media_play).build());
  }

  PlaybackShutdown.stopPhone(context);

  assertEquals(1,notifications.getActiveNotifications().length);
  assertEquals(2004,notifications.getActiveNotifications()[0].getId());
 }

 @Test public void swipingAwayTheTaskDoesNotStopTheCastService()throws Exception{
  Context context=RuntimeEnvironment.getApplication();
  var service=context.getPackageManager().getServiceInfo(
   new android.content.ComponentName(context,LocalCastService.class),0);
  assertEquals(0,service.flags&android.content.pm.ServiceInfo.FLAG_STOP_WITH_TASK);
 }
}
