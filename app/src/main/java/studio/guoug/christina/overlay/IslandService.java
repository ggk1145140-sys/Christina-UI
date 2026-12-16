package studio.guoug.christina.overlay;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.List;
import java.io.*;

public final class IslandService extends Service {
    static volatile IslandService current;
    static volatile boolean running;
    public static final String TIMER="studio.guoug.christina.TIMER";
    public static final String STOP_TIMER="studio.guoug.christina.STOP_TIMER";
    public static final String RESTYLE="studio.guoug.christina.REFRESH_ISLAND";
    private final Handler main=new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private WindowManager wm;
    private MediaSessionManager media;
    private MediaController controller;
    private boolean mediaBound, expanded, dragging, screenJustOff;
    private int dpWidth;
    private boolean plugged,batteryKnown,btConnected;
    private int batteryStatus=BatteryManager.BATTERY_STATUS_UNKNOWN;
    private AudioOutputs audioOutputs;
    private int battery=-1;
    private long batteryUntil, audioUntil, eventUntil, timerUntil, timerStarted, timerDone, snoozeUntil;
    private boolean stopwatch, noticeOnly;
    private IslandNotificationListener.Event event;
    private int merged;
    private LinearLayout root;
    private WindowManager.LayoutParams params;
    private final SpringAxis morphWidth=new SpringAxis(0), morphHeight=new SpringAxis(0), morphRadius=new SpringAxis(0);
    private long springFrame;
    private boolean springPending;
    private final Choreographer.FrameCallback spring=this::onSpringFrame;
    private ProgressBar nativeProgress;
    private TextView nativeTime, lyricsView;
    private LrcLyrics lyrics;
    private Bitmap character;
    private boolean characterLoaded;
    private SeekBar musicSeek;
    private int iconTint;
    private BroadcastReceiver receiver;
    private AppOpsManager.OnOpChangedListener appOpsWatch;
    private PendingIntent appLink;
    private Intent mediaOpen;
    private boolean draggingSeek;
    private final Runnable rerender=()->show();
    private final Runnable tick=new Runnable(){@Override public void run(){
        if(!running||current!=IslandService.this)return;
        long now=SystemClock.elapsedRealtime();
        if(timerUntil!=0&&now>=timerUntil){finishCountdown(now);show();return;}
        if(event!=null&&eventUntil<=now){event=null;merged=0;show();return;}
        long end=batteryUntil;
        if(end!=0&&end<=now){batteryUntil=0;show();return;}
        if(audioUntil!=0&&audioUntil<=now){audioUntil=0;show();return;}
        if(timerDone!=0&&timerDone<=now){timerDone=0;show();return;}
        if(snoozeUntil!=0&&snoozeUntil<=now){snoozeUntil=0;show();return;}
        if(nativeTime!=null&&(timerUntil>now||stopwatch))nativeTime.setText(clock(stopwatch?now-timerStarted:timerUntil-now));
        if(expanded&&musicSeek!=null&&!draggingSeek){
            MediaMetadata m=metadata();
            long pos=position(), duration=m==null?0:m.getLong(MediaMetadata.METADATA_KEY_DURATION);
            if(duration>0){musicSeek.setProgress((int)Math.min(1000,pos*1000/duration));if(nativeTime!=null)nativeTime.setText(clock(pos)+" / "+clock(duration));}
        }
        if(expanded&&lyricsView!=null&&lyrics!=null)lyricsView.setText(lyrics.at(position()));
        queueTick();
    }};
    private final SharedPreferences.OnSharedPreferenceChangeListener changed=(p,k)->{
        if(k!=null&&(k.startsWith("ov_")||k.equals("theme")||k.equals("accent")||k.equals("reduced_motion")||k.equals("anim_speed")||k.equals("language")||k.equals("character_file")||k.startsWith("glass_"))) {
            if(k.equals("ov_lyrics_tick"))lyrics=loadLrc();
            if(k.equals("ov_bluetooth_output"))bindAudioOutputs();
            if(k.equals("ov_timer_notification")||k.equals("ov_timer_live"))TimerNotice.update(this,timerUntil,false);
            if(k.equals("ov_music_enabled"))connectMedia();
            if(k.equals("ov_passthrough")&&p.getBoolean(k,false))expanded=false;
            if(k.equals("character_file")){characterLoaded=false;character=null;}
            if(k.equals("ov_notification_enabled")||k.equals("ov_notification_allow")||k.equals("ov_notification_deny")||k.equals("ov_notification_content")||k.equals("ov_notification_details")) {
                event=null;eventUntil=0;merged=0;
            }
            if(!dragging){main.removeCallbacks(rerender);main.post(rerender);}
        }
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions=this::useSessions;
    private final MediaController.Callback mediaCallback=new MediaController.Callback(){
        @Override public void onPlaybackStateChanged(PlaybackState state){show();OverlayCommon.refreshMusicWidget(IslandService.this);}
        @Override public void onMetadataChanged(MediaMetadata metadata){show();OverlayCommon.refreshMusicWidget(IslandService.this);}
        @Override public void onSessionDestroyed(){refreshSessions();}
    };

    @Override public void onCreate(){
        super.onCreate();
        current=this;prefs=OverlayCommon.prefs(this);wm=getSystemService(WindowManager.class);media=getSystemService(MediaSessionManager.class);
        prefs.registerOnSharedPreferenceChangeListener(changed);lyrics=loadLrc();
        appOpsWatch=OverlayCommon.watchOverlay(this,main,()->{
            remove();
            if(timerUntil>SystemClock.elapsedRealtime()&&TimerNotice.enabled(this)){enterNoticeOnly();queueTick();}
            else stopSelf();
        });
        receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
            if(Intent.ACTION_BATTERY_CHANGED.equals(i.getAction()))batteryUpdate(i);
            if(Intent.ACTION_BATTERY_LOW.equals(i.getAction())||Intent.ACTION_BATTERY_OKAY.equals(i.getAction())){batteryUntil=SystemClock.elapsedRealtime()+6500;show();}
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){screenJustOff=true;event=null;merged=0;main.post(IslandService.this::show);}
            if(Intent.ACTION_USER_PRESENT.equals(i.getAction())||Intent.ACTION_SCREEN_ON.equals(i.getAction())){screenJustOff=false;show();}
            if(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED.equals(i.getAction()))show();
        }};
        IntentFilter f=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_BATTERY_LOW); f.addAction(Intent.ACTION_BATTERY_OKAY);f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_USER_PRESENT);f.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        Intent initial=Build.VERSION.SDK_INT>=33?registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED):registerReceiver(receiver,f);
        if(initial!=null&&Intent.ACTION_BATTERY_CHANGED.equals(initial.getAction()))batteryUpdate(initial);
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        String action=i==null?null:i.getAction();
        if("studio.guoug.christina.STOP".equals(action)){stopSelf();return START_NOT_STICKY;}
        if(STOP_TIMER.equals(action)&&!running){TimerNotice.cancel(this);stopSelf();return START_NOT_STICKY;}
        boolean overlayAllowed=OverlayCommon.overlayOk(this), newCountdown=TIMER.equals(action)&&i.getIntExtra("minutes",0)>0;
        if(!overlayAllowed){
            if(TimerNotice.enabled(this)&&(newCountdown||(running&&noticeOnly))){
                noticeOnly=true;
            }else{stopSelf();return START_NOT_STICKY;}
        }else if(action==null){noticeOnly=false;}
        if(!running){
            try{OverlayCommon.startForeground(this,4101,IslandService.class,noticeOnly?tr("注意：仅系统通知倒计时","Countdown notification only"):tr("灵动岛已开启","Island enabled"));running=true;}
            catch(RuntimeException e){stopSelf();return START_NOT_STICKY;}
        }
        long now=SystemClock.elapsedRealtime();
        if(TIMER.equals(action)){
            int min=OverlayCommon.clamp(i.getIntExtra("minutes",0),0,1440);
            timerStarted=now;stopwatch=min==0;timerUntil=stopwatch?0:now+min*60_000L;timerDone=0;
            TimerNotice.update(this,timerUntil,false);
        }
        if(STOP_TIMER.equals(action))clearTimer();
        if(noticeOnly)enterNoticeOnly();
        else{connectMedia();bindAudioOutputs();}
        show();
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){
        if(current==this)current=null;running=false;
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(changed);
        OverlayCommon.unwatchOverlay(this,appOpsWatch);appOpsWatch=null;TimerNotice.cancel(this);
        if(receiver!=null)try{unregisterReceiver(receiver);}catch(Exception e){}
        disconnectMedia();if(audioOutputs!=null){audioOutputs.close();audioOutputs=null;}main.removeCallbacksAndMessages(null);remove(); event=null;stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    private void enterNoticeOnly(){
        noticeOnly=true;
        if(audioOutputs!=null){audioOutputs.close();audioOutputs=null;}
        event=null;merged=0;
        if(mediaBound||controller!=null)disconnectMedia();
    }
    boolean acceptsNotificationCards(){return running&&!noticeOnly&&OverlayCommon.overlayOk(this);}
    private void clearTimer(){stopwatch=false;timerUntil=0;timerDone=0;TimerNotice.cancel(this);}
    private void finishCountdown(long now){timerUntil=0;timerDone=now+7000;TimerNotice.update(this,0,true);}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);show();}
    private void batteryUpdate(Intent i){
        int lvl=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=i.getIntExtra(BatteryManager.EXTRA_SCALE,100);
        int last=battery, lastStatus=batteryStatus;
        battery=lvl<0||scale<=0?-1:lvl*100/scale;
        batteryStatus=i.getIntExtra(BatteryManager.EXTRA_STATUS,BatteryManager.BATTERY_STATUS_UNKNOWN);
        boolean nowPlugged=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)>0;
        boolean changed=nowPlugged!=plugged || (nowPlugged&&batteryStatus!=lastStatus
            &&(batteryStatus==BatteryManager.BATTERY_STATUS_FULL||batteryStatus==BatteryManager.BATTERY_STATUS_CHARGING||batteryStatus==BatteryManager.BATTERY_STATUS_NOT_CHARGING));
        boolean crossedLow=battery>=0&&battery<=15&&last>15;
        if(batteryKnown&&(changed||crossedLow))batteryUntil=SystemClock.elapsedRealtime()+6500;
        if(!batteryKnown&&nowPlugged)batteryUntil=SystemClock.elapsedRealtime()+5000;
        plugged=nowPlugged;batteryKnown=battery>=0;show();
    }
    private void bindAudioOutputs(){
        if(!running||noticeOnly)return;
        if(!prefs.getBoolean("ov_bluetooth_output",false)){
            if(audioOutputs!=null){audioOutputs.close();audioOutputs=null;}
            audioUntil=0;
            return;
        }
        if(audioOutputs!=null)return;
        audioOutputs=new AudioOutputs(this,main,connected->{
            btConnected=connected;
            if(!screenJustOff&&!OverlayCommon.shouldHide(this)){
                audioUntil=SystemClock.elapsedRealtime()+5500;show();
            }
        });
        audioOutputs.start();
    }
    void connectMedia(){
        if(media==null||prefs==null||noticeOnly||!prefs.getBoolean("ov_music_enabled",true)||!OverlayCommon.listenerOk(this)){disconnectMedia();return;}
        try{
            if(!mediaBound){media.addOnActiveSessionsChangedListener(sessions,OverlayCommon.listener(this),main);mediaBound=true;}
            refreshSessions();
        }catch(RuntimeException e){disconnectMedia();}
    }
    void disconnectMedia(){
        if(mediaBound)try{media.removeOnActiveSessionsChangedListener(sessions);}catch(RuntimeException e){}
        mediaBound=false;useSessions(null);
    }
    private void refreshSessions(){
        if(!mediaBound)return;
        try{useSessions(media.getActiveSessions(OverlayCommon.listener(this)));}catch(RuntimeException e){disconnectMedia();}
    }
    private void useSessions(List<MediaController> list){
        MediaController next=null;
        if(list!=null)for(MediaController m:list){
            if(!prefs.getBoolean("ov_music_enabled",true)||m.getPackageName().equals(getPackageName()))continue;
            if(next==null)next=m;
            PlaybackState ps=m.getPlaybackState();
            if(ps!=null&&(ps.getState()==PlaybackState.STATE_PLAYING||ps.getState()==PlaybackState.STATE_BUFFERING)){next=m;break;}
        }
        if(controller!=null&&(next==null||!controller.getSessionToken().equals(next.getSessionToken()))){controller.unregisterCallback(mediaCallback);controller=null;}
        if(controller==null&&next!=null){controller=next;controller.registerCallback(mediaCallback,main);}
        show();
    }
    void showEvent(IslandNotificationListener.Event e){
        if(screenJustOff||OverlayCommon.shouldHide(this))return;
        if(event!=null&&event.pkg.equals(e.pkg)&&!event.key.equals(e.key))merged++;else if(event==null||!event.key.equals(e.key))merged=1;
        event=e;eventUntil=SystemClock.elapsedRealtime()+6500;show();
    }
    void removeEvent(String key){if(event!=null&&event.key.equals(key)){event=null;merged=0;show();}}
    private boolean playing(){
        PlaybackState p=controller==null?null:controller.getPlaybackState();
        return p!=null&&(p.getState()==PlaybackState.STATE_PLAYING||p.getState()==PlaybackState.STATE_BUFFERING);
    }
    private MediaMetadata metadata(){return controller==null?null:controller.getMetadata();}
    private long position(){
        PlaybackState p=controller==null?null:controller.getPlaybackState();
        if(p==null)return 0;
        long base=Math.max(0,p.getPosition());
        return playing()&&p.getLastPositionUpdateTime()>0?Math.max(0,base+(long)Math.max(0,p.getPlaybackSpeed()*(SystemClock.elapsedRealtime()-p.getLastPositionUpdateTime()))):base;
    }
    private LrcLyrics loadLrc(){
        try(InputStream in=openFileInput("island_lyrics.lrc");ByteArrayOutputStream b=new ByteArrayOutputStream()){
            byte[] tmp=new byte[4096];int n;while((n=in.read(tmp))>0){if(b.size()+n>131072)return null;b.write(tmp,0,n);}
            byte[] data=b.toByteArray();return LrcLyrics.validate(data)?new LrcLyrics(data):null;
        }catch(IOException e){return null;}
    }
    private static String clock(long ms){long secs=Math.max(0,ms/1000);if(secs>=3600)return String.format(java.util.Locale.ROOT,"%d:%02d:%02d",secs/3600,secs/60%60,secs%60);return String.format(java.util.Locale.ROOT,"%02d:%02d",secs/60,secs%60);}
    private String tr(String c,String e){return OverlayCommon.tr(this,c,e);}
    private int dp(float v){return OverlayCommon.dp(this,v);}
    private void remove(){
        stopSpring();
        if(root!=null){try{wm.removeViewImmediate(root);}catch(RuntimeException e){}root=null;params=null;}
    }
    private void stopSpring(){
        if(springPending)Choreographer.getInstance().removeFrameCallback(spring);
        springPending=false;springFrame=0;
    }
    private void postSpring(){
        if(!springPending&&root!=null){springPending=true;Choreographer.getInstance().postFrameCallback(spring);}
    }
    private void onSpringFrame(long now){
        springPending=false;
        if(root==null||params==null||dragging||!running)return;
        if(!OverlayCommon.animated(this)){morphWidth.snap(morphWidth.target);morphHeight.snap(morphHeight.target);morphRadius.snap(morphRadius.target);}
        float dt=springFrame==0?1f/60f:(now-springFrame)*1e-9f;
        springFrame=now;
        float rate=prefs.getFloat("anim_speed",1);
        boolean animate=morphWidth.step(dt,rate)|morphHeight.step(dt,rate)|morphRadius.step(dt,rate);
        int w=OverlayCommon.clamp(Math.round(morphWidth.value),dp(75),dp(Math.max(75,dpWidth-8)));
        int h=Math.max(dp(25),Math.round(morphHeight.value));
        int max=dp(Math.max(0,(dpWidth-8)/2))-w/2;
        int x=OverlayCommon.clamp(params.x,-Math.max(0,max),Math.max(0,max));
        if(root.getBackground() instanceof GradientDrawable)((GradientDrawable)root.getBackground()).setCornerRadius(Math.max(0,morphRadius.value));
        if(params.width!=w||params.height!=h||params.x!=x){params.width=w;params.height=h;params.x=x;
            try{wm.updateViewLayout(root,params);}catch(RuntimeException e){remove();stopSelf();return;}
        }
        if(animate)postSpring();else springFrame=0;
    }
    private void queueTick(){
        main.removeCallbacks(tick);
        long now=SystemClock.elapsedRealtime(),next=Long.MAX_VALUE;
        if(event!=null&&eventUntil>now)next=Math.min(next,eventUntil-now);
        if(timerUntil>now)next=Math.min(next,root!=null?Math.min(1000,timerUntil-now):timerUntil-now);
        if(stopwatch&&root!=null)next=Math.min(next,1000);
        if(timerDone>now)next=Math.min(next,timerDone-now);
        if(batteryUntil>now)next=Math.min(next,batteryUntil-now);
        if(audioUntil>now)next=Math.min(next,audioUntil-now);
        if(snoozeUntil>now)next=Math.min(next,snoozeUntil-now);
        if(root!=null&&expanded&&(musicSeek!=null||lyricsView!=null)&&playing())next=Math.min(next,750);
        if(next!=Long.MAX_VALUE)main.postDelayed(tick,Math.max(12L,next));
    }
    private void show(){
        if(!running||prefs==null)return;
        long now=SystemClock.elapsedRealtime();
        if(timerUntil>0&&timerUntil<=now)finishCountdown(now);
        nativeTime=null; nativeProgress=null;musicSeek=null;lyricsView=null;appLink=null;mediaOpen=null;draggingSeek=false;
        if(!noticeOnly&&!OverlayCommon.overlayOk(this)&&timerUntil>now&&TimerNotice.enabled(this))enterNoticeOnly();
        if(noticeOnly){
            remove();
            if(TimerNotice.enabled(this)&&(timerUntil>now||timerDone>now)){queueTick();return;}
            stopSelf();return;
        }
        if(!OverlayCommon.overlayOk(this)){remove();stopSelf();return;}
        if(screenJustOff||OverlayCommon.shouldHide(this)||snoozeUntil>now){remove();queueTick();return;}
        if(eventUntil<=now){event=null;merged=0;}
        if(audioUntil<=now)audioUntil=0;
        int activity = event!=null?1: (timerUntil>now||timerDone>now||stopwatch)?2: (batteryUntil>now&&batteryKnown)?3 :
            (audioUntil>now)?5:(prefs.getBoolean("ov_music_enabled",true)&&metadata()!=null&&(playing()||prefs.getBoolean("ov_show_paused",true)))?4:0;
        if(activity==0&&prefs.getBoolean("ov_hide_idle",true)){expanded=false;remove();queueTick();return;}
        boolean fresh=root==null;
        if(root==null){
            root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
            root.setClipChildren(false);
        }
        root.removeAllViews();root.setPadding(dp(12),dp(7),dp(12),dp(7));
        int style=OverlayCommon.clamp(prefs.getInt("ov_style",1),0,4);
        int radius=OverlayCommon.clamp(prefs.getInt("ov_radius",22),8,64);
        iconTint=OverlayCommon.capsuleText(style);
        boolean split=style==4&&!expanded;
        root.setBackground(split?null:OverlayCommon.capsule(this,style,dp(radius)));
        if(split)root.setPadding(0,0,0,0);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setContentDescription("Christina UI · "+tr("灵动岛","Island"));
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(row,new LinearLayout.LayoutParams(-1,-2));
        int height=OverlayCommon.clamp(prefs.getInt("ov_height",38),28,70);
        row.setMinimumHeight(dp(height-14));
        String first, second; Bitmap art=null;Drawable appIcon=null;
        if(activity==1){
            first=(merged>1?"×"+merged+"  ":"")+event.title;second=event.message;appLink=event.open;
            try{appIcon=getPackageManager().getApplicationIcon(event.pkg);}catch(Exception ignored){}
        }
        else if(activity==2){first=stopwatch?tr("秒表","Stopwatch"):timerDone>now?tr("倒计时结束","Timer finished"):tr("倒计时","Timer");second=timerDone>now?"00:00":clock(stopwatch?now-timerStarted:timerUntil-now);}
        else if(activity==3){
            if(plugged && batteryStatus==BatteryManager.BATTERY_STATUS_FULL)first=tr("充电完成","Charge complete");
            else if(batteryStatus==BatteryManager.BATTERY_STATUS_CHARGING)first=tr("正在充电","Charging");
            else if(plugged)first=tr("已接通电源","External power");
            else first=battery<=15?tr("电量低","Low battery"):tr("已断开电源","External power disconnected");
            second=battery+"%";
        }
        else if(activity==5){
            first=btConnected?tr("蓝牙音频可用","Bluetooth audio available"):tr("蓝牙音频已断开","Bluetooth audio disconnected");
            second=tr("系统音频输出状态","System audio output status");
        }
        else if(activity==4){
            MediaMetadata m=metadata();
            first=m.getString(MediaMetadata.METADATA_KEY_TITLE);if(first==null||first.isEmpty())first=m.getDescription().getTitle()==null?tr("媒体播放","Media"):String.valueOf(m.getDescription().getTitle());
            second=m.getString(MediaMetadata.METADATA_KEY_ARTIST);if(second==null||second.isEmpty())second=playing()?tr("播放中","Playing"):tr("已暂停","Paused");
            art=m.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if(art==null)art=m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if(art==null)art=m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
            appLink=controller.getSessionActivity();
            if(appLink==null)mediaOpen=getPackageManager().getLaunchIntentForPackage(controller.getPackageName());
        }else{first="Christina";second=tr("无活动","No activity");}
        if(style==3&&art==null&&appIcon==null){
            if(!characterLoaded){character=OverlayCommon.themeCharacter(this,100,true);characterLoaded=true;}
            art=character;
        }
        LinearLayout contentRow=row;
        if(split){
            row.setGravity(Gravity.CENTER_VERTICAL);
            contentRow=new LinearLayout(this);contentRow.setGravity(Gravity.CENTER_VERTICAL);
            contentRow.setPadding(dp(5),dp(5),dp(7),dp(5));
            contentRow.setBackground(OverlayCommon.capsule(this,style,dp(radius)));
            row.addView(contentRow,new LinearLayout.LayoutParams(0,dp(height),1));
        }
        if((art!=null&&!art.isRecycled())||appIcon!=null){
            ImageView image=new ImageView(this);
            if(art!=null&&!art.isRecycled()){image.setImageBitmap(art);image.setScaleType(ImageView.ScaleType.CENTER_CROP);}
            else{image.setImageDrawable(appIcon);image.setScaleType(ImageView.ScaleType.FIT_CENTER);}
            image.setBackground(OverlayCommon.bg(0xff201a2a,dp(6),0));image.setClipToOutline(true);
            int sz=dp(expanded?46:24);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(sz,sz);lp.rightMargin=dp(8);contentRow.addView(image,lp);
        }else{
            String mark=activity==1?"◆":activity==2?"◷":activity==3?"ϟ":activity==5?"◖":activity==4?"♫":style==3?"✿":"✧";
            TextView icon=OverlayCommon.text(this,mark,16,style==2?0xff634985:OverlayCommon.accent(this));icon.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(24),dp(24));lp.rightMargin=dp(5);contentRow.addView(icon,lp);
        }
        LinearLayout names=new LinearLayout(this);names.setOrientation(LinearLayout.VERTICAL);contentRow.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        TextView title=line(first,expanded?16:13); title.setTypeface(null,android.graphics.Typeface.BOLD);names.addView(title);
        if(expanded){TextView subtitle=line(second,12);if(activity==1){subtitle.setSingleLine(false);subtitle.setMaxLines(3);}names.addView(subtitle);if(activity==2)nativeTime=subtitle;}
        else if(activity==2||activity==3){
            nativeTime=line(second,12);nativeTime.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);contentRow.addView(nativeTime);
        }
        if(split){
            View gap=new View(this);row.addView(gap,new LinearLayout.LayoutParams(dp(24),1));
            View stat=activity==4&&playing()?new Wave(this):line(activity==4?"Ⅱ":"●",13);
            if(stat instanceof TextView)((TextView)stat).setGravity(Gravity.CENTER);
            stat.setBackground(OverlayCommon.capsule(this,style,dp(radius)));
            row.addView(stat,new LinearLayout.LayoutParams(dp(height+6),dp(height)));
        }else if(activity==4&&!expanded){
            if(playing())row.addView(new Wave(this),new LinearLayout.LayoutParams(dp(26),dp(22)));
            else row.addView(line("Ⅱ",14));
        }
        if(expanded){
            if(activity==4)expandedMedia();
            if(activity==1&&event.max>0){
                nativeProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
                nativeProgress.setMax(event.max);nativeProgress.setProgress(event.progress);
                root.addView(nativeProgress,new LinearLayout.LayoutParams(-1,dp(7)));
            }
            if(activity==3&&batteryKnown){
                nativeProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);nativeProgress.setMax(100);nativeProgress.setProgress(battery);
                root.addView(nativeProgress,new LinearLayout.LayoutParams(-1,dp(8)));
            }
            if(appLink!=null||mediaOpen!=null)addButton(root,tr("打开应用","Open app"),this::sendApp);
            if(activity==2)addButton(root,tr("结束计时","End timer"),()->{clearTimer();expanded=false;show();});
            if(activity==1)addButton(root,tr("关闭这条提示","Dismiss this card"),()->{event=null;merged=0;expanded=false;show();});
        }
        row.setOnTouchListener(new Gesture(row,()->{expanded=!expanded;show();}));
        try{
            WindowManager.LayoutParams next=layout();
            int maxH=Math.max(dp(120),wm.getCurrentWindowMetrics().getBounds().height()-next.y-dp(12));
            root.measure(View.MeasureSpec.makeMeasureSpec(next.width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(maxH,View.MeasureSpec.AT_MOST));
            int targetH=Math.max(dp(25),root.getMeasuredHeight());
            float targetR=dp(radius+(expanded?4:0));
            if(fresh||!OverlayCommon.animated(this)){
                stopSpring();morphWidth.snap(next.width);morphHeight.snap(targetH);morphRadius.snap(targetR);
                next.height=targetH;
                if(root.getBackground() instanceof GradientDrawable)((GradientDrawable)root.getBackground()).setCornerRadius(targetR);
                if(fresh)wm.addView(root,next);else wm.updateViewLayout(root,next);
                params=next;
                if(fresh&&OverlayCommon.animated(this)){root.setAlpha(0f);root.animate().alpha(1f).setDuration(OverlayCommon.duration(this,150)).start();}
            }else if(!dragging){
                morphWidth.retarget(next.width);morphHeight.retarget(targetH);morphRadius.retarget(targetR);
                next.width=Math.max(dp(75),Math.round(morphWidth.value));next.height=Math.max(dp(25),Math.round(morphHeight.value));
                if(root.getBackground() instanceof GradientDrawable)((GradientDrawable)root.getBackground()).setCornerRadius(Math.max(0,morphRadius.value));
                wm.updateViewLayout(root,next);params=next;
                if(!(morphWidth.atRest()&&morphHeight.atRest()&&morphRadius.atRest()))postSpring();
            }
        }catch(RuntimeException e){remove();stopSelf();}
        queueTick();
    }
    private WindowManager.LayoutParams layout(){
        Rect bounds=wm.getCurrentWindowMetrics().getBounds();dpWidth=(int)(bounds.width()/getResources().getDisplayMetrics().density);
        int width=OverlayCommon.clamp(prefs.getInt(expanded?"ov_expanded_width":"ov_width",expanded?310:218),90,Math.max(90,dpWidth-16));
        int manual=OverlayCommon.clamp(prefs.getInt("ov_x",0),-180,180);
        int y=OverlayCommon.clamp(prefs.getInt("ov_y",0),0,400);
        int mode=prefs.getInt("ov_position",0);
        WindowInsets in=wm.getCurrentWindowMetrics().getWindowInsets();DisplayCutout cut=in.getDisplayCutout();
        if(mode==2){y+=Math.round((in.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top)/getResources().getDisplayMetrics().density)+4;}
        else if(cut!=null){
            Rect top=cut.getBoundingRectTop();
            if(!top.isEmpty()){
                manual+=Math.round((top.centerX()-bounds.width()/2f)/getResources().getDisplayMetrics().density);
                if(mode==0)y+=Math.max(2,(int)(top.top/getResources().getDisplayMetrics().density)+1);
                else{y+=(int)(top.bottom/getResources().getDisplayMetrics().density)+4;}
            }
        }else y+=2;
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(dp(width),WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        if(prefs.getBoolean("ov_passthrough",false)){
            lp.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            lp.alpha=OverlayCommon.passiveAlpha(this);
        }
        lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
        lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        int max=dp(Math.max(0,(dpWidth-width)/2-3));lp.x=OverlayCommon.clamp(dp(manual),-max,max);lp.y=dp(y);
        lp.setTitle("Christina UI Island");
        return lp;
    }
    private TextView line(String val,int size){TextView t=OverlayCommon.text(this,val,size,iconTint);t.setEllipsize(TextUtils.TruncateAt.END);t.setSingleLine(true);return t;}
    private void expandedMedia(){
        PlaybackState state=controller.getPlaybackState();long actions=state==null?0:state.getActions();
        MediaMetadata mm=metadata();long duration=mm==null?0:mm.getLong(MediaMetadata.METADATA_KEY_DURATION);
        if(duration>0){
            musicSeek=new SeekBar(this);musicSeek.setEnabled((actions&PlaybackState.ACTION_SEEK_TO)!=0);
            musicSeek.setMax(1000);musicSeek.setProgress((int)Math.min(1000,position()*1000/duration));root.addView(musicSeek);
            musicSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar s){draggingSeek=true;}
                public void onProgressChanged(SeekBar s,int p,boolean from){if(from&&nativeTime!=null)nativeTime.setText(clock(p*duration/1000)+" / "+clock(duration));}
                public void onStopTrackingTouch(SeekBar s){draggingSeek=false;if(controller!=null)controller.getTransportControls().seekTo(s.getProgress()*duration/1000);}
            });
            nativeTime=line(clock(position())+" / "+clock(duration),11);root.addView(nativeTime);
        }
        if(lyrics!=null){
            lyricsView=line(lyrics.at(position()),12); lyricsView.setContentDescription(tr("本地导入歌词","Locally imported lyrics"));
            root.addView(lyricsView);
        }
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER);root.addView(controls);
        if((actions&PlaybackState.ACTION_SKIP_TO_PREVIOUS)!=0)addButton(controls,tr("上一首","Previous"),()->{if(controller!=null)controller.getTransportControls().skipToPrevious();});
        if((actions&(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE))!=0)addButton(controls,playing()?tr("暂停","Pause"):tr("播放","Play"),this::toggleMedia);
        if((actions&PlaybackState.ACTION_SKIP_TO_NEXT)!=0)addButton(controls,tr("下一首","Next"),()->{if(controller!=null)controller.getTransportControls().skipToNext();});
        if(playing()){
            TextView dec=line(tr("波形为装饰，不读取音频频谱","Bars are decorative; no audio spectrum captured."),10);root.addView(dec);
        }
    }
    private void toggleMedia(){if(controller!=null){if(playing())controller.getTransportControls().pause();else controller.getTransportControls().play();}}
    private void sendApp(){
        try{
            if(appLink!=null){appLink.send();return;}
            if(mediaOpen!=null)startActivity(mediaOpen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }catch(Exception e){OverlayCommon.toast(this,"无法从当前应用打开","Unable to open from this app");}
    }
    private void addButton(LinearLayout box,String label,Runnable click){
        TextView b=line(label,13);b.setGravity(Gravity.CENTER);b.setPadding(dp(8),dp(9),dp(8),dp(9));
        b.setBackground(OverlayCommon.bg(0x35a99ac2,dp(13),0));
        LinearLayout.LayoutParams l=box.getOrientation()==LinearLayout.HORIZONTAL?
            new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
        l.setMargins(dp(2),dp(4),dp(2),dp(2));box.addView(b,l);b.setOnClickListener(v->click.run());
    }
    private void handle(String gesture,String fallback){
        String a=prefs.getString("ov_gesture_"+gesture,fallback);
        switch(a){
            case "expand": expanded=!expanded;show();break;
            case "collapse": expanded=false;show();break;
            case "dismiss":
                if(event!=null){event=null;merged=0;}else {batteryUntil=0;audioUntil=0;}
                expanded=false;show();break;
            case "snooze": snoozeUntil=SystemClock.elapsedRealtime()+60_000;expanded=false;show();break;
            case "music": toggleMedia();break;
            case "open": sendApp();break;
            default:break;
        }
    }
    private final class Wave extends View {
        final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        android.animation.ValueAnimator loop;
        float phase=.7f;
        Wave(Context c){super(c);setContentDescription(tr("装饰性播放动画","Decorative playback animation"));}
        @Override protected void onAttachedToWindow(){
            super.onAttachedToWindow();
            if(OverlayCommon.animated(IslandService.this)&&!prefs.getString("performance","balanced").equals("eco")){
                loop=android.animation.ValueAnimator.ofFloat(0,(float)(Math.PI*2));
                loop.setDuration(OverlayCommon.duration(IslandService.this,840));loop.setInterpolator(new android.view.animation.LinearInterpolator());
                loop.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                loop.addUpdateListener(a->{phase=(float)a.getAnimatedValue();invalidate();});
                loop.start();
            }
        }
        @Override protected void onDetachedFromWindow(){if(loop!=null){loop.cancel();loop=null;}super.onDetachedFromWindow();}
        @Override protected void onDraw(Canvas c){
            paint.setColor(iconTint);
            float w=getWidth()/2f,h=getHeight()/2f;
            for(int i=0;i<3;i++){
                float x=w+dp(5)*(i-1),half=dp(2f)+(float)(Math.sin(phase+i*1.33f)+1)*dp(2f);
                c.drawRoundRect(x-dp(1.25f),h-half,x+dp(1.25f),h+half,dp(1.25f),dp(1.25f),paint);
            }
        }
    }
    private final class Gesture implements View.OnTouchListener{
        final GestureDetector detector;float x,y;boolean moved;
        int beforeX,beforeY;
        Gesture(View row,Runnable click){
            row.setClickable(true);row.setOnClickListener(v->{if(prefs.getBoolean("ov_haptics",false))row.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);handle("tap","expand");});
            detector=new GestureDetector(IslandService.this,new GestureDetector.SimpleOnGestureListener(){
                @Override public boolean onDown(MotionEvent e){return true;}
                @Override public boolean onSingleTapConfirmed(MotionEvent e){if(!moved)row.performClick();return true;}
                @Override public boolean onDoubleTap(MotionEvent e){handle("double","music");return true;}
                @Override public void onLongPress(MotionEvent e){if(!moved)handle("long","open");}
            });
        }
        @Override public boolean onTouch(View v,MotionEvent e){
            boolean moveMode=prefs.getBoolean("ov_drag",false);
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    x=e.getRawX();y=e.getRawY();moved=false;beforeX=params==null?0:params.x;beforeY=params==null?0:params.y;break;
                case MotionEvent.ACTION_MOVE:
                    float dx=e.getRawX()-x,dy=e.getRawY()-y;
                    if(Math.abs(dx)>dp(10)||Math.abs(dy)>dp(10))moved=true;
                    if(moveMode&&moved&&params!=null){if(!dragging)stopSpring();dragging=true;params.x=beforeX+(int)dx;params.y=Math.max(0,beforeY+(int)dy);try{wm.updateViewLayout(root,params);}catch(RuntimeException ex){}}
                    break;
                case MotionEvent.ACTION_UP:
                    if(moved){
                        float xdiff=e.getRawX()-x,ydiff=e.getRawY()-y;
                        if(moveMode&&params!=null){
                            float d=getResources().getDisplayMetrics().density;
                            int nx=OverlayCommon.clamp(prefs.getInt("ov_x",0)+Math.round(xdiff/d),-180,180);
                            int ny=OverlayCommon.clamp(prefs.getInt("ov_y",0)+Math.round(ydiff/d),0,400);
                            prefs.edit().putInt("ov_x",nx).putInt("ov_y",ny).apply();dragging=false;show();
                        }else if(Math.abs(xdiff)>Math.abs(ydiff)){handle(xdiff<0?"left":"right",xdiff<0?"dismiss":"snooze");}
                        else{handle(ydiff<0?"up":"down",ydiff<0?"collapse":"expand");}
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:dragging=false;break;
            }
            detector.onTouchEvent(e);return true;
        }
    }
}
