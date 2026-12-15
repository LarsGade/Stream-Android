package dk.stream.android;

import java.util.*;

/** Unified groups and lists that retain each row's owning source. */
public final class CombinedCatalog {
 public final Catalog catalog=new Catalog();
 private final List<Library.Source> sources=new ArrayList<>();
 private final List<Catalog> catalogs=new ArrayList<>();
 private final Map<String,Library.Entry> television=new HashMap<>();

 public CombinedCatalog(List<Library.Source> ordered,Map<String,Catalog> loaded){
  for(Library.Source source:ordered){
   Catalog data=loaded.get(source.id);
   if(data==null)continue;
   sources.add(source);
   catalogs.add(data);
   for(Playlist.Kind kind:Playlist.Kind.values())if(source.includes(kind))
    for(String group:data.groups(kind))catalog.addGroup(kind,group);
   for(Playlist.Channel channel:data.items)if(source.includes(channel.kind)){
    catalog.add(channel);
    if(channel.kind==Playlist.Kind.TV)television.putIfAbsent(channel.url,new Library.Entry(source.id,channel));
   }
  }
 }
 Library.Entry television(String url){return television.get(url);}
 public List<Library.Entry> filter(Playlist.Kind kind,String group,String query){
  List<Library.Entry> result=new ArrayList<>();
  for(int i=0;i<sources.size();i++)if(sources.get(i).includes(kind))
   for(Playlist.Channel channel:catalogs.get(i).filter(kind,group,query))result.add(new Library.Entry(sources.get(i).id,channel));
  return result;
 }
 List<Library.Entry> search(Playlist.Kind kind,String query,int limit){return search(kind,null,query,limit);}
 List<Library.Entry> search(Playlist.Kind kind,String group,String query,int limit){
  List<Library.Entry> result=new ArrayList<>();
  for(int i=0;i<sources.size();i++)if(sources.get(i).includes(kind))for(Playlist.Channel channel:catalogs.get(i).items){
   if(channel.kind!=kind||(group!=null&&!group.equals(channel.group))||!SearchQuery.matches(channel.name,query))continue;
   result.add(new Library.Entry(sources.get(i).id,channel));
   if(result.size()==limit)return result;
  }
  return result;
 }
 public static boolean sameConnection(Library.Source a,Library.Source b){
  return a!=null&&b!=null&&a.xtream==b.xtream&&a.server.equals(b.server)&&a.username.equals(b.username)&&a.password.equals(b.password);
 }
}
