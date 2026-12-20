package dk.stream.android;

final class CarStartup {
 static boolean ready(boolean projected,boolean detached,boolean phoneOutput){
  return projected&&!detached&&!phoneOutput;
 }
 private CarStartup(){}
}
