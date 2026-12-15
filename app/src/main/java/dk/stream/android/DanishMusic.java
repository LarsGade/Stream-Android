package dk.stream.android;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.json.JSONObject;

final class DanishMusic {
 // The search source often omits artist country. Exact names supplement that metadata.
 private static final Set<String> KNOWN = new HashSet<>();
 static {
  for(String artist : Arrays.asList(
   "Aqua", "Christopher", "MØ", "Lukas Graham", "Volbeat", "Medina", "Rasmus Seebach",
   "Kim Larsen", "Gasolin'", "TV-2", "Danser med Drenge", "Dodo & The Dodos",
   "Thomas Helmig", "Anne Linnet", "Søs Fenger", "Gnags", "Shu-bi-dua",
   "Rocazino", "Sanne Salomonsen", "Lis Sørensen", "Lars H.U.G.", "Poul Krebs",
   "Nephew", "Carpark North", "Mew", "Kashmir", "D-A-D", "The Raveonettes",
   "The Minds of 99", "Tina Dickow", "Tina Dico", "Agnes Obel", "Oh Land",
   "Mads Langer", "Burhan G", "Nik & Jay", "L.O.C.", "Ulige Numre", "Peter Sommer",
   "Marie Key", "Rasmus Walter", "Balstyrko", "Ukendt Kunstner", "Suspekt",
   "Tobias Rahim", "Andreas Odbjerg", "Gilli", "Kesi", "Artigeardit", "D1MA",
   "Saveus", "JJ Paulo", "Hjalmer", "Guldimund", "APHACA", "Bette", "Soleima",
   "Malk de Koijn", "Outlandish", "Michael Learns to Rock", "Junior Senior",
   "Safri Duo", "Infernal", "Ida Corr", "Whigfield", "King Diamond", "Mercyful Fate",
   "Magtens Korridorer", "Pil", "Drew Sycamore", "Benjamin Hav", "Blæst", "Mumle")) {
   KNOWN.add(normalize(artist));
  }
 }

 static boolean artist(JSONObject metadata, String name) {
  for(String field : Arrays.asList("country", "countryCode", "country_code", "area")) {
   JSONObject area=metadata.optJSONObject(field);
   String value=area==null?metadata.optString(field,""):area.optString("name","");
   if(value.isEmpty())continue;
   String country=normalize(value);
   return country.equals("dk")||country.equals("dnk")||country.equals("denmark")||country.equals("danmark");
  }
  return known(name);
 }

 static boolean known(String name) { return KNOWN.contains(normalize(name)); }

 private static String normalize(String value) {
  return Normalizer.normalize(value,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
   .replaceAll("[^\\p{L}\\p{N}]", "");
 }

 private DanishMusic() {}
}
