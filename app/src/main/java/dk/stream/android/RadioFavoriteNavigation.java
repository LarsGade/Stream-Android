package dk.stream.android;
import java.util.*;
final class RadioFavoriteNavigation {
 static List<RadioStation> stations(Library library){List<RadioStation> stations=new ArrayList<>();for(FavoriteLists.Item item:FavoriteLists.items(library,"Radio"))if(item.radio!=null)stations.add(item.radio);return stations;}
 private static List<RadioStation> playingList=Collections.emptyList();
 static void rememberList(List<RadioStation> stations){playingList=new ArrayList<>(stations);}
 static RadioStation adjacent(Library library,String currentId,int direction){
  if(direction!=-1&&direction!=1)throw new IllegalArgumentException("Invalid direction");
  for(RadioStation station:playingList){
   if(station.id.equals(currentId))return adjacent(playingList,currentId,direction);
  }
  return adjacent(stations(library),currentId,direction);
 }
 private static RadioStation adjacent(List<RadioStation> stations,String currentId,int direction){
  if(stations.isEmpty())return null;
  for(int i=0;i<stations.size();i++){
   if(stations.get(i).id.equals(currentId)){
    return stations.size()==1?null:stations.get((i+direction+stations.size())%stations.size());
   }
  }
  return stations.get(direction>0?0:stations.size()-1);
 }
 private RadioFavoriteNavigation(){}
}
