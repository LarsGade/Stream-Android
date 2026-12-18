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

 static boolean partial(String trimmed){
  return !trimmed.isEmpty()&&!ready(trimmed);
 }
}
