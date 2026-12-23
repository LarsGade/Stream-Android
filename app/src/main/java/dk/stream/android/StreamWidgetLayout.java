package dk.stream.android;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class StreamWidgetLayout {
 static final int RADIO=4;
 enum Kind {
  STATION(1,R.string.stream_widget_station), PLAYER(2,R.string.stream_widget_player),
  QUEUE(4,R.string.stream_widget_queue), PAGE(2,R.string.stream_widget_page);
  final int width, label;
  Kind(int width,int label){this.width=width;this.label=label;}
 }
 static final class Tile {
  final Kind kind;
  final String page;
  final List<String> stations;
  Tile(Kind kind,String page,List<String> stations){
   this.kind=kind;this.page=page;this.stations=new ArrayList<>(stations);
  }
 }

 private final Tile[] tiles=new Tile[8];
 Tile at(int cell){return cell>=0&&cell<8?tiles[cell]:null;}

 boolean fits(int cell,Kind kind){
  if(cell<0||cell>=8||cell%4+kind.width>4)return false;
  int row=cell/4*4;
  for(int i=row;i<row+4;i++){
   Tile existing=tiles[i];
   if(i!=cell&&existing!=null&&i<cell+kind.width&&cell<i+existing.kind.width)return false;
  }
  return true;
 }

 void put(int cell,Tile tile){
  if(!fits(cell,tile.kind))throw new IllegalArgumentException("Widget tile overlaps");
  if(tile.kind==Kind.PAGE){
   if(!PageShortcut.valid(tile.page)||!tile.stations.isEmpty())throw new IllegalArgumentException("Invalid page tile");
  }else if(tile.stations.isEmpty()||tile.kind!=Kind.QUEUE&&tile.stations.size()!=1
    ||tile.stations.contains("")||new java.util.HashSet<>(tile.stations).size()!=tile.stations.size()){
   throw new IllegalArgumentException("Invalid radio tile");
  }
  tiles[cell]=tile;
 }

 void remove(int cell){tiles[cell]=null;}

 String json() throws JSONException {
  JSONArray array=new JSONArray();
  for(int i=0;i<tiles.length;i++){
   Tile tile=tiles[i];
   if(tile!=null)array.put(new JSONObject().put("cell",i).put("kind",tile.kind.name())
    .put("page",tile.page).put("stations",new JSONArray(tile.stations)));
  }
  return array.toString();
 }

 static StreamWidgetLayout read(String json) throws JSONException {
  StreamWidgetLayout result=new StreamWidgetLayout();
  JSONArray array=new JSONArray(json);
  for(int i=0;i<array.length();i++){
   JSONObject value=array.getJSONObject(i);
   if("PAGE".equals(value.getString("kind"))&&LocalMediaPage.retired(value.getString("page")))continue;
   int cell=value.getInt("cell");
   if(result.at(cell)!=null)throw new JSONException("Duplicate widget cell");
   JSONArray stationIds=value.getJSONArray("stations");
   List<String> ids=new ArrayList<>();
   for(int j=0;j<stationIds.length();j++)ids.add(stationIds.getString(j));
   String kind=value.getString("kind");
   result.put(cell,new Tile("CARD".equals(kind)?Kind.QUEUE:Kind.valueOf(kind),value.getString("page"),ids));
  }
  // Older widgets allowed independent tiles in the second row.
  var ids=new java.util.LinkedHashSet<String>();
  for(int cell=RADIO;cell<8;cell++){
   Tile old=result.at(cell);
   if(old==null)continue;
   result.remove(cell);
   ids.addAll(old.stations);
   if(old.kind==Kind.PAGE){
    for(int top=0;top<RADIO;top++)if(result.at(top)==null&&result.fits(top,old.kind)){
     result.put(top,old);
     break;
    }
   }
  }
  if(!ids.isEmpty())result.put(RADIO,new Tile(Kind.QUEUE,"",new ArrayList<>(ids)));
  return result;
 }
}
