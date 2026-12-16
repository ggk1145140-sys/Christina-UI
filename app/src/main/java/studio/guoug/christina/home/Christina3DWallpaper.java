package studio.guoug.christina.home;

import android.content.SharedPreferences;
import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.service.wallpaper.WallpaperService;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.widget.Toast;
import studio.guoug.christina.renderer.CharacterSurface;

/**
 * Dedicated EGL-only surface. 2D WallpaperService's Canvas or MP4 never touches this surface.
 * GPU/device failures are isolated and 2D remains available as a different system wallpaper.
 */
public final class Christina3DWallpaper extends WallpaperService {
 public static boolean bundled(Context c){
  try(java.io.InputStream f=c.getAssets().open(CharacterSurface.BUNDLED_LOW_ASSET)){return f.read()>=0;}
  catch(Exception e){return false;}
 }
 @Override public Engine onCreateEngine(){return new Live();}
 private final class Live extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener {
  final SharedPreferences prefs=HomeUi.prefs(Christina3DWallpaper.this);
  final Handler main=new Handler(Looper.getMainLooper());
  CharacterSurface renderer; boolean surfaceReady,visible,failed,destroyed; int w,h;
  final Runnable idle=()->{if(renderer!=null&&visible)renderer.play("Idle",true);};
  @Override public void onCreate(SurfaceHolder holder){
   super.onCreate(holder);holder.setFormat(PixelFormat.OPAQUE);setTouchEventsEnabled(true);
   prefs.registerOnSharedPreferenceChangeListener(this);
  }
  @Override public void onSurfaceChanged(SurfaceHolder holder,int format,int w,int h){
   super.onSurfaceChanged(holder,format,w,h);this.w=w;this.h=h;surfaceReady=true;
   if(renderer!=null)renderer.resize(w,h);maybeStart();
  }
  @Override public void onVisibilityChanged(boolean v){
   visible=v;
   if(v){maybeStart();if(renderer!=null){renderer.play("Idle",true);renderer.setVisible(true);}}
   else {main.removeCallbacks(idle);if(renderer!=null)renderer.setVisible(false);}
  }
  @Override public void onSurfaceDestroyed(SurfaceHolder holder){
   surfaceReady=false;release();failed=false;super.onSurfaceDestroyed(holder);
  }
  @Override public void onDestroy(){
   destroyed=true;surfaceReady=false;visible=false;release();prefs.unregisterOnSharedPreferenceChangeListener(this);super.onDestroy();
  }
  @Override public void onTouchEvent(MotionEvent e){
   if(e.getActionMasked()!=MotionEvent.ACTION_DOWN||renderer==null||!visible||!motion())return;
   renderer.play("TouchHead",false);main.removeCallbacks(idle);main.postDelayed(idle,1600);
  }
  void maybeStart(){
   if(renderer!=null||failed||!surfaceReady||!visible||destroyed||!studio.guoug.christina.Themes.experimental3d(Christina3DWallpaper.this))return;
   SurfaceHolder surfaceHolder=getSurfaceHolder();if(surfaceHolder.getSurface()==null||!surfaceHolder.getSurface().isValid())return;
   int background;
   switch(prefs.getString("theme","dream")){
    case "sakura":background=0xffc287aa;break;
    case "crystal":background=0xff739eb9;break;
    case "midnight":background=0xff211935;break;
    default:background=0xff9c81b7;
   }
   renderer=new CharacterSurface(Christina3DWallpaper.this,surfaceHolder.getSurface(),prefs.getBoolean("home_wall_3d_eco",true),background,new CharacterSurface.Listener(){
    public void onFirstFrame(){}
    public void onUnavailable(){
     if(destroyed||!surfaceReady)return;
     failed=true;release();
     if(isPreview())Toast.makeText(Christina3DWallpaper.this,"当前设备无法运行 3D 壁纸，请返回改用普通动态壁纸。",Toast.LENGTH_LONG).show();
    }
   });
   renderer.resize(w,h);renderer.setMotionEnabled(motion());renderer.play("Idle",true);renderer.setVisible(true);
  }
  boolean motion(){return !prefs.getBoolean("reduced_motion",false)&&prefs.getFloat("anim_speed",1)!=0;}
  void release(){main.removeCallbacks(idle);if(renderer!=null){renderer.dispose();renderer=null;}}
  @Override public void onSharedPreferenceChanged(SharedPreferences p,String key){
   if(renderer!=null&&(key==null||key.equals("anim_speed")||key.equals("reduced_motion")))renderer.setMotionEnabled(motion());
  }
 }
}
