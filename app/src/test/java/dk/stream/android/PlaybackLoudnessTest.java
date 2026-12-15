package dk.stream.android;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class PlaybackLoudnessTest {
 @Test public void gainDependsOnlyOnOutput(){
  assertEquals(500,PlaybackLoudness.targetGain(true));
  assertEquals(300,PlaybackLoudness.targetGain(false));
 }
}
