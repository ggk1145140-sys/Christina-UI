package studio.guoug.christina.overlay;

import android.animation.ObjectAnimator;
import android.animation.Keyframe;
import android.animation.PropertyValuesHolder;
import android.app.Service;
import android.app.AppOpsManager;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.*;
import android.view.*;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.*;
import studio.guoug.christina.renderer.Pet3DLayer;
import java.io.*;
import java.util.*;

public final class PetService extends Service {
    public static final String IMPORT_FILE="pet_character.png";
    static volatile boolean running;
    static volatile PetService current;
    private final Handler h=new Handler(Looper.getMainLooper());
    private SharedPreferences p;
    private WindowManager wm;
    private FrameLayout host, artFrame;
    private Pet3DLayer layer3D;
    private boolean ready3D, failed3D, approved3D;
    private int generation3D;
    private Runnable deadline3D;
    private ImageView picture;
    private TextView bubble;
    private LinearLayout menu;
    private WindowManager.LayoutParams lp;
    private BroadcastReceiver receiver;
    private AppOpsManager.OnOpChangedListener appOpsWatch;
    private ObjectAnimator breathing;
    private Bitmap custom;
    private Bitmap original;
    private boolean customLoaded, dragging, low, charge, asleep, musicPlaying, screenOff;
    private long hiddenUntil;
    private String clip="idle";
    private final LinkedHashMap<String,Bitmap[]> cache=new LinkedHashMap<>(8,.75f,true);
    private Bitmap[] frames;
    private int frameIndex;
    private boolean clipLoop;
    private MediaSessionManager media;
    private MediaController mc;
    private boolean hasMediaListener;
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions=this::pickSession;
    private final MediaController.Callback playback=new MediaController.Callback(){
        @Override public void onPlaybackStateChanged(PlaybackState state){settleIfNoGesture();}
        @Override public void onSessionDestroyed(){bindMedia();}
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsChanged=(q,k)->{
        if(k==null)return;
        if(k.equals("ov_pet_passthrough")){
            h.post(()->{detach();update();});
        }
        else if(k.equals("ov_pet_asset_tick")||k.equals("character_file")){customLoaded=false;custom=null;h.post(()->{detach();update();});}
        else if(k.equals("ov_pet_3d")||k.equals("performance")){
            failed3D=false;h.post(()->{detach();update();});
        }
        else if(k.startsWith("ov_pet_")||k.equals("reduced_motion")||k.equals("anim_speed")||k.equals("accent")){
            if(!dragging)h.post(()->{
                if(k.equals("ov_pet_quiet")||k.equals("reduced_motion")||k.equals("anim_speed")){if(picture!=null)picture.setImageDrawable(null);}
                if(layer3D!=null)layer3D.setMotionEnabled(activeMotion());
                update();settleIfNoGesture();
            });
        }
    };
    private final Runnable nextFrame=new Runnable(){public void run(){
        if(host==null||ready3D||frames==null||frames.length<2||!activeMotion())return;
        if(frameIndex+1>=frames.length&&!clipLoop)return;
        frameIndex=(frameIndex+1)%frames.length;picture.setImageBitmap(frames[frameIndex]);
        h.postDelayed(this,Math.max(54,OverlayCommon.duration(PetService.this,clip.equals("idle")||clip.equals("sleep")?185:110)));
    }};
    private final Runnable settle=()->settleMood();
    private final Runnable checkVisibility=()->update();
    private final Runnable clearBubble=()->{if(bubble!=null)bubble.setVisibility(View.GONE);};
    @Override public void onCreate(){
        super.onCreate();current=this;p=OverlayCommon.prefs(this);approved3D=OverlayCommon.approvedLivePet(this);wm=getSystemService(WindowManager.class);media=getSystemService(MediaSessionManager.class);
        p.registerOnSharedPreferenceChangeListener(prefsChanged);
        appOpsWatch=OverlayCommon.watchOverlay(this,h,()->{detach();stopSelf();});
        receiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
            String a=i.getAction();
            if(Intent.ACTION_SCREEN_OFF.equals(a)){screenOff=true;update();}
            else if(Intent.ACTION_SCREEN_ON.equals(a)||Intent.ACTION_USER_PRESENT.equals(a)){screenOff=false;update();}
            else if(Intent.ACTION_BATTERY_CHANGED.equals(a)){
                boolean next=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)>0;
                int lv=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),s=i.getIntExtra(BatteryManager.EXTRA_SCALE,100);
                boolean isLow=lv>=0&&s>0&&lv*100/s<=15&&!next;
                if(charge!=next||low!=isLow){charge=next;low=isLow;settleIfNoGesture();}
            }else if(Intent.ACTION_TIME_TICK.equals(a)){if(!dragging)settleIfNoGesture();}
            else update();
        }};
        IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_USER_PRESENT);f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_TIME_TICK);f.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        Intent init=Build.VERSION.SDK_INT>=33?registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED):registerReceiver(receiver,f);
        if(init!=null&&Intent.ACTION_BATTERY_CHANGED.equals(init.getAction()))receiver.onReceive(this,init);
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if((i!=null&&"studio.guoug.christina.STOP".equals(i.getAction()))||!OverlayCommon.overlayOk(this)){
            stopSelf();return START_NOT_STICKY;
        }
        if(!running){
            try{OverlayCommon.startForeground(this,4102,PetService.class,tr("桌宠已开启","Pet enabled"));running=true;}
            catch(RuntimeException e){stopSelf();return START_NOT_STICKY;}
        }
        bindMedia();update();return START_NOT_STICKY;
    }
    @Override public void onDestroy(){
        running=false;if(current==this)current=null;OverlayCommon.unwatchOverlay(this,appOpsWatch);appOpsWatch=null;if(p!=null)p.unregisterOnSharedPreferenceChangeListener(prefsChanged);
        if(receiver!=null)try{unregisterReceiver(receiver);}catch(RuntimeException e){}
        if(mc!=null)try{mc.unregisterCallback(playback);}catch(RuntimeException e){}
        if(hasMediaListener)try{media.removeOnActiveSessionsChangedListener(sessions);}catch(RuntimeException e){}
        detach();h.removeCallbacksAndMessages(null);stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);update();}
    void refreshNotificationAccess(){bindMedia();}
    private void bindMedia(){
        if(media==null||!OverlayCommon.listenerOk(this)){
            if(hasMediaListener)try{media.removeOnActiveSessionsChangedListener(sessions);}catch(RuntimeException e){}
            hasMediaListener=false;pickSession(null);return;
        }
        try{
            if(!hasMediaListener){media.addOnActiveSessionsChangedListener(sessions,OverlayCommon.listener(this),h);hasMediaListener=true;}
            pickSession(media.getActiveSessions(OverlayCommon.listener(this)));
        }catch(RuntimeException e){pickSession(null);}
    }
    private void pickSession(List<MediaController> list){
        if(mc!=null)mc.unregisterCallback(playback);mc=null;
        if(list!=null){mc=list.isEmpty()?null:list.get(0);for(MediaController c:list){
            PlaybackState s=c.getPlaybackState();if(s!=null&&s.getState()==PlaybackState.STATE_PLAYING){mc=c;break;}
        }}
        if(mc!=null)mc.registerCallback(playback,h);settleIfNoGesture();
    }
    private String tr(String c,String e){return OverlayCommon.tr(this,c,e);}
    private int dp(float n){return OverlayCommon.dp(this,n);}
    private int size(){return OverlayCommon.clamp(p.getInt("ov_pet_size",96),66,168);}
    private boolean activeMotion(){return OverlayCommon.animated(this)&&!p.getBoolean("ov_pet_quiet",false);}
    private void update(){
        if(!running)return;
        if(!OverlayCommon.overlayOk(this)){detach();stopSelf();return;}
        long now=SystemClock.elapsedRealtime();
        if(screenOff||OverlayCommon.shouldHide(this)||hiddenUntil>now){detach();if(hiddenUntil>now){h.removeCallbacks(checkVisibility);h.postDelayed(checkVisibility,hiddenUntil-now);}return;}
        if(host==null)attach(); if(host==null)return;
        FrameLayout.LayoutParams ip=(FrameLayout.LayoutParams)artFrame.getLayoutParams();ip.width=dp(size());ip.height=dp(size());artFrame.setLayoutParams(ip);
        applyTouchPolicy(lp);
        lp.width=dp(size()+20);
        lp.height=menu.getVisibility()==View.VISIBLE?dp(155):dp(size()+24);
        clampPosition();try{wm.updateViewLayout(host,lp);}catch(RuntimeException e){detach();stopSelf();}
    }
    private void clampPosition(){
        Rect b=wm.getCurrentWindowMetrics().getBounds();
        lp.x=OverlayCommon.clamp(lp.x,0,Math.max(0,b.width()-lp.width));
        lp.y=OverlayCommon.clamp(lp.y,dp(35),Math.max(dp(35),b.height()-lp.height-dp(26)));
    }
    private void attach(){
        if(!customLoaded){
            custom=OverlayCommon.loadLocal(this,IMPORT_FILE,"nonexistent_custom",256).bmp;
            if(custom==null)custom=OverlayCommon.themeCharacter(this,256,false);
            original=OverlayCommon.themeCharacter(this,256,true);
            customLoaded=true;
        }
        host=new FrameLayout(this);
        artFrame=new FrameLayout(this);artFrame.setContentDescription(tr("互动桌宠","Interactive pet"));artFrame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(dp(size()),dp(size()),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);host.addView(artFrame,ip);
        picture=new ImageView(this);picture.setScaleType(ImageView.ScaleType.FIT_CENTER);picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        artFrame.addView(picture,new FrameLayout.LayoutParams(-1,-1));
        bubble=OverlayCommon.text(this,"",11,0xfff9f2ff);bubble.setMaxLines(2);bubble.setGravity(Gravity.CENTER);
        bubble.setPadding(dp(4),dp(3),dp(4),dp(3));bubble.setBackground(OverlayCommon.bg(0xec392d4c,dp(10),0x82ffffff));bubble.setVisibility(View.GONE);
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);host.addView(bubble,bp);
        menu=new LinearLayout(this);menu.setOrientation(LinearLayout.VERTICAL);menu.setPadding(dp(5),dp(4),dp(5),dp(4));menu.setBackground(OverlayCommon.bg(0xf33c2d4e,dp(15),0x9dcdb8e9));
        menu.setVisibility(View.GONE);host.addView(menu,new FrameLayout.LayoutParams(-1,-1));
        button(tr("返回桌宠","Back"),()->{menu.setVisibility(View.GONE);artFrame.setVisibility(View.VISIBLE);mount3D();update();settleMood();});
        button(tr("隐藏十分钟","Hide for 10 min"),()->{hiddenUntil=SystemClock.elapsedRealtime()+600_000;update();});
        button(tr("关闭桌宠","Stop pet"),this::stopSelf);
        artFrame.setOnTouchListener(new PetGesture());
        lp=new WindowManager.LayoutParams(dp(size()+20),dp(size()+24),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|(wants3D()?WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED:0),PixelFormat.TRANSLUCENT);
        applyTouchPolicy(lp);
        lp.gravity=Gravity.TOP|Gravity.LEFT;
        Rect b=wm.getCurrentWindowMetrics().getBounds();
        lp.x=(int)(b.width()*p.getFloat("ov_pet_x_ratio",.76f));lp.y=(int)(b.height()*p.getFloat("ov_pet_y_ratio",.55f));clampPosition();
        lp.setTitle("Christina UI Pet");
        try{wm.addView(host,lp);settleMood();mount3D();}catch(RuntimeException e){detach();stopSelf();}
    }
    private void button(String txt,Runnable r){
        TextView b=OverlayCommon.text(this,txt,12,0xfffaf2ff);b.setGravity(Gravity.CENTER);menu.addView(b,new LinearLayout.LayoutParams(-1,0,1));
        b.setOnClickListener(v->r.run());
    }
    private void detach(){
        unmount3D();
        if(breathing!=null){breathing.cancel();breathing=null;}
        h.removeCallbacks(nextFrame);h.removeCallbacks(settle);h.removeCallbacks(clearBubble);frames=null;dragging=false;
        if(host!=null)try{wm.removeViewImmediate(host);}catch(RuntimeException e){}
        host=null;artFrame=null;picture=null;menu=null;bubble=null;lp=null;
    }
    private void applyTouchPolicy(WindowManager.LayoutParams window){
        if(p.getBoolean("ov_pet_passthrough",false)){window.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;window.alpha=OverlayCommon.passiveAlpha(this);}
        else{window.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;window.alpha=1f;}
    }
    private boolean wants3D(){return approved3D&&custom==null&&p.getBoolean("ov_pet_3d",false)&&!failed3D;}
    private void mount3D(){
        if(!wants3D()||artFrame==null||layer3D!=null||artFrame.getVisibility()!=View.VISIBLE)return;
        int token=++generation3D;
        ready3D=false;
        picture.setVisibility(View.VISIBLE);
        try{
            layer3D=new Pet3DLayer(this,"eco".equals(p.getString("performance","balanced")),new Pet3DLayer.Listener(){
                @Override public void onFirstFrame(){h.post(()->{
                    if(token!=generation3D||layer3D==null||artFrame==null||!artFrame.isShown())return;
                    if(deadline3D!=null){h.removeCallbacks(deadline3D);deadline3D=null;}
                    ready3D=true;h.removeCallbacks(nextFrame);if(breathing!=null){breathing.cancel();breathing=null;}
                    picture.animate().cancel();picture.setVisibility(View.INVISIBLE);
                });}
                @Override public void onUnavailable(){h.post(()->fallback3D(token));}
            });
            layer3D.setClickable(false);layer3D.setFocusable(false);layer3D.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            artFrame.addView(layer3D,0,new FrameLayout.LayoutParams(-1,-1));
            layer3D.setHostVisible(true);
            layer3D.setMotionEnabled(activeMotion());
            layer3D.play(rigClip(clip),clipLoop);
            deadline3D=()->fallback3D(token);
            h.postDelayed(deadline3D,12_000);
        }catch(RuntimeException|LinkageError e){fallback3D(token);}
    }
    private void fallback3D(int token){
        if(token!=generation3D)return;
        failed3D=true;
        unmount3D();
        if(picture!=null){picture.setImageDrawable(null);setClip(clip,clipLoop);}
    }
    private void unmount3D(){
        generation3D++;
        if(deadline3D!=null){h.removeCallbacks(deadline3D);deadline3D=null;}
        if(layer3D!=null){
            layer3D.setHostVisible(false);layer3D.dispose();
            if(artFrame!=null)artFrame.removeView(layer3D);
            layer3D=null;
        }
        ready3D=false;
        if(picture!=null)picture.setVisibility(View.VISIBLE);
    }
    private static String rigClip(String k){
        switch(k){
            case "charging": return "Charging";
            case "lowbattery": return "LowBattery";
            case "touchhead": return "TouchHead";
            case "wakeup": return "WakeUp";
            case "dragged": return "Dragged";
            default: return k.isEmpty()?"Idle":Character.toUpperCase(k.charAt(0))+k.substring(1);
        }
    }
    private Bitmap[] getFrames(String s){
        if(cache.containsKey(s))return cache.get(s);
        List<Bitmap> bits=new ArrayList<>();
        try{
            String fileState=s.equals("charging")?"charge":s.equals("lowbattery")?"low":s.equals("touchhead")?"touch":s.equals("wakeup")?"wake":s.equals("dragged")?"drag":s;
            String loc="characters/frames/"+fileState;
            String[] names=getAssets().list(loc);
            if(names!=null){
                Arrays.sort(names);for(String n:names){
                    if(bits.size()>=16)break;
                    if(!n.endsWith(".png")&&!n.endsWith(".webp"))continue;
                    Bitmap b=OverlayCommon.loadLocal(this,null,loc+"/"+n,160).bmp;
                    if(b!=null)bits.add(b);
                }
            }
        }catch(IOException e){}
        Bitmap[] seq=bits.toArray(new Bitmap[0]);cache.put(s,seq);
        while(cache.size()>3){Iterator<String> it=cache.keySet().iterator();it.next();it.remove();}
        return seq;
    }
    private void settleIfNoGesture(){
        if(!dragging&&(clip.equals("idle")||clip.equals("sleep")||clip.equals("charging")||clip.equals("lowbattery")||clip.equals("music")))settleMood();
    }
    private void settleMood(){
        if(host==null||menu.getVisibility()==View.VISIBLE||dragging)return;
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        asleep=p.getBoolean("ov_pet_sleep",true)&&(hour>=23||hour<7);
        PlaybackState st=mc==null?null:mc.getPlaybackState();musicPlaying=st!=null&&st.getState()==PlaybackState.STATE_PLAYING;
        setClip(charge?"charging":low?"lowbattery":musicPlaying?"music":asleep?"sleep":"idle",true);
    }
    private void setClip(String next,boolean loop){
        if(host==null)return;
        if(layer3D!=null && !next.equals(clip)){layer3D.setMotionEnabled(activeMotion());layer3D.play(rigClip(next),loop);}
        if(ready3D){clip=next;clipLoop=loop;return;}
        if(next.equals(clip) && picture.getDrawable()!=null && ((frames!=null&&frames.length>1)||breathing!=null))return;
        clip=next;clipLoop=loop;
        h.removeCallbacks(nextFrame);if(breathing!=null){breathing.cancel();breathing=null;}picture.animate().cancel();
        picture.setScaleX(1);picture.setScaleY(1);picture.setRotation(0);picture.setTranslationY(0);
        frames=custom==null?getFrames(next):new Bitmap[0];
        if(frames.length==0&&loop&&!next.equals("idle")&&custom==null)frames=getFrames("idle");
        Bitmap single=custom!=null?custom:frames.length>0?frames[0]:original;
        if(single!=null)picture.setImageBitmap(single);else picture.setImageDrawable(new Placeholder());
        frameIndex=0;
        if(!activeMotion())return;
        if(frames.length>1){h.postDelayed(nextFrame,Math.max(54,OverlayCommon.duration(this,110)));return;}
        if(loop) ambient(next);else gestureTween(next);
    }
    private void ambient(String next){
        if(next.equals("dragged"))return; // movement can directly set tilt, without any ticker.
        if(next.equals("music")){
            motion(1250,true,new float[]{0,-dp(4),0,-dp(3),0},new float[]{0,-4,0,4,0},
                new float[]{1,1.01f,1,1.01f,1},new float[]{1,1.025f,1,1.025f,1});
        }else if(next.equals("charging")){
            motion(1600,true,new float[]{0,-dp(5),-dp(2),0,0},new float[]{0,-2,0,0,0},
                new float[]{1,.98f,1.015f,1,1},new float[]{1,1.055f,.99f,1,1});
        }else if(next.equals("lowbattery")||next.equals("sleep")){
            int dip=next.equals("sleep")?2:3;
            motion(next.equals("sleep")?3200:2700,true,new float[]{0,dp(dip),0},new float[]{0,2,0},
                new float[]{1,1.02f,1},new float[]{1,.96f,1});
        }else{
            motion(2800,true,new float[]{0,-dp(2),0},new float[]{0,-.5f,0},
                new float[]{1,1.006f,1},new float[]{1,1.026f,1});
        }
    }
    private void gestureTween(String next){
        if(next.equals("happy")){
            motion(610,false,new float[]{0,dp(3),-dp(9),-dp(3),0},new float[]{0,-3,5,-2,0},
                new float[]{1,1.07f,.98f,1.025f,1},new float[]{1,.92f,1.08f,.98f,1});
        }else if(next.equals("wakeup")){
            motion(720,false,new float[]{dp(2),dp(5),-dp(5),0,0},new float[]{3,-2,2,-1,0},
                new float[]{1,1.04f,.98f,1.014f,1},new float[]{1,.91f,1.06f,.995f,1});
        }else{
            motion(440,false,new float[]{0,dp(4),-dp(2),0,0},new float[]{0,-4,2,0,0},
                new float[]{1,1.045f,.993f,1.009f,1},new float[]{1,.938f,1.027f,.992f,1});
        }
    }
    private void motion(int ms,boolean loop,float[] y,float[] r,float[] sx,float[] sy){
        if(picture==null)return;
        breathing=ObjectAnimator.ofPropertyValuesHolder(picture,
            PropertyValuesHolder.ofFloat(View.TRANSLATION_Y,y),
            PropertyValuesHolder.ofFloat(View.ROTATION,r),
            PropertyValuesHolder.ofFloat(View.SCALE_X,sx),
            PropertyValuesHolder.ofFloat(View.SCALE_Y,sy));
        breathing.setDuration(OverlayCommon.duration(this,ms));breathing.setInterpolator(new AccelerateDecelerateInterpolator());
        if(loop)breathing.setRepeatCount(ObjectAnimator.INFINITE);
        breathing.start();
    }
    private void react(String state,String text,int duration){
        if(host==null||menu.getVisibility()==View.VISIBLE||p.getBoolean("ov_pet_quiet",false))return;
        if(ready3D&&layer3D!=null&&state.equals(clip))layer3D.play(rigClip(state),false);
        if(!ready3D&&picture!=null)picture.setImageDrawable(null);
        setClip(state,false);
        if(text!=null&&!text.isEmpty()){
            bubble.setText(text);bubble.setVisibility(View.VISIBLE);h.removeCallbacks(clearBubble);h.postDelayed(clearBubble,1200);
        }
        h.removeCallbacks(settle);h.postDelayed(settle,duration);
    }
    private void showMenu(){
        if(host==null)return;h.removeCallbacks(nextFrame);if(breathing!=null){breathing.cancel();breathing=null;}
        bubble.setVisibility(View.GONE);unmount3D();artFrame.setVisibility(View.GONE);menu.setVisibility(View.VISIBLE);update();
    }
    private final class PetGesture implements View.OnTouchListener{
        float x,y;int ox,oy;boolean moved,held;
        final GestureDetector g=new GestureDetector(PetService.this,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onSingleTapConfirmed(MotionEvent e){
                if(!moved&&!held)react(asleep?"wakeup":"touchhead",p.getString("ov_pet_phrase",tr("我在。","Here.")),1100);return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e){if(!moved)react("happy",tr("♪","♪"),1450);return true;}
            @Override public void onLongPress(MotionEvent e){if(!moved){held=true;showMenu();}}
        });
        public boolean onTouch(View v,MotionEvent e){
            if(lp==null)return false;
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    moved=false;held=false;x=e.getRawX();y=e.getRawY();ox=lp.x;oy=lp.y;break;
                case MotionEvent.ACTION_MOVE:
                    if(held)break;
                    float dx=e.getRawX()-x,dy=e.getRawY()-y;
                    if(!moved&&(Math.abs(dx)>dp(9)||Math.abs(dy)>dp(9))){moved=true;dragging=true;h.removeCallbacks(settle);setClip("dragged",true);}
                    if(moved){
                        lp.x=ox+(int)dx;lp.y=oy+(int)dy;clampPosition();
                        if(activeMotion()&&!ready3D)picture.setRotation(Math.max(-10,Math.min(10,dx/dp(7))));
                        try{wm.updateViewLayout(host,lp);}catch(RuntimeException ex){}
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if(moved){
                        Rect b=wm.getCurrentWindowMetrics().getBounds();
                        if(p.getBoolean("ov_pet_snap",true))lp.x=lp.x+lp.width/2<b.width()/2?dp(2):b.width()-lp.width-dp(2);
                        clampPosition();
                        p.edit().putFloat("ov_pet_x_ratio",(float)lp.x/Math.max(1,b.width())).putFloat("ov_pet_y_ratio",(float)lp.y/Math.max(1,b.height())).apply();
                        dragging=false;update();settleMood();
                    }break;
                case MotionEvent.ACTION_CANCEL:dragging=false;settleMood();break;
            }
            g.onTouchEvent(e);return true;
        }
    }
    private final class Placeholder extends android.graphics.drawable.Drawable{
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r=new RectF();
        void e(Canvas c,float l,float t,float rr,float b,int color){paint.setColor(color);r.set(l,t,rr,b);c.drawOval(r,paint);}
        @Override public void draw(Canvas c){
            c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/100f,getBounds().height()/100f);
            int clr=OverlayCommon.accent(PetService.this), outline=0xff685b80;
            e(c,19,30,81,91,outline);e(c,21,28,79,88,0xfff1ebff);
            e(c,24,10,76,62,outline);e(c,25,11,75,60,0xffe5dcf3);
            e(c,29,22,71,57,0xffffebe8);
            paint.setColor(0xffffffff);Path horns=new Path();horns.moveTo(28,23);horns.quadTo(15,6,24,5);horns.lineTo(36,16);horns.close();horns.moveTo(72,23);horns.quadTo(85,6,76,5);horns.lineTo(64,16);horns.close();c.drawPath(horns,paint);
            e(c,36,36,44,44,0xff7967a3);e(c,56,36,64,44,0xff7967a3);e(c,48,48,52,51,0xff8a6682);
            e(c,34,63,66,86,clr);c.restore();
        }
        @Override public void setAlpha(int a){paint.setAlpha(a);}
        @Override public void setColorFilter(ColorFilter cf){paint.setColorFilter(cf);}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
