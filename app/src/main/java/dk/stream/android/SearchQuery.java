package dk.stream.android;

final class SearchQuery {
 private SearchQuery(){}

 static boolean ready(CharSequence input){
  String raw=input.toString().trim();
  if(!raw.isEmpty()&&raw.charAt(0)=='"'&&!exact(raw))return false;
  String text=term(raw);
  return text.codePointCount(0,text.length())>=2;
 }

 static boolean exact(String query){
  return query.length()>=2&&query.charAt(0)=='"'&&query.charAt(query.length()-1)=='"';
 }

 static String term(String query){
  return exact(query)?query.substring(1,query.length()-1).trim():query;
 }

 static boolean matches(String title,String query){
  return matches(title,title,query);
 }

 static boolean matches(String title,String searchable,String query){
  return exact(query)?title.equalsIgnoreCase(term(query))
   :searchable.toLowerCase(java.util.Locale.ROOT).contains(query.toLowerCase(java.util.Locale.ROOT));
 }

 static java.util.Comparator<OpenSpotSaavnApi.Entity> artistOrder(String query){
  String search=normalizeName(term(query));
  return java.util.Comparator.<OpenSpotSaavnApi.Entity>comparingInt(artist->nameRank(normalizeName(artist.name),search))
   .thenComparing(artist->!artist.danishArtist);
 }

 static String normalizeName(String name){
  String normalized=java.text.Normalizer.normalize(name,java.text.Normalizer.Form.NFC)
   .toLowerCase(java.util.Locale.ROOT);
  StringBuilder result=new StringBuilder(normalized.length());
  boolean space=false;
  for(int index=0;index<normalized.length();){
   int codePoint=normalized.codePointAt(index);
   index+=Character.charCount(codePoint);
   if(Character.isWhitespace(codePoint)||Character.isSpaceChar(codePoint)||codePoint==0x85){
    space=result.length()>0;
   }else{
    if(space)result.append(' ');
    result.appendCodePoint(codePoint);
    space=false;
   }
  }
  return result.toString();
 }

 private static int nameRank(String name,String search){
  if(name.equals(search))return 0;
  if(search.isEmpty())return 4;
  for(int index=name.indexOf(search);index>=0;index=name.indexOf(search,index+1)){
   int end=index+search.length();
   if((index==0||!Character.isLetterOrDigit(name.codePointBefore(index)))
     &&(end==name.length()||!Character.isLetterOrDigit(name.codePointAt(end))))return index==0?1:2;
  }
  return name.contains(search)?3:4;
 }

 static boolean partial(String trimmed){
  return !trimmed.isEmpty()&&!ready(trimmed);
 }
}
