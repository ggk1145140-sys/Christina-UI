package studio.guoug.christina.home;

import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaPlayer;
import android.os.*;
import android.service.wallpaper.WallpaperService;
import android.view.*;

public final class ChristinaWallpaper extends WallpaperService {
 @Override public Engine onCreateEngine(){return new Scene();}
 private final class Scene extends Engine implements Choreographer.FrameCallback,SharedPreferences.OnSharedPreferenceChangeListener,Drawable.Callback{
  final SharedPreferences p=HomeUi.prefs(ChristinaWallpaper.this);
  final Handler handler=new Handler(Looper.getMainLooper());
  final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  boolean visible,ready,posted,dead,video,prepared,videoError;
  int w,h;float parallax=.5f,tx,ty;long last,started=SystemClock.uptimeMillis(),tap=-5000;
  Drawable bg; Bitmap character, themeAsset;MediaPlayer player;
  int seqCount; final android.util.LruCache<Integer,Bitmap> frameCache=new android.util.LruCache<>(5);
  @Override public void onCreate(SurfaceHolder h){super.onCreate(h);setTouchEventsEnabled(true);p.registerOnSharedPreferenceChangeListener(this);reload();}
  @Override public void onSurfaceChanged(SurfaceHolder sh,int f,int width,int height){super.onSurfaceChanged(sh,f,width,height);w=width;h=height;ready=true;if(video)prepare();frame();}
  @Override public void onSurfaceDestroyed(SurfaceHolder sh){ready=false;stopFrames();drop();super.onSurfaceDestroyed(sh);}
  @Override public void onVisibilityChanged(boolean value){
   visible=value;
   if(value){last=0;prepare();if(prepared&&player!=null)try{player.start();}catch(Exception ignored){}
    if(bg instanceof AnimatedImageDrawable && !isReduced())((AnimatedImageDrawable)bg).start();
    frame();
   }else{
    stopFrames();if(player!=null&&prepared)try{player.pause();}catch(Exception ignored){}
    if(bg instanceof AnimatedImageDrawable)((AnimatedImageDrawable)bg).stop();
   }
  }
  @Override public void onDestroy(){dead=true;visible=false;stopFrames();handler.removeCallbacksAndMessages(null);drop();p.unregisterOnSharedPreferenceChangeListener(this);if(bg!=null)bg.setCallback(null);super.onDestroy();}
  @Override public void onOffsetsChanged(float x,float y,float xs,float ys,int xp,int yp){parallax=x;frame();}
  @Override public void onTouchEvent(MotionEvent e){if(e.getActionMasked()==MotionEvent.ACTION_DOWN){tap=SystemClock.uptimeMillis();tx=e.getX();ty=e.getY();frame();}}
  @Override public void onSharedPreferenceChanged(SharedPreferences pref,String key){
   if(key==null || key.equals("home_wall_asset_revision") || key.equals("theme") || key.equals("character_file") || key.equals("theme_wallpaper_file"))reload();
   if((key==null||key.equals("reduced_motion")||key.equals("anim_speed"))&&bg instanceof AnimatedImageDrawable){
    AnimatedImageDrawable gif=(AnimatedImageDrawable)bg;if(isReduced()||!visible)gif.stop();else gif.start();
   }
   if(key==null || key.startsWith("home_wall_") || key.equals("theme") || key.equals("character_file") || key.equals("theme_wallpaper_file") || key.equals("reduced_motion") || key.equals("anim_speed"))frame();
  }
  void reload(){
   if(bg!=null){
    if(bg instanceof AnimatedImageDrawable)((AnimatedImageDrawable)bg).stop();
    bg.setCallback(null);
   }
   drop();videoError=false;
   video=p.getBoolean("home_wall_video",false)&&HomeMedia.file(ChristinaWallpaper.this,"wall_bg").isFile();
   bg=video?null:HomeMedia.drawable(HomeMedia.file(ChristinaWallpaper.this,"wall_bg"),1800);
   java.io.File pickedBackdrop=HomeMedia.themeFile(ChristinaWallpaper.this,"theme_wallpaper_file");
   themeAsset=pickedBackdrop==null?null:HomeMedia.decode(ChristinaWallpaper.this,pickedBackdrop,1800);
   if(themeAsset==null)themeAsset=HomeMedia.asset(ChristinaWallpaper.this,"wallpapers/"+selectedTheme()+".webp",1800);
   character=HomeMedia.character(ChristinaWallpaper.this,960);
   frameCache.evictAll();seqCount=Math.min(32,Math.max(0,p.getInt("home_wall_sequence_count",0)));
   if(bg!=null){bg.setCallback(this);if(visible&&!isReduced()&&bg instanceof AnimatedImageDrawable)((AnimatedImageDrawable)bg).start();}
   prepare();
  }
  String selectedTheme(){
   String v=p.getString("theme","dream");
   if(v.equals("crystal")||v.equals("sakura")||v.equals("midnight"))return v;
   return "dream";
  }
  void prepare(){
   if(!video||!visible||!ready||player!=null||videoError||dead)return;
   try{
    MediaPlayer m=new MediaPlayer();player=m;
    m.setDataSource(HomeMedia.file(ChristinaWallpaper.this,"wall_bg").getAbsolutePath());
    m.setSurface(getSurfaceHolder().getSurface());m.setVolume(0f,0f);m.setLooping(true);
    m.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
    m.setOnPreparedListener(o->{if(o!=player)return;prepared=true;if(visible&&ready)try{o.start();}catch(Exception ignored){}});
    m.setOnErrorListener((o,what,extra)->{if(o==player){drop();videoError=true;frame();}return true;});
    m.prepareAsync();
   }catch(Exception e){drop();videoError=true;frame();}
  }
  void drop(){prepared=false;if(player!=null){try{player.release();}catch(Exception ignored){}player=null;}}
  void stopFrames(){if(posted){Choreographer.getInstance().removeFrameCallback(this);posted=false;}}
  void frame(){if(visible&&ready&&!dead&&(!video||videoError)&&!posted){
   posted=true;Choreographer.getInstance().postFrameCallback(this);
  }}
  @Override public void doFrame(long ns){
   posted=false;if(!visible||!ready||dead||(video&&!videoError))return;
   int option=p.getInt("home_wall_fps",0);
   WindowManager wm=getSystemService(WindowManager.class);
   int hz=wm==null||wm.getDefaultDisplay()==null?60:Math.round(wm.getDefaultDisplay().getRefreshRate());
   int fps=option==0?30:option==1?60:Math.min(120,Math.max(30,hz));
   boolean reduced=isReduced();
   if(last==0||ns-last>=1000000000L/fps-500000){last=ns;render();}
   if(!reduced&&(p.getBoolean("home_wall_character_on",true)&&(character!=null||seqCount>0)||p.getInt("home_wall_particle",1)!=0||SystemClock.uptimeMillis()-tap<800))frame();
  }
  @Override public void invalidateDrawable(Drawable d){frame();}
  @Override public void scheduleDrawable(Drawable d,Runnable r,long when){if(visible&&!dead)handler.postAtTime(r,d,when);}
  @Override public void unscheduleDrawable(Drawable d,Runnable r){handler.removeCallbacks(r,d);}
  boolean isReduced(){return p.getBoolean("reduced_motion",false)||p.getFloat("anim_speed",1)==0;}
  Bitmap characterAt(float sec,boolean reduced){
   if(seqCount<2)return character;
   int i=reduced?0:((int)(sec*10))%seqCount;Bitmap b=frameCache.get(i);
   if(b==null){b=HomeMedia.decode(ChristinaWallpaper.this,HomeMedia.file(ChristinaWallpaper.this,"wall_frame_"+i),512);if(b!=null)frameCache.put(i,b);}
   return b==null?character:b;
  }
  void render(){
   SurfaceHolder sh=getSurfaceHolder();Canvas c=null;
   try{
    c=sh.lockCanvas();if(c==null)return;
    int width=c.getWidth(),height=c.getHeight();
    int[] colors=colors(); paint.setShader(new LinearGradient(0,0,width,height,colors,null,Shader.TileMode.CLAMP));
    c.drawRect(0,0,width,height,paint);paint.setShader(null);
    float offset=p.getBoolean("home_wall_parallax",true)?(parallax-.5f)*width*.055f:0;
    if(bg!=null){
     int bw=Math.max(1,bg.getIntrinsicWidth()),bh=Math.max(1,bg.getIntrinsicHeight());
     float k=Math.max((width+Math.abs(offset)*2)/bw,(float)height/bh);
     int dx=(int)((width-bw*k)/2+offset),dy=(int)((height-bh*k)/2);
     bg.setBounds(dx,dy,dx+(int)(bw*k),dy+(int)(bh*k));bg.draw(c);
    }else if(themeAsset!=null){
     float k=Math.max((width+Math.abs(offset)*2)/themeAsset.getWidth(),(float)height/themeAsset.getHeight());
     float sw=themeAsset.getWidth()*k,shh=themeAsset.getHeight()*k;
     c.drawBitmap(themeAsset,null,new RectF((width-sw)/2+offset,(height-shh)/2,(width+sw)/2+offset,(height+shh)/2),paint);
    }else{
     paint.setShader(new RadialGradient(width*.65f,height*.35f,width*.68f, new int[]{0x62f6e8ff,0x00f6e8ff},null,Shader.TileMode.CLAMP));
     c.drawRect(0,0,width,height,paint);paint.setShader(null);
    }
    if(p.getBoolean("home_wall_night",true)&&(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES)c.drawColor(0x3b100d24);
    boolean reduced=isReduced();
    float sec=(SystemClock.uptimeMillis()-started)/1000f*Math.max(0,Math.min(3,p.getFloat("anim_speed",1f)));
    if(!reduced)particles(c,width,height,sec);
    Bitmap character=characterAt(sec,reduced);
    if(character!=null&&p.getBoolean("home_wall_character_on",true)){
     float factor=p.getInt("home_wall_size",63)/100f;
     float dw=width*factor,dh=(float)character.getHeight()/character.getWidth()*dw;
     float bx=width*p.getInt("home_wall_x",50)/100f+offset*.55f;
     float by=height*p.getInt("home_wall_y",66)/100f+(reduced?0:(float)Math.sin(sec*2)*height*.0045f);
     paint.setAlpha(Math.max(0,Math.min(255,p.getInt("home_wall_alpha",100)*255/100)));
     c.save(); c.rotate(p.getInt("home_wall_rotate",0),bx,by);
     c.drawBitmap(character,null,new RectF(bx-dw*.5f,by-dh*.5f,bx+dw*.5f,by+dh*.5f),paint);c.restore();paint.setAlpha(255);
    }
    String caption=p.getString("home_wall_caption","");
    if(!caption.isEmpty()){paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(width*.045f);paint.setColor(Color.WHITE);paint.setShadowLayer(3,0,2,0xa3201230);c.drawText(caption,width/2f,height*.86f,paint);paint.clearShadowLayer();}
    if(!reduced&&p.getBoolean("home_wall_ripple",true)){
     float q=(SystemClock.uptimeMillis()-tap)/800f;
     if(q>=0&&q<=1){paint.setColor(((int)(100*(1-q))<<24)|0x00ffffff);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.6f);c.drawCircle(tx,ty,12+q*width*.15f,paint);paint.setStyle(Paint.Style.FILL);}
    }
    paint.setAlpha(255);
   }catch(RuntimeException ignored){}finally{if(c!=null)try{sh.unlockCanvasAndPost(c);}catch(RuntimeException ignored){}}
  }
  int[] colors(){switch(selectedTheme()){
    case "midnight":return new int[]{0xff181431,0xff332854,0xff161024};
    case "sakura":return new int[]{0xfff6cddc,0xffe8c6e2,0xff9f9bc2};
    case "crystal":return new int[]{0xffd6f5ff,0xff98c7e3,0xff7f87b8};
    default:return new int[]{0xffe9d8ff,0xffcbb6e8,0xffa798d6};
   }}
  void particles(Canvas c,int w,int h,float time){
   int type=p.getInt("home_wall_particle",1);if(type==0)return;
   for(int i=0;i<34;i++){
    float drift=(float)Math.sin(i*1.7+time*.5)*w*.034f;
    float x=((i*.618034f)%1)*w+drift;
    float velocity=type==3?.27f:type==2?.037f:.025f;
    float y=((i*.4142136f+time*velocity)%1)*h;
    float r=w*(.0018f+(i%5)*.00055f);
    paint.setColor(type==4?0xfffce1ed:0xffffffff);
    paint.setAlpha((int)(100+58*(1+Math.sin(i+time*2.2))/2));
    if(type==3){paint.setStrokeWidth(r);c.drawLine(x,y,x-w*.012f,y+h*.015f,paint);}
    else if(type==4){c.save();c.rotate((i*31+time*22)%360,x,y);c.drawOval(x-r,y-r*.7f,x+r*1.5f,y+r*.7f,paint);c.restore();}
    else if(type==1&&i%6==0){paint.setStrokeWidth(r*.5f);c.drawLine(x-r*2,y,x+r*2,y,paint);c.drawLine(x,y-r*2,x,y+r*2,paint);}
    else c.drawCircle(x,y,r,paint);
   }paint.setAlpha(255);
  }
 }
}
