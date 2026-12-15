package dk.stream.android;
import java.util.*;
import org.json.*;
/** Home shortcuts migrate independently of saved favorite assignments. */
final class FavoriteHomeOrder {
 static final int VERSION=4;
 static final String[] NAMES={"TV","Film","Serier","Radio","Musik","Podcast","Cloud","Lokale filer"};
 private static final List<String> PREVIOUS_DEFAULT=Arrays.asList("TV","Film","Serier","Radio","Musik","Podcast","Lokale filer","Cloud","Videoer","Billeder");
 static List<String> read(JSONArray saved)throws JSONException{return read(saved,0);}
 static List<String> read(JSONArray saved,int version)throws JSONException{
  List<String> names=new ArrayList<>();Set<String> seen=new HashSet<>();
  List<String> allowed=saved.length()==4?Arrays.asList(FavoriteLists.NAMES):saved.length()==6?Arrays.asList("TV","Film","Serier","Radio","Podcast","Musik"):saved.length()==7?Arrays.asList("TV","Film","Serier","Musik","Radio","Lokale filer","Cloud"):saved.length()==10?PREVIOUS_DEFAULT:Arrays.asList(NAMES);
  if(saved.length()!=allowed.size())throw new JSONException("Invalid home order");
  for(int i=0;i<saved.length();i++){String name=saved.getString(i);if(!allowed.contains(name)||!seen.add(name))throw new JSONException("Invalid home order");if(name.equals("Streaming"))names.addAll(Arrays.asList("TV","Film","Serier"));else names.add(name);}
  if((version<3&&(names.equals(PREVIOUS_DEFAULT)||names.equals(PREVIOUS_DEFAULT.subList(0,8))))||(version<2&&names.equals(Arrays.asList("TV","Film","Serier","Musik","Radio","Podcast","Lokale filer","Cloud")))||names.equals(Arrays.asList("TV","Film","Serier","Radio","Lokale filer","Cloud","Musik"))||names.equals(Arrays.asList("TV","Film","Serier","Musik","Radio","Lokale filer","Cloud")))return new ArrayList<>(Arrays.asList(NAMES));
  names.removeIf(LocalMediaPage::retired);
  for(String name:NAMES)if(!names.contains(name))names.add(name);return names;
 }
 private FavoriteHomeOrder(){}
}
