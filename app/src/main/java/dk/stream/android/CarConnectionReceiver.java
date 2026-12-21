package dk.stream.android;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Some hosts deliver a targeted update before binding to the library service. */
public final class CarConnectionReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context context,Intent intent){
  // Never start from broadcast extras. Verify the projection through the provider.
  if(AndroidAutoConnection.UPDATED.equals(intent.getAction()))AndroidAutoConnection.refresh();
 }
}
