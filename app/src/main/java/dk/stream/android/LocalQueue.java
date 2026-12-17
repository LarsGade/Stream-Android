package dk.stream.android;

import java.util.*;

/** Snapshot of the displayed files; folder rows are never playback items. */
public final class LocalQueue {
 public final List<LocalMedia> entries;
 public final int start;
 public LocalQueue(List<LocalMedia> displayed,LocalMedia selected) {
  List<LocalMedia> files=new ArrayList<>();Set<String> seen=new HashSet<>();int index=-1;
  for(LocalMedia entry:displayed) if(!entry.folder && entry.supported() && entry.image()==selected.image() && seen.add(entry.uri)) {
   if(entry.uri.equals(selected.uri)) index=files.size();files.add(entry.withHistoryDisabled(selected.historyDisabled));
  }
  if(index<0) {files.clear();files.add(selected);index=0;}
  if(selected.folder || !selected.supported()) throw new IllegalArgumentException("Media file required");
  entries=Collections.unmodifiableList(files);start=index;
 }
 boolean matchesOrder(LocalQueue other) {
  if(other==null||entries.size()!=other.entries.size())return false;
  for(int index=0;index<entries.size();index++){
   LocalMedia file=entries.get(index),previous=other.entries.get(index);
   if(file.historyDisabled!=previous.historyDisabled||!file.uri.equals(previous.uri)||!file.podcastCoverKey.equals(previous.podcastCoverKey))return false;
  }
  return true;
 }

 boolean selectedFromCloud() {
  return PcloudDocument.is(entries.get(start).uri);
 }

 boolean usesSingleFileCast(){
  return selectedFromCloud()||entries.stream().anyMatch(file->!file.audio()&&!file.image()||PcloudDocument.is(file.uri));
 }

 LocalQueue forCastReceiver() {
  LocalMedia selected=entries.get(start);
  return usesSingleFileCast()?new LocalQueue(Collections.singletonList(selected),selected):this;
 }
}
