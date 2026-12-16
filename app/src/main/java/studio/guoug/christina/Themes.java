package studio.guoug.christina;

import android.content.*;
import android.graphics.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

public final class Themes {
 public static final String PREFS="christina";
 public static final String[] IDS={"dream","midnight","sakura","crystal"};
 public static final String[] NAMES={"Christina · Dream","Christina · Midnight","Sakura Glass","Crystal Blue"};
 public static final int[] ACC={0xffc8b8e8,0xffa792d9,0xffefb9d1,0xff9ccce8};
 public static final int[] SECOND={0xffe8ddf8,0xffd6c9f6,0xffc2dbb9,0xffd7efff};
 public static final int[] BG={0xff17151f,0xff141022,0xff281b25,0xff102232};
 public static final int[] LIGHT={0xfff8f7fc,0xfff7f3fe,0xfffff4f8,0xffeefaff};
 public static final int[] DARK={0xff282433,0xff241e39,0xff3d2a39,0xff1b364b};
 public static final String CHARACTER="characters/christina.png", WALL="wallpaper/background.png", ISLAND="island/config.json", WALL_LAYOUT="wallpaper/config.json";
 private static final Set<String> ALLOWED=Set.of("manifest.json","colors.json","editor.json","animations.json","preview.webp",CHARACTER,WALL,ISLAND,WALL_LAYOUT);
 public static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
 public static int index(String id){for(int i=0;i<IDS.length;i++)if(IDS[i].equals(id))return i;return 0;}
 public static void builtIn(Context c,int i){prefs(c).edit().putString("theme",IDS[i]).putInt("accent",ACC[i]).putInt("secondary",SECOND[i]).putInt("surface",LIGHT[i]).putInt("background",BG[i]).remove("active_pack").remove("active_pack_name").remove("editor").apply();}
 public static boolean experimental3d(Context c){
   try(InputStream approved=c.getAssets().open("characters/enable_3d");InputStream model=c.getAssets().open("characters/Christina_Chibi_Low.glb")){
     return approved.read()!=-1&&model.read()=='g'&&model.read()=='l'&&model.read()=='T'&&model.read()=='F';
   }catch(IOException e){return false;}
 }
 public static void configureOptional3dWallpaper(Context c){
   try{
     ComponentName name=new ComponentName(c,"studio.guoug.christina.home.Christina3DWallpaper");
     android.content.pm.PackageManager pm=c.getPackageManager();
     int wanted=experimental3d(c)?android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED:android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
     if(pm.getComponentEnabledSetting(name)!=wanted)pm.setComponentEnabledSetting(name,wanted,android.content.pm.PackageManager.DONT_KILL_APP);
   }catch(RuntimeException ignored){}
 }
 public static int accent(Context c){SharedPreferences p=prefs(c);return p.getInt("accent",ACC[index(p.getString("theme","dream"))]);}
 public static String color(int n){return String.format(Locale.ROOT,"#%06X",n&0xffffff);}
 public static final class Pack {
   public final String id,name,author,description; final Map<String,byte[]> data;
   Pack(Map<String,byte[]> d)throws Exception{
     JSONObject m=json(d.get("manifest.json"));
     if(m.optInt("schema",-1)!=1||m.optInt("minVersionCode",1)>100)throw new IOException("不支持的主题版本 / unsupported theme version");
     id=m.optString("id"); name=m.optString("name"); author=m.optString("author"); description=m.optString("description");
     if(!id.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,63}")||name.isEmpty()||name.length()>80||author.length()>80||description.length()>512)throw new IOException("无效的主题信息 / invalid metadata");
     if(m.optJSONArray("dependencies")!=null&&m.getJSONArray("dependencies").length()>0)throw new IOException("主题依赖暂不支持 / dependencies not supported");
     if(d.containsKey("colors.json"))validateColors(json(d.get("colors.json")));
     if(d.containsKey("editor.json")){
       Layout layout=Layout.parse(json(d.get("editor.json")).toString(),true);
       for(Layout.Layer x:layout.layers)if(!x.ref.isEmpty()&&!d.containsKey("images/"+x.ref+".webp"))throw new IOException("主题缺少图层图片");
     }
     for(Map.Entry<String,byte[]> image:d.entrySet())if(layerEntry(image.getKey())){
       validateBitmap(image.getValue());
       if(!image.getKey().equals("images/"+fingerprint(image.getValue())+".webp"))throw new IOException("图层图片与内容编号不匹配");
     }
     if(d.containsKey("animations.json"))validateAnimations(json(d.get("animations.json")));
     if(d.containsKey(ISLAND))numericModules(json(d.get(ISLAND)),ISLAND_CONFIG);
     if(d.containsKey(WALL_LAYOUT))numericModules(json(d.get(WALL_LAYOUT)),WALL_CONFIG);
     for(String f:List.of(CHARACTER,WALL,"preview.webp"))if(d.containsKey(f))validateBitmap(d.get(f));
     data=d;
   }
 }
 static JSONObject json(byte[] d)throws Exception{if(d==null)throw new IOException("缺少 manifest.json");return new JSONObject(new String(d,java.nio.charset.StandardCharsets.UTF_8));}
 private static boolean layerEntry(String path){return path.matches("images/[0-9a-f]{24}[.]webp");}
 private static String fingerprint(byte[] bytes)throws Exception{
   byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(bytes);StringBuilder out=new StringBuilder();
   for(int i=0;i<12;i++)out.append(String.format(Locale.ROOT,"%02x",digest[i] & 255));return out.toString();
 }
 private static boolean directoryAllowed(String path){return Set.of("characters/","wallpaper/","island/","widgets/","icons/","audio/","fonts/","images/").contains(path);}
 static Pack read(InputStream in)throws Exception{
   if(in==null)throw new IOException("文件不可读取 / no file");
   Map<String,byte[]> map=new LinkedHashMap<>();
   int count=0,total=0;
   try(ZipInputStream zip=new ZipInputStream(in)){
     ZipEntry e;
     while((e=zip.getNextEntry())!=null){
       if(++count>36)throw new IOException("主题内容过多 / too many entries");
       String n=e.getName();
       if(e.isDirectory()){
         if(!directoryAllowed(n)||zip.read()!=-1)throw new IOException("不允许的目录 / invalid directory");continue;
       }
       if((!ALLOWED.contains(n)&&!layerEntry(n))||map.containsKey(n))throw new IOException("不支持或重复的路径 / unsupported or duplicate path: "+n.substring(0,Math.min(n.length(),80)));
       int limit=n.endsWith(".json")?64*1024:8*1024*1024;
       if(e.getSize()>limit)throw new IOException("单文件过大 / entry exceeds limit");
       ByteArrayOutputStream bytes=new ByteArrayOutputStream();
       byte[] b=new byte[8192];int r;
       while((r=zip.read(b))!=-1){total+=r;if(total>20*1024*1024||bytes.size()+r>limit)throw new IOException("主题解压超出限制 / decompression limit");bytes.write(b,0,r);}
       map.put(n,bytes.toByteArray());
     }
   }
   return new Pack(map);
 }
 private static void validateColors(JSONObject j)throws Exception{
   for(String k:List.of("accent","secondary","surface","background"))if(j.has(k)){
     Object o=j.get(k); if(!(o instanceof String)||!((String)o).matches("#[0-9a-fA-F]{6}"))throw new IOException("无效的主题颜色");
   }
   range(j,"opacity",.10,1);range(j,"gloss",0,1);range(j,"blur",0,40);range(j,"radius",0,64);
   range(j,"refraction",0,1);range(j,"saturation",0,2);range(j,"brightness",.4,1.8);
   range(j,"tint",0,1);range(j,"inner_shadow",0,1);range(j,"outer_shadow",0,1);
   range(j,"stroke_width",0,5);range(j,"stroke_alpha",0,1);range(j,"noise",0,.35);range(j,"highlight_direction",0,360);
 }
 private static void validateAnimations(JSONObject j)throws Exception{
   range(j,"speed",0,3);
   if(j.has("reducedMotion")&&!(j.get("reducedMotion") instanceof Boolean))throw new IOException("无效的动画设置");
 }
 private static final String[][] ISLAND_CONFIG={
    {"style","ov_style","0","4","1"},{"position","ov_position","0","2","1"},
    {"width","ov_width","90","350","218"},{"height","ov_height","28","70","38"},
    {"expandedWidth","ov_expanded_width","180","410","310"},{"radius","ov_radius","8","64","22"},
    {"x","ov_x","-180","180","0"},{"y","ov_y","0","250","0"}
 };
 private static final String[][] WALL_CONFIG={
    {"characterSize","home_wall_size","15","95","63"},{"characterX","home_wall_x","0","100","50"},
    {"characterY","home_wall_y","0","100","66"},{"characterOpacity","home_wall_alpha","0","100","100"},
    {"characterRotation","home_wall_rotate","-45","45","0"},{"particle","home_wall_particle","0","4","1"},
    {"fps","home_wall_fps","0","2","0"}
 };
 private static void numericModules(JSONObject j,String[][] spec)throws Exception{
   for(String[] row:spec)if(j.has(row[0])){
     range(j,row[0],Integer.parseInt(row[2]),Integer.parseInt(row[3]));
     if(j.getDouble(row[0])!=j.getInt(row[0]))throw new IOException("需要整数 / expected integer");
   }
 }
 private static void putModule(SharedPreferences.Editor e,JSONObject j,String[][] spec)throws Exception{
   for(String[] row:spec)if(j.has(row[0]))e.putInt(row[1],j.getInt(row[0]));
 }
 private static JSONObject module(SharedPreferences p,String[][] spec)throws Exception{
   JSONObject j=new JSONObject();
   for(String[] row:spec){int v=p.getInt(row[1],Integer.parseInt(row[4]));j.put(row[0],Math.max(Integer.parseInt(row[2]),Math.min(v,Integer.parseInt(row[3]))));}
   return j;
 }
 static void range(JSONObject j,String k,double a,double b)throws Exception{
   if(j.has(k)){Object v=j.get(k);if(!(v instanceof Number)||!Double.isFinite(((Number)v).doubleValue())||((Number)v).doubleValue()<a||((Number)v).doubleValue()>b)throw new IOException("超出范围 / out of range: "+k);}
 }
 private static void validateBitmap(byte[] b)throws Exception{
   if(b==null||b.length<12)throw new IOException("损坏的图片 / malformed image");
   BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(b,0,b.length,o);
   if(o.outWidth<1||o.outHeight<1||o.outWidth>4096||o.outHeight>4096||((long)o.outWidth*o.outHeight)>12582912||
      !Set.of("image/png","image/jpeg","image/webp").contains(o.outMimeType==null?"":o.outMimeType))throw new IOException("图片类型或尺寸不支持 / invalid bitmap");
   o.inJustDecodeBounds=false;o.inSampleSize=4;Bitmap check=BitmapFactory.decodeByteArray(b,0,b.length,o);
   if(check==null)throw new IOException("图片无法解码 / image decode failed");check.recycle();
 }
 public static File packDir(Context c){File dir=new File(c.getFilesDir(),"themes");dir.mkdirs();return dir;}
 public static File themeFile(Context c,String name)throws IOException{
   if(!name.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,63}"))throw new IOException("非法主题 ID");
   return new File(packDir(c),name+".christina");
 }
 public static void install(Context c,Pack p)throws Exception{
   File out=themeFile(c,p.id);
   File f=File.createTempFile(".import-", ".tmp",packDir(c));
   try{write(p.data,new FileOutputStream(f));if(!f.renameTo(out))throw new IOException("保存失败");}
   finally{f.delete();}
 }
 static void write(Map<String,byte[]> map,OutputStream out)throws IOException{
   if(out==null)throw new IOException("文件不可写");
   try(ZipOutputStream z=new ZipOutputStream(out)){
     for(Map.Entry<String,byte[]> e:map.entrySet()){ZipEntry n=new ZipEntry(e.getKey());z.putNextEntry(n);z.write(e.getValue());z.closeEntry();}
   }
 }
 public static Pack open(Context c,String id)throws Exception{return read(new FileInputStream(themeFile(c,id)));}
 static void apply(Context c,Pack p,boolean visual,boolean layout,boolean character,boolean wallpaper,boolean anim)throws Exception{
   apply(c,p,visual,layout,character,wallpaper,anim,false,false);
 }
 static void apply(Context c,Pack p,boolean visual,boolean layout,boolean character,boolean wallpaper,boolean anim,boolean islandProfile,boolean wallpaperProfile)throws Exception{
   SharedPreferences sp=prefs(c);SharedPreferences.Editor e=sp.edit();
   if(islandProfile&&p.data.containsKey(ISLAND))putModule(e,json(p.data.get(ISLAND)),ISLAND_CONFIG);
   if(wallpaperProfile&&p.data.containsKey(WALL_LAYOUT))putModule(e,json(p.data.get(WALL_LAYOUT)),WALL_CONFIG);
   JSONObject manifest=json(p.data.get("manifest.json"));
   int i=index(manifest.optString("base","dream"));
   if(visual){
     e.putString("theme",IDS[i]).putString("active_pack",p.id).putString("active_pack_name",p.name);
     JSONObject j=p.data.containsKey("colors.json")?json(p.data.get("colors.json")):new JSONObject();
     e.putInt("accent",Color.parseColor(j.optString("accent",color(ACC[i])))).putInt("secondary",Color.parseColor(j.optString("secondary",color(SECOND[i]))))
       .putInt("surface",Color.parseColor(j.optString("surface",color(LIGHT[i])))).putInt("background",Color.parseColor(j.optString("background",color(BG[i]))));
     for(String k:List.of("opacity","gloss","blur","radius","refraction","saturation","brightness","tint","inner_shadow","outer_shadow","stroke_width","stroke_alpha","noise","highlight_direction")){
       if(j.has(k))e.putFloat("glass_"+k,(float)j.getDouble(k));else e.remove("glass_"+k);
     }
   }
   if(layout&&p.data.containsKey("editor.json")){
     for(Map.Entry<String,byte[]> f:p.data.entrySet())if(layerEntry(f.getKey()))saveLayerImage(c,fingerprint(f.getValue()),f.getValue());
     e.putString("editor",json(p.data.get("editor.json")).toString());
   }
   if(anim&&p.data.containsKey("animations.json")){
     JSONObject j=json(p.data.get("animations.json"));if(j.has("speed"))e.putFloat("anim_speed",(float)j.getDouble("speed"));
     if(j.has("reducedMotion"))e.putBoolean("reduced_motion",j.getBoolean("reducedMotion"));
   }
   if(character&&p.data.containsKey(CHARACTER)){
     File f=saveImage(c,"character",p.data.get(CHARACTER)); e.putString("character_file",f.getAbsolutePath());
   }
   if(wallpaper&&p.data.containsKey(WALL)){
     File f=saveImage(c,"wallpaper_theme",p.data.get(WALL)); e.putString("theme_wallpaper_file",f.getAbsolutePath());
   }
   e.apply();
 }
 static File saveImage(Context c,String name,byte[] data)throws Exception {
   File f=new File(c.getFilesDir(),name+".img"),tmp=File.createTempFile("visual",".img",c.getFilesDir());
   try{try(FileOutputStream s=new FileOutputStream(tmp)){s.write(data);}if(!tmp.renameTo(f))throw new IOException("保存失败");return f;}
   finally{tmp.delete();}
 }
 public static Bitmap character(Context c){
   String path=prefs(c).getString("character_file","");
   if(!path.isEmpty()){Bitmap b=decode(path);if(b!=null)return b;}
   try(InputStream in=c.getAssets().open(CHARACTER)){return BitmapFactory.decodeStream(in);}catch(Exception ex){return null;}
 }
 static Bitmap backdrop(Context c){
   String path=prefs(c).getString("theme_wallpaper_file","");
   if(!path.isEmpty()){Bitmap b=decode(path);if(b!=null)return b;}
   try(InputStream in=c.getAssets().open("wallpapers/"+IDS[index(prefs(c).getString("theme","dream"))]+".webp")){return BitmapFactory.decodeStream(in);}catch(Exception e){return null;}
 }
 private static Bitmap decode(String p){
   BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(p,o);
   int i=1;while(Math.max(o.outWidth,o.outHeight)/i>900)i*=2;o.inJustDecodeBounds=false;o.inSampleSize=i;
   return BitmapFactory.decodeFile(p,o);
 }
 static Pack export(Context c,String name)throws Exception{
   SharedPreferences p=prefs(c); String id=p.getString("theme","dream");
   JSONObject m=new JSONObject().put("schema",1).put("id","studio_"+Long.toString(System.currentTimeMillis(),36)).put("name",name).put("author","GuouG Studio")
      .put("version","1.0").put("description","Exported Christina UI preset").put("minVersionCode",1).put("license","User-provided local assets; share only if authorized").put("modules",new JSONArray(List.of("colors","editor","characters","wallpaper","animations","island"))).put("base",id);
   JSONObject col=new JSONObject().put("accent",color(accent(c))).put("secondary",color(p.getInt("secondary",SECOND[index(id)]))).put("background",color(p.getInt("background",BG[index(id)]))).put("surface",color(p.getInt("surface",LIGHT[index(id)])));
   GlassRenderer.Style g=new GlassRenderer.Style(p);
   float[] v={g.opacity,g.gloss,g.blur,g.radius,g.refraction,g.saturation,g.brightness,g.tint,g.innerShadow,g.outerShadow,g.strokeWidth,g.strokeAlpha,g.noise,g.direction};
   String[] k={"opacity","gloss","blur","radius","refraction","saturation","brightness","tint","inner_shadow","outer_shadow","stroke_width","stroke_alpha","noise","highlight_direction"};
   for(int i=0;i<k.length;i++)col.put(k[i],v[i]);
   JSONObject anim=new JSONObject().put("speed",p.getFloat("anim_speed",1)).put("reducedMotion",p.getBoolean("reduced_motion",false));
   Map<String,byte[]> data=new LinkedHashMap<>();
   for(Object[] x:new Object[][]{{"manifest.json",m},{"colors.json",col},{"editor.json",Layout.from(p).json()},{"animations.json",anim},{ISLAND,module(p,ISLAND_CONFIG)},{WALL_LAYOUT,module(p,WALL_CONFIG)}})
     data.put((String)x[0],x[1].toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
   String ch=p.getString("character_file",""), wallpaper=p.getString("theme_wallpaper_file","");
   if(!ch.isEmpty())try(InputStream in=new FileInputStream(ch)){data.put(CHARACTER,limited(in,8*1024*1024));}
   if(!wallpaper.isEmpty())try(InputStream in=new FileInputStream(wallpaper)){data.put(WALL,limited(in,8*1024*1024));}
   int total=data.values().stream().mapToInt(b->b.length).sum();
   for(Layout.Layer met:Layout.from(p).layers)if(!met.ref.isEmpty()){
     String key="images/"+met.ref+".webp";if(data.containsKey(key))continue;
     try(InputStream in=new FileInputStream(layerFile(c,met.ref))){byte[] bytes=limited(in,8*1024*1024);total+=bytes.length;
       if(total>20*1024*1024)throw new IOException("导出的主题超过 20 MB，请减少图层图片");
       data.put(key,bytes);
     }
   }
   return new Pack(data);
 }
 static byte[] limited(InputStream i,int max)throws IOException{
    if(i==null)throw new IOException("文件不可读取"); ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
    while((n=i.read(b))!=-1){if(o.size()+n>max)throw new IOException("文件太大 / file exceeds limit");o.write(b,0,n);}return o.toByteArray();
 }
 static File layerFile(Context c,String ref)throws IOException{
   if(!ref.matches("[0-9a-f]{24}"))throw new IOException("无效图片编号");
   File dir=new File(c.getFilesDir(),"studio-images");dir.mkdirs();return new File(dir,ref+".webp");
 }
 private static void saveLayerImage(Context c,String ref,byte[] bytes)throws Exception{
   File f=layerFile(c,ref);if(f.isFile())return;File tmp=File.createTempFile(".image-", ".tmp",f.getParentFile());
   try{try(FileOutputStream stream=new FileOutputStream(tmp)){stream.write(bytes);}
     if(!tmp.renameTo(f))throw new IOException("保存图层图片失败");
   }finally{tmp.delete();}
 }
 static String importLayerImage(Context c,InputStream in)throws Exception{
   byte[] b;try(InputStream src=in){b=limited(src,16*1024*1024);}validateBitmap(b);
   BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(b,0,b.length,o);
   o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1440)o.inSampleSize*=2;
   o.inJustDecodeBounds=false;Bitmap decoded=BitmapFactory.decodeByteArray(b,0,b.length,o);
   if(decoded==null)throw new IOException("图片无法解码");byte[] bytes;
   try{ByteArrayOutputStream stream=new ByteArrayOutputStream();decoded.compress(Bitmap.CompressFormat.WEBP_LOSSLESS,100,stream);bytes=stream.toByteArray();}
   finally{decoded.recycle();}
   if(bytes.length>8*1024*1024)throw new IOException("图层图片太大");String id=fingerprint(bytes);saveLayerImage(c,id,bytes);return id;
 }
 static Bitmap layerBitmap(Context c,String ref){
   try{return decode(layerFile(c,ref).getAbsolutePath());}catch(IOException e){return null;}
 }
 static File importImage(Context c,String name,InputStream i)throws Exception{
   byte[] data;
   try(InputStream in=i){data=limited(in,16*1024*1024);}
   validateBitmap(data);
   BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,o);
   o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>2048)o.inSampleSize*=2;
   o.inJustDecodeBounds=false;Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,o);
   if(b==null)throw new IOException("图片无法读取");
   try {ByteArrayOutputStream bytes=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.WEBP_LOSSLESS,90,bytes);
    if(bytes.size()>8*1024*1024)throw new IOException("图片太大");return saveImage(c,name,bytes.toByteArray());}finally{b.recycle();}
 }
}
