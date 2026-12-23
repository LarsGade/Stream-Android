package dk.stream.android;

import android.appwidget.AppWidgetManager;
import android.content.*;
import android.os.Bundle;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.util.List;

@androidx.media3.common.util.UnstableApi
public final class PagePairWidgetConfigureActivity extends AppCompatActivity {
 private Spinner top,bottom;
 private CheckBox background;
 private List<String> pages;

 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  setResult(RESULT_CANCELED);
  int id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
  var manager=AppWidgetManager.getInstance(this);
  var info=manager.getAppWidgetInfo(id);
  if(info==null||!new ComponentName(this,PagePairWidgetProvider.class).equals(info.provider)){finish();return;}
  try{pages=PageShortcut.choices(new LibraryStore(this).load());}
  catch(Exception unavailable){UiText.toast(this,R.string.storage_failed,Toast.LENGTH_LONG).show();finish();return;}
  if(pages.isEmpty()){finish();return;}
  LinearLayout content=new LinearLayout(this);
  content.setOrientation(LinearLayout.VERTICAL);
  int pad=Math.round(20*getResources().getDisplayMetrics().density);
  content.setPadding(pad,pad,pad,0);
  top=picker(content,R.string.page_pair_widget_top,choice(id,PagePairWidgetProvider.TOP,state,"Musik"));
  String other=pages.get(0);
  if(other.equals(selected(top))&&pages.size()>1)other=pages.get(1);
  String fallback=pages.contains("Podcast")&&!"Podcast".equals(selected(top))?"Podcast":other;
  bottom=picker(content,R.string.page_pair_widget_bottom,choice(id,PagePairWidgetProvider.BOTTOM,state,fallback));
  background=WidgetBackground.option(this,id,state,true);
  content.addView(background);
  ScrollView scroll=new ScrollView(this);
  scroll.addView(content);
  new AlertDialog.Builder(this).setTitle(R.string.page_pair_widget).setView(scroll)
   .setNegativeButton(android.R.string.cancel,(d,w)->finish()).setOnCancelListener(d->finish())
   .setPositiveButton(R.string.save,(d,w)->{
    if(PagePairWidgetProvider.save(this,id,selected(top),selected(bottom))){
     WidgetBackground.save(this,id,background.isChecked());
     manager.updateAppWidget(id,PagePairWidgetProvider.views(this,id));
     setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));
    }else UiText.toast(this,R.string.storage_failed,Toast.LENGTH_LONG).show();
    finish();
   }).show();
 }
 private String choice(int id,String slot,Bundle state,String fallback){
  String saved=state==null?PagePairWidgetProvider.page(this,id,slot):state.getString(slot);
  return pages.contains(saved)?saved:fallback;
 }
 private Spinner picker(LinearLayout parent,int label,String value){
  TextView title=new TextView(this);
  title.setText(label);
  parent.addView(title);
  Spinner spinner=new Spinner(this);
  spinner.setContentDescription(getString(label));
  spinner.setMinimumHeight(Math.round(48*getResources().getDisplayMetrics().density));
  var adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,UiText.labels(pages.toArray(new String[0])));
  adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
  spinner.setAdapter(adapter);
  spinner.setSelection(Math.max(0,pages.indexOf(value)));
  parent.addView(spinner);
  return spinner;
 }
 private String selected(Spinner spinner){return pages.get(spinner.getSelectedItemPosition());}
 @Override protected void onSaveInstanceState(Bundle state){
  super.onSaveInstanceState(state);
  if(background==null)return;
  state.putString(PagePairWidgetProvider.TOP,selected(top));
  state.putString(PagePairWidgetProvider.BOTTOM,selected(bottom));
  state.putBoolean("background",background.isChecked());
 }
}
