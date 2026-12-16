package studio.guoug.christina.home;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class ChristinaHome extends Activity {
 private final int BIND=79, CONFIGURE=80, SAVE_LAYOUT=83, LOAD_LAYOUT=84;
 private LinearLayout root, appsContainer, dock;
 private EditText search;
 private AppWidgetHost host;
 private AppWidgetManager widgets;
 private SharedPreferences p;
 private LauncherLayout layout;
 private List<LocalApps.Entry> installed=new ArrayList<>();
 private final Map<String,LocalApps.Entry> byId=new HashMap<>();
 private boolean drawer=true,showHidden=false;
 private int pendingId;
 @Override protected void onCreate(Bundle saved){
  super.onCreate(saved);
  p=HomeUi.prefs(this);layout=LauncherLayout.load(p);host=new AppWidgetHost(this,8290);widgets=AppWidgetManager.getInstance(this);
  if(saved!=null)pendingId=saved.getInt("pending");
  drawer=!Intent.ACTION_MAIN.equals(getIntent().getAction())||!getIntent().hasCategory(Intent.CATEGORY_HOME);
  ui();
 }
 @Override protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);setIntent(intent);drawer=false;if(search!=null)search.setText("");ui();
 }
 @Override protected void onStart(){super.onStart();try{host.startListening();}catch(RuntimeException ignored){} }
 @Override protected void onResume(){super.onResume();installed=LocalApps.list(this);byId.clear();for(LocalApps.Entry e:installed)byId.put(e.comp.flattenToString(),e);if(appsContainer!=null)populate();}
 @Override protected void onStop(){super.onStop();try{host.stopListening();}catch(RuntimeException ignored){}}
 @Override protected void onSaveInstanceState(Bundle out){out.putInt("pending",pendingId);super.onSaveInstanceState(out);}
 private void ui(){
  root=HomeUi.page(this,drawer?"应用抽屉":"Christina Home","试用时不会成为系统默认桌面。");
  HomeUi.button(root,drawer?"回到桌面布局":"打开应用抽屉",()->{drawer=!drawer;showHidden=false;ui();});
  HomeUi.button(root,"桌面选项",this::options);
  if(drawer){
   search=HomeUi.edit(root,"搜索应用","");
   search.setSingleLine(true);search.addTextChangedListener(new IconPanel.TextWatcherAdapter(this::populate));
  }else{
   search=null;
   LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
   TextView previous=nav("‹",()->go(-1)), next=nav("›",()->go(1));
   row.addView(previous,new LinearLayout.LayoutParams(HomeUi.dp(this,46),HomeUi.dp(this,48)));
   TextView here=HomeUi.title(this,layout.current().name+"   "+(layout.page+1)+"/"+layout.pages.size(),14);here.setGravity(Gravity.CENTER);
   here.setOnClickListener(v->pageChooser());row.addView(here,new LinearLayout.LayoutParams(0,HomeUi.dp(this,48),1));
   row.addView(next,new LinearLayout.LayoutParams(HomeUi.dp(this,46),HomeUi.dp(this,48)));root.addView(row);
  }
  dock=new LinearLayout(this);dock.setOrientation(LinearLayout.HORIZONTAL);dock.setGravity(Gravity.CENTER);
  root.addView(dock,new LinearLayout.LayoutParams(-1,HomeUi.dp(this,70)));
  if(!drawer)showWidget();
  appsContainer=HomeUi.col(this);root.addView(appsContainer);
  populate();
 }
 private TextView nav(String t,Runnable r){TextView b=HomeUi.title(this,t,26);b.setGravity(Gravity.CENTER);b.setOnClickListener(v->r.run());return b;}
 private void go(int offset){layout.page=(layout.page+offset+layout.pages.size())%layout.pages.size();persist();drawer=false;ui();}
 private void persist(){layout.save(p);}
 private void pageChooser(){
  String[] a=new String[layout.pages.size()];for(int i=0;i<a.length;i++)a[i]=layout.pages.get(i).name;
  new AlertDialog.Builder(this).setTitle("切换页面").setItems(a,(d,n)->{layout.page=n;persist();drawer=false;ui();}).show();
 }
 private boolean visible(String id){return byId.containsKey(id)&&(showHidden||!layout.hidden.contains(id));}
 private void populate(){
  if(appsContainer==null||dock==null)return;appsContainer.removeAllViews();dock.removeAllViews();
  int cols=layout.columns;List<View> views=new ArrayList<>();
  String q=search==null?"":search.getText().toString().toLowerCase(Locale.ROOT).trim();
  for(String id:layout.dock){
   LocalApps.Entry e=byId.get(id);if(e!=null&&!layout.hidden.contains(id))dock.addView(tile(e,true,()->drawerMenu(e)),new LinearLayout.LayoutParams(0,-1,1));
  }
  if(dock.getChildCount()==0)dock.addView(HomeUi.body(this,"长按应用图标加入 Dock。"));
  if(drawer)for(LocalApps.Entry e:installed){
   if(visible(e.comp.flattenToString())&&(q.isEmpty()||e.label.toLowerCase(Locale.ROOT).contains(q)))views.add(tile(e,false,()->drawerMenu(e)));
  }else{
   LauncherLayout.Page page=layout.current();
   for(LauncherLayout.Item i:page.entries){
    if(i.folder())views.add(folderTile(i));
    else if(visible(i.app))views.add(tile(byId.get(i.app),false,()->pageMenu(i)));
   }
  }
  if(views.isEmpty()){appsContainer.addView(HomeUi.body(this,drawer?"没有匹配应用":"在应用抽屉长按，将图标放进这一页。"));return;}
  for(int y=0;y<views.size();y+=cols){
   LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.TOP);appsContainer.addView(row,new LinearLayout.LayoutParams(-1,HomeUi.dp(this,90)));
   for(int x=0;x<cols;x++){int n=y+x;row.addView(n<views.size()?views.get(n):new View(this),new LinearLayout.LayoutParams(0,-1,1));}
  }
 }
 private View tile(LocalApps.Entry e,boolean small,Runnable hold){
  LinearLayout box=HomeUi.col(this);box.setGravity(Gravity.CENTER);
  int ico=HomeUi.dp(this,small?30:layout.iconSize);ImageView im=new ImageView(this);im.setScaleType(ImageView.ScaleType.FIT_CENTER);
  try{im.setImageDrawable(e.ri.loadIcon(getPackageManager()));}catch(Exception ignored){}
  box.addView(im,new LinearLayout.LayoutParams(ico,ico));
  TextView tx=caption(e.label,small);box.addView(tx);
  box.setContentDescription(e.label);box.setFocusable(true);
  box.setOnClickListener(v->HomeUi.launch(this,LocalApps.target(e.comp)));
  box.setOnLongClickListener(v->{hold.run();return true;});return box;
 }
 private TextView caption(String name,boolean small){
  TextView t=HomeUi.title(this,name,small?9:11);t.setMaxLines(2);t.setGravity(Gravity.CENTER);t.setEllipsize(android.text.TextUtils.TruncateAt.END);return t;
 }
 private View folderTile(LauncherLayout.Item item){
  LinearLayout box=HomeUi.col(this);box.setGravity(Gravity.CENTER);
  TextView badge=HomeUi.title(this,"▦",25);badge.setGravity(Gravity.CENTER);
  badge.setBackground(HomeUi.bg(0xff443a55,0xffa590bc,13,this));int size=HomeUi.dp(this,layout.iconSize);
  box.addView(badge,new LinearLayout.LayoutParams(size,size));box.addView(caption(item.title,false));
  box.setContentDescription("文件夹："+item.title);box.setFocusable(true);
  box.setOnClickListener(v->openFolder(item));box.setOnLongClickListener(v->{pageMenu(item);return true;});
  return box;
 }
 private void drawerMenu(LocalApps.Entry e){
  String k=e.comp.flattenToString();String[] labels={"放到当前页："+layout.current().name,"放进文件夹",layout.dock.contains(k)?"从 Dock 移除":"加入 Dock",layout.hidden.contains(k)?"取消隐藏":"隐藏图标"};
  new AlertDialog.Builder(this).setTitle(e.label).setItems(labels,(d,index)->{
   if(index==0){if(addApp(layout.current(),k)){persist();populate();HomeUi.toast(this,"已放到 "+layout.current().name);}}
   if(index==1)chooseFolder(k,null);
   if(index==2){if(layout.dock.contains(k))layout.dock.remove(k);else if(layout.dock.size()<LauncherLayout.MAX_DOCK)layout.dock.add(k);else{HomeUi.toast(this,"Dock 最多 6 个应用");return;}persist();populate();}
   if(index==3){if(layout.hidden.contains(k))layout.hidden.remove(k);else if(layout.hidden.size()<200)layout.hidden.add(k);else return;persist();populate();}
  }).show();
 }
 private boolean addApp(LauncherLayout.Page pg,String k){
  if(pg.entries.stream().anyMatch(j->k.equals(j.app))){HomeUi.toast(this,"这一页已有此应用");return false;}
  if(pg.entries.size()>=LauncherLayout.MAX_PAGE_ITEMS){HomeUi.toast(this,"这一页已满");return false;}
  pg.entries.add(new LauncherLayout.Item(k,""));return true;
 }
 private void pageMenu(LauncherLayout.Item item){
  if(item.folder()){
   new AlertDialog.Builder(this).setTitle(item.title).setItems(new String[]{"添加应用","重命名","向前移动","向后移动","移到其他页","仅删除此文件夹"},(d,i)->{
    switch(i){
     case 0:LocalApps.pick(this,e->{folderAdd(item,e.comp.flattenToString(),null);});break;
     case 1:nameDialog("重命名文件夹",item.title,n->{item.title=n;persist();populate();});break;
     case 2:reorder(item,-1);break;
     case 3:reorder(item,1);break;
     case 4:movePage(item);break;
     case 5:new AlertDialog.Builder(this).setTitle("移除此文件夹？").setMessage("只移除桌面布局，里面的应用不会卸载。").setNegativeButton("取消",null).setPositiveButton("移除",(v,w)->{layout.current().entries.remove(item);persist();populate();}).show();break;
    }
   }).show();
  }else{
   LocalApps.Entry e=byId.get(item.app);String label=e==null?"应用":e.label;
   new AlertDialog.Builder(this).setTitle(label).setItems(new String[]{"向前移动","向后移动","移到其他页","移入文件夹","从此页移除"},(d,i)->{
    if(i==0)reorder(item,-1);if(i==1)reorder(item,1);if(i==2)movePage(item);
    if(i==3)chooseFolder(item.app,item);if(i==4){layout.current().entries.remove(item);persist();populate();}
   }).show();
  }
 }
 private void reorder(LauncherLayout.Item item,int delta){
  List<LauncherLayout.Item> l=layout.current().entries;int i=l.indexOf(item);
  if(i>=0&&i+delta>=0&&i+delta<l.size()){Collections.swap(l,i,i+delta);persist();populate();}
 }
 private void movePage(LauncherLayout.Item item){
  List<LauncherLayout.Page> alt=new ArrayList<>(layout.pages);alt.remove(layout.current());
  if(alt.isEmpty()){HomeUi.toast(this,"先创建另一页");return;}
  String[] names=new String[alt.size()];for(int i=0;i<names.length;i++)names[i]=alt.get(i).name;
  new AlertDialog.Builder(this).setTitle("选择目标页面").setItems(names,(d,j)->{
   LauncherLayout.Page target=alt.get(j);
   if(target.entries.size()>=LauncherLayout.MAX_PAGE_ITEMS||!item.folder()&&target.entries.stream().anyMatch(o->item.app.equals(o.app))){
    HomeUi.toast(this,"目标页已满或已有该应用");return;
   }
   layout.current().entries.remove(item);target.entries.add(item);layout.page=layout.pages.indexOf(target);persist();ui();
  }).show();
 }
 private void chooseFolder(String app,LauncherLayout.Item old){
  List<LauncherLayout.Item> fs=new ArrayList<>();for(LauncherLayout.Item j:layout.current().entries)if(j.folder())fs.add(j);
  String[] names=new String[fs.size()+1];for(int i=0;i<fs.size();i++)names[i]=fs.get(i).title;names[fs.size()]="新建文件夹";
  new AlertDialog.Builder(this).setTitle("移入当前页文件夹").setItems(names,(d,j)->{
   if(j<fs.size())folderAdd(fs.get(j),app,old);else nameDialog("新建文件夹","",label->{
    if(layout.current().entries.size()>=LauncherLayout.MAX_PAGE_ITEMS&&old==null){HomeUi.toast(this,"这一页已满");return;}
    LauncherLayout.Item o=new LauncherLayout.Item(null,label);layout.current().entries.add(o);folderAdd(o,app,old);
   });
  }).show();
 }
 private void folderAdd(LauncherLayout.Item f,String app,LauncherLayout.Item old){
  if(f.children.contains(app)){HomeUi.toast(this,"文件夹已包含该应用");return;}
  if(f.children.size()>=LauncherLayout.MAX_FOLDER_ITEMS){HomeUi.toast(this,"文件夹已满");return;}
  f.children.add(app);if(old!=null)layout.current().entries.remove(old);
  persist();populate();HomeUi.toast(this,"已放入 "+f.title);
 }
 private void openFolder(LauncherLayout.Item f){
  LinearLayout body=HomeUi.col(this);body.setPadding(HomeUi.dp(this,13),0,HomeUi.dp(this,13),0);
  ScrollView sc=new ScrollView(this);sc.addView(body);
  AlertDialog dlg=new AlertDialog.Builder(this).setTitle(f.title).setView(sc)
    .setNeutralButton("添加应用",(d,j)->LocalApps.pick(this,e->{folderAdd(f,e.comp.flattenToString(),null);openFolder(f);}))
    .setPositiveButton("关闭",null).create();
  for(String id:f.children){
   LocalApps.Entry e=byId.get(id);if(e==null||layout.hidden.contains(id))continue;
   TextView b=HomeUi.button(body,e.label,()->HomeUi.launch(this,LocalApps.target(e.comp)));
   b.setOnLongClickListener(v->{dlg.dismiss();new AlertDialog.Builder(this).setTitle(e.label).setItems(new String[]{"移出到当前页","从文件夹移除"},(d,i)->{
    if(i==1||addApp(layout.current(),id)){f.children.remove(id);persist();populate();}openFolder(f);
   }).show();return true;});
  }
  if(body.getChildCount()==0)body.addView(HomeUi.body(this,"文件夹还没有可显示应用。"));
  dlg.show();
 }
 private void nameDialog(String title,String initial,java.util.function.Consumer<String> found){
  EditText input=new EditText(this);input.setSingleLine(true);input.setText(initial);input.setHint("不超过 32 个字符");
  AlertDialog d=new AlertDialog.Builder(this).setTitle(title).setView(input).setNegativeButton("取消",null).setPositiveButton("保存",null).create();
  d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   try{String name=LauncherLayout.name(input.getText().toString());d.dismiss();found.accept(name);}catch(Exception e){input.setError("请输入不超过 32 个字符的名称");}
  }));d.show();
 }
 private void options(){
  String[] items={"设为默认桌面（系统确认）","切回 OriginOS / 系统桌面","设置网格与图标大小",showHidden?"不显示隐藏项":"临时显示隐藏项","添加桌面组件","移除桌面组件","新建桌面页","重命名当前页","删除当前页","新建文件夹","备份桌面布局","从文件恢复布局"};
  new AlertDialog.Builder(this).setTitle("桌面选项").setItems(items,(d,i)->{
   switch(i){
    case 0:HomePanel.chooseHome(this);break;
    case 1:HomeUi.launch(this,new Intent(Settings.ACTION_HOME_SETTINGS));break;
    case 2:gridOptions();break;
    case 3:drawer=true;showHidden=!showHidden;ui();break;
    case 4:chooseWidget();break;
    case 5:removeWidget();ui();break;
    case 6:if(layout.pages.size()>=LauncherLayout.MAX_PAGES){HomeUi.toast(this,"最多 9 页");break;}nameDialog("新建桌面页","",n->{layout.pages.add(new LauncherLayout.Page(n));layout.page=layout.pages.size()-1;persist();drawer=false;ui();});break;
    case 7:nameDialog("重命名当前页",layout.current().name,n->{layout.current().name=n;persist();drawer=false;ui();});break;
    case 8:if(layout.pages.size()==1){HomeUi.toast(this,"至少保留一个桌面页");break;}new AlertDialog.Builder(this).setTitle("删除当前页？").setMessage("只移除此页的图标布局，不会卸载应用。")
      .setNegativeButton("取消",null).setPositiveButton("删除",(q,w)->{layout.pages.remove(layout.page);layout.page=Math.min(layout.page,layout.pages.size()-1);persist();drawer=false;ui();}).show();break;
    case 9:if(layout.current().entries.size()>=LauncherLayout.MAX_PAGE_ITEMS){HomeUi.toast(this,"这一页已满");break;}nameDialog("新建文件夹","",n->{layout.current().entries.add(new LauncherLayout.Item(null,n));persist();drawer=false;ui();});break;
    case 10:filePicker(true);break;
    case 11:filePicker(false);break;
   }
  }).show();
 }
 private void gridOptions(){
  LinearLayout body=HomeUi.col(this);
  body.setPadding(HomeUi.dp(this,16),0,HomeUi.dp(this,16),0);
  Spinner cols=new Spinner(this);cols.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"3 列","4 列","5 列","6 列"}));
  cols.setSelection(layout.columns-3);body.addView(cols);TextView s=HomeUi.body(this,"图标大小："+layout.iconSize+" dp");body.addView(s);
  SeekBar sz=new SeekBar(this);sz.setMax(29);sz.setProgress(layout.iconSize-25);body.addView(sz);
  sz.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean x){s.setText("图标大小："+(25+p)+" dp");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  new AlertDialog.Builder(this).setTitle("网格和图标").setView(body).setNegativeButton("取消",null).setPositiveButton("保存",(d,j)->{layout.columns=cols.getSelectedItemPosition()+3;layout.iconSize=25+sz.getProgress();persist();ui();}).show();
 }
 private void filePicker(boolean save){
  String message=save?"包含手动添加的应用标识、文件夹、隐藏项和排布。不含账号、媒体、通知、图片和组件授权。":"从你选择的本地备份替换当前布局。不会安装应用或恢复组件绑定。";
  new AlertDialog.Builder(this).setTitle(save?"备份桌面布局":"恢复桌面布局").setMessage(message).setNegativeButton("取消",null).setPositiveButton("选择文件",(d,j)->{
   Intent i=new Intent(save?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).setType(save?"application/json":"*/*").addCategory(Intent.CATEGORY_OPENABLE);
   if(save)i.putExtra(Intent.EXTRA_TITLE,"Christina_Home_Layout.json");
   try{startActivityForResult(i,save?SAVE_LAYOUT:LOAD_LAYOUT);}catch(Exception e){HomeUi.toast(this,"文件选择器不可用");}
  }).show();
 }
 private void handleLayoutFile(int request,int result,Intent data){
  if(result!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData();String backup="";
  try{if(request==SAVE_LAYOUT)backup=layout.json().toString(2);}catch(Exception e){HomeUi.toast(this,"布局无法导出");return;}
  final String content=backup;
  new Thread(()->{
   try{
    if(request==SAVE_LAYOUT){try(java.io.OutputStream s=getContentResolver().openOutputStream(uri,"wt")){if(s==null)throw new java.io.IOException();s.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));}runOnUiThread(()->HomeUi.toast(this,"布局已备份"));return;}
    LauncherLayout candidate;
    try(java.io.InputStream i=getContentResolver().openInputStream(uri)){candidate=LauncherLayout.read(i);}
    runOnUiThread(()->new AlertDialog.Builder(this).setTitle("应用备份？").setMessage("备份包含 "+candidate.pages.size()+" 个桌面页。当前组件保留，此操作只替换图标与布局。")
      .setNegativeButton("取消",null).setPositiveButton("应用",(d,k)->{layout=candidate;persist();drawer=false;ui();}).show());
   }catch(Exception e){runOnUiThread(()->HomeUi.toast(this,"无法读写布局，或备份格式不受支持"));}
  },"ChristinaHomeBackup").start();
 }
 private void showWidget(){
  int id=p.getInt("home_launcher_widget",0);if(id==0)return;
  AppWidgetProviderInfo info=widgets.getAppWidgetInfo(id);if(info==null)return;
  try{AppWidgetHostView widget=host.createView(this,id,info);widget.setAppWidget(id,info);
   root.addView(widget,new LinearLayout.LayoutParams(-1,HomeUi.dp(this,130)));
   widget.updateAppWidgetSize(null,180,105,370,140);
  }catch(RuntimeException ignored){root.addView(HomeUi.body(this,"这个组件暂时无法加载。"));}
 }
 private void chooseWidget(){
  List<AppWidgetProviderInfo> all=widgets.getInstalledProviders();
  if(all.isEmpty()){HomeUi.toast(this,"没有可用组件");return;}
  String[] labels=new String[all.size()];
  for(int j=0;j<labels.length;j++)labels[j]=all.get(j).loadLabel(getPackageManager());
  new AlertDialog.Builder(this).setTitle("选择桌面组件").setItems(labels,(d,j)->{
   AppWidgetProviderInfo info=all.get(j);pendingId=host.allocateAppWidgetId();
   try{if(widgets.bindAppWidgetIdIfAllowed(pendingId,info.provider))configure();
    else startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,pendingId)
      .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,info.provider),BIND);
   }catch(RuntimeException e){discard();HomeUi.toast(this,"系统未开放组件绑定");}
  }).show();
 }
 private void configure(){
  AppWidgetProviderInfo info=widgets.getAppWidgetInfo(pendingId);
  if(info==null){discard();return;}
  if(info.configure==null){firstWidget();return;}
  try{host.startAppWidgetConfigureActivityForResult(this,pendingId,0,CONFIGURE,null);}
  catch(Exception e){discard();HomeUi.toast(this,"组件配置无法打开");}
 }
 private void discard(){if(pendingId!=0){try{host.deleteAppWidgetId(pendingId);}catch(Exception ignored){}pendingId=0;}}
 private void firstWidget(){removeWidget();p.edit().putInt("home_launcher_widget",pendingId).apply();pendingId=0;drawer=false;ui();}
 private void removeWidget(){int old=p.getInt("home_launcher_widget",0);if(old!=0){try{host.deleteAppWidgetId(old);}catch(Exception ignored){}p.edit().remove("home_launcher_widget").apply();}}
 @Override protected void onActivityResult(int r,int result,Intent d){
  super.onActivityResult(r,result,d);
  if(r==SAVE_LAYOUT||r==LOAD_LAYOUT){handleLayoutFile(r,result,d);return;}
  if(r!=BIND&&r!=CONFIGURE)return;
  if(result!=RESULT_OK){discard();return;}if(r==BIND)configure();else firstWidget();
 }
}
