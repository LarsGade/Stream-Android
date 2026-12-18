package dk.stream.android;

import java.util.*;
import org.json.*;

/** Ordered local sources and favorite snapshots. Serialize only into encrypted storage. */
public final class Library {
 public static final class Source {
  public final String id,name,server,username,password,epgId;
  public final boolean xtream;
  public final int sections;
  public Source(String id,String name,String server,String username,String password,boolean xtream) {this(id,name,server,username,password,xtream,"");}
  public Source(String id,String name,String server,String username,String password,boolean xtream,String epgId) {
   this(id,name,server,username,password,xtream,epgId,7);
  }
  Source(String id,String name,String server,String username,String password,boolean xtream,String epgId,int sections){
   this.id=id; this.name=name; this.server=server; this.username=username; this.password=password; this.xtream=xtream;this.epgId=epgId;this.sections=sections>0&&sections<=7?sections:7;
  }
  public Source withEpg(String epgId) {return new Source(id,name,server,username,password,xtream,epgId,sections);}
  static int section(Playlist.Kind kind){return 1<<kind.ordinal();}
  boolean includes(Playlist.Kind kind){return (sections&section(kind))!=0;}
  Source withSections(int mask){return new Source(id,name,server,username,password,xtream,epgId,mask);}
  public static Source m3u(String name,String url) {
   String normalized=Playlist.httpUrl(url).toString();
   return new Source(UUID.randomUUID().toString(),label(name,normalized),normalized,"","",false);
  }
  public static Source xtream(String name,String server,String username,String password) {
   Playlist.xtreamUrl(server,username,password);
   String normalized=Playlist.httpUrl(server).toString();
   return new Source(UUID.randomUUID().toString(),label(name,normalized),normalized,username.trim(),password,true);
  }
  private static String label(String name,String url) { return name.trim().isEmpty()?Playlist.httpUrl(url).host():name.trim(); }
  @Override public String toString() { return name; }
 }
 public static final class Guide {
  public final String id,name,url;
  public Guide(String id,String name,String url) {this.id=id;this.name=name;this.url=url;}
  public static Guide create(String name,String url) {
   if(name.trim().isEmpty()) throw new IllegalArgumentException("Guide name required");
   return new Guide(UUID.randomUUID().toString(),name.trim(),Playlist.httpUrl(url).toString());
  }
  @Override public String toString() {return name;}
 }
 public final List<LocalMedia> driveDocuments=new ArrayList<>();
 public final List<LocalMedia> localFiles=new ArrayList<>(),localFavorites=new ArrayList<>(),imageFavorites=new ArrayList<>();
 public boolean favoritesLocal,favoritesImages;
 public PcloudAccount pcloud;
 public final List<LocalMedia> pcloudFolders=new ArrayList<>();
 public final Map<String,List<LocalMedia>> mediaSources=new LinkedHashMap<>();
 public boolean isLocalFavorite(String uri) {for(LocalMedia entry:localFavorites) if(entry.uri.equals(uri)) return true;for(LocalMedia entry:imageFavorites) if(entry.uri.equals(uri)) return true;return false;}
 public void addLocal(LocalMedia entry) {for(LocalMedia old:localFiles) if(old.uri.equals(entry.uri)) return;localFiles.add(entry);}
 public void setLocalSource(LocalMedia folder) {
  if(!folder.folder) throw new IllegalArgumentException("Folder required");
  localFiles.clear();localFiles.add(folder);
 }
 public void replaceLocalFolder(String oldUri,LocalMedia replacement) {
  if(!replacement.folder) throw new IllegalArgumentException("Folder required");
  int index=-1;for(int i=0;i<localFiles.size();i++) if(localFiles.get(i).uri.equals(oldUri)&&localFiles.get(i).folder) {index=i;break;}
  if(index<0) throw new IllegalArgumentException("Source folder missing");
  localFiles.set(index,replacement);
  for(int i=localFiles.size()-1;i>=0;i--) if(i!=index&&localFiles.get(i).uri.equals(replacement.uri)) localFiles.remove(i);
  for(int i=0;i<localFavorites.size();i++) if(localFavorites.get(i).uri.equals(oldUri)){
   FavoriteLists.rekey(this,FavoriteLists.of(localFavorites.get(i)).key(),FavoriteLists.of(replacement).key());
   localFavorites.set(i,replacement);
  }
  Set<String> seen=new HashSet<>();for(int i=0;i<localFavorites.size();) {if(seen.add(localFavorites.get(i).uri)) i++;else localFavorites.remove(i);}
 }
 public void removeLocal(String uri) {for(int i=localFiles.size()-1;i>=0;i--) if(localFiles.get(i).uri.equals(uri)) localFiles.remove(i);}
 public void toggleLocalFavorite(LocalMedia entry) {List<LocalMedia> target=entry.image()?imageFavorites:localFavorites;for(int i=0;i<target.size();i++)if(target.get(i).uri.equals(entry.uri)){target.remove(i);return;}target.add(entry);}
 public final List<RadioStation> radioFavorites=new ArrayList<>();
 public RadioStation findRadio(String id) {for(RadioStation station:radioFavorites) if(station.id.equals(id)) return station;return null;}
 public void addRadio(RadioStation station) {if(findRadio(station.id)==null) radioFavorites.add(station);}
 public void removeRadio(String id) {for(int i=radioFavorites.size()-1;i>=0;i--) if(radioFavorites.get(i).id.equals(id)) radioFavorites.remove(i);}
 public void renameRadio(String id,String name) {for(int i=0;i<radioFavorites.size();i++) if(radioFavorites.get(i).id.equals(id)) {radioFavorites.set(i,radioFavorites.get(i).renamed(name));return;}}
 public void reorderRadio(List<RadioStation> ordered) {
  Set<String> expected=new HashSet<>();for(RadioStation station:radioFavorites) expected.add(station.id);
  if(ordered.size()!=radioFavorites.size()) throw new IllegalArgumentException("Favorite set changed");
  for(RadioStation station:ordered) if(!expected.remove(station.id)) throw new IllegalArgumentException("Favorite set changed");
  List<RadioStation> fresh=new ArrayList<>();for(RadioStation station:ordered) fresh.add(findRadio(station.id));radioFavorites.clear();radioFavorites.addAll(fresh);
 }
 public final List<Guide> guides=new ArrayList<>();
 public Guide findGuide(String id) {for(Guide guide:guides) if(guide.id.equals(id)) return guide;return null;}
 public void putGuide(Guide guide) {for(int i=0;i<guides.size();i++) if(guides.get(i).id.equals(guide.id)) {guides.set(i,guide);return;}guides.add(guide);}
 public void assignEpg(String sourceId,String epgId) {for(int i=0;i<sources.size();i++) if(sources.get(i).id.equals(sourceId)) sources.set(i,sources.get(i).withEpg(epgId));}
 public void removeGuide(String id) {
  for(int i=guides.size()-1;i>=0;i--) if(guides.get(i).id.equals(id)) guides.remove(i);
  for(int i=0;i<sources.size();i++) if(sources.get(i).epgId.equals(id)) sources.set(i,sources.get(i).withEpg(""));
 }
 public static final class Entry {
  public final String sourceId;
  public final Playlist.Channel channel;
  public Entry(String sourceId,Playlist.Channel channel) { this.sourceId=sourceId; this.channel=channel; }
  boolean same(Entry other) {
   return sourceId.equals(other.sourceId) && channel.kind==other.channel.kind
    && Objects.equals(channel.seriesId,other.channel.seriesId) && channel.url.equals(other.channel.url);
  }
 }
 public final List<Source> sources=new ArrayList<>();
 public final List<Entry> favorites=new ArrayList<>();
 public int favoritesStartKind;
 public final Map<String,Integer> tvFavoriteLists=new LinkedHashMap<>();
 public final Map<String,Integer> favoriteKinds=new LinkedHashMap<>();
 public final Map<String,String> favoriteAssignments=new LinkedHashMap<>();
 final Map<String,Set<String>> fileFavoriteLists=new LinkedHashMap<>();
 final Set<String> podcastFavoriteExclusions=new LinkedHashSet<>();
 public final List<String> favoriteOrder=new ArrayList<>();
 final Map<String,Map<String,String>> favoriteNames=new LinkedHashMap<>();
 public final Map<String,List<String>> favoriteListOrders=new LinkedHashMap<>();
 public final List<String> favoriteHomeOrder=new ArrayList<>(java.util.Arrays.asList(FavoriteHomeOrder.NAMES));
 public final Map<String,Boolean> pageFavorites=new LinkedHashMap<>();
 public boolean showHomeRecents;
 public boolean showListRecents=true;
 public final Set<String> hiddenHomeButtons=new java.util.LinkedHashSet<>();
 public int favoritesStartOption(){return favoritesStartTab==7?7:favoritesStartTab==6?0:favoritesStartTab>=1&&favoritesStartTab<=3?favoritesStartTab+3:favoritesStartKind+1;}
 public void setFavoritesStartOption(int option){if(option<0||option>7)throw new IllegalArgumentException("Unknown start option");setFavoritesStartTab(option==7?7:option==0?6:option<=3?0:option-3);if(option>=1&&option<=3)favoritesStartKind=option-1;}
 public void moveFavoriteHome(String name,int direction){int index=favoriteHomeOrder.indexOf(name);if(index<0||(direction!=-1&&direction!=1))throw new IllegalArgumentException("Unknown home button movement");int target=index+direction;if(target>=0&&target<favoriteHomeOrder.size())java.util.Collections.swap(favoriteHomeOrder,index,target);}
 public String saavnApiUrl=SaavnApi.DEFAULT;
 public String audiusApiUrl=AudiusApi.DEFAULT;
 public String podcastApiUrl=DrLydCatalog.DEFAULT;
 public String archiveApiUrl=ArchiveAudio.DEFAULT;
 public String radioApiUrl=RadioBrowser.DEFAULT;
 public String openSpotApiUrl=OpenSpotSaavnApi.DEFAULT,openSpotProxyUrl=OpenSpotSaavnApi.PROXY;
 private final Set<String> androidAutoHiddenTabs=new LinkedHashSet<>();
 boolean androidAutoTabVisible(String page){return !androidAutoHiddenTabs.contains(page);}
 void setAndroidAutoTabVisible(String page,boolean visible){
  if(!AndroidAutoPages.TABS.contains(page))return;
  if(visible)androidAutoHiddenTabs.remove(page);
  else androidAutoHiddenTabs.add(page);
 }
 String visibleAndroidAutoStartPage(){
  String page=AndroidAutoPages.normalize(androidAutoStartPage);
  return androidAutoTabVisible(page)?page:AndroidAutoPages.ROOT;
 }
 private final Map<String,Boolean> androidAutoPageFavorites=new LinkedHashMap<>();
 boolean androidAutoShowsFavorites(String page){
  return androidAutoPageFavorites.getOrDefault(page,!AndroidAutoPages.MUSIC.equals(page)&&androidAutoFavorites);
 }
 void setAndroidAutoPageFavorites(String page,boolean favorites){
  if(AndroidAutoPages.VIEW_PAGES.contains(page))androidAutoPageFavorites.put(page,favorites);
 }
 public boolean androidAutoFavorites=true,androidAutoAutoPlay=true;
 public String androidAutoStartPage=AndroidAutoPages.ROOT;
 public String appLanguage="da";
 public boolean dailyGuideUpdate=true;
 public boolean keepScreenOnFullscreen=true;
 public Boolean startupFavorites=null;
 public String startupDestination="";
 public boolean favoritesOnStart=true,favoritesRadio,autoPlayLast=true,miniPlayer=true;
 public int favoritesStartTab=6,favoritesCurrentTab;
 public List<LocalMedia> sourceFavorites(boolean cloud){List<LocalMedia> result=new ArrayList<>();for(List<LocalMedia> list:java.util.Arrays.asList(localFavorites,imageFavorites))for(LocalMedia entry:list)if(DriveDocuments.isCloud(entry.uri)==cloud&&FavoriteLists.isInList(this,FavoriteLists.of(entry),FavoriteLists.sourceList(cloud)))result.add(entry);return result;}
 public static Playlist.Kind favoriteKind(int tab){return tab==4?Playlist.Kind.FILM:tab==5?Playlist.Kind.SERIES:Playlist.Kind.TV;}
 public boolean hasFavoriteTab(int tab){switch(tab){case 0:case 4:case 5:for(Entry entry:favorites)if(favoriteKind(tab)==entry.channel.kind)return true;return false;case 1:return !radioFavorites.isEmpty();case 2:return !sourceFavorites(false).isEmpty();case 3:return !sourceFavorites(true).isEmpty();default:return false;}}
 public static List<Integer> favoriteTabOrder(){return java.util.Arrays.asList(0,4,5,1,2,3);}
 public int availableFavoriteTab(int preferred){if(hasFavoriteTab(preferred))return preferred;for(int tab:favoriteTabOrder())if(hasFavoriteTab(tab))return tab;return -1;}
 public void setFavoritesStartTab(int tab){if(tab<0||tab>7)throw new IllegalArgumentException("Unknown favorites tab");favoritesStartTab=tab;}
 public Playlist.Channel lastPlayed;
 public long lastPlayedPosition;
 public String lastSourceId="";
 public Source findSource(String id) { for(Source source:sources) if(source.id.equals(id)) return source; return null; }
 public Source addSource(Source source) {
  for(int i=0;i<sources.size();i++) if(sources.get(i).id.equals(source.id)) {sources.set(i,source);return source;}
  for(int i=0;i<sources.size();i++) {
   Source old=sources.get(i);
   if(old.xtream==source.xtream && old.server.equals(source.server) && old.username.equals(source.username) && old.password.equals(source.password)) {
    Source updated=old.withEpg(source.includes(Playlist.Kind.TV)?source.epgId:old.epgId).withSections(old.sections|source.sections);sources.set(i,updated);return updated;
   }
  }
  sources.add(source); return source;
 }
 public void removeSource(String id) {
  for(int i=sources.size()-1;i>=0;i--) if(sources.get(i).id.equals(id)) sources.remove(i);
  for(int i=favorites.size()-1;i>=0;i--) if(favorites.get(i).sourceId.equals(id)){String key=FavoriteLists.of(favorites.get(i)).key();favoriteAssignments.remove(key);favoriteKinds.remove(key);tvFavoriteLists.remove(key);favoriteOrder.remove(key);favorites.remove(i);}
  if(lastSourceId.equals(id)) lastSourceId=sources.isEmpty()?"":sources.get(0).id;
 }
 public boolean isFavorite(Entry entry) { for(Entry item:favorites) if(item.same(entry)) return true; return false; }
 public void toggleFavorite(Entry entry) {
  for(int i=0;i<favorites.size();i++) if(favorites.get(i).same(entry)) {favorites.remove(i);return;}
  favorites.add(entry);
 }
 public void removeFavorite(Entry entry) {for(int i=favorites.size()-1;i>=0;i--) if(favorites.get(i).same(entry)) favorites.remove(i);}
 public void reorderVisibleFavorites(List<Entry> ordered){
  List<Integer> slots=new ArrayList<>();List<Entry> remaining=new ArrayList<>(ordered);
  for(int i=0;i<favorites.size();i++)for(int j=0;j<remaining.size();j++)if(favorites.get(i).same(remaining.get(j))){slots.add(i);remaining.remove(j);break;}
  if(!remaining.isEmpty()||slots.size()!=ordered.size())throw new IllegalArgumentException("Favorite set changed");
  for(int i=0;i<slots.size();i++)favorites.set(slots.get(i),ordered.get(i));
 }
 public void reorderFavorites(List<Entry> ordered) {
  if(ordered.size()!=favorites.size()) throw new IllegalArgumentException("Favorite set changed");
  List<Entry> remaining=new ArrayList<>(favorites);
  for(Entry entry:ordered) {int found=-1;for(int i=0;i<remaining.size();i++) if(remaining.get(i).same(entry)) {found=i;break;}if(found<0) throw new IllegalArgumentException("Favorite set changed");remaining.remove(found);}
  favorites.clear();favorites.addAll(ordered);
 }
 public List<Entry> favoriteItems(Playlist.Kind kind,String group,String query) {
  List<Entry> result=new ArrayList<>();String q=query.toLowerCase(Locale.ROOT);
  for(Entry entry:favorites) {
   Playlist.Channel item=entry.channel;
   if(item.kind==kind && (group==null || group.equals(item.group)) && (item.name+" "+item.group).toLowerCase(Locale.ROOT).contains(q)) result.add(entry);
  }
  return result;
 }
 public void refreshFavorites(String sourceId,List<Playlist.Channel> items) {
  // Avoid building indexes for large catalogs when this source has no favorites.
  boolean needed=false;for(Entry entry:favorites) if(entry.sourceId.equals(sourceId)) {needed=true;break;}
  if(!needed) return;
  // Keep favorites in the user's order while refreshing names, logos and links from this source.
  Set<String> wantedIds=new HashSet<>(),wantedNames=new HashSet<>(),wantedEpg=new HashSet<>();
  for(Entry entry:favorites) if(entry.sourceId.equals(sourceId)) {
   wantedIds.add(identity(entry.channel));wantedNames.add(entry.channel.kind+":"+LocalChannelLogos.key(entry.channel.name));
   if(!entry.channel.epgId.isEmpty()) wantedEpg.add(entry.channel.kind+":"+entry.channel.epgId);
  }
  Map<String,Playlist.Channel> current=new HashMap<>();
  Map<String,Playlist.Channel> byEpg=new HashMap<>(),byName=new HashMap<>();Set<String> duplicateEpg=new HashSet<>(),duplicateName=new HashSet<>();
  for(Playlist.Channel item:items) {
   String identity=identity(item);if(wantedIds.contains(identity)) current.put(identity,item);
   String name=item.kind+":"+LocalChannelLogos.key(item.name);
   if(wantedNames.contains(name) && byName.put(name,item)!=null) duplicateName.add(name);
   if(!item.epgId.isEmpty()) {String id=item.kind+":"+item.epgId;if(wantedEpg.contains(id) && byEpg.put(id,item)!=null) duplicateEpg.add(id);}
  }
  for(int i=0;i<favorites.size();i++) {
   Entry old=favorites.get(i);
   if(old.sourceId.equals(sourceId)) {
    Playlist.Channel fresh=current.get(identity(old.channel));
    String epg=old.channel.kind+":"+old.channel.epgId,name=old.channel.kind+":"+LocalChannelLogos.key(old.channel.name);
    if(fresh==null && !old.channel.epgId.isEmpty() && !duplicateEpg.contains(epg)) fresh=byEpg.get(epg);
    if(fresh==null && !duplicateName.contains(name)) fresh=byName.get(name);
    if(fresh!=null){Entry replacement=new Entry(sourceId,fresh);FavoriteLists.rekey(this,FavoriteLists.of(old).key(),FavoriteLists.of(replacement).key());favorites.set(i,replacement);}
   }
  }
 }
 private static String identity(Playlist.Channel item) { return item.kind.name()+":"+(item.seriesId==null?item.url:item.seriesId); }
 public String toJson() throws JSONException {
  JSONObject root=new JSONObject();root.put("showHomeRecents",showHomeRecents);root.put("showListRecents",showListRecents);root.put("appLanguage",AppLanguage.normalize(appLanguage));root.put("startupDestination",startupDestination);root.put("startupFavorites",startupFavorites==null?JSONObject.NULL:startupFavorites);root.put("pageFavorites",new JSONObject(pageFavorites));root.put("tvFavoriteLists",new JSONObject(tvFavoriteLists));root.put("hiddenHomeButtons",new JSONArray(hiddenHomeButtons));root.put("homeOrderVersion",FavoriteHomeOrder.VERSION);root.put("favoriteHomeOrder",new JSONArray(favoriteHomeOrder));root.put("favoritesStartKind",favoritesStartKind);root.put("favoriteKinds",new JSONObject(favoriteKinds));root.put("favoriteAssignments",new JSONObject(favoriteAssignments));root.put("favoriteOrder",new JSONArray(favoriteOrder));if(pcloud!=null)root.put("pcloud",pcloud.json()); root.put("version",1);root.put("favoritesOnStart",favoritesOnStart);root.put("favoritesStartTab",favoritesStartTab);root.put("favoritesCurrentTab",favoritesCurrentTab);root.put("favoritesRadio",favoritesRadio);root.put("favoritesLocal",favoritesLocal);root.put("favoritesImages",favoritesImages);
  JSONObject orders=new JSONObject();
  for(Map.Entry<String,List<String>> order:favoriteListOrders.entrySet())orders.put(order.getKey(),new JSONArray(order.getValue()));
  root.put("favoriteListOrders",orders);
  JSONObject names=new JSONObject();
  for(var list:favoriteNames.entrySet())names.put(list.getKey(),new JSONObject(list.getValue()));
  root.put("favoriteNames",names);
  JSONObject fileLists=new JSONObject();
  for(Map.Entry<String,Set<String>> entry:fileFavoriteLists.entrySet())fileLists.put(entry.getKey(),new JSONArray(entry.getValue()));
  root.put("fileFavoriteLists",fileLists);
  root.put("podcastFavoriteExclusions",new JSONArray(podcastFavoriteExclusions));
  JSONObject mediaRoots=new JSONObject();
  for(Map.Entry<String,List<LocalMedia>> source:mediaSources.entrySet()){
   JSONArray entries=new JSONArray();
   for(LocalMedia entry:source.getValue())entries.put(entry.json());
   mediaRoots.put(source.getKey(),entries);
  }
  root.put("mediaSources",mediaRoots);
  JSONArray cloudFolders=new JSONArray();for(LocalMedia entry:pcloudFolders)cloudFolders.put(entry.json());root.put("pcloudFolders",cloudFolders);
  JSONArray drive=new JSONArray();for(LocalMedia entry:driveDocuments)drive.put(entry.json());root.put("driveDocuments",drive);
  JSONArray locals=new JSONArray(),localStars=new JSONArray();for(LocalMedia entry:localFiles) locals.put(entry.json());for(LocalMedia entry:localFavorites) localStars.put(entry.json());root.put("localFiles",locals);root.put("localFavorites",localStars);root.put("lastSourceId",lastSourceId);
  JSONArray photos=new JSONArray();for(LocalMedia photo:imageFavorites)photos.put(photo.json());root.put("imageFavorites",photos);
  root.put("podcastApiUrl",podcastApiUrl);root.put("archiveApiUrl",archiveApiUrl);root.put("radioApiUrl",radioApiUrl);root.put("openSpotApiUrl",openSpotApiUrl);root.put("openSpotProxyUrl",openSpotProxyUrl);root.put("audiusApiUrl",audiusApiUrl);root.put("saavnApiUrl",saavnApiUrl);root.put("androidAutoStartPage",visibleAndroidAutoStartPage());root.put("androidAutoHiddenTabs",new JSONArray(androidAutoHiddenTabs));root.put("androidAutoFavorites",androidAutoFavorites);root.put("androidAutoPageFavorites",new JSONObject(androidAutoPageFavorites));root.put("androidAutoAutoPlay",androidAutoAutoPlay);root.put("dailyGuideUpdate",dailyGuideUpdate);root.put("autoPlayLast",autoPlayLast);root.put("miniPlayer",miniPlayer);root.put("keepScreenOnFullscreen",keepScreenOnFullscreen);root.put("lastPlayedPosition",lastPlayedPosition);
  if(lastPlayed!=null) {
   JSONObject value=new JSONObject();value.put("name",lastPlayed.name);value.put("url",lastPlayed.url);value.put("group",lastPlayed.group);value.put("kind",lastPlayed.kind.name());value.put("logoUrl",lastPlayed.logoUrl);value.put("epgId",lastPlayed.epgId);value.put("epgName",lastPlayed.epgName);root.put("lastPlayed",value);
  }
  JSONArray savedSources=new JSONArray();
  for(Source source:sources) {
   JSONObject value=new JSONObject();value.put("id",source.id);value.put("name",source.name);value.put("server",source.server);value.put("username",source.username);value.put("password",source.password);value.put("xtream",source.xtream);value.put("epgId",source.epgId);value.put("sections",source.sections);savedSources.put(value);
  }
  root.put("sources",savedSources);
  JSONArray savedGuides=new JSONArray();
  for(Guide guide:guides) {JSONObject value=new JSONObject();value.put("id",guide.id);value.put("name",guide.name);value.put("url",guide.url);savedGuides.put(value);}
  root.put("guides",savedGuides);
  JSONArray savedFavorites=new JSONArray();
  for(Entry entry:favorites) {
   Playlist.Channel channel=entry.channel;JSONObject value=new JSONObject();value.put("sourceId",entry.sourceId);value.put("name",channel.name);value.put("url",channel.url);value.put("group",channel.group);value.put("kind",channel.kind.name());value.put("seriesId",channel.seriesId==null?JSONObject.NULL:channel.seriesId);value.put("logoUrl",channel.logoUrl);value.put("epgId",channel.epgId);value.put("epgName",channel.epgName);savedFavorites.put(value);
  }
  root.put("favorites",savedFavorites);JSONArray radios=new JSONArray();for(RadioStation station:radioFavorites) radios.put(station.toJson());root.put("radioFavorites",radios);return root.toString();
 }
 public static Library fromJson(String json) throws JSONException {
  Library library=new Library();JSONObject root=new JSONObject(json);library.showHomeRecents=root.optBoolean("showHomeRecents");library.showListRecents=root.optBoolean("showListRecents",true);library.startupDestination=root.optString("startupDestination","");if(LocalMediaPage.retired(library.startupDestination))library.startupDestination=StartupPages.HOME;if(!library.startupDestination.isEmpty()&&!StartupPages.HOME.equals(library.startupDestination)&&!java.util.Arrays.asList(FavoriteHomeOrder.NAMES).contains(library.startupDestination))throw new JSONException("Invalid startup destination");library.appLanguage=AppLanguage.normalize(root.optString("appLanguage","da"));if(root.has("startupFavorites")&&!root.isNull("startupFavorites"))library.startupFavorites=root.getBoolean("startupFavorites");JSONObject pageViews=root.optJSONObject("pageFavorites");if(pageViews!=null){java.util.Iterator<String> pages=pageViews.keys();while(pages.hasNext()){String name=pages.next();if(LocalMediaPage.retired(name))continue;if(!java.util.Arrays.asList(FavoriteHomeOrder.NAMES).contains(name))throw new JSONException("Invalid page preference");library.pageFavorites.put(name,pageViews.getBoolean(name));}}JSONObject tvLists=root.optJSONObject("tvFavoriteLists");if(tvLists!=null){java.util.Iterator<String> tvKeys=tvLists.keys();while(tvKeys.hasNext()){String key=tvKeys.next();int mask=tvLists.getInt(key);if(mask<1||mask>15)throw new JSONException("Invalid TV favorite list");library.tvFavoriteLists.put(key,mask);}}if(root.has("favoriteHomeOrder")){library.favoriteHomeOrder.clear();library.favoriteHomeOrder.addAll(FavoriteHomeOrder.read(root.getJSONArray("favoriteHomeOrder"),root.optInt("homeOrderVersion",0)));}if(root.has("hiddenHomeButtons")){JSONArray hidden=root.getJSONArray("hiddenHomeButtons");for(int i=0;i<hidden.length();i++){String name=hidden.getString(i);if(LocalMediaPage.retired(name))continue;if(!java.util.Arrays.asList(FavoriteHomeOrder.NAMES).contains(name)||!library.hiddenHomeButtons.add(name))throw new JSONException("Invalid hidden home button");}}library.favoritesStartKind=Math.max(0,Math.min(2,root.optInt("favoritesStartKind",0)));JSONObject kinds=root.optJSONObject("favoriteKinds");if(kinds!=null){java.util.Iterator<String> keys=kinds.keys();while(keys.hasNext()){String key=keys.next();int kind=kinds.getInt(key);if(kind<0||kind>2)throw new JSONException("Unknown streaming kind");library.favoriteKinds.put(key,kind);}}JSONArray order=root.optJSONArray("favoriteOrder");if(order!=null)for(int i=0;i<order.length();i++)if(!library.favoriteOrder.contains(order.getString(i)))library.favoriteOrder.add(order.getString(i));JSONObject assignments=root.optJSONObject("favoriteAssignments");if(assignments!=null){java.util.Iterator<String> keys=assignments.keys();while(keys.hasNext()){String key=keys.next(),list=assignments.getString(key);if(!FavoriteLists.valid(list)&&!LocalMediaPage.retired(list))throw new JSONException("Unknown favorite list");library.favoriteAssignments.put(key,"DR".equals(list)?"Podcast":list);}}
  if(root.optJSONObject("pcloud")!=null)library.pcloud=PcloudAccount.from(root.getJSONObject("pcloud"));
  if(root.optInt("version")!=1) throw new JSONException("Unsupported library format");
  library.favoritesOnStart=root.optBoolean("favoritesOnStart",true);library.favoritesRadio=root.optBoolean("favoritesRadio");library.favoritesLocal=root.optBoolean("favoritesLocal");library.favoritesImages=root.optBoolean("favoritesImages");library.favoritesStartTab=Math.max(0,Math.min(7,root.optInt("favoritesStartTab",library.favoritesImages?3:library.favoritesLocal?2:library.favoritesRadio?1:6)));
  if(root.optInt("favoritesStartTab",-1)==6)library.favoritesStartTab=6;
  library.favoritesCurrentTab=Math.max(0,Math.min(5,root.optInt("favoritesCurrentTab",library.favoritesImages?3:library.favoritesLocal?2:library.favoritesRadio?1:6)));
  JSONObject names=root.optJSONObject("favoriteNames");
  if(names!=null)for(Iterator<String> lists=names.keys();lists.hasNext();){
   String list=lists.next();
   JSONObject aliases=names.optJSONObject(list);
   if(aliases==null)continue;
   Map<String,String> entries=new LinkedHashMap<>();
   for(Iterator<String> keys=aliases.keys();keys.hasNext();){
    String key=keys.next();
    String name=aliases.optString(key,"").trim();
    if(!name.isEmpty())entries.put(key,name);
   }
   if(!entries.isEmpty())library.favoriteNames.put(list,entries);
  }
  JSONObject orders=root.optJSONObject("favoriteListOrders");
  if(orders!=null)for(Iterator<String> keys=orders.keys();keys.hasNext();){
   String key=keys.next();
   JSONArray values=orders.getJSONArray(key);
   List<String> entries=new ArrayList<>();
   for(int i=0;i<values.length();i++)entries.add(values.getString(i));
   library.favoriteListOrders.put(key,entries);
  }
  JSONObject fileLists=root.optJSONObject("fileFavoriteLists");
  if(fileLists!=null)for(Iterator<String> keys=fileLists.keys();keys.hasNext();){
   String key=keys.next();JSONArray values=fileLists.optJSONArray(key);
   if(!key.startsWith("file:")||values==null)throw new JSONException("Invalid file favorite lists");
   Set<String> lists=new LinkedHashSet<>();
   for(int j=0;j<values.length();j++){
    String list=values.getString(j);
    if(!FavoriteLists.valid(list)&&!LocalMediaPage.retired(list))throw new JSONException("Invalid file favorite list");
    lists.add("DR".equals(list)?"Podcast":list);
   }
   if(!lists.isEmpty())library.fileFavoriteLists.put(key,lists);
  }
  JSONArray podcastExclusions=root.optJSONArray("podcastFavoriteExclusions");
  if(podcastExclusions!=null)for(int i=0;i<podcastExclusions.length();i++){
   String uri=podcastExclusions.optString(i);
   if(uri.startsWith("content://")&&!LocalMedia.retiredReference(uri))library.podcastFavoriteExclusions.add(uri);
  }
  JSONObject mediaRoots=root.optJSONObject("mediaSources");
  if(mediaRoots!=null)for(Iterator<String> keys=mediaRoots.keys();keys.hasNext();){
   String page=keys.next();
   if(!LocalMediaPage.hasSources(page)&&!LocalMediaPage.retired(page))throw new JSONException("Invalid media source page");
   JSONArray values=mediaRoots.getJSONArray(page);
   List<LocalMedia> entries=new ArrayList<>();
   for(int i=0;i<values.length();i++){
    LocalMedia entry=LocalMedia.from(values.getJSONObject(i));
    if(!LocalMediaPage.includes(page,entry))throw new JSONException("Invalid media source");
    entries.add(entry);
   }
   library.mediaSources.put(page,entries);
  }
  JSONArray cloudFolders=root.optJSONArray("pcloudFolders");
  if(cloudFolders!=null)for(int i=0;i<cloudFolders.length();i++){
   LocalMedia entry=LocalMedia.from(cloudFolders.getJSONObject(i));
   try{
    if(!entry.supported())throw new IllegalArgumentException("Unsupported media");
    PcloudDocument.url(library.pcloud,entry.uri);
    library.pcloudFolders.add(entry);
   }catch(IllegalArgumentException invalid){throw new JSONException("Invalid pCloud folder");}
  }
  JSONArray drive=root.optJSONArray("driveDocuments");
  if(drive!=null)for(int i=0;i<drive.length();i++){
   LocalMedia entry=LocalMedia.from(drive.getJSONObject(i));
   if(!DriveDocuments.is(entry.uri)||!entry.supported())throw new JSONException("Invalid Google Drive document");
   library.driveDocuments.add(entry);
  }
  JSONArray locals=root.optJSONArray("localFiles"),localStars=root.optJSONArray("localFavorites");if(locals!=null) for(int i=0;i<locals.length();i++) library.addLocal(LocalMedia.from(locals.getJSONObject(i)));if(localStars!=null) for(int i=0;i<localStars.length();i++) {LocalMedia entry=LocalMedia.from(localStars.getJSONObject(i));if(!library.isLocalFavorite(entry.uri))(entry.image()?library.imageFavorites:library.localFavorites).add(entry);}
  JSONArray photos=root.optJSONArray("imageFavorites");if(photos!=null)for(int i=0;i<photos.length();i++){LocalMedia photo=LocalMedia.from(photos.getJSONObject(i));if(photo.image()&&!library.isLocalFavorite(photo.uri))library.imageFavorites.add(photo);}
  library.lastSourceId=root.optString("lastSourceId","");
  try{
   library.podcastApiUrl=DrLydCatalog.endpoint(root.optString("podcastApiUrl",DrLydCatalog.DEFAULT)).toString();
   library.archiveApiUrl=DrLydCatalog.endpoint(root.optString("archiveApiUrl",ArchiveAudio.DEFAULT)).toString();
   library.radioApiUrl=DrLydCatalog.endpoint(root.optString("radioApiUrl",RadioBrowser.DEFAULT)).toString();
  }
  catch(IllegalArgumentException invalid){throw new JSONException("Invalid podcast API address");}
  try{library.openSpotApiUrl=OpenSpotSaavnApi.endpoint(root.optString("openSpotApiUrl",OpenSpotSaavnApi.DEFAULT)).toString();library.openSpotProxyUrl=OpenSpotSaavnApi.endpoint(root.optString("openSpotProxyUrl",OpenSpotSaavnApi.PROXY)).toString();}catch(IllegalArgumentException invalid){throw new JSONException("Invalid Saavn connection address");}
  try{library.audiusApiUrl=SaavnApi.base(root.optString("audiusApiUrl",AudiusApi.DEFAULT)).toString();}catch(IllegalArgumentException invalid){throw new JSONException("Invalid Audius API address");}
  try{library.saavnApiUrl=SaavnApi.base(root.optString("saavnApiUrl",SaavnApi.DEFAULT)).toString();}catch(IllegalArgumentException invalid){throw new JSONException("Invalid music API address");}
  library.androidAutoFavorites=root.optBoolean("androidAutoFavorites",true);library.androidAutoAutoPlay=root.optBoolean("androidAutoAutoPlay",true);library.androidAutoStartPage=AndroidAutoPages.normalize(root.optString("androidAutoStartPage",AndroidAutoPages.ROOT));
  JSONArray hiddenCarTabs=root.optJSONArray("androidAutoHiddenTabs");
  if(hiddenCarTabs!=null)for(int i=0;i<hiddenCarTabs.length();i++)
   library.setAndroidAutoTabVisible(hiddenCarTabs.getString(i),false);
  library.androidAutoStartPage=library.visibleAndroidAutoStartPage();
  JSONObject carViews=root.optJSONObject("androidAutoPageFavorites");
  if(carViews!=null)for(String page:AndroidAutoPages.VIEW_PAGES)
   if(carViews.has(page))library.setAndroidAutoPageFavorites(page,carViews.getBoolean(page));
  library.dailyGuideUpdate=root.optBoolean("dailyGuideUpdate",true);library.autoPlayLast=root.optBoolean("autoPlayLast",true);library.miniPlayer=root.optBoolean("miniPlayer",true);library.keepScreenOnFullscreen=root.optBoolean("keepScreenOnFullscreen",true);library.lastPlayedPosition=Math.max(0,root.optLong("lastPlayedPosition"));
  JSONObject last=root.optJSONObject("lastPlayed");
  if(last!=null) {
   try {library.lastPlayed=new Playlist.Channel(last.getString("name"),last.getString("url"),last.optString("group",""),Playlist.Kind.valueOf(last.getString("kind")),null,last.optString("logoUrl",""),last.optString("epgId",""),last.optString("epgName",""));}
   catch(IllegalArgumentException e) {throw new JSONException("Unsupported playback type");}
  }
  JSONArray sources=root.getJSONArray("sources");
  for(int i=0;i<sources.length();i++) {
   JSONObject value=sources.getJSONObject(i);
   library.sources.add(new Source(value.getString("id"),value.getString("name"),value.getString("server"),value.optString("username",""),value.optString("password",""),value.getBoolean("xtream"),value.optString("epgId",""),value.optInt("sections",7)));
  }
  JSONArray guides=root.optJSONArray("guides");
  if(guides!=null) for(int i=0;i<guides.length();i++) {JSONObject value=guides.getJSONObject(i);library.guides.add(new Guide(value.getString("id"),value.getString("name"),value.getString("url")));}
  JSONArray favorites=root.getJSONArray("favorites");
  for(int i=0;i<favorites.length();i++) {
   JSONObject value=favorites.getJSONObject(i);
   if(library.findSource(value.getString("sourceId"))==null) continue;
   Playlist.Kind kind;
   try { kind=Playlist.Kind.valueOf(value.getString("kind")); } catch(IllegalArgumentException e) { throw new JSONException("Unsupported content type"); }
   Playlist.Channel channel=new Playlist.Channel(value.getString("name"),value.getString("url"),value.optString("group",""),kind,value.isNull("seriesId")?null:value.getString("seriesId"),value.optString("logoUrl",""),value.optString("epgId",""),value.optString("epgName",""));
   library.favorites.add(new Entry(value.getString("sourceId"),channel));
  }
  JSONArray radios=root.optJSONArray("radioFavorites");if(radios!=null) for(int i=0;i<radios.length();i++) library.addRadio(RadioStation.fromJson(radios.getJSONObject(i)));
  library.localFiles.removeIf(file->LocalMedia.retiredReference(file.uri));
  library.localFavorites.removeIf(file->LocalMedia.retiredReference(file.uri));
  library.imageFavorites.removeIf(file->LocalMedia.retiredReference(file.uri));
  for(List<LocalMedia> entries:library.mediaSources.values())
   entries.removeIf(file->LocalMedia.retiredReference(file.uri));
  java.util.function.Predicate<String> retiredKey=key->key.startsWith("file:")&&LocalMedia.retiredReference(key.substring(5));
  library.favoriteAssignments.keySet().removeIf(retiredKey);
  library.favoriteKinds.keySet().removeIf(retiredKey);
  library.favoriteOrder.removeIf(retiredKey);
  library.fileFavoriteLists.keySet().removeIf(retiredKey);
  for(var aliases:library.favoriteNames.values())aliases.keySet().removeIf(retiredKey);
  for(var ordering:library.favoriteListOrders.values())ordering.removeIf(retiredKey);
  library.migrateMediaPages();
  return library;
 }
 private void migrateMediaPages(){
  for(String page:new String[]{"Billeder","Videoer"}){
   List<LocalMedia> sources=mediaSources.remove(page);
   if(sources!=null)for(LocalMedia file:sources){
    boolean cloud=PcloudDocument.is(file.uri);
    if(file.folder){
     if(!cloud)addLocal(file);
     else if(!pcloudFolders.isEmpty()&&LocalMediaPage.cloudAvailable(pcloud,file)
       &&pcloudFolders.stream().noneMatch(folder->folder.uri.equals(file.uri)))pcloudFolders.add(file);
    }else FavoriteLists.assignHome(this,FavoriteLists.of(file),FavoriteLists.sourceList(cloud));
   }
   Map<String,String> aliases=favoriteNames.remove(page);
   List<String> ordering=favoriteListOrders.remove(page);
   List<LocalMedia> fileFavorites=new ArrayList<>(localFavorites);
   fileFavorites.addAll(imageFavorites);
   for(LocalMedia file:fileFavorites){
    String key=FavoriteLists.of(file).key();
    String destination=FavoriteLists.sourceList(DriveDocuments.isCloud(file.uri));
    Set<String> memberships=fileFavoriteLists.get(key);
    boolean moved=memberships!=null&&memberships.remove(page);
    if(moved)memberships.add(destination);
    if(page.equals(favoriteAssignments.get(key))){
     favoriteAssignments.put(key,destination);
     moved=true;
    }
    if(!moved)continue;
    if(aliases!=null&&aliases.containsKey(key))
     favoriteNames.computeIfAbsent(destination,ignored->new LinkedHashMap<>()).putIfAbsent(key,aliases.get(key));
   }
   if(ordering!=null)for(String key:ordering){
    String destination=favoriteAssignments.get(key);
    if(key.startsWith("file:"))destination=FavoriteLists.sourceList(DriveDocuments.isCloud(key.substring(5)));
    if(destination==null)continue;
    List<String> order=favoriteListOrders.computeIfAbsent(destination,ignored->new ArrayList<>());
    if(!order.contains(key))order.add(key);
   }
  }
 }

}
