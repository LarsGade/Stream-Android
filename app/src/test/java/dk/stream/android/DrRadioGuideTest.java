package dk.stream.android;

import org.junit.Test;
import static org.junit.Assert.*;

public class DrRadioGuideTest {
 @Test public void matchesDrDistrictAndUsesOnlyTheCurrentProgrammeTitle()throws Exception{
  var schedule=DrRadioGuide.parse("""
      [{
        "type":"Live","title":"Morgen på P4","description":"Dagens nyheder og gæster",
        "startTime":"2026-11-22T08:00:00+01:00","endTime":"2026-11-22T08:30:00+01:00",
        "channel":{"slug":"p4vest","title":"P4 Midt og Vest"},
        "audioAssets":[{"url":"https://live-icy.dr.dk/A/A01H.mp3"}]
      },{
        "type":"Live","description":"En beskrivelse uden titel",
        "startTime":"2026-11-22T07:00:00Z","endTime":"2026-11-22T07:30:00Z",
        "channel":{"slug":"p1","title":"P1"}
      }]
      """);
  RadioStation station=new RadioStation("p4","DR P4 Midt & Vest","https://example.org/radio","");
  var programme=DrRadioGuide.find(schedule,station);
  assertNotNull(programme);
  assertEquals("Morgen på P4",programme.titleAt(EpgData.time("20261122070000Z")));
  assertEquals("",programme.titleAt(EpgData.time("20261122065959Z")));
  assertEquals("",programme.titleAt(EpgData.time("20261122073000Z")));
  assertSame(programme,DrRadioGuide.find(schedule,new RadioStation("p4","Regional radio","https://live-icy.dr.dk/A/A01H.mp3","")));
  assertNull(DrRadioGuide.find(schedule,new RadioStation("p1","DR P1","https://example.org/p1","")));
  assertNull(DrRadioGuide.find(schedule,new RadioStation("other","P4 Midt & Vest","https://example.org/other","")));
 }
 @Test public void refreshesAtTheProgrammeBoundaryAndRetriesWhenTheGuideStillIsOld(){
  var programme=new DrRadioGuide.Programme("Morgen",1000,60000);
  var schedule=java.util.Map.of("p1",programme);
  assertEquals(30000,DrRadioGuide.refreshDelay(schedule,1000));
  assertEquals(500,DrRadioGuide.refreshDelay(schedule,59500));
  assertEquals(2000,DrRadioGuide.refreshDelay(schedule,60000));
  assertEquals("",programme.titleAt(60000));
 }
}
