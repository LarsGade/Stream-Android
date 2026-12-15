package dk.stream.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Central registry for portable settings outside the encrypted Library. */
final class AppSettingsState {
 private AppSettingsState(){}

 static Map<String,Map<String,Object>> capture(Context context)throws Exception{
  Map<String,Map<String,Object>> result=BackupPreferences.empty();
  for(String name:BackupPreferences.STORES){
   Map<String,Object> snapshot=result.get(name);
   if(name.equals("parked_playback")){
    String parked=ParkedPlayback.portable(context);
    if(parked!=null)snapshot.put("selection",parked);
    continue;
   }
   context.getSharedPreferences(name,0).getAll().forEach((key,value)->
    snapshot.put(key,value instanceof Set<?> set?new LinkedHashSet<>(set):value));
  }
  Map<String,Object> output=result.get("audio_output");
  if(output.get("device") instanceof Integer id&&!output.containsKey("name")){
   AudioManager audio=context.getSystemService(AudioManager.class);
   if(audio!=null)try{
    for(AudioDeviceInfo device:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
     if(device.getId()==id){
      output.put("name",device.getProductName().toString());
      break;
     }
    }
   }catch(SecurityException unavailable){}
  }
  return result;
 }

 static void restore(Context context,Map<String,Map<String,Object>> state)throws Exception{
  for(String name:BackupPreferences.STORES){
   SharedPreferences.Editor editor=context.getSharedPreferences(name,0).edit().clear();
   Map<String,Object> snapshot=state.get(name);
   if(name.equals("parked_playback")){
    if(snapshot.get("selection") instanceof String selection){
     ParkedPlayback parked=ParkedPlayback.fromPortable(selection);
     if(parked!=null)editor.putString("selection",parked.forDevice());
    }
   }else{
    for(Map.Entry<String,Object> entry:snapshot.entrySet())put(editor,entry.getKey(),entry.getValue());
   }
   if(!editor.commit())throw new IOException("Could not save settings");
  }
 }

 private static void put(SharedPreferences.Editor editor,String key,Object value)throws IOException{
  if(value instanceof String text)editor.putString(key,text);
  else if(value instanceof Boolean flag)editor.putBoolean(key,flag);
  else if(value instanceof Integer number)editor.putInt(key,number);
  else if(value instanceof Long number)editor.putLong(key,number);
  else if(value instanceof Float number)editor.putFloat(key,number);
  else if(value instanceof Set<?> set){
   Set<String> strings=new LinkedHashSet<>();
   for(Object item:set)strings.add((String)item);
   editor.putStringSet(key,strings);
  }else throw new IOException("Unsupported preference value");
 }
}
