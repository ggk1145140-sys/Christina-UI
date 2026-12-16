package studio.guoug.christina;

import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

public final class Layout {
 static final Set<String> TYPES=Set.of("clock","character","text","glass","date","battery","image","shape","divider","progress","ring","icon","button","data");
 static final Set<String> SHAPES=Set.of("rounded","rectangle","circle","diamond");
 static final Set<String> VARIABLES=Set.of("battery","time","date","charge","theme","day","music","artist","playing","manual");
 static final Set<String> ACTIONS=Set.of("none","modules","themes","home","settings");
 static final Set<String> ICONS=Set.of("✦","☾","♡","♪","◇","☀","✿","⊙");
 public static class Layer {
  public String type,text,ref="",shape="rounded",source="battery",action="none"; public float value=.65f; public float x,y,scale,opacity,rotation; public int color;
  Layer(String t,float a,float b,float s,float o,String text){type=t;x=a;y=b;scale=s;opacity=o;this.text=text;}
  Layer copy(){Layer q=new Layer(type,x,y,scale,opacity,text);q.rotation=rotation;q.color=color;q.shape=shape;q.source=source;q.action=action;q.value=value;q.ref=ref;return q;}
  JSONObject json()throws JSONException{return new JSONObject().put("type",type).put("x",x).put("y",y).put("scale",scale).put("opacity",opacity).put("rotation",rotation).put("color",color).put("text",text==null?"":text).put("shape",shape).put("source",source).put("action",action).put("value",value).put("ref",ref);}
 }
 final ArrayList<Layer> layers=new ArrayList<>();
 static Layout defaults(){
   Layout l=new Layout(); l.layers.add(new Layer("clock",.5f,.19f,.92f,1,""));l.layers.add(new Layer("date",.50f,.29f,.82f,.85f,""));
   l.layers.add(new Layer("character",.52f,.63f,.70f,1,"")); l.layers.add(new Layer("glass",.53f,.85f,.71f,.8f,""));
   l.layers.add(new Layer("text",.54f,.85f,.7f,1,"CHRISTINA")); return l;
 }
 static Layout from(SharedPreferences p){try{return parse(p.getString("editor",""),false);}catch(Exception e){return defaults();}}
 JSONObject json(){JSONObject j=new JSONObject();try{JSONArray ar=new JSONArray();for(Layer l:layers)ar.put(l.json());j.put("layers",ar);}catch(Exception ignored){}return j;}
 private static String allowed(JSONObject o,String key,String fallback,Set<String> set){
   String v=o.optString(key,fallback);if(!set.contains(v))throw new IllegalArgumentException("无效配置: "+key);return v;
 }
 static Layout parse(String raw,boolean strict)throws Exception{
   if(raw.isEmpty())return defaults();JSONObject j=new JSONObject(raw);JSONArray a=j.getJSONArray("layers");Layout l=new Layout();
   if(a.length()>24)throw new IllegalArgumentException("图层过多");
   for(int i=0;i<a.length();i++){
     JSONObject o=a.getJSONObject(i);String t=o.optString("type");if(!TYPES.contains(t)){if(strict)throw new IllegalArgumentException("不支持的图层");continue;}
     for(String p:List.of("x","y","opacity"))Themes.range(o,p,0,1);Themes.range(o,"scale",.10,2);Themes.range(o,"rotation",-180,180);
     String txt=o.optString("text","");if(txt.length()>96)throw new IllegalArgumentException("图层文字太长");
     Layer layer=new Layer(t,(float)o.optDouble("x",.5),(float)o.optDouble("y",.5),(float)o.optDouble("scale",1),(float)o.optDouble("opacity",1),txt);
     layer.rotation=(float)o.optDouble("rotation",0); layer.color=o.optInt("color",0);
     layer.shape=allowed(o,"shape","rounded",SHAPES);layer.source=allowed(o,"source","battery",VARIABLES);layer.action=allowed(o,"action","none",ACTIONS);
     Themes.range(o,"value",0,1);layer.value=(float)o.optDouble("value",.65);
     layer.ref=o.optString("ref","");if(!layer.ref.isEmpty()&&!layer.ref.matches("[0-9a-f]{24}"))throw new IllegalArgumentException("无效的图片编号");
     l.layers.add(layer);
   }
   return l;
 }
}
