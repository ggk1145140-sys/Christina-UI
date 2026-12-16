package studio.guoug.christina;

import android.animation.ValueAnimator;
import android.content.*;
import android.graphics.*;
import android.os.BatteryManager;
import android.view.*;
import java.text.*;
import java.util.*;

final class ThemePreview extends View {
 final SharedPreferences p;
 final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 final GlassRenderer glass=new GlassRenderer();
 Layout layout;
 boolean editable,grid;
 int choice=-1;
 final LinkedHashSet<Integer> group=new LinkedHashSet<>();
 final Map<Integer,float[]> dragOrigins=new LinkedHashMap<>();
 interface Action {void run(String name);}
 Action onAction;
 private String lastAction="none";
 private boolean previewMoved;
 private final android.util.LruCache<String,Bitmap> layerImages=new android.util.LruCache<>(4);
 float dx,dy,originX,originY,tx,ty,touch=.0f;
 Runnable onSelect,onStart,onEnd;
 private Bitmap bg,character,custom;
 private ValueAnimator pulse;
 private boolean moving;
 private final Runnable refreshTime=new Runnable(){
   @Override public void run(){if(isShown()){invalidate();postDelayed(this,60000-System.currentTimeMillis()%60000);}}
 };
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();postDelayed(refreshTime,60000-System.currentTimeMillis()%60000);}
 @Override protected void onDetachedFromWindow(){removeCallbacks(refreshTime);if(pulse!=null)pulse.cancel();super.onDetachedFromWindow();}

 private int accent,second,bgColor,theme;
 private final RectF device=new RectF();
 ThemePreview(Context c,Layout l,boolean edit){super(c);p=Themes.prefs(c);layout=l;editable=edit;grid=p.getBoolean("editor_grid",true);refreshAssets();setContentDescription("实时主题预览 / Interactive theme preview");}
 void refreshAssets(){
   accent=Themes.accent(getContext()); theme=Themes.index(p.getString("theme","dream"));second=p.getInt("secondary",Themes.SECOND[theme]);
   bgColor=p.getInt("background",Themes.BG[theme]);
   character=Themes.character(getContext());custom=Themes.backdrop(getContext());bg=null;invalidate();
 }
 void bind(Layout l){layout=l;invalidate();}
 @Override protected void onSizeChanged(int w,int h,int ow,int oh){bg=null;super.onSizeChanged(w,h,ow,oh);}
 private void backdrop(){
   int w=getWidth(),h=getHeight();if(w<2||h<2)return;if(bg!=null)return;
   bg=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
   Canvas t=new Canvas(bg);brush.setAlpha(255);
   int top=GlassRenderer.mix(bgColor,accent,theme==1?.13f:.28f);
   int bottom=GlassRenderer.mix(bgColor,second,theme==1?.32f:.58f);
   brush.setShader(new LinearGradient(0,0,w*.3f,h,new int[]{top,bgColor,bottom},new float[]{0,.56f,1},Shader.TileMode.CLAMP));t.drawPaint(brush);brush.setShader(null);
   if(custom!=null){cover(t,custom,new RectF(0,0,w,h),brush);}
   else{
     for(int i=0;i<3;i++){
       float x=w*(.15f+.31f*i),y=h*(.33f+.18f*(i%2)),r=w*(.39f-.037f*i);
       brush.setShader(new RadialGradient(x,y,r,new int[]{GlassRenderer.alpha(i==1?second:accent,.43f),GlassRenderer.alpha(i==1?second:accent,0)},null,Shader.TileMode.CLAMP));
       t.drawCircle(x,y,r,brush);brush.setShader(null);
     }
     for(int j=0;j<46;j++){
       float x=(.08f+((j*71)%97)/115f)*w,y=(.05f+((j*89)%131)/150f)*h;
       brush.setColor(GlassRenderer.alpha(0xffffffff,j%5==0?.60f:.22f));
       float r=w*(j%5==0?.005f:.0022f);
       t.drawCircle(x,y,r,brush);
     }
   }
 }
 @Override public void onDraw(Canvas c){
   super.onDraw(c);float unit=getResources().getDisplayMetrics().density;int w=getWidth(),h=getHeight();
   if(w<2||h<2)return;backdrop();device.set(unit*3,unit*3,w-unit*3,h-unit*3);
   Path pp=new Path();pp.addRoundRect(device,unit*28,unit*28,Path.Direction.CW);
   c.save();c.clipPath(pp);brush.setColor(0xffffffff);brush.setAlpha(255);brush.setShader(null);if(bg!=null)c.drawBitmap(bg,0,0,brush);
   GlassRenderer.Style style=new GlassRenderer.Style(p);String perf=p.getString("performance","balanced");
   if(editable&&grid){
     brush.setStrokeWidth(1f);brush.setColor(0x33ffffff);for(int i=1;i<5;i++){float x=w*i/5f;float y=h*i/5f;c.drawLine(x,0,x,h,brush);c.drawLine(0,y,w,y,brush);}
   }
   for(int i=0;i<layout.layers.size();i++){Layout.Layer l=layout.layers.get(i);RectF r=rect(l);c.save();c.rotate(l.rotation,r.centerX(),r.centerY());
     brush.setAlpha(255);brush.setStyle(Paint.Style.FILL);
     int color=l.color==0?Color.WHITE:l.color;
     int ink=GlassRenderer.alpha(color,l.opacity);
     switch(l.type){
       case "character","image":
         Bitmap bm=l.type.equals("character")?character:layerBitmap(l);
         if(bm!=null){brush.setColor(0xffffffff);brush.setAlpha((int)(l.opacity*255));contain(c,bm,r,brush);}
         else if(l.type.equals("character")){crest(c,r,accent,l.opacity);}
         break;
       case "glass":
         glass.pane(c,r,bg,l.color==0?accent:color,style,unit,l.opacity,perf,tx,ty,touch);break;
       case "clock":
         label(c,new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date()),r,ink,w*.174f*l.scale,true);break;
       case "date":
         label(c,new SimpleDateFormat("EEE · MM/dd",Locale.getDefault()).format(new Date()),r,ink,w*.064f*l.scale,false);break;
       case "battery":
         BatteryManager b=getContext().getSystemService(BatteryManager.class);
         int v=b==null?-1:b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
         label(c,v>=0&&v<=100?v+"%":"—",r,ink,w*.078f*l.scale,true);break;
       case "shape":
         brush.setColor(ink);
         if(l.shape.equals("circle"))c.drawOval(r,brush);
         else if(l.shape.equals("diamond")){Path d=new Path();d.moveTo(r.centerX(),r.top);d.lineTo(r.right,r.centerY());d.lineTo(r.centerX(),r.bottom);d.lineTo(r.left,r.centerY());d.close();c.drawPath(d,brush);}
         else if(l.shape.equals("rectangle"))c.drawRect(r,brush);
         else c.drawRoundRect(r,unit*12,unit*12,brush);
         break;
       case "divider":
         brush.setStrokeWidth(Math.max(1f,unit*l.scale));brush.setColor(ink);c.drawLine(r.left,r.centerY(),r.right,r.centerY(),brush);break;
       case "progress","ring":
         float val=fraction(l);brush.setColor(GlassRenderer.alpha(color,l.opacity*.24f));
         if(l.type.equals("ring")){
            brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(Math.max(2,unit*3*l.scale));brush.setStrokeCap(Paint.Cap.ROUND);c.drawOval(r,brush);
            if(val>=0){brush.setColor(ink);c.drawArc(r,-90,360*val,false,brush);}brush.setStyle(Paint.Style.FILL);
         }else{
            c.drawRoundRect(r,unit*4,unit*4,brush);if(val>=0){brush.setColor(ink);c.drawRoundRect(new RectF(r.left,r.top,r.left+r.width()*val,r.bottom),unit*4,unit*4,brush);}
         }break;
       case "button":
         glass.pane(c,r,bg,accent,style,unit,l.opacity,perf,tx,ty,touch);label(c,l.text,r,ink,w*.055f*l.scale,false);break;
       case "data":
         label(c,display(l),r,ink,w*.074f*l.scale,false);break;
       default:label(c,l.text,r,ink,w*.074f*l.scale,!l.type.equals("icon"));
     }
     if(editable&&(i==choice||group.contains(i))){
       brush.setStrokeWidth(unit*1.3f);brush.setColor(0xffeadcff);brush.setStyle(Paint.Style.STROKE);
       c.drawRoundRect(r,unit*8,unit*8,brush);brush.setStyle(Paint.Style.FILL);
     }
     c.restore();
   }
   c.restore();brush.setColor(0x63ffffff);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(unit*1.4f);c.drawRoundRect(device,unit*28,unit*28,brush);brush.setStyle(Paint.Style.FILL);
 }
 private RectF rect(Layout.Layer l){
   float w=getWidth(),h=getHeight();float rx=w*.43f*l.scale, ry=h*.069f*l.scale;
   if(l.type.equals("character")||l.type.equals("image")){rx=w*.49f*l.scale;ry=h*.46f*l.scale;}
   else if(l.type.equals("glass")){rx=w*.46f*l.scale;ry=h*.074f*l.scale;}
   else if(l.type.equals("text")||l.type.equals("data")){rx=w*.39f*l.scale;ry=h*.055f*l.scale;}
   else if(l.type.equals("progress")){rx=w*.37f*l.scale;ry=h*.010f*l.scale;}
   else if(l.type.equals("ring")){rx=w*.12f*l.scale;ry=rx;}
   else if(l.type.equals("divider")){rx=w*.41f*l.scale;ry=h*.020f*l.scale;}
   else if(l.type.equals("shape")){rx=w*.28f*l.scale;ry=l.shape.equals("circle")?rx:h*.092f*l.scale;}
   else if(l.type.equals("icon")){rx=w*.10f*l.scale;ry=rx;}
   else if(l.type.equals("button")){rx=w*.35f*l.scale;ry=h*.057f*l.scale;}
   return new RectF(w*l.x-rx,h*l.y-ry,w*l.x+rx,h*l.y+ry);
 }
 private Bitmap layerBitmap(Layout.Layer l){
   if(l.ref.isEmpty())return custom;Bitmap got=layerImages.get(l.ref);
   if(got==null){got=Themes.layerBitmap(getContext(),l.ref);if(got!=null)layerImages.put(l.ref,got);}
   return got;
 }
 static boolean hit(RectF r,float angle,float x,float y){
   float rad=(float)Math.toRadians(-angle),dx=x-r.centerX(),dy=y-r.centerY();
   return r.contains(r.centerX()+dx*(float)Math.cos(rad)-dy*(float)Math.sin(rad),r.centerY()+dx*(float)Math.sin(rad)+dy*(float)Math.cos(rad));
 }
 private int battery(){
   BatteryManager b=getContext().getSystemService(BatteryManager.class);int q=b==null?-1:b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
   return q>=0&&q<=100?q:-1;
 }
 private float fraction(Layout.Layer l){
   Calendar cal=Calendar.getInstance();
   return switch(l.source){case "manual"->l.value;case "time","day"->(cal.get(Calendar.HOUR_OF_DAY)*60+cal.get(Calendar.MINUTE))/1440f;default->battery()/100f;};
 }
 private String display(Layout.Layer l){
   return switch(l.source){
     case "time"->new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date());
     case "date","day"->new SimpleDateFormat("EEE · MM/dd",Locale.getDefault()).format(new Date());
     case "theme"->Themes.NAMES[theme];
     case "charge"->{BatteryManager b=getContext().getSystemService(BatteryManager.class);yield b==null?"—":b.isCharging()?"⚡":"—";}
     case "music","artist","playing"->media(l.source);
     case "manual"->Math.round(l.value*100)+"%";
     default->{int n=battery();yield n<0?"—":n+"%";}
   };
 }
 private long lastMediaRead=-1;private String mediaTitle="—",mediaArtist="—",mediaPlaying="—";
 private String media(String selector){
   // Never query private services on every frame. The platform callback path is used by the actual island;
   // studio text uses a throttled local read only while one of these variables is present.
   long n=android.os.SystemClock.elapsedRealtime();
   if(lastMediaRead<0||n-lastMediaRead>=2500){
     lastMediaRead=n;mediaTitle=mediaArtist=mediaPlaying="—";
     try{
       android.media.session.MediaSessionManager manager=getContext().getSystemService(android.media.session.MediaSessionManager.class);
       ComponentName listener=new ComponentName(getContext(),"studio.guoug.christina.overlay.IslandNotificationListener");
       List<android.media.session.MediaController> active=manager.getActiveSessions(listener);
       if(!active.isEmpty()){
         android.media.session.MediaController c=active.get(0);android.media.MediaMetadata m=c.getMetadata();
         if(m!=null){
           String t=m.getString(android.media.MediaMetadata.METADATA_KEY_TITLE),a=m.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
           if(t!=null)mediaTitle=t;if(a!=null)mediaArtist=a;
         }
         android.media.session.PlaybackState ps=c.getPlaybackState();
         if(ps!=null)mediaPlaying=ps.getState()==android.media.session.PlaybackState.STATE_PLAYING?"▶":"Ⅱ";
       }
     }catch(RuntimeException ignored){}
   }
   return selector.equals("music")?mediaTitle:selector.equals("artist")?mediaArtist:mediaPlaying;
 }
 private void setDrag(float deltaX,float deltaY){
   float minX=-1,maxX=1,minY=-1,maxY=1;
   for(float[] anchor:dragOrigins.values()){
     minX=Math.max(minX,-anchor[0]);maxX=Math.min(maxX,1-anchor[0]);
     minY=Math.max(minY,-anchor[1]);maxY=Math.min(maxY,1-anchor[1]);
   }
   deltaX=Math.max(minX,Math.min(maxX,deltaX));deltaY=Math.max(minY,Math.min(maxY,deltaY));
   for(Map.Entry<Integer,float[]> e:dragOrigins.entrySet()){
     Layout.Layer q=layout.layers.get(e.getKey());q.x=e.getValue()[0]+deltaX;q.y=e.getValue()[1]+deltaY;
   }
 }
 private void label(Canvas c,String text,RectF r,int color,float size,boolean serif){
   if(text==null||text.isEmpty())return;brush.setTypeface(serif?Typeface.create("serif",Typeface.NORMAL):Typeface.create("sans-serif",Typeface.NORMAL));
   brush.setTextSize(Math.max(1,size));float length=brush.measureText(text);
   if(length>r.width()&&length>0)brush.setTextSize(size*r.width()/length);
   brush.setTextAlign(Paint.Align.CENTER);brush.setColor(color);c.drawText(text,r.centerX(),r.centerY()-(brush.ascent()+brush.descent())*.5f,brush);
 }
 private void crest(Canvas c,RectF r,int col,float opacity){
   float x=r.centerX(),y=r.centerY(),z=Math.min(r.width(),r.height())*.32f;Path p=new Path();
   p.moveTo(x,y-z);p.quadTo(x+z*.11f,y-z*.14f,x+z,y);p.quadTo(x+z*.14f,y+z*.11f,x,y+z);
   p.quadTo(x-z*.11f,y+z*.14f,x-z,y);p.quadTo(x-z*.14f,y-z*.11f,x,y-z);p.close();
   brush.setColor(GlassRenderer.alpha(col,opacity*.84f));c.drawPath(p,brush);brush.setColor(GlassRenderer.alpha(0xffffffff,opacity*.62f));c.drawCircle(x,y,z*.16f,brush);
 }
 @Override public boolean onTouchEvent(android.view.MotionEvent ev){
   switch(ev.getActionMasked()){
     case MotionEvent.ACTION_DOWN:
       tx=ev.getX();ty=ev.getY();dx=tx;dy=ty; moving=false;previewMoved=false;lastAction="none";dragOrigins.clear();
       int found=-1;
       for(int i=layout.layers.size()-1;i>=0;i--){
         Layout.Layer l=layout.layers.get(i);if((editable||l.type.equals("button"))&&hit(rect(l),l.rotation,tx,ty)){found=i;break;}
       }
       if(editable) {
         choice=found;
         if(choice>=0){
           if(!group.isEmpty()&&!group.contains(choice))group.clear();
           Layout.Layer l=layout.layers.get(choice);originX=l.x;originY=l.y;
           if(group.isEmpty())dragOrigins.put(choice,new float[]{l.x,l.y});
           else for(int i:group){Layout.Layer g=layout.layers.get(i);dragOrigins.put(i,new float[]{g.x,g.y});}
           getParent().requestDisallowInterceptTouchEvent(true);
         }else group.clear();
         if(onSelect!=null)onSelect.run();
       }else if(found>=0)lastAction=layout.layers.get(found).action;
       if(pulse!=null)pulse.cancel();float f=Spring.speed(getContext());
       if(f>0){pulse=ValueAnimator.ofFloat(1,0);pulse.setDuration((long)(550/f));pulse.addUpdateListener(a->{touch=(Float)a.getAnimatedValue();invalidate();});pulse.start();}
       invalidate();return true;
     case MotionEvent.ACTION_MOVE:
       float x=ev.getX()-dx,y=ev.getY()-dy;
       if(Math.hypot(x,y)>5)previewMoved=true;
       if(editable&&choice>=0){
         if(!moving&&previewMoved){moving=true;if(onStart!=null)onStart.run();}
         if(moving){setDrag(x/getWidth(),y/getHeight());invalidate();}
       } return true;
     case MotionEvent.ACTION_UP:
     case MotionEvent.ACTION_CANCEL:
       if(moving&&choice>=0){if(grid){Layout.Layer l=layout.layers.get(choice);setDrag(Math.round(l.x*20)/20f-originX,Math.round(l.y*20)/20f-originY);} if(onEnd!=null)onEnd.run();}
       else if(!editable&&!previewMoved&&onAction!=null&&!lastAction.equals("none")&&ev.getActionMasked()==MotionEvent.ACTION_UP)onAction.run(lastAction);
       if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);moving=false;invalidate();performClick();return true;
   }return super.onTouchEvent(ev);
 }
 @Override public boolean performClick(){super.performClick();return true;}
 private static float clamp(float v){return Math.min(.97f,Math.max(.03f,v));}
 private static void cover(Canvas c,Bitmap b,RectF d,Paint p){float z=Math.max(d.width()/b.getWidth(),d.height()/b.getHeight());float w=b.getWidth()*z/2,h=b.getHeight()*z/2;c.drawBitmap(b,null,new RectF(d.centerX()-w,d.centerY()-h,d.centerX()+w,d.centerY()+h),p);}
 private static void contain(Canvas c,Bitmap b,RectF d,Paint p){float z=Math.min(d.width()/b.getWidth(),d.height()/b.getHeight());float w=b.getWidth()*z/2,h=b.getHeight()*z/2;c.drawBitmap(b,null,new RectF(d.centerX()-w,d.centerY()-h,d.centerX()+w,d.centerY()+h),p);}
}
