package studio.guoug.christina.home;

import android.content.ComponentName;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Versioned local arrangement, containing only identifiers selected by the owner, never host bindings. */
final class LauncherLayout {
 static final int MAX_BYTES=120*1024, MAX_PAGES=9, MAX_PAGE_ITEMS=45, MAX_FOLDER_ITEMS=32, MAX_DOCK=6;
 int columns=4,iconSize=37,page=0;
 final ArrayList<Page> pages=new ArrayList<>();
 final ArrayList<String> dock=new ArrayList<>();
 final LinkedHashSet<String> hidden=new LinkedHashSet<>();
 LauncherLayout(){pages.add(new Page("主页面"));}
 static final class Page {
  String name;
  ArrayList<Item> entries=new ArrayList<>();
  Page(String name){this.name=name;}
 }
 static final class Item {
  final String app;String title;
  final ArrayList<String> children=new ArrayList<>();
  Item(String app,String title){this.app=app;this.title=title;}
  boolean folder(){return app==null;}
 }
 Page current(){return pages.get(Math.max(0,Math.min(pages.size()-1,page)));}
 static LauncherLayout load(SharedPreferences p){
  try{
   String v=p.getString("home_launcher_layout","");
   if(!v.isEmpty())return parse(v);
  }catch(Exception ignored){}
  LauncherLayout l=new LauncherLayout();
  l.columns=Math.max(3,Math.min(6,p.getInt("home_launcher_columns",4)));
  for(String v:p.getStringSet("home_launcher_favorite",new HashSet<>())){
   if(valid(v)&&l.dock.size()<MAX_DOCK){l.dock.add(v);l.current().entries.add(new Item(v,""));}
  }
  for(String v:p.getStringSet("home_launcher_hidden",new HashSet<>()))if(valid(v)&&l.hidden.size()<200)l.hidden.add(v);
  return l;
 }
 void save(SharedPreferences p){try{p.edit().putString("home_launcher_layout",json().toString()).apply();}catch(JSONException e){throw new IllegalStateException(e);}}
 JSONObject json()throws JSONException {
  JSONObject root=new JSONObject().put("schema","christina.home").put("version",1)
    .put("columns",columns).put("iconSize",iconSize).put("page",page).put("dock",new JSONArray(dock)).put("hidden",new JSONArray(hidden));
  JSONArray arr=new JSONArray();
  for(Page pg:pages){
   JSONArray entries=new JSONArray();
   for(Item it:pg.entries){
    JSONObject j=new JSONObject();
    if(it.folder())j.put("title",it.title).put("folder",new JSONArray(it.children));
    else j.put("app",it.app);
    entries.put(j);
   }arr.put(new JSONObject().put("name",pg.name).put("entries",entries));
  }return root.put("pages",arr);
 }
 static LauncherLayout parse(String text)throws Exception{
  if(text.length()>MAX_BYTES||text.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)throw new IOException("Layout too large");
  checkDepth(text);
  JSONObject r=new JSONObject(text);
  if(!"christina.home".equals(r.getString("schema"))||r.getInt("version")!=1)throw new IOException("Layout version unsupported");
  LauncherLayout l=new LauncherLayout();l.pages.clear();
  l.columns=range(r.getInt("columns"),3,6);l.iconSize=range(r.optInt("iconSize",37),25,54);
  JSONArray pages=r.getJSONArray("pages");
  if(pages.length()==0||pages.length()>MAX_PAGES)throw new IOException("Invalid page count");
  for(int i=0;i<pages.length();i++){
   JSONObject p=pages.getJSONObject(i);Page pg=new Page(name(p.getString("name")));l.pages.add(pg);
   JSONArray entries=p.getJSONArray("entries");
   if(entries.length()>MAX_PAGE_ITEMS)throw new IOException("Too many items");
   HashSet<String> seen=new HashSet<>();
   for(int j=0;j<entries.length();j++){
    JSONObject o=entries.getJSONObject(j);
    if(o.has("app")&&!o.has("folder")){
     String id=o.getString("app");if(!valid(id)||!seen.add(id))throw new IOException("Invalid or duplicate app");
     pg.entries.add(new Item(id,""));
    }else if(!o.has("app")&&o.has("folder")){
     Item folder=new Item(null,name(o.getString("title")));
     folder.children.addAll(ids(o.getJSONArray("folder"),MAX_FOLDER_ITEMS));
     pg.entries.add(folder);
    }else throw new IOException("Invalid item");
   }
  }
  l.page=range(r.optInt("page",0),0,l.pages.size()-1);
  l.dock.addAll(ids(r.getJSONArray("dock"),MAX_DOCK));
  l.hidden.addAll(ids(r.optJSONArray("hidden"),200));
  return l;
 }
 static void checkDepth(String text)throws IOException{
  int depth=0;boolean string=false,escape=false;
  for(int j=0;j<text.length();j++){
   char c=text.charAt(j);
   if(string){if(escape)escape=false;else if(c==92)escape=true;else if(c=='"')string=false;continue;}
   if(c=='"')string=true;
   else if(c=='{'||c=='['){if(++depth>12)throw new IOException("Layout too deeply nested");}
   else if(c=='}'||c==']'){if(--depth<0)throw new IOException("Malformed layout");}
  }
  if(depth!=0||string)throw new IOException("Malformed layout");
 }
 static LauncherLayout read(InputStream in)throws Exception{
  if(in==null)throw new IOException("Layout unavailable");
  ByteArrayOutputStream b=new ByteArrayOutputStream();
  byte[] buf=new byte[4096];
  for(int n;(n=in.read(buf))>=0;){if(b.size()+n>MAX_BYTES)throw new IOException("Layout too large");if(n>0)b.write(buf,0,n);}
  return parse(b.toString("UTF-8"));
 }
 static int range(int value,int min,int max)throws IOException{if(value<min||value>max)throw new IOException("Invalid layout value");return value;}
 static String name(String s)throws IOException{
  String n=s.trim();if(n.isEmpty()||n.length()>32||n.codePoints().anyMatch(v->Character.isISOControl(v)||Character.getType(v)==Character.FORMAT))throw new IOException("Invalid page text");
  return n;
 }
 static ArrayList<String> ids(JSONArray a,int max)throws Exception{
  ArrayList<String> n=new ArrayList<>();if(a==null)return n;
  if(a.length()>max)throw new IOException("Too many app identifiers");
  HashSet<String> seen=new HashSet<>();
  for(int i=0;i<a.length();i++){String z=a.getString(i);if(!valid(z)||!seen.add(z))throw new IOException("Invalid application identifier");n.add(z);}
  return n;
 }
 static boolean valid(String s){
  if(s==null||s.length()>240||!s.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)*/[A-Za-z0-9_.$]+"))return false;
  return s.indexOf('/')==s.lastIndexOf('/');
 }
}
