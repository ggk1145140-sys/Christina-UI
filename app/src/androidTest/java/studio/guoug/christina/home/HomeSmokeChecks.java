package studio.guoug.christina.home;

import android.app.Instrumentation;
import android.app.PendingIntent;
import android.content.*;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import studio.guoug.christina.R;

public final class HomeSmokeChecks {
 private HomeSmokeChecks(){}
 public static String[] run(Instrumentation inst,Context c)throws Exception{
  ArrayList<String> result=new ArrayList<>();
  LauncherLayout l=new LauncherLayout();l.columns=5;l.iconSize=46;l.page=1;l.dock.add("android/android.Settings");
  LauncherLayout.Page p=new LauncherLayout.Page("夜景");l.pages.add(p);
  LauncherLayout.Item f=new LauncherLayout.Item(null,"工作");f.children.add("com.example/com.example.Sample");p.entries.add(f);
  p.entries.add(new LauncherLayout.Item("org.example/org.example.Other",""));
  LauncherLayout decoded=LauncherLayout.read(new ByteArrayInputStream(l.json().toString().getBytes(StandardCharsets.UTF_8)));
  if(decoded.pages.size()!=2||decoded.page!=1||decoded.columns!=5||decoded.iconSize!=46||
      !decoded.current().entries.get(0).folder()||decoded.current().entries.get(0).children.size()!=1)throw new AssertionError("Launcher layout roundtrip");
  result.add("launcher snapshot restores pages, folders, identifiers and grid size");
  JSONObject bad=l.json().put("version",5);
  reject(()->LauncherLayout.parse(bad.toString()));
  bad.put("version",1);bad.getJSONArray("dock").put("not-a-component");
  reject(()->LauncherLayout.parse(bad.toString()));
  reject(()->LauncherLayout.read(new ByteArrayInputStream(new byte[LauncherLayout.MAX_BYTES+1])));
  reject(()->LauncherLayout.parse("[".repeat(40)+"]".repeat(40)));
  result.add("launcher backup rejects bad versions, identifiers and oversize");
  if(!WidgetGrid.has("clock,battery,music,app","music")||WidgetGrid.has("clock,battery,arbitrary!,app","music"))throw new AssertionError("widget fields");
  result.add("widget layout rejects unknown custom variables");
  Bitmap b=SafeSvg.load(new ByteArrayInputStream(bytes("<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 16 16'><path fill='#B89FE2' d='M 0 0 L16 0 L16 16 L0 16 z'/></svg>")));
  if(b==null||b.getPixel(160,160)!=0xffb89fe2)throw new AssertionError("SVG rasterization");
  b.recycle();reject(()->SafeSvg.load(new ByteArrayInputStream(bytes("<!DOCTYPE svg SYSTEM 'https://invalid/'><svg/>"))));
  result.add("basic SVG renders pixels and rejects external declarations");
  int id=-8192;
  SharedPreferences prefs=ChristinaWidget.config(c);
  prefs.edit().putString(ChristinaWidget.key(id,"grid"),"clock,date,text,empty").putString(ChristinaWidget.key(id,"text"),"Smoke 本地内容").commit();
  final Throwable[] error={null};
  try{
   inst.runOnMainSync(()->{
    try{
     RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.home_widget_card);
     PendingIntent pi=PendingIntent.getActivity(c,-8192,new Intent(c,WidgetSetup.class),PendingIntent.FLAG_IMMUTABLE);
     WidgetGrid.fill(c,v,id,prefs,pi);
     View real=v.apply(c,null);
     if(real.findViewById(R.id.home_grid).getVisibility()!=View.VISIBLE||
        real.findViewById(R.id.home_grid_clock0).getVisibility()!=View.VISIBLE||
        !((TextView)real.findViewById(R.id.home_grid_text2)).getText().toString().equals("Smoke 本地内容"))throw new AssertionError("RemoteViews native grid content");
    }catch(Throwable e){error[0]=e;}
   });
  }finally{prefs.edit().remove(ChristinaWidget.key(id,"grid")).remove(ChristinaWidget.key(id,"text")).commit();}
  if(error[0]!=null)throw new IllegalStateException("RemoteViews grid inflation failed",error[0]);
  result.add("Android RemoteViews grid inflated with actual TextClock/data slots");
  return result.toArray(new String[0]);
 }
 interface Call{void run()throws Exception;}
 private static void reject(Call c)throws Exception{try{c.run();}catch(IOException e){return;}throw new AssertionError("invalid input accepted");}
 static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
}
