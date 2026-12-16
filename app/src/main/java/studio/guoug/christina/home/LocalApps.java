package studio.guoug.christina.home;

import android.content.*;
import android.content.pm.*;
import java.util.*;

final class LocalApps {
 static final class Entry {final ResolveInfo ri; final String label; final ComponentName comp;
   Entry(ResolveInfo r,PackageManager pm){ri=r;label=r.loadLabel(pm).toString();comp=new ComponentName(r.activityInfo.packageName,r.activityInfo.name);}
 }
 static List<Entry> list(Context c){
  PackageManager pm=c.getPackageManager();LinkedHashMap<String,Entry> apps=new LinkedHashMap<>();
  for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
   if(r.activityInfo==null||!r.activityInfo.exported||!r.activityInfo.enabled)continue;
   Entry e=new Entry(r,pm);apps.put(e.comp.flattenToString(),e);
  }
  ArrayList<Entry> values=new ArrayList<>(apps.values());java.text.Collator sort=java.text.Collator.getInstance();
  values.sort((a,b)->sort.compare(a.label,b.label));return values;
 }
 static void pick(android.app.Activity a,java.util.function.Consumer<Entry> success){
  List<Entry> e=list(a);if(e.isEmpty()){HomeUi.toast(a,"未找到可启动应用");return;}
  String[] labels=new String[e.size()];for(int i=0;i<labels.length;i++)labels[i]=e.get(i).label;
  new android.app.AlertDialog.Builder(a).setTitle("选择应用").setItems(labels,(d,w)->success.accept(e.get(w))).setNegativeButton("取消",null).show();
 }
 static Intent target(ComponentName cc){return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cc).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);}
 static boolean available(Context c,ComponentName cc){
  if(cc==null)return false;for(Entry e:list(c))if(cc.equals(e.comp))return true;return false;
 }
}
