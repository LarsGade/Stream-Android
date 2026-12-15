package dk.stream.android;
import java.util.*;

final class FavoriteLists {
 static String displayName(String page) {
  switch (page) {
   case "TV": return "TV-favoritliste";
   case "Film": return "Film-favoritliste";
   case "Serier": return "Serier-favoritliste";
   case "Radio": return "Radio-favoritliste";
   case "Musik": return "Musik-favoritliste";
   case "Lokale filer": return "Lokale filer-favoritliste";
   case "Cloud": return "Cloud-favoritliste";
   case "Podcast": return "Podcast-favoritliste";
   default: return page;
  }
 }
 static final String[] NAMES={"Streaming","Radio","Podcast","Musik"};
 static boolean valid(String name){return Arrays.asList(NAMES).contains(name)||"Lokale filer".equals(name)||"Cloud".equals(name)||"DR".equals(name)||LocalMediaPage.isTyped(name);}
 // Preserve older favorite categorization independently of artwork availability.
 private static boolean legacyPodcast(LocalMedia file){if(file.folder||file.image()||SaavnMusic.is(file.uri))return false;String name=java.text.Normalizer.normalize(file.name,java.text.Normalizer.Form.NFKC).toLowerCase(java.util.Locale.ROOT);return name.contains("anders og anders")||name.contains("bæltestedet")||name.contains("baeltestedet")||name.contains("r8dio")||name.contains("den korte radioavis");}
 static final class Item {
  final Library.Entry stream;final RadioStation radio;final LocalMedia file;
  Item(Library.Entry stream,RadioStation radio,LocalMedia file){this.stream=stream;this.radio=radio;this.file=file;}
  String name(){return stream!=null?stream.channel.name:radio!=null?radio.displayName():file.displayFileName();}
  String key(){return stream!=null?"stream:"+stream.sourceId+":"+stream.channel.kind+":"+stream.channel.seriesId+":"+stream.channel.url:radio!=null?"radio:"+radio.id:"file:"+file.uri;}
  boolean streamedSong(){return file!=null&&SaavnMusic.is(file.uri);}
  String defaultList(){if(stream!=null)return "Streaming";if(radio!=null)return "Radio";return streamedSong()?"Musik":legacyPodcast(file)?"Podcast":sourceList(DriveDocuments.isCloud(file.uri));}
  Playlist.Kind kind(Library library){Integer kind=library.favoriteKinds.get(key());return kind==null?kind():Playlist.Kind.values()[kind];}
  Playlist.Kind kind(){return stream!=null?stream.channel.kind:radio!=null?Playlist.Kind.TV:Playlist.Kind.FILM;}
 }
 static Item of(Library.Entry entry){return new Item(entry,null,null);}static Item of(RadioStation radio){return new Item(null,radio,null);}static Item of(LocalMedia file){return new Item(null,null,file);}
 static List<Item> items(Library library,String list){List<Item> result=new ArrayList<>();if(list.matches("TV [234]")){for(Library.Entry entry:TvFavorites.list(library,Integer.parseInt(list.substring(3))-1))result.add(of(entry));return result;}for(Library.Entry entry:library.favorites)add(result,library,of(entry),list);for(RadioStation entry:library.radioFavorites)add(result,library,of(entry),list);for(LocalMedia entry:library.localFavorites)add(result,library,of(entry),list);for(LocalMedia entry:library.imageFavorites)add(result,library,of(entry),list);if(list.equals("Podcast")||list.equals("Musik"))Collections.sort(result,(a,b)->{boolean af=a.file!=null&&a.file.folder,bf=b.file!=null&&b.file.folder;return af!=bf?(af?-1:1):NaturalNameOrder.compare(a.name(),b.name());});if(!library.favoriteOrder.isEmpty())Collections.sort(result,(a,b)->{int ai=library.favoriteOrder.indexOf(a.key()),bi=library.favoriteOrder.indexOf(b.key());return Integer.compare(ai<0?Integer.MAX_VALUE:ai,bi<0?Integer.MAX_VALUE:bi);});sort(library,list,result,Item::key);return result;}
 private static void add(List<Item> items,Library library,Item item,String list){if(list.equals("Streaming")&&item.stream!=null&&item.kind(library)==Playlist.Kind.TV&&(TvFavorites.mask(library,item.stream)&1)==0)return;if(matchesList(library,item,list))items.add(item);}
 static boolean isInList(Library library,Item item,String list){
  return contains(library,item)&&matchesList(library,item,list);
 }
 static String sourceList(boolean cloud){return cloud?"Cloud":"Lokale filer";}
 private static boolean matchesList(Library library,Item item,String list){
  if(item.streamedSong())return "Musik".equals(list);
  Set<String> memberships=library.fileFavoriteLists.get(item.key());
  return memberships==null?list.equals(assignedList(library,item)):memberships.contains(list);
 }
 private static Set<String> fileLists(Library library,Item item){
  Set<String> lists=library.fileFavoriteLists.get(item.key());
  if(lists!=null)return lists;
  lists=new LinkedHashSet<>();
  if(contains(library,item))lists.add(assignedList(library,item));
  return lists;
 }
 private static String assignedList(Library library,Item item){
  return item.streamedSong()?"Musik":library.favoriteAssignments.getOrDefault(item.key(),item.defaultList());
 }
 static boolean contains(Library library,Item item){return item.stream!=null?library.isFavorite(item.stream):item.radio!=null?library.findRadio(item.radio.id)!=null:library.isLocalFavorite(item.file.uri);}
 static void assign(Library library,Item item,String list){if(!valid(list))throw new IllegalArgumentException("Unknown favorite list");if(item.streamedSong())list="Musik";if(item.file!=null){
  Set<String> lists=fileLists(library,item);
  if(list.equals("Podcast"))library.podcastFavoriteExclusions.remove(item.file.uri);
  if(!contains(library,item))library.toggleLocalFavorite(item.file);
  lists.add(list);
  library.fileFavoriteLists.put(item.key(),lists);
  library.favoriteAssignments.put(item.key(),lists.iterator().next());
  return;
 }if(!contains(library,item)){if(item.stream!=null)library.toggleFavorite(item.stream);else if(item.radio!=null)library.addRadio(item.radio);else library.toggleLocalFavorite(item.file);}library.favoriteAssignments.put(item.key(),list);if(!list.equals("Streaming")){library.favoriteKinds.remove(item.key());library.tvFavoriteLists.remove(item.key());}}
 static void removePodcastFavorite(Library library,Item item){
  remove(library,item,"Podcast");
  library.podcastFavoriteExclusions.add(item.file.uri);
 }
 static void remove(Library library,Item item,String list){
  if(item.file==null){if(isInList(library,item,list))remove(library,item);return;}
  if(!isInList(library,item,list))return;
  clearName(library,list.equals("TV")?"TV 1":list,item);
  Set<String> lists=fileLists(library,item);
  if(item.streamedSong())lists.clear();
  else lists.remove(list);
  if(lists.isEmpty())remove(library,item);
  else{
   library.fileFavoriteLists.put(item.key(),lists);
   library.favoriteAssignments.put(item.key(),lists.iterator().next());
  }
 }
 static void remove(Library library,Item item){if(contains(library,item)){if(item.stream!=null)library.toggleFavorite(item.stream);else if(item.radio!=null)library.removeRadio(item.radio.id);else library.toggleLocalFavorite(item.file);}library.tvFavoriteLists.remove(item.key());library.favoriteAssignments.remove(item.key());library.fileFavoriteLists.remove(item.key());library.favoriteKinds.remove(item.key());library.favoriteOrder.remove(item.key());for(List<String> order:library.favoriteListOrders.values())order.remove(item.key());for(Map<String,String> names:library.favoriteNames.values())names.remove(item.key());}
 static void assignStreaming(Library library,Item item,int kind){if(kind<0||kind>2)throw new IllegalArgumentException("Unknown streaming kind");assign(library,item,"Streaming");library.favoriteKinds.put(item.key(),kind);}
 static boolean homeAllowed(Item item,String name){
  if(item.radio!=null)return name.equals("Radio");
  if(item.stream!=null){
   int kind=Arrays.asList("TV","Film","Serier").indexOf(name);
   return kind==item.stream.channel.kind.ordinal();
  }
  if(item.streamedSong())return name.equals("Musik");
  if(name.equals("Musik"))return !item.file.folder&&item.file.audio();
  if(name.equals("Film")&&item.file.folder)return false;
  if(LocalMediaPage.isTyped(name))return LocalMediaPage.includes(name,item.file);
  return name.equals("Podcast")||name.equals(sourceList(DriveDocuments.isCloud(item.file.uri)));
 }
 static String name(Library library,String list,Item item,String fallback){
  return library.favoriteNames.getOrDefault(list,Collections.emptyMap()).getOrDefault(item.key(),fallback);
 }
 static void rename(Library library,String list,Item item,String name){
  String value=name.trim();
  if(value.isEmpty())return;
  library.favoriteNames.computeIfAbsent(list,key->new LinkedHashMap<>()).put(item.key(),value);
 }
 static void clearName(Library library,String list,Item item){
  Map<String,String> names=library.favoriteNames.get(list);
  if(names!=null){names.remove(item.key());if(names.isEmpty())library.favoriteNames.remove(list);}
 }
 static List<Item> orderedItems(Library library,String list){
  if(list.equals("TV 1")){
   List<Item> entries=streamingItems(library,"TV");
   sort(library,list,entries,Item::key);
   return entries;
  }
  return LocalMediaPage.streamingKind(list)!=null?streamingItems(library,list):items(library,list);
 }
 static boolean pageFavorite(Library library,Item item,String page){
  return isInList(library,item,item.stream!=null?"Streaming":page);
 }
 static List<Item> streamingItems(Library library,String page){
  List<Item> entries=items(library,page);
  Playlist.Kind kind=LocalMediaPage.streamingKind(page);
  for(Item item:items(library,"Streaming"))if(item.stream!=null&&item.kind(library)==kind)entries.add(item);
  sort(library,page,entries,Item::key);
  return entries;
 }
 static void assignHome(Library library,Item item,String name){if(!homeAllowed(item,name))throw new IllegalArgumentException("Favorite source does not match list");int kind=Arrays.asList("TV","Film","Serier").indexOf(name);if(kind>=0&&item.stream!=null)assignStreaming(library,item,kind);else assign(library,item,name);}
 enum ClearTarget {
  TV_ONE(0), TV_TWO(1),
  TV_THREE(2), TV_FOUR(3),
  FILM("Film", Playlist.Kind.FILM), SERIES("Serier", Playlist.Kind.SERIES),
  RADIO("Radio"), MUSIC("Musik"), PODCAST("Podcast"), LOCAL("Lokale filer"),
  CLOUD("Cloud"), ALL(null);

