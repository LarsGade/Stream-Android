package dk.stream.android;

import android.app.Activity;
import android.text.InputType;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;

/** Music connection settings live in the app's Settings menu. */
final class MusicSourceSettings {
 interface Save {boolean save(String address,String proxy);}
 static void show(Activity activity,Library library,Save save){
  FolderSourceView content=new FolderSourceView(activity);
  int urlType=InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI;
  EditText address=content.field(UiText.text("API-adresse"),urlType);
  EditText proxy=content.field(UiText.text("Søgeserver"),urlType);
  address.setText(library.openSpotApiUrl);
  proxy.setText(library.openSpotProxyUrl);
  AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(R.string.music_source_label).setView(content).setNegativeButton(UiText.text("Annuller"),null).setNeutralButton(UiText.text("Standard"),(picker,which)->save.save(OpenSpotSaavnApi.DEFAULT,OpenSpotSaavnApi.PROXY)).setPositiveButton(UiText.text("Gem"),null).create();
  dialog.setOnShowListener(shown->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view->{try{String base=OpenSpotSaavnApi.endpoint(address.getText().toString()).toString();String relay=OpenSpotSaavnApi.endpoint(proxy.getText().toString()).toString();if(save.save(base,relay))dialog.dismiss();}catch(IllegalArgumentException invalid){UiText.toast(activity,invalid.getMessage(),Toast.LENGTH_LONG).show();}}));dialog.show();
 }
 private MusicSourceSettings(){}
}
