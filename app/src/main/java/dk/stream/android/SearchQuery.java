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
  return java.util.Comparator.<OpenSpotSaavnApi.Entity>comparingInt(artist->artistRank(artist.name,query))
   .thenComparing(artist->!artist.danishArtist);
 }

 static int artistRank(String name,String query){
  String term=normalizeName(term(query));
  String candidate=normalizeName(name);
  if(term.equals(candidate))return 0;
  String search=term.replace(".","");
  String compact=candidate.replace(".","");
  if(search.isEmpty())return 5;
  if(compact.equals(search))return 1;
  return 1+nameRank(compact,search);
 }

 static boolean artistMatches(String name,String query){
  return artistRank(name,query)<(exact(query)||initials(term(query))?2:5);
 }

 static boolean exactArtist(String name,String query){
  return artistRank(name,query)<2;
 }

 static boolean fileArtistMatches(String filename,String query){
  int separator=filename.indexOf(" - ");
  return separator>0&&exactArtist(filename.substring(0,separator),query);
 }

 private static boolean initials(String query){
  return normalizeName(query).matches("(?:\\p{L}\\.)+\\p{L}\\.?");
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