  final String name;
  final int tvIndex;
  final Playlist.Kind streamingKind;

  ClearTarget(String name) { this(name, -1, null); }
  ClearTarget(int tvIndex) { this(null, tvIndex, null); }
  ClearTarget(String name, Playlist.Kind kind) { this(name, -1, kind); }

  ClearTarget(String name, int tvIndex, Playlist.Kind kind) {
   this.name = name;
   this.tvIndex = tvIndex;
   streamingKind = kind;
  }

  void clear(Library library) {
   if (this == ALL) {
    library.favorites.clear();
    library.radioFavorites.clear();
    library.localFavorites.clear();
    library.imageFavorites.clear();
    library.tvFavoriteLists.clear();
    library.fileFavoriteLists.clear();
    library.podcastFavoriteExclusions.clear();
    library.favoriteAssignments.clear();
    library.favoriteKinds.clear();
    library.favoriteOrder.clear();
    library.favoriteListOrders.clear();
    library.favoriteNames.clear();
   } else if (tvIndex >= 0) {
    for (Library.Entry entry : TvFavorites.list(library, tvIndex))
     TvFavorites.remove(library, entry, tvIndex);
    if(tvIndex==0)for(Item item:items(library,"TV"))remove(library,item,"TV");
   } else if (this == RADIO) {
    for (RadioStation station : new ArrayList<>(library.radioFavorites)) remove(library, of(station));
   } else if (streamingKind != null) {
    for(Item item:streamingItems(library,name))remove(library,item,item.stream!=null?"Streaming":name);
   } else {
    for (Item item : items(library, name)) remove(library, item, name);
    if(this==PODCAST)library.podcastFavoriteExclusions.clear();
   }
  }
 }
 static void rekey(Library library,String oldKey,String newKey){if(oldKey.equals(newKey))return;for(Map<String,String> names:library.favoriteNames.values()){String alias=names.remove(oldKey);if(alias!=null)names.putIfAbsent(newKey,alias);}Set<String> fileLists=library.fileFavoriteLists.remove(oldKey);if(fileLists!=null)library.fileFavoriteLists.computeIfAbsent(newKey,key->new LinkedHashSet<>()).addAll(fileLists);Integer tv=library.tvFavoriteLists.remove(oldKey);if(tv!=null)library.tvFavoriteLists.put(newKey,tv);Integer kind=library.favoriteKinds.remove(oldKey);if(kind!=null)library.favoriteKinds.put(newKey,kind);String list=library.favoriteAssignments.remove(oldKey);if(list!=null)library.favoriteAssignments.put(newKey,list);int position=library.favoriteOrder.indexOf(oldKey);if(position>=0)library.favoriteOrder.set(position,newKey);for(List<String> order:library.favoriteListOrders.values()){int index=order.indexOf(oldKey);if(index>=0)order.set(index,newKey);}}
 static void move(Library library,String list,Item item,int direction){move(library,items(library,list),item,direction);}
 static void move(Library library,List<Item> displayed,Item item,int direction){List<Item> items=new ArrayList<>(displayed);int position=-1;for(int i=0;i<items.size();i++)if(items.get(i).key().equals(item.key()))position=i;int target=position+direction;if(position<0||target<0||target>=items.size())return;Collections.swap(items,position,target);for(Item entry:items)library.favoriteOrder.remove(entry.key());for(Item entry:items)library.favoriteOrder.add(entry.key());}
 static <T> void sort(Library library,String list,List<T> entries,java.util.function.Function<T,String> key){
  List<String> order=library.favoriteListOrders.get(list);
  if(order==null)return;
  Map<String,Integer> positions=new HashMap<>();
  for(int i=0;i<order.size();i++)positions.put(order.get(i),i);
  entries.sort(Comparator.comparingInt(entry->positions.getOrDefault(key.apply(entry),Integer.MAX_VALUE)));
 }
 static void saveOrder(Library library,String list,List<Item> entries){
  List<String> order=new ArrayList<>();
  for(Item entry:entries)order.add(entry.key());
  library.favoriteListOrders.put(list,order);
 }
 static void move(Library library,String list,List<Item> displayed,Item item,int direction){
  List<Item> ordered=new ArrayList<>(displayed);
  int index=0;
  while(index<ordered.size()&&!ordered.get(index).key().equals(item.key()))index++;
  int target=index+direction;
  if(index>=ordered.size()||target<0||target>=ordered.size())return;
  Collections.swap(ordered,index,target);
  saveOrder(library,list,ordered);
 }
 private FavoriteLists(){}
}
