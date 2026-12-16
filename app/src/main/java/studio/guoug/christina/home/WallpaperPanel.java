package studio.guoug.christina.home;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.util.concurrent.Executors;

public final class WallpaperPanel extends Activity {
 private static final int BACKGROUND=301,CHARACTER=302,SEQUENCE=303;
 private android.content.SharedPreferences p;
 private LinearLayout main;
 @Override public void onCreate(Bundle b){super.onCreate(b);p=HomeUi.prefs(this);draw();}
 private void draw(){
  main=HomeUi.page(this,"动态壁纸","系统壁纸服务 · 仅在可见时渲染");
  HomeUi.button(main,"通过系统预览并应用",()->HomeUi.launch(this,new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,new ComponentName(this,ChristinaWallpaper.class))));
  studio.guoug.christina.Themes.configureOptional3dWallpaper(this);
  if(studio.guoug.christina.Themes.experimental3d(this)&&Christina3DWallpaper.bundled(this)){
   HomeUi.button(main,"实时 3D 角色壁纸 · 系统预览",()->HomeUi.launch(this,new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,new ComponentName(this,Christina3DWallpaper.class))));
   HomeUi.check(main,"下次打开 3D 壁纸时用省电档",p.getBoolean("home_wall_3d_eco",true),v->p.edit().putBoolean("home_wall_3d_eco",v).apply());
   main.addView(HomeUi.body(this,"3D 壁纸是独立实验入口，使用角色模型和纯色背景；二维图层与视频继续走普通壁纸入口。"));
  }
  HomeUi.button(main,"选背景 · 图片 / GIF / MP4",()->pick(BACKGROUND,new String[]{"image/*","video/mp4"}));
  HomeUi.button(main,"选透明角色图",()->pick(CHARACTER,new String[]{"image/png","image/webp","image/jpeg"}));
  HomeUi.button(main,"导入多帧 PNG 角色序列",()->{
   Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/png").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
   try{startActivityForResult(i,SEQUENCE);}catch(Exception e){HomeUi.toast(this,"文件选择器不可用");}
  });
  if(p.getInt("home_wall_sequence_count",0)>0)main.addView(HomeUi.body(this,"已导入 "+p.getInt("home_wall_sequence_count",0)+" 帧；按文件名顺序循环。"));
  HomeUi.button(main,"将当前静态背景设为锁屏壁纸",this::setLock);
  HomeUi.button(main,"恢复主题背景与默认角色",()->{
   HomeMedia.file(this,"wall_bg").delete();HomeMedia.file(this,"wall_character").delete();
   p.edit().remove("home_wall_video").remove("home_wall_sequence_count").putLong("home_wall_asset_revision",System.nanoTime()).apply();
   clearSequence();
   draw();
  });
  HomeUi.space(main,9);main.addView(HomeUi.title(this,"图层与动态",22));
  if(p.getBoolean("home_wall_video",false))main.addView(HomeUi.body(this,"MP4 由系统媒体表面解码，不叠加其他图层；关闭壁纸可见状态会暂停。"));
  HomeUi.check(main,"角色图层",p.getBoolean("home_wall_character_on",true),v->p.edit().putBoolean("home_wall_character_on",v).apply());
  HomeUi.check(main,"触摸涟漪",p.getBoolean("home_wall_ripple",true),v->p.edit().putBoolean("home_wall_ripple",v).apply());
  HomeUi.check(main,"桌面视差",p.getBoolean("home_wall_parallax",true),v->p.edit().putBoolean("home_wall_parallax",v).apply());
  HomeUi.check(main,"随系统昼夜色调",p.getBoolean("home_wall_night",true),v->p.edit().putBoolean("home_wall_night",v).apply());
  choice("漂浮效果",new String[]{"关闭","星光","雪","雨","樱花"},p.getInt("home_wall_particle",1),"home_wall_particle");
  choice("帧率上限",new String[]{"30 帧","60 帧","跟随显示器（最高120 帧）"},p.getInt("home_wall_fps",0),"home_wall_fps");
  slider("角色大小",p.getInt("home_wall_size",63),15,95,"home_wall_size");
  slider("角色横向位置",p.getInt("home_wall_x",50),0,100,"home_wall_x");
  slider("角色纵向位置",p.getInt("home_wall_y",66),0,100,"home_wall_y");
  slider("角色旋转（°）",p.getInt("home_wall_rotate",0),-45,45,"home_wall_rotate");
  slider("角色不透明度",p.getInt("home_wall_alpha",100),0,100,"home_wall_alpha");
  EditText caption=HomeUi.edit(main,"壁纸文字（可留空）",p.getString("home_wall_caption",""));
  HomeUi.button(main,"保存壁纸文字",()->{p.edit().putString("home_wall_caption",HomeUi.tidy(caption.getText().toString(),36)).apply();HomeUi.toast(this,"已保存");});
 }
 private void choice(String title,String[] labels,int selected,String key){
  main.addView(HomeUi.body(this,title));
  Spinner sp=new Spinner(this);ArrayAdapter<String> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels);sp.setAdapter(ad);
  main.addView(sp);sp.setSelection(Math.max(0,Math.min(labels.length-1,selected)));
  sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> o,View v,int pos,long id){p.edit().putInt(key,pos).apply();}public void onNothingSelected(AdapterView<?> a){}});
 }
 private void slider(String label,int value,int min,int max,String key){
  TextView t=HomeUi.body(this,label+" · "+value);main.addView(t);
  SeekBar bar=new SeekBar(this);bar.setMax(max-min);bar.setProgress(value-min);main.addView(bar);
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar b,int pos,boolean user){t.setText(label+" · "+(min+pos));if(user)p.edit().putInt(key,min+pos).apply();}
   public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
  });
 }
 private void pick(int r,String[] types){
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_MIME_TYPES,types);
  try{startActivityForResult(i,r);}catch(ActivityNotFoundException e){HomeUi.toast(this,"文件选择器不可用");}
 }
 @Override protected void onActivityResult(int r,int status,Intent data){
  super.onActivityResult(r,status,data);if(status!=RESULT_OK||data==null)return;
  if(r==SEQUENCE){saveSequence(data);return;}
  if(data.getData()==null||(r!=BACKGROUND&&r!=CHARACTER))return;
  Uri u=data.getData();String mime=getContentResolver().getType(u);boolean video=r==BACKGROUND&&("video/mp4".equals(mime)||"video/*".equals(mime));
  String target=r==BACKGROUND?"wall_bg":"wall_character";String pending=target+"_pending";
  new Thread(()->{
   boolean ok=HomeMedia.copy(this,u,pending,video?96L*1024*1024:20L*1024*1024);
   java.io.File f=HomeMedia.file(this,pending);
   if(ok){if(video){try(android.media.MediaMetadataRetriever m=new android.media.MediaMetadataRetriever()){
     m.setDataSource(f.getAbsolutePath());ok="yes".equals(m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO));
    }catch(Exception e){ok=false;}}
    else ok=HomeMedia.drawable(f,256)!=null;
   }
   if(ok)ok=f.renameTo(HomeMedia.file(this,target));
   f.delete();boolean accepted=ok;
   if(ok){android.content.SharedPreferences.Editor e=p.edit().putLong("home_wall_asset_revision",System.nanoTime());
     if(r==BACKGROUND)e.putBoolean("home_wall_video",video);else {e.remove("home_wall_sequence_count");clearSequence();} e.apply();}
   runOnUiThread(()->{HomeUi.toast(this,accepted?"已导入到本机":"不支持该文件，或文件超过大小上限");if(accepted)draw();});
  },"ChristinaWallpaperImport").start();
 }
 private void clearSequence(){for(int k=0;k<32;k++)HomeMedia.file(this,"wall_frame_"+k).delete();}
 private String basename(Uri u){
  try(android.database.Cursor c=getContentResolver().query(u,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
   if(c!=null&&c.moveToFirst())return java.util.Objects.toString(c.getString(0),"");
  }catch(Exception ignored){}
  return "";
 }
 private void saveSequence(Intent data){
  java.util.List<Uri> list=new java.util.ArrayList<>();ClipData clip=data.getClipData();
  if(clip!=null)for(int j=0;j<clip.getItemCount();j++){Uri v=clip.getItemAt(j).getUri();if(v!=null)list.add(v);}
  else if(data.getData()!=null)list.add(data.getData());
  if(list.size()<2||list.size()>32){HomeUi.toast(this,"请选择 2 至 32 张按文件名排序的 PNG");return;}
  new Thread(()->{
   java.util.Map<Uri,String> names=new java.util.HashMap<>();for(Uri u:list)names.put(u,basename(u));
   list.sort(java.util.Comparator.comparing(names::get));
   java.io.File f=null;
   java.util.List<java.io.File> stage=new java.util.ArrayList<>();
   boolean good=true;
   try{
    for(Uri u:list){
     f=java.io.File.createTempFile("home_frame_stage_","",getFilesDir());stage.add(f);
     Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),u),(decoder,info,source)->HomeMedia.size(decoder,info,512));
     try(java.io.FileOutputStream out=new java.io.FileOutputStream(f)){good=b.compress(Bitmap.CompressFormat.PNG,100,out);}
     finally{b.recycle();}
     if(!good)break;
    }
    if(good){
     clearSequence();
     for(int j=0;j<stage.size();j++)if(!stage.get(j).renameTo(HomeMedia.file(this,"wall_frame_"+j))){good=false;break;}
     p.edit().putInt("home_wall_sequence_count",good?stage.size():0).putLong("home_wall_asset_revision",System.nanoTime()).apply();
    }
   }catch(Exception e){good=false;}finally{for(java.io.File t:stage)t.delete();}
   final boolean ok=good;
   runOnUiThread(()->{HomeUi.toast(this,ok?"角色序列已导入":"无法导入这些帧");if(ok)draw();});
  },"ChristinaWallpaperSequence").start();
 }
 private void setLock(){
  new AlertDialog.Builder(this).setTitle("更换锁屏壁纸？").setMessage("只替换系统锁屏的静态背景，不更改密码、指纹或原生锁屏。动态视频和 GIF 不会被设置为锁屏。").setNegativeButton("取消",null).setPositiveButton("设置", (d,w)->new Thread(()->{
   try{
    if(p.getBoolean("home_wall_video",false))throw new IllegalStateException();
    android.graphics.drawable.Drawable still=HomeMedia.drawable(HomeMedia.file(this,"wall_bg"),1700);
    if(still instanceof android.graphics.drawable.AnimatedImageDrawable)throw new IllegalStateException();
    Bitmap b=HomeMedia.decode(this,HomeMedia.file(this,"wall_bg"),1700);
    if(b==null)b=HomeMedia.character(this,1400);
    if(b==null)throw new IllegalStateException();
    WallpaperManager m=WallpaperManager.getInstance(this);if(!m.isWallpaperSupported()||!m.isSetWallpaperAllowed())throw new SecurityException();
    m.setBitmap(b,null,true,WallpaperManager.FLAG_LOCK);
    runOnUiThread(()->HomeUi.toast(this,"锁屏壁纸已设置"));
   }catch(Exception e){runOnUiThread(()->HomeUi.toast(this,"系统不允许设置，或当前没有静态图片"));}
  },"ChristinaLockWallpaper").start()).show();
 }
}
