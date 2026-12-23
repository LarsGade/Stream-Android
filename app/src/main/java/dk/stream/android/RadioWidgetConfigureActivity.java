package dk.stream.android;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.*;

@androidx.media3.common.util.UnstableApi
public final class RadioWidgetConfigureActivity extends AppCompatActivity {
 private android.widget.CheckBox background;
 private int selected;
 @Override protected void onSaveInstanceState(Bundle state){
  if(background!=null)state.putBoolean("background",background.isChecked());

  state.putInt("index",selected);
  super.onSaveInstanceState(state);
 }
 @Override public void onCreate(Bundle state) {
  super.onCreate(state);setResult(RESULT_CANCELED);
  int widgetId=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
  if(widgetId==AppWidgetManager.INVALID_APPWIDGET_ID) {finish();return;}
  try {
   Library library=new LibraryStore(this).load();
   if(library.radioFavorites.isEmpty()) {new AlertDialog.Builder(this).setTitle(R.string.radio_widget).setMessage(R.string.radio_favorites_empty).setPositiveButton(android.R.string.ok,(d,w)->finish()).setOnCancelListener(d->finish()).show();return;}
   String[] names=new String[library.radioFavorites.size()];for(int i=0;i<names.length;i++) names[i]=library.radioFavorites.get(i).displayName();
   String current=RadioWidgetProvider.favoriteId(this,widgetId);
   for(int i=0;i<names.length;i++)if(current.equals(library.radioFavorites.get(i).id))selected=i;
   if(state!=null)selected=Math.min(names.length-1,state.getInt("index",selected));
   background=WidgetBackground.option(this,widgetId,state,RadioWideWidgetProvider.owns(this,widgetId));
   new AlertDialog.Builder(this).setTitle(R.string.radio_widget_choose).setView(background).setSingleChoiceItems(UiText.labels(names),selected,(d,index)->selected=index)
    .setPositiveButton(R.string.save,(d,button)->{
    int which=selected;
    RadioWidgetProvider.bind(this,widgetId,library.radioFavorites.get(which).id);WidgetBackground.save(this,widgetId,background.isChecked());
    if(RadioWideWidgetProvider.owns(this,widgetId))RadioWideWidgetProvider.update(this,AppWidgetManager.getInstance(this),widgetId);else RadioWidgetProvider.update(this,AppWidgetManager.getInstance(this),widgetId);
    setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widgetId));finish();
   }).setNegativeButton(android.R.string.cancel,(d,w)->finish()).setOnCancelListener(d->finish()).show();
  } catch(Exception failure) {new AlertDialog.Builder(this).setMessage(R.string.storage_failed).setPositiveButton(android.R.string.ok,(d,w)->finish()).show();}
 }
}
