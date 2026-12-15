package dk.stream.android;

import android.app.Activity;
import android.app.AlertDialog;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Predicate;
import okhttp3.HttpUrl;

final class PcloudFolderPicker {
 private final Activity activity;
 private final Executor worker;
 private final PcloudAccount account;
 private final String mediaPage;
 private final boolean folders;
 private final Predicate<List<LocalMedia>> save;
 private final Map<HttpUrl,LocalMedia> selected=new LinkedHashMap<>();
 private final HttpUrl root;
 private final List<WebDavClient.Entry> path=new ArrayList<>();
 private final List<WebDavClient.Entry> children=new ArrayList<>();
 private FolderSourceView view;
 private AlertDialog dialog;
 private WebDavClient active;
 private int status;

 PcloudFolderPicker(Activity activity,Executor worker,PcloudAccount account,List<LocalMedia> entries,
                    String mediaPage,boolean folders,Predicate<List<LocalMedia>> save){
  this.activity=activity;
  this.worker=worker;
  this.account=account;
  this.mediaPage=mediaPage;
  this.folders=folders;
  this.save=save;
  root=HttpUrl.get(account.server);
  for(LocalMedia entry:entries)selected.put(PcloudDocument.url(account,entry.uri),entry);
 }

 void show(){
  view=new FolderSourceView(activity);
  dialog=new AlertDialog.Builder(activity).setTitle(folders?R.string.add_source_folder:R.string.add_source_files).setView(view)
   .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.save,null).create();
  dialog.setOnDismissListener(ignored->{if(active!=null){active.cancel();active=null;}});
  dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
   if(save.test(new ArrayList<>(selected.values())))dialog.dismiss();
  }));
  dialog.show();
  load();
 }

 private void load(){
  if(active!=null)active.cancel();
  WebDavClient client=new WebDavClient(account);
  active=client;
  HttpUrl folder=path.isEmpty()?root:path.get(path.size()-1).url;
  children.clear();
  status=R.string.loading_cloud_folders;
  render();
  view.scrollTo(0,0);
  worker.execute(()->{
   List<WebDavClient.Entry> result=null;
   try{result=client.list(folder);}catch(Exception unavailable){}
   List<WebDavClient.Entry> loaded=result;
   activity.runOnUiThread(()->{
    if(active!=client||activity.isDestroyed()||!dialog.isShowing())return;
    active=null;
    if(loaded==null)status=R.string.cloud_folder_load_failed;
    else{
     status=0;
     for(WebDavClient.Entry entry:loaded){
      LocalMedia media=entry.media(account);
      if(entry.folder||!folders&&media.supported()&&LocalMediaPage.includes(mediaPage,media))children.add(entry);
     }
    }
    render();
   });
  });
 }

 private void render(){
  view.content.removeAllViews();
  HttpUrl current=path.isEmpty()?root:path.get(path.size()-1).url;
  if(!path.isEmpty()){
   android.widget.TextView breadcrumb=view.section("");
   BrowsePath.fit(breadcrumb,15);
   List<HttpUrl> trail=BrowsePath.cloudFolders(current);
   BrowsePath.show(breadcrumb,BrowsePath.cloudNames(trail),index->{
    path.subList(index+1,path.size()).clear();
    load();
   });
  }
  if(!path.isEmpty())view.button(view.content,R.string.folder_up,()->{path.remove(path.size()-1);load();});
  if(status!=0)view.label(view.content,activity.getString(status));
  for(WebDavClient.Entry entry:children){
   android.widget.LinearLayout row=view.actions();
   if(entry.folder&&!folders){
    view.button(row,entry.name,()->{path.add(entry);load();});
    continue;
   }
   view.checkbox(row,entry.name,selected.containsKey(entry.url),(box,checked)->{
    if(checked)selected.put(entry.url,entry.media(account));
    else selected.remove(entry.url);
    showSelection();
   });
   if(entry.folder)view.button(row,R.string.open_source_folder,()->{path.add(entry);load();});
  }
  selection=new android.widget.LinearLayout(activity);
  selection.setOrientation(android.widget.LinearLayout.VERTICAL);
  view.content.addView(selection);
  showSelection();
 }

 private android.widget.LinearLayout selection;
 private void showSelection(){
  selection.removeAllViews();
  if(selected.isEmpty()){
   if(mediaPage.isEmpty())view.label(selection,activity.getString(R.string.pcloud_entire_drive));
   return;
  }
  view.label(selection,activity.getString(R.string.selected_media_sources));
  for(Map.Entry<HttpUrl,LocalMedia> entry:selected.entrySet()){
   android.widget.CheckBox selectedSource=view.checkbox(selection,entry.getKey().uri().getPath(),true,(box,checked)->{
    if(!checked){
     selected.remove(entry.getKey());
     render();
    }
   });
   BrowsePath.fit(selectedSource,16);
  }
 }
}
