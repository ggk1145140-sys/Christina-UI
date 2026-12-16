package studio.guoug.christina.home;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.view.View;
import android.widget.*;

public final class WidgetSetup extends Activity {
 private int id=AppWidgetManager.INVALID_APPWIDGET_ID;
 private ComponentName chosen;
 private String chosenLabel;
 private EditText title,body,colour,minutes;
 private Spinner variant;
 private TextView preview,app;
 private String grid;
 @Override protected void onCreate(Bundle b){
  super.onCreate(b);id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,0);setResult(RESULT_CANCELED);
  if(!ChristinaWidget.known(this,AppWidgetManager.getInstance(this),id)){finish();return;}
  SharedPreferences p=ChristinaWidget.config(this);
  grid=p.getString(ChristinaWidget.key(id,"grid"),WidgetGrid.DEFAULT);
  chosen=ComponentName.unflattenFromString(p.getString(ChristinaWidget.key(id,"app"),""));chosenLabel=p.getString(ChristinaWidget.key(id,"appLabel"),"");
  LinearLayout root=HomeUi.page(this,"桌面组件","配置后由原生桌面显示。也可点现有组件重新配置。");
  variant=new Spinner(this);variant.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,ChristinaWidget.MODES));root.addView(variant);
  variant.setSelection(ChristinaWidget.mode(this,id));
  title=HomeUi.edit(root,"标题（可留空）",p.getString(ChristinaWidget.key(id,"title"),""));
  body=HomeUi.edit(root,"文字 / 语录 / 待办",p.getString(ChristinaWidget.key(id,"text"),""));
  colour=HomeUi.edit(root,"背景色 #AARRGGBB",String.format("#%08X",p.getInt(ChristinaWidget.key(id,"color"),0xdd282433)));
  minutes=HomeUi.edit(root,"倒计时分钟（保存后开始）","25");minutes.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  app=HomeUi.button(root,chosenLabel.isEmpty()?"选择快捷启动应用":"已选："+chosenLabel,()->LocalApps.pick(this,e->{chosen=e.comp;chosenLabel=e.label;app.setText("已选："+chosenLabel);}));
  HomeUi.button(root,"导入组件图片",()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),51);}catch(Exception e){HomeUi.toast(this,"文件选择器不可用");}});
  HomeUi.button(root,"导入本地 LRC 歌词",()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),52);}catch(Exception e){HomeUi.toast(this,"文件选择器不可用");}});
  HomeUi.button(root,"将歌词绑定到当前歌曲",()->{
   String song=LocalLyrics.title(ChristinaWidget.media(this));if(song.isEmpty()){HomeUi.toast(this,"没有可识别的当前歌曲");return;}
   ChristinaWidget.config(this).edit().putString(ChristinaWidget.key(id,"lrcTrack"),song).apply();HomeUi.toast(this,"已绑定："+song);
  });
  HomeUi.button(root,"编辑组合组件 · 拖动格子",()->{
   variant.setSelection(13);
   WidgetGrid.edit(this,grid,out->{grid=out;HomeUi.toast(this,"布局已应用，保存后显示在桌面");});
  });
  preview=HomeUi.body(this,"");root.addView(preview);
  HomeUi.button(root,"保存并应用",this::save);
  root.addView(HomeUi.body(this,"音乐组件需要你开启通知访问。封面、媒体、待办都只在本机处理。除时钟和倒计时外，系统控制组件刷新间隔。"));
  variant.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> parent,View v,int pos,long l){preview.setText("当前类型："+ChristinaWidget.MODES[pos]);}public void onNothingSelected(AdapterView<?> parent){}});
 }
 @Override protected void onActivityResult(int r,int result,Intent data){
  super.onActivityResult(r,result,data);if((r!=51&&r!=52)||result!=RESULT_OK||data==null||data.getData()==null)return;
  if(r==52){
   android.net.Uri u=data.getData();
   new Thread(()->{String in="lrc_pending_"+id;boolean ok=HomeMedia.copy(this,u,in,LocalLyrics.LIMIT);java.io.File tmp=HomeMedia.file(this,in);
    try{ok=ok&&!LocalLyrics.parse(tmp).isEmpty()&&tmp.renameTo(HomeMedia.file(this,"widget_lrc_"+id));}catch(java.io.IOException e){ok=false;}
    tmp.delete();final boolean accepted=ok;
    runOnUiThread(()->{if(accepted)ChristinaWidget.config(this).edit().remove(ChristinaWidget.key(id,"lrcTrack")).apply();HomeUi.toast(this,accepted?"已导入本地歌词":"LRC 没有有效时间戳，或超过 256 KB");});
   },"ChristinaLyricsImport").start();return;
  }
  android.net.Uri image=data.getData();
  new Thread(()->{String in="widget_pending_"+id;boolean accepted=HomeMedia.copy(this,image,in,20L*1024*1024);
    java.io.File temp=HomeMedia.file(this,in);
    accepted=accepted&&HomeMedia.decode(this,temp,250)!=null&&temp.renameTo(HomeMedia.file(this,"widget_img_"+id));temp.delete();
    final boolean ok=accepted;runOnUiThread(()->HomeUi.toast(this,ok?"图片已导入":"无法读取图片"));},"ChristinaWidgetImport").start();
 }
 private void save(){
  int selected=variant.getSelectedItemPosition(),bkg;
  if((selected==9||selected==13&&WidgetGrid.has(grid,"app"))&&chosen==null){HomeUi.toast(this,"请先选择一个应用");return;}
  try{bkg=android.graphics.Color.parseColor(colour.getText().toString().trim());}
  catch(Exception e){colour.setError("例如 #DD282433");return;}
  SharedPreferences.Editor ed=ChristinaWidget.config(this).edit().putInt(ChristinaWidget.key(id,"mode"),selected)
   .putString(ChristinaWidget.key(id,"title"),HomeUi.tidy(title.getText().toString(),42))
   .putString(ChristinaWidget.key(id,"text"),HomeUi.tidy(body.getText().toString(),140))
   .putInt(ChristinaWidget.key(id,"color"),bkg).putString(ChristinaWidget.key(id,"grid"),grid);
  if(chosen!=null){ed.putString(ChristinaWidget.key(id,"app"),chosen.flattenToString());ed.putString(ChristinaWidget.key(id,"appLabel"),chosenLabel);}
  if(selected==10||selected==13&&WidgetGrid.has(grid,"timer")){try{int n=Integer.parseInt(minutes.getText().toString());
    if(n<1||n>10080)throw new IllegalArgumentException();ed.putLong(ChristinaWidget.key(id,"due"),System.currentTimeMillis()+n*60000L);
   }catch(Exception e){minutes.setError("请输入 1–10080 分钟");return;}}
  ed.apply();
  ChristinaWidget.update(this,AppWidgetManager.getInstance(this),id);
  setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));finish();
 }
}
