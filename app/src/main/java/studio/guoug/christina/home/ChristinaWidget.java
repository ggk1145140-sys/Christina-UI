package studio.guoug.christina.home;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;

import android.graphics.*;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.*;
import android.view.View;
import android.widget.RemoteViews;
import java.text.DateFormat;
import java.util.*;
import studio.guoug.christina.R;

public final class ChristinaWidget extends AppWidgetProvider {
 static final String[] MODES={"数字时钟","模拟时钟","日期","月历","电池状态","音乐控制","专辑封面","角色图片","角色语录","应用快捷启动","倒计时","待办事项","自定义文本","组合信息卡","本地 LRC 歌词"};
 static final String ACT="studio.guoug.christina.home.WIDGET_COMMAND";
 static SharedPreferences config(Context c){return c.getSharedPreferences("christina_widgets",Context.MODE_PRIVATE);}
 static String key(int id,String name){return id+"."+name;}
 static int mode(Context c,int id){return Math.max(0,Math.min(MODES.length-1,config(c).getInt(key(id,"mode"),0)));}
 static MediaController media(Context c){
  try{
   MediaSessionManager mm=c.getSystemService(MediaSessionManager.class);
   List<MediaController> list=mm.getActiveSessions(new ComponentName(c,"studio.guoug.christina.overlay.IslandNotificationListener"));
   for(MediaController m:list){PlaybackState s=m.getPlaybackState();if(s!=null&&s.getState()==PlaybackState.STATE_PLAYING)return m;}
   return list.isEmpty()?null:list.get(0);
  }catch(Exception e){return null;}
 }
 public static void refreshMusic(Context c){
  AppWidgetManager m=AppWidgetManager.getInstance(c);int[] ids=m.getAppWidgetIds(new ComponentName(c,ChristinaWidget.class));
  for(int id:ids){int mode=mode(c,id);if(mode==5||mode==6||mode==14||mode==13&&WidgetGrid.has(config(c).getString(key(id,"grid"),WidgetGrid.DEFAULT),"music"))update(c,m,id);}
 }
 private static MediaMetadata metadata(MediaController c){try{return c==null?null:c.getMetadata();}catch(Exception e){return null;}}
 private static String mediaText(MediaMetadata m){
  if(m==null)return "没有可读取的系统媒体会话";
  String title=m.getString(MediaMetadata.METADATA_KEY_TITLE),artist=m.getString(MediaMetadata.METADATA_KEY_ARTIST);
  if(title==null)title=m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
  if(title==null)title="当前媒体未提供标题";
  return HomeUi.tidy(title+(artist==null?"":" · "+artist),130);
 }
 private static Bitmap artwork(MediaMetadata m){
  if(m==null)return null;
  Bitmap b=m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
  if(b==null)b=m.getBitmap(MediaMetadata.METADATA_KEY_ART);
  if(b==null)b=m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
  if(b==null)return null;
  int max=Math.max(b.getWidth(),b.getHeight());return max>220?Bitmap.createScaledBitmap(b,Math.max(1,b.getWidth()*220/max),Math.max(1,b.getHeight()*220/max),true):b;
 }
 private static Bitmap cardBitmap(int rgba){
  Bitmap b=Bitmap.createBitmap(120,76,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(rgba);c.drawRoundRect(2,2,118,74,13,13,p);
  p.setColor(0x55e6d5ff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);c.drawRoundRect(2,2,118,74,13,13,p);
  return b;
 }
 private static Bitmap monthBitmap(Calendar now){
  Bitmap b=Bitmap.createBitmap(294,168,Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  p.setTextSize(21);p.setTextAlign(Paint.Align.CENTER);p.setColor(0xffeee5fa);
  String[] wd=new java.text.DateFormatSymbols(Locale.getDefault()).getShortWeekdays();
  for(int j=0;j<7;j++){String v=wd[(j+1)%7+1];if(v.length()>2)v=v.substring(v.length()-1);c.drawText(v,j*42+21,18,p);}
  Calendar first=(Calendar)now.clone();first.set(Calendar.DAY_OF_MONTH,1);int offset=(first.get(Calendar.DAY_OF_WEEK)+5)%7;
  for(int n=1;n<=now.getActualMaximum(Calendar.DAY_OF_MONTH);n++){
   int q=offset+n-1;float x=(q%7)*42+21,y=(q/7)*24+41;
   if(n==now.get(Calendar.DAY_OF_MONTH)){p.setColor(0xffc8b8e8);c.drawCircle(x,y-7,13,p);p.setColor(0xff23192f);}else p.setColor(0xfff8efff);
   c.drawText(Integer.toString(n),x,y,p);
  }return b;
 }
 static PendingIntent command(Context c,int id,String op){
  Intent i=new Intent(c,ChristinaWidget.class).setAction(ACT).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).putExtra("op",op);
  i.setData(android.net.Uri.parse("christina://widget/"+id+"/"+op));
  return PendingIntent.getBroadcast(c,id,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
 static void update(Context c,AppWidgetManager m,int id){
  SharedPreferences p=config(c);int kind=mode(c,id);
  RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.home_widget_card);
  String userTitle=p.getString(key(id,"title"),"");
  v.setTextViewText(R.id.home_widget_title,userTitle.isEmpty()?MODES[kind]:userTitle);
  v.setImageViewBitmap(R.id.home_widget_tint,cardBitmap(p.getInt(key(id,"color"),0x00282433)));
  Intent editor=new Intent(c,WidgetSetup.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);
  editor.setData(android.net.Uri.parse("christina://widget/setup/"+id));
  PendingIntent edit=PendingIntent.getActivity(c,id,editor,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  v.setOnClickPendingIntent(R.id.home_widget_root,edit);v.setOnClickPendingIntent(R.id.home_widget_title,edit);v.setOnClickPendingIntent(R.id.home_widget_body,edit);
  v.setViewVisibility(R.id.home_widget_clock,kind==0?View.VISIBLE:View.GONE);
  v.setViewVisibility(R.id.home_widget_analog,kind==1?View.VISIBLE:View.GONE);
  v.setViewVisibility(R.id.home_grid,View.GONE);v.setViewVisibility(R.id.home_widget_timer,View.GONE);v.setViewVisibility(R.id.home_widget_controls,View.GONE);v.setViewVisibility(R.id.home_widget_image,View.GONE);
  boolean show=false;String value="";
  switch(kind){
  case 2:value=DateFormat.getDateInstance(DateFormat.FULL).format(new Date());show=true;break;
  case 3:{Calendar t=Calendar.getInstance();value=new java.text.SimpleDateFormat("yyyy 年 M 月",Locale.getDefault()).format(t.getTime());
      v.setTextViewText(R.id.home_widget_title,userTitle.isEmpty()?value:userTitle);
      v.setImageViewBitmap(R.id.home_widget_image,monthBitmap(t));v.setViewVisibility(R.id.home_widget_image,View.VISIBLE);
      break;}
  case 4:{BatteryManager battery=c.getSystemService(BatteryManager.class);int q=battery==null?-1:battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
     value=q>=0&&q<=100?q+"%"+(battery.isCharging()?" · 正在充电":""):"系统未提供电量";show=true;break;}
  case 5:case 6:{
    MediaController mc=media(c);MediaMetadata mm=metadata(mc);value=mediaText(mm);show=true;
    if(kind==6){
      Bitmap b=artwork(mm);
      if(b!=null){v.setImageViewBitmap(R.id.home_widget_image,b);v.setViewVisibility(R.id.home_widget_image,View.VISIBLE);}
    }else if(mc!=null){
      v.setViewVisibility(R.id.home_widget_controls,View.VISIBLE);
      v.setOnClickPendingIntent(R.id.home_widget_prev,command(c,id,"prev"));
      v.setOnClickPendingIntent(R.id.home_widget_play,command(c,id,"play"));
      v.setOnClickPendingIntent(R.id.home_widget_next,command(c,id,"next"));
    }break;}
  case 7:{Bitmap b=HomeMedia.decode(c,HomeMedia.file(c,"widget_img_"+id),250);if(b==null)b=HomeMedia.character(c,220);
    if(b!=null){v.setImageViewBitmap(R.id.home_widget_image,b);v.setViewVisibility(R.id.home_widget_image,View.VISIBLE);}
    else {value="点击配置并选择图片";show=true;}break;}
  case 8:value=p.getString(key(id,"text"),"今天也按自己的节奏来。"); if(value.isEmpty())value="今天也按自己的节奏来。";show=true;break;
  case 9:{ComponentName cc=ComponentName.unflattenFromString(p.getString(key(id,"app"),""));show=true;value=p.getString(key(id,"appLabel"),"选择一个应用");
    if(LocalApps.available(c,cc)){PendingIntent open=PendingIntent.getActivity(c,id+54321,LocalApps.target(cc),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
      v.setOnClickPendingIntent(R.id.home_widget_body,open);}break;}
  case 10:{long due=p.getLong(key(id,"due"),0), remaining=due-System.currentTimeMillis();show=remaining<=0; value=due==0?"点组件设置倒计时":"倒计时已结束";
    if(remaining>0){v.setChronometer(R.id.home_widget_timer,SystemClock.elapsedRealtime()+remaining,null,true);
      v.setChronometerCountDown(R.id.home_widget_timer,true);v.setViewVisibility(R.id.home_widget_timer,View.VISIBLE);}break;}
  case 11:{boolean done=p.getBoolean(key(id,"done"),false);value=(done?"✓ ":"○ ")+p.getString(key(id,"text"),""); if(value.length()<=2)value="在组件设置里添加待办";show=true;
      v.setOnClickPendingIntent(R.id.home_widget_body,command(c,id,"toggle"));break;}
  case 12:value=p.getString(key(id,"text"),"");if(value.isEmpty())value="点击配置自定义文字";show=true;break;
  case 13:WidgetGrid.fill(c,v,id,p,edit);break;
  case 14:value=LocalLyrics.line(c,id,media(c));show=true;
   v.setTextViewText(R.id.home_widget_title,userTitle.isEmpty()?"本地歌词 · 点正文刷新":userTitle);
   v.setOnClickPendingIntent(R.id.home_widget_body,command(c,id,"refresh"));break;
  }
  v.setViewVisibility(R.id.home_widget_body,show?View.VISIBLE:View.GONE);v.setTextViewText(R.id.home_widget_body,value);
  m.updateAppWidget(id,v);
 }
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids)update(c,m,id);}
 @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle b){update(c,m,id);}
 @Override public void onDeleted(Context c,int[] ids){
  SharedPreferences p=config(c);SharedPreferences.Editor e=p.edit();
  for(int id:ids){for(String name:p.getAll().keySet())if(name.startsWith(id+"."))e.remove(name);HomeMedia.file(c,"widget_img_"+id).delete();HomeMedia.file(c,"widget_lrc_"+id).delete();}
  e.apply();
 }
 static boolean known(Context c,AppWidgetManager m,int id){AppWidgetProviderInfo i=m.getAppWidgetInfo(id);return i!=null&&new ComponentName(c,ChristinaWidget.class).equals(i.provider);}
 @Override public void onReceive(Context c,Intent i){
  super.onReceive(c,i);if(!ACT.equals(i.getAction()))return;
  int id=i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,0);
  AppWidgetManager m=AppWidgetManager.getInstance(c);if(!known(c,m,id))return;
  String op=i.getStringExtra("op");int kind=mode(c,id);if(op==null)return;
  if(op.equals("toggle")&&(kind==11||kind==13&&WidgetGrid.has(config(c).getString(key(id,"grid"),WidgetGrid.DEFAULT),"todo"))){SharedPreferences p=config(c);p.edit().putBoolean(key(id,"done"),!p.getBoolean(key(id,"done"),false)).apply();}
  else if(kind==5){
   MediaController mc=media(c);
   try{
    if(mc!=null){
     PlaybackState state=mc.getPlaybackState();long action=state==null?0:state.getActions();
     MediaController.TransportControls t=mc.getTransportControls();
     if(op.equals("prev")&&(action&PlaybackState.ACTION_SKIP_TO_PREVIOUS)!=0)t.skipToPrevious();
     if(op.equals("next")&&(action&PlaybackState.ACTION_SKIP_TO_NEXT)!=0)t.skipToNext();
     if(op.equals("play")&&state!=null){
      if(state.getState()==PlaybackState.STATE_PLAYING&&(action&(PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE))!=0)t.pause();
      else if((action&(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PLAY_PAUSE))!=0)t.play();
     }
    }
   }catch(Exception ignored){}
  }
  update(c,m,id);
 }
}
