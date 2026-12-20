package dk.stream.android;

final class CarStartup {
 static boolean ready(boolean projected,boolean detached,boolean phoneOutput){
  return projected&&!detached&&!phoneOutput;
 }
 static boolean shouldResume(boolean projected,boolean hasController,boolean detached,boolean alreadyPlaying){
  return projected&&hasController&&!detached&&!alreadyPlaying;
 }
 static boolean reuseQueue(String currentKey,String lastKey){
  return currentKey!=null&&currentKey.equals(lastKey);
 }
 private CarStartup(){}
}
