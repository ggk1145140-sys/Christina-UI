package studio.guoug.christina.home;

import android.app.*;
import android.app.role.RoleManager;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.provider.Settings;
import android.widget.*;

public final class HomePanel {
 private HomePanel(){}
 public static void show(Activity a){
  LinearLayout l=HomeUi.col(a);l.setPadding(HomeUi.dp(a,14),HomeUi.dp(a,8),HomeUi.dp(a,14),0);
  HomeUi.button(l,"动态壁纸 · 编辑和应用",()->HomeUi.launch(a,new Intent(a,WallpaperPanel.class)));
  HomeUi.button(l,"桌面组件 · 添加到原生桌面",()->pinWidget(a));
  HomeUi.button(l,"自定义图标 · 添加快捷方式",()->HomeUi.launch(a,new Intent(a,IconPanel.class)));
  HomeUi.button(l,"Christina Launcher · 先预览",()->HomeUi.launch(a,new Intent(a,ChristinaHome.class)));
  HomeUi.button(l,"系统默认桌面设置",()->HomeUi.launch(a,new Intent(Settings.ACTION_HOME_SETTINGS)));
  l.addView(HomeUi.body(a,"所有入口都可单独使用，不会自动替换 OriginOS 桌面。"));
  ScrollView sv=new ScrollView(a);sv.addView(l);
  new AlertDialog.Builder(a).setTitle("桌面与壁纸").setView(sv).setPositiveButton("关闭",null).show();
 }
 static void pinWidget(Activity a){
  AppWidgetManager m=AppWidgetManager.getInstance(a);
  if(m.isRequestPinAppWidgetSupported()){
   try{ if(m.requestPinAppWidget(new ComponentName(a,ChristinaWidget.class),null,null))return; }catch(Exception ignored){}
  }
  new AlertDialog.Builder(a).setTitle("在桌面手动添加").setMessage("返回原生桌面，长按空白处，在组件列表选择「Christina 自定义组件」。系统不允许应用直接替你添加组件。").setPositiveButton("知道了",null).show();
 }
 static void chooseHome(Activity a){
  RoleManager rm=a.getSystemService(RoleManager.class);
  if(rm!=null&&rm.isRoleAvailable(RoleManager.ROLE_HOME)&&!rm.isRoleHeld(RoleManager.ROLE_HOME)){
   HomeUi.launch(a,rm.createRequestRoleIntent(RoleManager.ROLE_HOME));
  }else HomeUi.launch(a,new Intent(Settings.ACTION_HOME_SETTINGS));
 }
}
