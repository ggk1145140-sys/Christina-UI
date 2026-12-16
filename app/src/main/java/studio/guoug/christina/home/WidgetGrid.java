package studio.guoug.christina.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import studio.guoug.christina.R;
import java.util.*;

final class WidgetGrid {
 private WidgetGrid(){}
 static final String[] IDS={"clock","date","battery","meter","music","photo","text","todo","timer","app","empty"};
 static final String[] NAMES={"时钟","日期","电量","电量进度","曲名","角色图","自定义文字","待办","倒计时","应用按钮","留空"};
 static final String DEFAULT="clock,date,battery,text";
 static final int[] T={R.id.home_grid_text0,R.id.home_grid_text1,R.id.home_grid_text2,R.id.home_grid_text3};
 static final int[] C={R.id.home_grid_clock0,R.id.home_grid_clock1,R.id.home_grid_clock2,R.id.home_grid_clock3};
 static final int[] I={R.id.home_grid_image0,R.id.home_grid_image1,R.id.home_grid_image2,R.id.home_grid_image3};
 static final int[] M={R.id.home_grid_timer0,R.id.home_grid_timer1,R.id.home_grid_timer2,R.id.home_grid_timer3};
 static final int[] CELL={R.id.home_grid_cell0,R.id.home_grid_cell1,R.id.home_grid_cell2,R.id.home_grid_cell3};
 static String[] parse(String s){
  String[] a=s==null?new String[0]:s.split(",",-1);if(a.length!=4)return DEFAULT.split(",");
  for(String id:a)if(!Arrays.asList(IDS).contains(id))return DEFAULT.split(",");
  return a;
 }
 static boolean has(String grid,String op){return Arrays.asList(parse(grid)).contains(op);}
 private static String name(String k){int i=Arrays.asList(IDS).indexOf(k);return NAMES[Math.max(0,i)];}
 static void edit(Activity a,String start,java.util.function.Consumer<String> commit){
  LinearLayout body=HomeUi.col(a);body.setPadding(HomeUi.dp(a,10),HomeUi.dp(a,4),HomeUi.dp(a,10),HomeUi.dp(a,6));
  body.addView(HomeUi.body(a,"点选格子设置内容；长按拖到另一个格子可交换位置。"));
  final String[][] state={parse(start)};
  final TextView[] cells=new TextView[4];final Runnable[] redraw={null};
  ArrayDeque<String[]> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
  java.util.function.Consumer<String[]> record=newValue->{
   if(Arrays.equals(newValue,state[0]))return;
   undo.push(state[0].clone());if(undo.size()>30)undo.removeLast();
   redo.clear();state[0]=newValue;redraw[0].run();
  };
  for(int row=0;row<2;row++){
   LinearLayout lane=new LinearLayout(a);body.addView(lane);
   for(int col=0;col<2;col++){
    final int n=row*2+col;
    TextView b=HomeUi.title(a,"",15);b.setGravity(Gravity.CENTER);b.setFocusable(true);
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,HomeUi.dp(a,60),1);p.setMargins(3,3,3,3);lane.addView(b,p);cells[n]=b;
    b.setOnClickListener(v->new AlertDialog.Builder(a).setTitle("格子 "+(n+1)).setItems(NAMES,(d,i)->{
      String[] next=state[0].clone();next[n]=IDS[i];record.accept(next);
     }).setCancelable(true).show());
    b.setOnLongClickListener(v->{android.content.ClipData d=android.content.ClipData.newPlainText("christina-slot",Integer.toString(n));return v.startDragAndDrop(d,new View.DragShadowBuilder(v),Integer.valueOf(n),0);});
    b.setOnDragListener((v,e)->{
     if(!(e.getLocalState() instanceof Integer))return false;
     switch(e.getAction()){
      case DragEvent.ACTION_DRAG_STARTED:return true;
      case DragEvent.ACTION_DRAG_ENTERED:b.setBackground(HomeUi.bg(0xff5c4774,0xffccb6e8,13,a));return true;
      case DragEvent.ACTION_DRAG_EXITED:case DragEvent.ACTION_DRAG_ENDED:redraw[0].run();return true;
      case DragEvent.ACTION_DROP:
       int x=(Integer)e.getLocalState();if(x>=0&&x<4&&x!=n){String[] next=state[0].clone();next[n]=state[0][x];next[x]=state[0][n];record.accept(next);}return true;
      default:return true;
     }
    });
   }
  }
  redraw[0]=()->{for(int j=0;j<4;j++){cells[j].setText(name(state[0][j]));cells[j].setBackground(HomeUi.bg(0xff332a42,0xff806c97,13,a));}};
  redraw[0].run();
  LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER);body.addView(row);
  addAction(a,row,"撤销",()->{if(!undo.isEmpty()){redo.push(state[0].clone());state[0]=undo.pop();redraw[0].run();}});
  addAction(a,row,"重做",()->{if(!redo.isEmpty()){undo.push(state[0].clone());state[0]=redo.pop();redraw[0].run();}});
  addAction(a,row,"恢复",()->record.accept(parse(DEFAULT)));
  new AlertDialog.Builder(a).setTitle("组合组件 · 2×2 网格").setView(body).setNegativeButton("取消",null)
    .setPositiveButton("应用布局",(d,j)->commit.accept(String.join(",",state[0]))).show();
 }
 private static void addAction(Activity a,LinearLayout row,String label,Runnable r){
  Button b=new Button(a);b.setText(label);b.setOnClickListener(v->r.run());row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
 }
 static void fill(Context c,RemoteViews v,int id,SharedPreferences p,PendingIntent edit){
  String[] model=parse(p.getString(ChristinaWidget.key(id,"grid"),DEFAULT));
  v.setViewVisibility(R.id.home_grid,View.VISIBLE);
  BatteryManager bat=c.getSystemService(BatteryManager.class);
  int battery=bat==null?-1:bat.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
  String body=p.getString(ChristinaWidget.key(id,"text"),"");
  for(int j=0;j<4;j++){
   v.setViewVisibility(T[j],View.VISIBLE);v.setViewVisibility(C[j],View.GONE);v.setViewVisibility(I[j],View.GONE);v.setViewVisibility(M[j],View.GONE);
   v.setOnClickPendingIntent(CELL[j],edit);
   String value="";
   switch(model[j]){
    case "clock":v.setViewVisibility(T[j],View.GONE);v.setViewVisibility(C[j],View.VISIBLE);break;
    case "date":value=java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(new Date());break;
    case "battery":value=battery>=0&&battery<=100?battery+"%":"未提供电量";break;
    case "meter":if(battery>=0&&battery<=100){v.setImageViewBitmap(I[j],meter(battery));v.setViewVisibility(T[j],View.GONE);v.setViewVisibility(I[j],View.VISIBLE);}else value="未提供电量";break;
    case "music":value=LocalLyrics.title(ChristinaWidget.media(c));if(value.isEmpty())value="无活动媒体";break;
    case "photo":{
     Bitmap b=HomeMedia.decode(c,HomeMedia.file(c,"widget_img_"+id),180);if(b==null)b=HomeMedia.character(c,150);
     if(b!=null){v.setImageViewBitmap(I[j],b);v.setViewVisibility(T[j],View.GONE);v.setViewVisibility(I[j],View.VISIBLE);}else value="选择角色图";break;}
    case "text":value=body.isEmpty()?"设置文字":body;break;
    case "todo":value=(p.getBoolean(ChristinaWidget.key(id,"done"),false)?"✓ ":"○ ")+(body.isEmpty()?"待办":body);
     v.setOnClickPendingIntent(CELL[j],ChristinaWidget.command(c,id,"toggle"));break;
    case "timer":{
     long due=p.getLong(ChristinaWidget.key(id,"due"),0),remaining=due-System.currentTimeMillis();
     if(remaining>0){v.setViewVisibility(T[j],View.GONE);v.setViewVisibility(M[j],View.VISIBLE);v.setChronometer(M[j],SystemClock.elapsedRealtime()+remaining,null,true);v.setChronometerCountDown(M[j],true);}
     else value=due==0?"设置计时":"已结束";break;}
    case "app":{
     ComponentName app=ComponentName.unflattenFromString(p.getString(ChristinaWidget.key(id,"app"),""));
     value=p.getString(ChristinaWidget.key(id,"appLabel"),"设置应用");
     if(LocalApps.available(c,app))v.setOnClickPendingIntent(CELL[j],PendingIntent.getActivity(c,id*7+j,LocalApps.target(app),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
     break;}
   }
   v.setTextViewText(T[j],value);
  }
 }
 private static Bitmap meter(int amount){
  Bitmap b=Bitmap.createBitmap(140,63,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xff544961);c.drawRoundRect(10,27,130,44,8,8,p);
  p.setColor(0xffc8b8e8);if(amount>0)c.drawRoundRect(10,27,10+1.2f*amount,44,8,8,p);
  p.setTextSize(20);p.setTextAlign(Paint.Align.CENTER);p.setColor(Color.WHITE);c.drawText(amount+"%",70,20,p);
  return b;
 }
}
