package studio.guoug.christina.overlay;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

final class OverlayCommon {
    private OverlayCommon(){}
    static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("christina",Context.MODE_PRIVATE);}
    static int dp(Context c, float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static int clamp(int v,int lo,int hi){return Math.max(lo,Math.min(hi,v));}
    static boolean zh(Context c){return !"en".equals(prefs(c).getString("language","zh"));}
    static String tr(Context c,String cn,String en){return zh(c)?cn:en;}
    static int accent(Context c){return prefs(c).getInt("accent",0xffc8b8e8);}
    static GradientDrawable bg(int color, float radius, int border){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(radius);if(border!=0)b.setStroke(1,border);return b;}
    static GradientDrawable capsule(Context c,int style,float radiusPx){
        int color=style==0?0xff121218:style==2?0xf0decef5:style==3?0xf04a3760:style==4?0xf71d1925:0xe5292334;
        return style==0?bg(color,radiusPx,0):studio.guoug.christina.GlassRenderer.windowSurface(c,color,radiusPx,0x98d9caef);
    }
    static int capsuleText(int style){return style==2?0xff2d213e:0xfff9f4ff;}
    static TextView text(Context c,String s,int size,int color){TextView t=new TextView(c);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    static void toast(Context c,String cn,String en){Toast.makeText(c,tr(c,cn,en),Toast.LENGTH_SHORT).show();}
    static boolean overlayOk(Context c){return Settings.canDrawOverlays(c);}
    static AppOpsManager.OnOpChangedListener watchOverlay(Context c,android.os.Handler h,Runnable clear){
        AppOpsManager m=c.getSystemService(AppOpsManager.class);if(m==null)return null;
        AppOpsManager.OnOpChangedListener l=(op,pkg)->h.post(()->{if(!overlayOk(c))clear.run();});
        try{m.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,c.getPackageName(),l);return l;}
        catch(RuntimeException ignored){return null;}
    }
    static void unwatchOverlay(Context c,AppOpsManager.OnOpChangedListener l){
        if(l==null)return;AppOpsManager m=c.getSystemService(AppOpsManager.class);
        if(m!=null)try{m.stopWatchingMode(l);}catch(RuntimeException ignored){}
    }
    static float passiveAlpha(Context c){
        float max=.8f;
        try{
            android.hardware.input.InputManager m=c.getSystemService(android.hardware.input.InputManager.class);
            if(m!=null)max=m.getMaximumObscuringOpacityForTouch();
        }catch(RuntimeException ignored){}
        // Reserve opacity budget for both Christina overlays; do not change the OS limit.
        return Math.max(0,Math.min(.52f,(1f-(float)Math.sqrt(1f-Math.max(0f,Math.min(1f,max))))*.92f));
    }
    static void openOverlay(Activity a){try{a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+a.getPackageName())));}catch(Exception e){a.startActivity(new Intent(Settings.ACTION_SETTINGS));}}
    static ComponentName listener(Context c){return new ComponentName(c,IslandNotificationListener.class);}
    static boolean listenerOk(Context c){try{return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(listener(c));}catch(RuntimeException e){return false;}}
    static boolean shouldHide(Context c){
        PowerManager pm=c.getSystemService(PowerManager.class);
        KeyguardManager km=c.getSystemService(KeyguardManager.class);
        return !pm.isInteractive() || km.isKeyguardLocked()
            || (prefs(c).getBoolean("ov_hide_landscape",true) && c.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE)
            || (prefs(c).getBoolean("ov_power_save",true) && pm.isPowerSaveMode());
    }
    static void startForeground(Service s,int id,Class<?> cls,String text){
        NotificationManager n=s.getSystemService(NotificationManager.class);
        NotificationChannel ch=new NotificationChannel("christina_overlay",tr(s,"悬浮模块","Floating modules"),NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);n.createNotificationChannel(ch);
        Intent open=new Intent(s,OverlayPanel.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent entry=PendingIntent.getActivity(s,id,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(s,id,new Intent(s,cls).setAction("studio.guoug.christina.STOP"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification nn=new Notification.Builder(s,"christina_overlay").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Christina UI")
                .setContentText(text).setContentIntent(entry).setOnlyAlertOnce(true).setOngoing(true)
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,tr(s,"停止","Stop"),stop).build()).build();
        if(Build.VERSION.SDK_INT>=34)s.startForeground(id,nn,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);else s.startForeground(id,nn);
    }
    static boolean approvedLivePet(Context c){
        try(java.io.InputStream gate=c.getAssets().open("characters/live-pet-approved.txt")){return gate.read()!=-1;}catch(java.io.IOException e){return false;}
    }
    static boolean animated(Context c){return !prefs(c).getBoolean("reduced_motion",false)&&prefs(c).getFloat("anim_speed",1)>0
        && android.animation.ValueAnimator.areAnimatorsEnabled();}
    static int duration(Context c,int ms){return (int)(ms/Math.max(.25f,prefs(c).getFloat("anim_speed",1)));}
    static boolean inList(String list,String pkg){
        if(list==null||pkg==null)return false;
        for(String item:list.split("[,，;；\\s]+"))if(item.equals(pkg))return true;
        return false;
    }
    static BitmapHolder loadLocal(Context c,String file,String asset,int target){
        android.graphics.BitmapFactory.Options opt=new android.graphics.BitmapFactory.Options(); opt.inJustDecodeBounds=true;
        boolean local=file!=null && new java.io.File(c.getFilesDir(),file).isFile();
        try(java.io.InputStream in=local?c.openFileInput(file):c.getAssets().open(asset)){android.graphics.BitmapFactory.decodeStream(in,null,opt);}catch(Exception e){return new BitmapHolder(null);}
        int sample=1; while(Math.max(opt.outWidth,opt.outHeight)/sample>target*2)sample*=2;
        opt.inJustDecodeBounds=false;opt.inSampleSize=sample;
        try(java.io.InputStream in=local?c.openFileInput(file):c.getAssets().open(asset)){return new BitmapHolder(android.graphics.BitmapFactory.decodeStream(in,null,opt));}catch(Exception e){return new BitmapHolder(null);}
    }
    static android.graphics.Bitmap themeCharacter(Context c,int target,boolean defaultFallback){
        String selected=prefs(c).getString("character_file","");
        try{
            java.io.File src=new java.io.File(selected).getCanonicalFile(),root=c.getFilesDir().getCanonicalFile();
            if(src.getPath().startsWith(root.getPath()+java.io.File.separator)&&src.isFile()){
                android.graphics.BitmapFactory.Options b=new android.graphics.BitmapFactory.Options();b.inJustDecodeBounds=true;
                android.graphics.BitmapFactory.decodeFile(src.getPath(),b);b.inJustDecodeBounds=false;b.inSampleSize=1;
                while(Math.max(b.outWidth,b.outHeight)/b.inSampleSize>target*2)b.inSampleSize*=2;
                return android.graphics.BitmapFactory.decodeFile(src.getPath(),b);
            }
        }catch(Exception e){}
        return defaultFallback?loadLocal(c,null,"characters/christina.png",target).bmp:null;
    }
    static void refreshMusicWidget(Context c){
        try{
            Class.forName("studio.guoug.christina.home.ChristinaWidget").getMethod("refreshMusic",Context.class).invoke(null,c);
        }catch(Exception e){}
    }
    static final class BitmapHolder{final android.graphics.Bitmap bmp;BitmapHolder(android.graphics.Bitmap b){bmp=b;}}
}
