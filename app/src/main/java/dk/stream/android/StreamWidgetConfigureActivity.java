package dk.stream.android;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@androidx.media3.common.util.UnstableApi
public final class StreamWidgetConfigureActivity extends AppCompatActivity {
 private android.widget.CheckBox background;
 private int widget;
 private Library library;
 private StreamWidgetLayout layout;
 private LinearLayout grid;
 private android.widget.CheckBox border;

 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  setResult(RESULT_CANCELED);
  widget=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
  if(!StreamWidgetProvider.owns(this,widget)){finish();return;}
  try{
   library=new LibraryStore(this).load();
   layout=state==null?StreamWidgetProvider.read(this,widget):StreamWidgetLayout.read(state.getString("layout","[]"));
  }catch(Exception unavailable){
   UiText.toast(this,R.string.storage_failed,android.widget.Toast.LENGTH_LONG).show();finish();return;
  }
  ScrollView scroll=new ScrollView(this);
  androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll,(view,insets)->{
   androidx.core.graphics.Insets safe=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()
    |androidx.core.view.WindowInsetsCompat.Type.displayCutout());
   view.setPadding(safe.left,safe.top,safe.right,safe.bottom);
   return insets;
  });
  LinearLayout content=new LinearLayout(this);
  content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(dp(16),dp(16),dp(16),dp(16));
  scroll.addView(content);
  setContentView(scroll);
  TextView title=new TextView(this);
  title.setText(R.string.stream_widget);
  title.setTextSize(24);
  title.setTypeface(null,android.graphics.Typeface.BOLD);
  content.addView(title);
  TextView help=new TextView(this);
  help.setText(R.string.stream_widget_edit_hint);
  help.setPadding(0,dp(8),0,dp(12));
  content.addView(help);
  grid=new LinearLayout(this);
  grid.setOrientation(LinearLayout.VERTICAL);
  content.addView(grid,new LinearLayout.LayoutParams(-1,-2));
  border=new android.widget.CheckBox(this);
  border.setText(R.string.stream_widget_border);
  border.setChecked(state==null?StreamWidgetProvider.showBorder(this,widget):state.getBoolean("border",true));
  background=WidgetBackground.option(this,widget,state,true);
  content.addView(background);
  content.addView(border);
  Button save=new Button(this);
  save.setText(R.string.save);
  save.setOnClickListener(view->save());
  content.addView(save,new LinearLayout.LayoutParams(-1,-2));
  render();
  int cell=getIntent().getIntExtra(StreamWidgetProvider.CELL,-1);
  if(state==null&&cell==StreamWidgetLayout.RADIO)chooseRadio();
  else if(state==null&&cell<StreamWidgetLayout.RADIO&&layout.fits(cell,StreamWidgetLayout.Kind.STATION))chooseType(cell);
 }

 private void render(){
  grid.removeAllViews();
  LinearLayout row=new LinearLayout(this);
  grid.addView(row,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(88)));
  for(int x=0;x<StreamWidgetLayout.RADIO;){
   int cell=x;
   StreamWidgetLayout.Tile tile=layout.at(cell);
   int span=tile==null?1:tile.kind.width;
   Button button=new Button(this);
   button.setAllCaps(false);
   button.setTextSize(13);
   button.setPadding(dp(2),0,dp(2),0);
   button.setGravity(Gravity.CENTER);
   button.setText(tile==null?"+":summary(tile));
   if(tile==null)button.setContentDescription(getString(R.string.stream_widget_add));
   button.setOnClickListener(view->chooseType(cell));
   row.addView(button,new LinearLayout.LayoutParams(0,-1,span));
   x+=span;
  }
  Button radio=new Button(this);
  radio.setAllCaps(false);
  List<String> names=new ArrayList<>();
  for(RadioStation station:selectedStations())names.add(station.displayName());
  radio.setText(getString(R.string.radio_widget_queue_choose)+(names.isEmpty()?"":"\n"+android.text.TextUtils.join(", ",names)));
  radio.setOnClickListener(view->chooseRadio());
  grid.addView(radio,new LinearLayout.LayoutParams(-1,-2));
 }

 private List<RadioStation> selectedStations(){
  var queue=layout.at(StreamWidgetLayout.RADIO);
  return queue==null?Collections.emptyList():RadioWidgetQueue.available(library.radioFavorites,queue.stations);
 }

 private void chooseRadio(){
  chooseContent(StreamWidgetLayout.RADIO,StreamWidgetLayout.Kind.QUEUE);
 }

 private String summary(StreamWidgetLayout.Tile tile){
  if(tile.kind==StreamWidgetLayout.Kind.PAGE)return UiText.text(tile.page);
  RadioStation station=library.findRadio(tile.stations.get(0));
  return tile.kind==StreamWidgetLayout.Kind.QUEUE||station==null?getString(tile.kind.label):station.displayName();
 }

 private void chooseType(int cell){
  List<StreamWidgetLayout.Kind> kinds=new ArrayList<>();
  List<CharSequence> labels=new ArrayList<>();
  for(StreamWidgetLayout.Kind kind:StreamWidgetLayout.Kind.values())if(layout.fits(cell,kind)){
   kinds.add(kind);labels.add(getString(kind.label));
  }
  if(layout.at(cell)!=null)labels.add(getString(R.string.stream_widget_remove));
  new AlertDialog.Builder(this).setTitle(R.string.stream_widget_add)
   .setItems(labels.toArray(new CharSequence[0]),(dialog,index)->{
    if(index==kinds.size()){layout.remove(cell);render();}
    else chooseContent(cell,kinds.get(index));
   }).setNegativeButton(android.R.string.cancel,null).show();
 }

 private void chooseContent(int cell,StreamWidgetLayout.Kind kind){
  if(kind==StreamWidgetLayout.Kind.PAGE){
   List<String> pages=PageShortcut.choices(library);
   if(pages.isEmpty()){showEmpty(R.string.stream_widget_no_pages);return;}
   new AlertDialog.Builder(this).setTitle(R.string.page_widget_choose)
    .setItems(UiText.labels(pages.toArray(new String[0])),(dialog,index)->{
     layout.put(cell,new StreamWidgetLayout.Tile(kind,pages.get(index),Collections.emptyList()));render();
    }).setNegativeButton(android.R.string.cancel,null).show();
   return;
  }
  List<RadioStation> stations=RadioFavoriteNavigation.stations(library);
  if(stations.isEmpty()){showEmpty(R.string.radio_favorites_empty);return;}
  CharSequence[] names=new CharSequence[stations.size()];
  for(int i=0;i<names.length;i++)names[i]=stations.get(i).displayName();
  if(kind!=StreamWidgetLayout.Kind.QUEUE){
   new AlertDialog.Builder(this).setTitle(R.string.radio_widget_choose).setItems(names,(dialog,index)->
    setStations(cell,kind,Collections.singletonList(stations.get(index).id)))
    .setNegativeButton(android.R.string.cancel,null).show();
   return;
  }
  boolean[] checked=new boolean[stations.size()];
  StreamWidgetLayout.Tile previous=layout.at(cell);
  for(int i=0;i<stations.size();i++)checked[i]=previous!=null&&previous.stations.contains(stations.get(i).id);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.radio_widget_queue_choose)
   .setMultiChoiceItems(names,checked,(choice,index,on)->checked[index]=on)
   .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.save,null).create();
  dialog.setOnShowListener(view->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
   List<String> selected=new ArrayList<>();
   for(int i=0;i<checked.length;i++)if(checked[i])selected.add(stations.get(i).id);
   if(selected.isEmpty()){UiText.toast(this,R.string.stream_widget_select_station,android.widget.Toast.LENGTH_SHORT).show();return;}
   setStations(cell,kind,selected);
   dialog.dismiss();
  }));
  dialog.show();
 }

 private void setStations(int cell,StreamWidgetLayout.Kind kind,List<String> stations){
  layout.put(cell,new StreamWidgetLayout.Tile(kind,"",stations));render();
 }

 private void showEmpty(int message){
  new AlertDialog.Builder(this).setMessage(message).setPositiveButton(android.R.string.ok,null).show();
 }

 private void save(){
  try{
   if(selectedStations().isEmpty()){chooseRadio();return;}
   if(!StreamWidgetProvider.owns(this,widget)||!StreamWidgetProvider.save(this,widget,layout,border.isChecked()))return;
   WidgetBackground.save(this,widget,background.isChecked());
    StreamWidgetProvider.update(this,AppWidgetManager.getInstance(this),widget);
   setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widget));
   finish();
  }catch(Exception failure){UiText.toast(this,R.string.storage_failed,android.widget.Toast.LENGTH_LONG).show();}
 }

 @Override protected void onSaveInstanceState(Bundle state){
  if(background!=null)state.putBoolean("background",background.isChecked());

  super.onSaveInstanceState(state);
  if(border!=null)state.putBoolean("border",border.isChecked());
  if(layout!=null)try{state.putString("layout",layout.json());}catch(org.json.JSONException ignored){}
 }
 private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
