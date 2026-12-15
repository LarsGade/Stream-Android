package dk.stream.android;

import android.content.Context;
import android.os.Looper;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.ForwardingRenderer;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.exoplayer.text.TextOutput;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

@UnstableApi
final class SubtitleTiming extends DefaultRenderersFactory {
 private static final Map<Player,SubtitleTiming> SETTINGS=new WeakHashMap<>();
 private volatile int tenths;

 SubtitleTiming(Context context){super(context);}
 void attach(Player player){
  SETTINGS.put(player,this);
  player.addListener(new Player.Listener(){
   @Override public void onMediaItemTransition(MediaItem item,int reason){tenths=0;}
  });
 }
 static SubtitleTiming forPlayer(Player player){return SETTINGS.get(player);}
 int offset(){return tenths;}
 void adjust(Player player,int direction){
  tenths+=direction;
  if(player.isCurrentMediaItemSeekable())player.seekTo(player.getCurrentPosition());
 }
 private long shifted(long positionUs){return positionUs-tenths*100_000L;}
 @Override protected void buildTextRenderers(Context context,TextOutput output,Looper looper,int extensionMode,
                                             ArrayList<Renderer> renderers){
  int start=renderers.size();
  super.buildTextRenderers(context,output,looper,extensionMode,renderers);
  for(int i=start;i<renderers.size();i++)renderers.set(i,new ForwardingRenderer(renderers.get(i)){
   @Override public void resetPosition(long positionUs)throws ExoPlaybackException{super.resetPosition(shifted(positionUs));}
   @Override public void render(long positionUs,long elapsedRealtimeUs)throws ExoPlaybackException{
    super.render(shifted(positionUs),elapsedRealtimeUs);
   }
  });
 }
}
