package studio.guoug.christina.home;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import java.io.*;

final class HomeMedia{
 private HomeMedia(){}
 static File file(Context c, String name){return new File(c.getFilesDir(),"home_"+name);}
 static boolean copy(Context c,Uri src,String name,long limit){
  File tmp=new File(c.getFilesDir(),"home_upload_tmp_"+System.nanoTime()), dest=file(c,name);
  try(InputStream in=c.getContentResolver().openInputStream(src);FileOutputStream out=new FileOutputStream(tmp)){
    if(in==null)return false;
    long total=0;byte[] buf=new byte[16384];
    for(int k;(k=in.read(buf))!=-1;){if((total+=k)>limit)return false;out.write(buf,0,k);}
    if(total==0)return false; out.flush();out.close();
    return tmp.renameTo(dest);
  }catch(IOException|SecurityException e){return false;}finally{tmp.delete();}
 }
 static Bitmap decode(Context c, File f,int max){
   if(!f.isFile())return null;
   try{return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f),(d,i,s)->size(d,i,max));}catch(Exception e){return null;}
 }
 static Drawable drawable(File f,int max){
   if(!f.isFile())return null;
   try{return ImageDecoder.decodeDrawable(ImageDecoder.createSource(f),(d,i,s)->size(d,i,max));}catch(Exception e){return null;}
 }
 static void size(ImageDecoder d,ImageDecoder.ImageInfo i,int max){
  int w=i.getSize().getWidth(),h=i.getSize().getHeight();int largest=Math.max(w,h);
  if(w<1||h<1||w>20000||h>20000)throw new IllegalArgumentException("Unsupported image dimensions");
  if(largest>max)d.setTargetSize(Math.max(1,(int)((long)w*max/largest)),Math.max(1,(int)((long)h*max/largest)));
  d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
 }
 static File themeFile(Context c,String key){
  String path=HomeUi.prefs(c).getString(key,"");
  if(path.isEmpty())return null;
  try{File f=new File(path).getCanonicalFile();return f.isFile()&&c.getFilesDir().getCanonicalFile().equals(f.getParentFile())?f:null;}
  catch(IOException e){return null;}
 }
 static Bitmap character(Context c,int max){
   Bitmap user=decode(c,file(c,"wall_character"),max);
   if(user!=null)return user;
   File fromTheme=themeFile(c,"character_file");
   if(fromTheme!=null){Bitmap t=decode(c,fromTheme,max);if(t!=null)return t;}
   if(max>600){Bitmap hi=asset(c,"characters/wallpaper/christina.png",max);if(hi!=null)return hi;}
   try(InputStream f=c.getAssets().open("characters/christina.png")){return ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(f.readAllBytes())),(d,i,so)->size(d,i,max));}
   catch(Exception e){return null;}
 }
 static Bitmap asset(Context c,String name,int max){
   try(InputStream f=c.getAssets().open(name)){return ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(f.readAllBytes())),(d,i,so)->size(d,i,max));}
   catch(Exception e){return null;}
 }
}
