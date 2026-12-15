package dk.stream.android;
import android.content.Context;
import androidx.appcompat.app.AlertDialog;
final class FavoritePicker {
 interface Save {boolean apply(Runnable change);}
 static void show(Context context,Library library,Save save,FavoriteLists.Item item,Runnable changed){if(item.stream!=null&&item.stream.channel.kind==Playlist.Kind.TV){int[] selected={TvFavorites.mask(library,item.stream)};if(!library.isFavorite(item.stream))selected[0]=1;boolean[] checked=new boolean[4];for(int i=0;i<4;i++)checked[i]=(selected[0]&(1<<i))!=0;new AlertDialog.Builder(context).setTitle(UiText.text("Vælg TV-favoritlister")).setMultiChoiceItems(UiText.labels(new String[]{FavoriteLists.displayName("TV"),"TV Backupliste 1","TV Backupliste 2","TV Backupliste 3"}),checked,(dialog,index,on)->{if(on)selected[0]|=1<<index;else selected[0]&=~(1<<index);}).setPositiveButton(UiText.text("Gem"),(dialog,which)->{if(save.apply(()->TvFavorites.set(library,item.stream,selected[0])))changed.run();}).setNegativeButton(UiText.text("Annuller"),null).show();return;}java.util.List<String> available=new java.util.ArrayList<>();for(String name:library.favoriteHomeOrder)if(FavoriteLists.homeAllowed(item,name))available.add(name);String[] names=available.toArray(new String[0]);String[] labels=new String[names.length];for(int i=0;i<names.length;i++)labels[i]=FavoriteLists.displayName(names[i]);new AlertDialog.Builder(context).setTitle(UiText.text("Vælg favoritliste")).setItems(UiText.labels(labels),(dialog,position)->{if(save.apply(()->FavoriteLists.assignHome(library,item,names[position])))changed.run();}).setNegativeButton(UiText.text("Annuller"),null).show();}
 static void podcast(Context menuContext,android.widget.PopupMenu menu,Library library,Save save,FavoriteLists.Item item,Runnable changed){if(!FavoriteLists.homeAllowed(item,"Podcast")||FavoriteLists.isInList(library,item,"Podcast"))return;menu.getMenu().add(0,0,MediaMenuOrder.OTHER_FAVORITE,actionLabel(menuContext,false,FavoriteLists.displayName("Podcast"))).setOnMenuItemClickListener(choice->{if(save.apply(()->FavoriteLists.assignHome(library,item,"Podcast")))changed.run();return true;});}
 static String actionLabel(Context context,boolean saved,String listName){
  return context.getString(saved?R.string.remove_from_named_list:R.string.add_to_named_list,UiText.text(listName));
 }
 static void addReorderActions(android.widget.PopupMenu menu,java.util.List<FavoriteLists.Item> items,
  FavoriteLists.Item item,java.util.function.IntConsumer move){
  int position=-1;
  for(int i=0;i<items.size();i++)if(items.get(i).key().equals(item.key())){position=i;break;}
  menu.getMenu().add(0,0,MediaMenuOrder.MOVE_UP,UiText.text("Flyt op")).setEnabled(position>0)
   .setOnMenuItemClickListener(choice->{move.accept(-1);return true;});
  menu.getMenu().add(0,0,MediaMenuOrder.MOVE_DOWN,UiText.text("Flyt ned")).setEnabled(position>=0&&position<items.size()-1)
   .setOnMenuItemClickListener(choice->{move.accept(1);return true;});
 }
 static void addRename(android.widget.PopupMenu menu,Context context,String current,java.util.function.Consumer<String> change){
  menu.getMenu().add(0,0,MediaMenuOrder.RENAME,UiText.text("Omdøb")).setOnMenuItemClickListener(choice->{
   android.widget.EditText name=new android.widget.EditText(context);
   name.setSingleLine(true);
   name.setText(current);
   AlertDialog dialog=new AlertDialog.Builder(context).setTitle(UiText.text("Omdøb")).setView(name)
    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.save,null).create();
   dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
    String value=name.getText().toString().trim();
    if(value.isEmpty())return;
    change.accept(value);
    dialog.dismiss();
   }));
   dialog.show();
   return true;
  });
 }
 static void addRename(android.widget.PopupMenu menu,Context context,Library library,String list,
  FavoriteLists.Item item,Save save,Runnable changed){
  addRename(menu,context,FavoriteLists.name(library,list,item,item.name()),value->{
   if(save.apply(()->FavoriteLists.rename(library,list,item,value)))changed.run();
  });
 }
 private FavoritePicker(){}
}
