package dk.stream.android;
import android.content.*;
import android.media.*;
import android.graphics.Color;
import android.view.View;
import android.widget.*;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.*;

/** Routes this app's AudioTracks with the public preferred-device API (Android 6+). */
@androidx.media3.common.util.UnstableApi
@android.annotation.SuppressLint("ViewConstructor")
final class BluetoothOutputButton extends androidx.appcompat.widget.AppCompatImageButton {
 private static final Map<ExoPlayer,Context> players=new WeakHashMap<>();
 private final Runnable tick=new Runnable(){public void run(){refresh();postDelayed(this,1000);}};
 BluetoothOutputButton(Context context){super(context);setImageResource(R.drawable.ic_bluetooth);setBackgroundColor(Color.TRANSPARENT);setPadding(0,0,0,0);setScaleType(ScaleType.CENTER);setVisibility(GONE);setContentDescription(UiText.text("Vælg Bluetooth-enhed eller telefonhøjttaler"));setOnClickListener(view->choose());refresh();}
 static boolean streamPlaying(){for(ExoPlayer player:new ArrayList<>(players.keySet()))try{if(player.getPlayWhenReady()&&player.getPlaybackSuppressionReason()==androidx.media3.common.Player.PLAYBACK_SUPPRESSION_REASON_NONE&&player.getPlaybackState()!=androidx.media3.common.Player.STATE_IDLE&&player.getPlaybackState()!=androidx.media3.common.Player.STATE_ENDED&&player.getPlayerError()==null)return true;}catch(IllegalStateException ignored){}return false;}
 private static boolean bluetooth(AudioDeviceInfo info){int type=info.getType();return type==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP||type==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||type==26||type==27||type==30;}
 private static boolean useCarRoute;
 static void useCarRoute(boolean enabled){
  useCarRoute=enabled;
  for(ExoPlayer player:new ArrayList<>(players.keySet())){
   try{player.setPreferredAudioDevice(preferred(players.get(player)));}
   catch(RuntimeException unavailable){/* Let Android select the available device. */}
  }
 }

 static AudioDeviceInfo preferred(Context context){
  if(useCarRoute)return null;
  AudioManager manager=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);android.content.SharedPreferences prefs=context.getSharedPreferences("audio_output",0);int id=prefs.getInt("device",-1),type=prefs.getInt("type",-1);String name=prefs.getString("name","");for(AudioDeviceInfo info:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){if(type==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER&&info.getType()==type)return info;if(!name.isEmpty()){if(info.getType()==type&&name.equals(info.getProductName().toString()))return info;}else if(info.getId()==id&&(type<0||info.getType()==type))return info;}return null;}

 static void register(Context context,ExoPlayer player){register(context,player,player::play);}
 static void unregister(ExoPlayer player){players.remove(player);BluetoothPlayback.unregister(player);}
 static void register(Context context,ExoPlayer player,Runnable resume){BluetoothPlayback.register(context,player,resume);players.put(player,context.getApplicationContext());try{player.setPreferredAudioDevice(preferred(context));}catch(RuntimeException unsupported){}}
 private void refresh(){
  AudioManager manager=getContext().getSystemService(AudioManager.class);
  boolean available=false;
  try{
   for(AudioDeviceInfo device:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
    if(mediaBluetooth(device)){available=true;break;}
   }
  }catch(SecurityException ignored){}
  setVisibility(available?VISIBLE:GONE);
  setEnabled(available);
  if(!available)return;
  boolean active=false;
  try{
   AudioDeviceInfo selected=preferred(getContext());
   active=selected!=null?bluetooth(selected):manager.isBluetoothA2dpOn();
  }catch(SecurityException ignored){}
  if(CastPlayback.hasMedia(getContext()))active=false;
  setImageTintList(PlaybackPressFeedback.colors(active?0xFF3686FF:Color.WHITE));
 }
 private void choose(){if(CastPlayback.connected(getContext())){UiText.toast(getContext(),"Stop casting for at vælge lydudgang på telefonen.",Toast.LENGTH_LONG).show();return;}
  AudioManager manager=(AudioManager)getContext().getSystemService(Context.AUDIO_SERVICE);
  AudioDeviceInfo[] outputs=manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
  AudioDeviceInfo selected=preferred(getContext());
  if(selected==null){
   boolean wireless=false;
   try{wireless=manager.isBluetoothA2dpOn();}catch(SecurityException ignored){}
   for(AudioDeviceInfo device:outputs){
    if(wireless?mediaBluetooth(device):device.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER){selected=device;break;}
   }
  }
  List<AudioDeviceInfo> devices=choices(outputs,selected);
  CharSequence[] labels=new CharSequence[devices.size()];
  for(int i=0;i<labels.length;i++){
   AudioDeviceInfo device=devices.get(i);
   String name=device.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
       ?UiText.text("Telefonens højttaler"):device.getProductName().toString();
   labels[i]=selected!=null&&device.getId()==selected.getId()&&device.getType()==selected.getType()?OutputDeviceLabel.active(name):name;
  }
  new androidx.appcompat.app.AlertDialog.Builder(getContext()).setTitle(UiText.text("Vælg lydudgang"))
      .setItems(UiText.labels(labels),(dialog,position)->select(devices.get(position)))
      .setNegativeButton(UiText.text("Annuller"),null).show();
 }
 private static boolean mediaBluetooth(AudioDeviceInfo device){
  return bluetooth(device)&&device.getType()!=AudioDeviceInfo.TYPE_BLUETOOTH_SCO;
 }

 static List<AudioDeviceInfo> choices(AudioDeviceInfo[] outputs,AudioDeviceInfo selected){
  Map<String,AudioDeviceInfo> devices=new LinkedHashMap<>();
  for(AudioDeviceInfo device:outputs){
   String key;
   if(device.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)key="speaker";
   else if(mediaBluetooth(device)){
    String name=device.getProductName().toString().trim().toLowerCase(Locale.ROOT);
    key=name.isEmpty()?"id:"+device.getId():"bluetooth:"+name;
   }else continue;
   if(selected==device||selected!=null&&selected.getId()==device.getId()&&selected.getType()==device.getType())devices.put(key,device);
   else devices.putIfAbsent(key,device);
  }
  return new ArrayList<>(devices.values());
 }

 private void select(AudioDeviceInfo device){
  useCarRoute=false;
  getContext().getSharedPreferences("audio_output",0).edit()
      .putInt("device",device.getId()).putInt("type",device.getType())
      .putString("name",device.getProductName().toString()).apply();
  BluetoothPlayback.selectedOutput();
  for(ExoPlayer player:new ArrayList<>(players.keySet())){
   try{player.setPreferredAudioDevice(device);}catch(IllegalStateException released){}
  }
  refresh();
 }
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();post(tick);}
 @Override protected void onDetachedFromWindow(){removeCallbacks(tick);super.onDetachedFromWindow();}
}
