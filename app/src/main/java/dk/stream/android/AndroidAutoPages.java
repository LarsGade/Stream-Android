package dk.stream.android;
import java.util.*;
final class AndroidAutoPages {
 static final String START="radio-start",ROOT="radio-root",FAVORITES="radio-favorites",PODCAST="car-podcast",MUSIC="car-music",COUNTRIES="radio-countries";
 static final String MUSIC_MENU="car-music-menu",RADIO_MENU="car-radio-menu",PODCAST_MENU="car-podcast-menu";
 static final String TV="car-tv";
 static final String[] IDS={ROOT,FAVORITES,MUSIC,PODCAST,TV};
 static final List<String> TABS=List.of(FAVORITES,MUSIC,PODCAST,TV);
 static final List<String> VIEW_PAGES=List.of(FAVORITES,MUSIC,PODCAST);
 static final String[] LABELS={"Forside","Radio","Musik","Podcast","TV"};
 static String normalize(String id){return Arrays.asList(IDS).contains(id)?id:FAVORITES;}
 static int index(String id){return Arrays.asList(IDS).indexOf(normalize(id));}
 static String view(String page,boolean favorites){String id=normalize(page);return ROOT.equals(id)||TV.equals(id)?id:favorites?id:FAVORITES.equals(id)?COUNTRIES:id+"-all";}
 static String label(String id){if(START.equals(id))return "Stream";if(ROOT.equals(id))return "Alle sider";if(COUNTRIES.equals(id))return "Alle radiostationer";if("radio-danish".equals(id))return "Danmark";if("radio-england".equals(id))return "England";if("radio-usa".equals(id))return "USA";return LABELS[index(id!=null&&id.endsWith("-all")?id.substring(0,id.length()-4):id)];}
 static String menu(String page){
  return switch(normalize(page)){
   case FAVORITES -> RADIO_MENU;
   case MUSIC -> MUSIC_MENU;
   case PODCAST -> PODCAST_MENU;
   case TV -> TV;
   default -> ROOT;
  };
 }
 static String menuPage(String id){
  if(RADIO_MENU.equals(id))return FAVORITES;
  if(MUSIC_MENU.equals(id))return MUSIC;
  if(PODCAST_MENU.equals(id))return PODCAST;
  return null;
 }
 static String tabForBranch(String id){
  if(id==null)return null;
  String page=menuPage(id);
  if(page!=null)return page;
  if(COUNTRIES.equals(id)||List.of("radio-danish","radio-england","radio-usa").contains(id))return FAVORITES;
  if((MUSIC+"-all").equals(id))return MUSIC;
  if((PODCAST+"-all").equals(id))return PODCAST;
  return id;
 }
 static String browseLabel(String id){
  String page=menuPage(id);
  if(page!=null)return label(page);
  if(VIEW_PAGES.contains(id))return "Favoritter";
  if(COUNTRIES.equals(id)||id!=null&&id.endsWith("-all"))return "Alle";
  return label(id);
 }
 static boolean pageButton(String id){return ROOT.equals(id)||TV.equals(id)||menuPage(id)!=null;}
 static boolean folder(String id){return START.equals(id)||ROOT.equals(id)||menuPage(id)!=null||PODCAST.equals(id)||Arrays.asList(IDS).contains(id)||Arrays.asList(MUSIC+"-all",PODCAST+"-all",COUNTRIES,"radio-danish","radio-england","radio-usa").contains(id)||id!=null&&id.startsWith("car-folder:");}
 static String effective(String id,boolean hasFavorites){return normalize(id);}
 static <T> List<T> startItems(String page,List<T> contents,T allPages){List<T> result=new ArrayList<>(contents);if(!ROOT.equals(page))result.add(allPages);return result;}
 static void preferListLayout(android.os.Bundle extras){
  extras.putBoolean("android.media.browse.CONTENT_STYLE_SUPPORTED",true);
  extras.putInt("android.media.browse.CONTENT_STYLE_BROWSABLE_HINT",1);
  extras.putInt("android.media.browse.CONTENT_STYLE_PLAYABLE_HINT",1);
 }
 static androidx.media3.common.MediaMetadata.Builder folderMetadata(String title,android.os.Bundle extras){
  preferListLayout(extras);
  extras.putInt("android.media.browse.CONTENT_STYLE_SINGLE_ITEM_HINT",1);
  return new androidx.media3.common.MediaMetadata.Builder().setTitle(title).setDisplayTitle(title)
   .setIsBrowsable(true).setIsPlayable(false)
   .setMediaType(androidx.media3.common.MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).setExtras(extras);
 }
 private AndroidAutoPages(){}
}
