package studio.guoug.christina.overlay;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public final class OverlayPanel extends Activity {
    public static void show(Activity a){a.startActivity(new Intent(a,OverlayPanel.class));}
    private static final int PICK_PET=4120,PICK_LRC=4121;
    private SharedPreferences p;
    private LinearLayout content;
    private TextView overlayStatus,nlsStatus,demo,petStatus,islandStatus,timerStatus;
    private int fg,card,muted;
    private final Handler main=new Handler(Looper.getMainLooper());
    private Runnable statusTick;
    String tr(String en,String zh){return OverlayCommon.tr(this,zh,en);}
    int dp(float d){return OverlayCommon.dp(this,d);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);p=OverlayCommon.prefs(this);
        if(android.os.Build.VERSION.SDK_INT>=35 && getApplicationInfo().targetSdkVersion>=35) getWindow().setDecorFitsSystemWindows(true);
        setup();
        statusTick=this::updateStatus;
    }
    @Override public void onResume(){super.onResume();updateStatus();
        if(IslandService.running)try{startService(new Intent(this,IslandService.class).setAction(IslandService.RESTYLE));}catch(Exception e){}
    }
    @Override public void onDestroy(){main.removeCallbacksAndMessages(null);super.onDestroy();}
    private void setup(){
        boolean dark=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES||"midnight".equals(p.getString("theme","dream"));
        fg=dark?0xfff8f5ff:0xff292236;muted=dark?0xffd0c4de:0xff60566d;card=dark?0xff30283c:0xfffaf6ff;
        int bg=dark?0xff1b1725:0xfff0e9f8;
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setClipToPadding(false);
        scroll.setBackgroundColor(bg);scroll.setVerticalScrollBarEnabled(false);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(14),dp(20),dp(16));scroll.addView(content);
        scroll.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets bars=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(0,bars.top,0,bars.bottom);return in;});
        setContentView(scroll);
        button(content,tr("‹  Christina UI","‹  Christina UI"),this::finish,false);
        text(content,tr("Floating modules","灵动岛和桌宠"),28,fg);
        text(content,tr("Runs locally. OriginOS stays your home screen.","只在本机运行，不替换 OriginOS 桌面。"),14,muted);
        section("Access & privacy","权限与隐私");
        overlayStatus=text(content,"",13,muted);
        button(content,tr("Manage draw-over permission","管理悬浮窗权限"),()->OverlayCommon.openOverlay(this),false);
        nlsStatus=text(content,"",13,muted);
        button(content,tr("Manage notification access for media and chosen apps","管理媒体及选定应用的通知访问"),()->settings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),false);
        if(Build.VERSION.SDK_INT>=33)button(content,tr("Allow service-control notifications","允许显示服务控制通知"),()->requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},41),false);
        text(content,tr("Notification access is optional. Media session titles, controls and covers are read locally. Message previews stay off by default.","通知访问是可选项。音乐标题、控制与封面只在本机读取；默认不展示通知正文。"),12,muted);

        section("Island","灵动岛");
        islandStatus=text(content,"",13,muted);
        LinearLayout runtime=row();
        button(runtime,tr("Start island","启动灵动岛"),()->start(IslandService.class,null),true);
        button(runtime,tr("Stop","关闭"),()->{stopService(new Intent(this,IslandService.class));later();},false);
        demo=OverlayCommon.text(this,"",15,fg);demo.setGravity(Gravity.CENTER);demo.setPadding(dp(8),dp(10),dp(8),dp(10));content.addView(demo);
        preview();
        choice("ov_style","Appearance","外观",new String[]{"Black","Glass","Lilac","Character","Split"},new String[]{"黑色","玻璃","淡紫","角色","分离"},1);
        choice("ov_position","Placement","位置",new String[]{"Camera centered","Below camera (coexist)","Below status bar"},new String[]{"挖孔居中","挖孔下方（原子岛共存）","状态栏下方"},0);
        value("ov_width","Width","收起宽度",90,350,218);
        value("ov_height","Minimum height","收起高度",28,70,38);
        value("ov_expanded_width","Expanded width","展开宽度",180,410,310);
        value("ov_radius","Roundness","圆角",8,64,22);
        value("ov_x","Horizontal offset","X 位置偏移",-180,180,0);
        value("ov_y","Vertical offset","Y 位置偏移",0,250,0);
        toggle("ov_drag","Drag to calibrate (disables swipes until turned off)","拖动校准（开启时暂停滑动手势）",false);
        toggle("ov_passthrough","Display-only, allow touch through","只展示，允许触摸穿透",false);
        text(content,tr("Display-only mode makes this window dimmer and disables all gestures on it. Android may still block touches through other overlapping or protected windows.","开启后窗口变淡，不再响应手势；其他悬浮窗重叠或受保护界面仍可能由系统拦截触摸。"),12,muted);
        toggle("ov_hide_idle","Hide when idle","无活动时隐藏",true);
        toggle("ov_music_enabled","Use active MediaSession","读取活动媒体会话",true);
        toggle("ov_bluetooth_output","Show Bluetooth audio output changes","提示蓝牙音频输出变化",false);
        text(content,tr("Shows audio-device connection state only. It does not read names, addresses or headphone battery.","只显示系统音频输出连接状态，不读取设备名、地址或耳机电量。"),12,muted);
        toggle("ov_show_paused","Keep paused media visible","暂停时继续显示媒体",true);
        toggle("ov_hide_landscape","Hide in landscape","横屏时隐藏",true);
        toggle("ov_power_save","Pause overlays in battery saver","省电时暂停悬浮模块",true);
        toggle("ov_haptics","Vibrate on expansion","展开时轻震",false);

        section("Gestures","手势");
        for(String[] g:new String[][]{{"tap","Tap","单击","expand"},{"double","Double tap","双击","music"},{"long","Long press","长按","open"},
             {"up","Swipe up","上滑","collapse"},{"down","Swipe down","下滑","expand"},{"left","Swipe left","左滑","dismiss"},{"right","Swipe right","右滑","snooze"}})gesture(g);
        button(content,tr("Reset island position","重置灵动岛位置"),()->{p.edit().remove("ov_x").remove("ov_y").remove("ov_width").remove("ov_height").remove("ov_expanded_width").apply();recreate();},false);

        section("Notification rules","通知规则");
        toggle("ov_notification_enabled","Display only allowlisted notifications","显示白名单通知",false);
        toggle("ov_notification_content","Show non-sensitive text (default off)","可显示非敏感摘要（默认关闭）",false);
        button(content,tr("Pick allowed apps","选择白名单应用"),()->chooseApps("ov_notification_allow"),false);
        button(content,tr("Choose apps allowed to show a summary","选择可展示摘要的应用"),()->chooseApps("ov_notification_details"),false);
        text(content,tr("A notification can show a summary only if its app is in both lists and the summary switch is on.","通知来源必须同时在白名单和摘要名单里，并打开摘要开关，才会展示非敏感摘要。"),12,muted);
        field("ov_notification_allow","Allowlist package names (comma separated)","白名单包名（逗号分隔）",256);
        field("ov_notification_deny","Blocklist package names (comma separated)","黑名单包名（逗号分隔）",256);
        text(content,tr("No app names are read from foreground apps; the list controls notification senders only. Sensitive filter uses local rules, not a guarantee. Keep message text off for private apps.","白名单和黑名单仅针对通知来源。敏感过滤是本地规则，无法保证拦住所有私密内容，建议保留默认关闭。"),12,muted);

        section("Local activities","本地实时活动");
        LinearLayout timers=row();
        button(timers,tr("Stopwatch","秒表"),()->timer(0),true);
        button(timers,tr("Countdown…","倒计时…"),this::chooseTimer,false);
        toggle("ov_timer_notification","Show my countdown in system notifications","在系统通知里显示我的倒计时",false);
        if(Build.VERSION.SDK_INT>=36)toggle("ov_timer_live","Request a native Live Update for my countdown","申请把我的倒计时显示为系统实时活动",false);
        timerStatus=text(content,"",13,muted);
        text(content,tr("Only your own countdown is eligible. On Android 16 the system and manufacturer decide whether to promote it; otherwise it stays an ordinary notification.","只对你主动设置的倒计时生效，不必开悬浮窗。Android 16 是否提升为实时活动由系统和机型决定，否则仍是普通通知。"),12,muted);
        button(content,tr("End active timer","结束计时"),()->{if(IslandService.running)start(IslandService.class,new Intent().setAction(IslandService.STOP_TIMER));},false);
        LinearLayout lyrics=row();
        button(lyrics,tr("Import local LRC","导入本地 LRC"),()->open("text/*",PICK_LRC),false);
        button(lyrics,tr("Clear LRC","清除歌词"),()->{deleteFile("island_lyrics.lrc");p.edit().putLong("ov_lyrics_tick",SystemClock.elapsedRealtime()).apply();},false);
        text(content,tr("The imported LRC is used for the current song. Automatic lyric matching is not included.","导入的 LRC 用于当前歌曲，未提供自动歌词匹配。"),12,muted);

        section("Interactive pet","互动桌宠");
        petStatus=text(content,"",13,muted);
        LinearLayout pet=row();
        button(pet,tr("Start pet","启动桌宠"),()->start(PetService.class,null),true);
        button(pet,tr("Stop pet","关闭桌宠"),()->{stopService(new Intent(this,PetService.class));later();},false);
        button(content,tr("Pick a local character image","导入本地角色图片"),()->open("image/*",PICK_PET),false);
        button(content,tr("Restore theme character","恢复主题角色"),()->{
            deleteFile(PetService.IMPORT_FILE);p.edit().putLong("ov_pet_asset_tick",SystemClock.elapsedRealtime()).apply();
            OverlayCommon.toast(this,"已恢复主题角色","Theme character restored");
        },false);
        if(OverlayCommon.approvedLivePet(this)){
            toggle("ov_pet_3d","Try live 3D pet (experimental)","尝试实时 3D 桌宠（实验性）",false);
            text(content,tr("2D remains the default and is used automatically if 3D cannot render or if you import another image. 3D pauses when hidden.","默认使用二维素材。3D 不可用或导入了其他角色图时自动使用二维；隐藏时停止渲染。"),12,muted);
        }
        value("ov_pet_size","Pet size","桌宠大小",66,168,96);
        field("ov_pet_phrase","Touch bubble","点击时的气泡文字",90);
        toggle("ov_pet_snap","Snap to the side after dragging","拖动后自动贴边",true);
        toggle("ov_pet_passthrough","Display-only, allow touch through","只展示，允许触摸穿透",false);
        toggle("ov_pet_sleep","Sleep at 23:00–07:00","23:00–07:00 夜间休息",true);
        toggle("ov_pet_quiet","Quiet mode (no movement or bubbles)","勿扰（不动、不显示气泡）",false);
        text(content,tr("Drag to move; double tap to interact; long press to hide or stop. Screen lock, landscape (optional) and screen-off hide the overlay.","拖动移动，双击互动，长按可隐藏或退出。熄屏、锁屏和可选的横屏模式会隐藏悬浮窗。"),13,muted);

        section("OriginOS","OriginOS 兼容");
        text(content,tr("If Atomic Island overlaps, pick “Below camera”. Per-app foreground, keyboard and portrait full-screen detection are not available without additional access. Window glass is translucent approximation, not screen recording or true blur.","原子岛重叠时用「挖孔下方」。未读取前台应用，无法判断竖屏全屏游戏、键盘弹出或指定应用。悬浮玻璃为半透明近似，不录屏，也不读取其他应用画面。"),13,muted);
        text(content,tr("If an overlay disappears, first check lock/landscape/power saver, then check vivo's background and startup settings for Christina UI. System menu names vary. This app never changes those settings for you.","悬浮模块消失时，可先检查锁屏、横屏与省电模式，再在 vivo 设置里检查 Christina UI 的后台运行、自启动和电池管理。菜单随系统版本变化，软件不会替你修改系统设置。"),13,muted);
        button(content,tr("Open Christina app settings","打开 Christina 应用设置"),()->{
            try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(Exception e){}
        },false);
    }
    private void chooseTimer(){
        EditText e=new EditText(this);e.setInputType(InputType.TYPE_CLASS_NUMBER);e.setHint("5");
        new AlertDialog.Builder(this).setTitle(tr("Minutes (1–1440)","分钟（1–1440）")).setView(e).setNegativeButton(tr("Cancel","取消"),null)
            .setPositiveButton(tr("Start","开始"),(d,w)->{
                try{int n=Integer.parseInt(e.getText().toString().trim());if(n>0&&n<=1440)timer(n);else throw new IllegalArgumentException();}
                catch(Exception ex){OverlayCommon.toast(this,"请输入 1–1440 分钟","Enter 1–1440 minutes");}
            }).show();
    }
    private void timer(int min){start(IslandService.class,new Intent().setAction(IslandService.TIMER).putExtra("minutes",min));}
    private void start(Class<?> target,Intent info){
        boolean nativeTimer=target==IslandService.class&&info!=null&&IslandService.TIMER.equals(info.getAction())
            &&info.getIntExtra("minutes",0)>0&&TimerNotice.enabled(this);
        boolean stopping=target==IslandService.class&&info!=null&&IslandService.STOP_TIMER.equals(info.getAction())&&IslandService.running;
        if(!OverlayCommon.overlayOk(this)&&!nativeTimer&&!stopping){OverlayCommon.toast(this,"请先授权悬浮窗，或为倒计时打开系统通知","Allow overlays, or enable notifications for countdowns");OverlayCommon.openOverlay(this);return;}
        try{
            Intent i=info==null?new Intent():info;
            i.setClass(this,target);startForegroundService(i);later();
        }catch(RuntimeException e){OverlayCommon.toast(this,"系统未允许启动服务，请检查权限","Unable to start service; check permissions");}
    }
    private void later(){if(statusTick!=null){main.removeCallbacks(statusTick);main.postDelayed(statusTick,500);}}
    private void updateStatus(){
        if(overlayStatus==null)return;
        overlayStatus.setText(OverlayCommon.overlayOk(this)?tr("Draw over apps: allowed","悬浮窗：已授权"):tr("Draw over apps: off","悬浮窗：未授权"));
        nlsStatus.setText(OverlayCommon.listenerOk(this)?tr("Media / notification access: allowed","媒体／通知访问：已授权"):tr("Media / notification access: off","媒体／通知访问：未授权"));
        islandStatus.setText(IslandService.running?tr("Island service: running","灵动岛服务：运行中"):tr("Island service: stopped","灵动岛服务：已停止"));
        if(timerStatus!=null){
            int mode=TimerNotice.activeMode(this);
            timerStatus.setText(mode==2?tr("Current countdown: system promoted","当前倒计时：系统已标记为实时活动"):
                mode==1?tr("Current status: ordinary system notification","当前状态：普通系统通知"):tr("No countdown notification currently posted","当前没有倒计时通知"));
        }
        petStatus.setText(PetService.running?tr("Pet service: running","桌宠服务：运行中"):tr("Pet service: stopped","桌宠服务：已停止"));
    }
    private void settings(String action){try{startActivity(new Intent(action));}catch(Exception e){startActivity(new Intent(Settings.ACTION_SETTINGS));}}
    private TextView text(LinearLayout parent,String s,int z,int c){
        TextView t=OverlayCommon.text(this,s,z,c);t.setPadding(0,dp(5),0,dp(6));t.setLineSpacing(dp(2),1f);parent.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;
    }
    private void section(String en,String zh){
        TextView t=text(content,tr(en,zh),18,fg); t.setTypeface(null,android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams l=(LinearLayout.LayoutParams)t.getLayoutParams();l.topMargin=dp(16);t.setLayoutParams(l);
    }
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);content.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
    private void button(LinearLayout parent,String s,Runnable run,boolean primary){
        TextView b=OverlayCommon.text(this,s,14,primary?0xff241934:fg);
        b.setGravity(Gravity.CENTER);b.setMinimumHeight(dp(45));b.setPadding(dp(8),dp(9),dp(8),dp(9));
        b.setBackground(OverlayCommon.bg(primary?OverlayCommon.accent(this):card,dp(17),0x48bbabd0));
        b.setClickable(true);b.setFocusable(true);b.setOnClickListener(v->run.run());
        LinearLayout.LayoutParams lp=parent.getOrientation()==LinearLayout.HORIZONTAL?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(dp(2),dp(4),dp(2),dp(4));parent.addView(b,lp);
    }
    private void toggle(String key,String en,String cn,boolean fallback){
        Switch v=new Switch(this);v.setText(tr(en,cn));v.setTextColor(fg);v.setTextSize(14);v.setPadding(dp(2),dp(8),dp(2),dp(8));
        v.setChecked(p.getBoolean(key,fallback));content.addView(v,new LinearLayout.LayoutParams(-1,-2));
        v.setOnCheckedChangeListener((b,c)->{p.edit().putBoolean(key,c).apply();if(key.startsWith("ov_timer_"))later();});
    }
    private void choice(String key,String en,String cn,String[] names,String[] zh,int fallback){
        final String[] labels=OverlayCommon.zh(this)?zh:names;
        TextView b=text(content,tr(en,cn)+" · "+labels[OverlayCommon.clamp(p.getInt(key,fallback),0,labels.length-1)],15,fg);
        b.setBackground(OverlayCommon.bg(card,dp(12),0x44a391b9));b.setPadding(dp(13),dp(13),dp(10),dp(13));
        b.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(tr(en,cn)).setSingleChoiceItems(labels,p.getInt(key,fallback),(d,n)->{
            p.edit().putInt(key,n).apply();b.setText(tr(en,cn)+" · "+labels[n]);preview();d.dismiss();
        }).show());
    }
    private void value(String key,String en,String cn,int lo,int hi,int initial){
        TextView label=text(content,"",14,fg);int v=OverlayCommon.clamp(p.getInt(key,initial),lo,hi);
        label.setText(tr(en,cn)+" · "+v+" dp");
        SeekBar b=new SeekBar(this);b.setMax(hi-lo);b.setProgress(v-lo);content.addView(b);
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int q,boolean from){label.setText(tr(en,cn)+" · "+(q+lo)+" dp");if(from){p.edit().putInt(key,q+lo).apply();preview();}}
            public void onStopTrackingTouch(SeekBar s){}
        });
    }
    private void preview(){
        if(demo==null)return;
        int style=OverlayCommon.clamp(p.getInt("ov_style",1),0,4);
        demo.setBackground(OverlayCommon.capsule(this,style,dp(p.getInt("ov_radius",22))));
        demo.setTextColor(OverlayCommon.capsuleText(style));
        demo.setText(tr("Appearance preview","样式预览")+(style==4?"     ◇":""));
        demo.setMinimumHeight(dp(p.getInt("ov_height",38)));
        LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(Math.min(dp(p.getInt("ov_width",218)),getResources().getDisplayMetrics().widthPixels-dp(56)),-2);
        l.gravity=Gravity.CENTER_HORIZONTAL;l.topMargin=dp(8);l.bottomMargin=dp(8);demo.setLayoutParams(l);
    }
    private void gesture(String[] g){
        String[] vals={"expand","collapse","dismiss","snooze","music","open","none"};
        String[] labels=OverlayCommon.zh(this)?new String[]{"切换展开","收起","关闭提示","隐藏一分钟","暂停／播放","打开来源","无操作"}:
             new String[]{"Toggle expansion","Collapse","Dismiss prompt","Hide for 1 min","Play / pause","Open source","No action"};
        String key="ov_gesture_"+g[0];
        button(content,tr(g[1],g[2]),()->{
            int current=Math.max(0,Arrays.asList(vals).indexOf(p.getString(key,g[3])));
            new AlertDialog.Builder(this).setTitle(tr(g[1],g[2])).setSingleChoiceItems(labels,current,(d,n)->{
                p.edit().putString(key,vals[n]).apply();d.dismiss();
            }).show();
        },false);
    }
    private void field(String key,String en,String cn,int max){
        button(content,tr(en,cn),()->{
            EditText e=new EditText(this);e.setSingleLine(true);e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});
            e.setText(p.getString(key,""));
            if(!key.equals("ov_pet_phrase"))e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            new AlertDialog.Builder(this).setTitle(tr(en,cn)).setView(e).setNegativeButton(tr("Cancel","取消"),null)
                .setPositiveButton(tr("Save","保存"),(d,w)->p.edit().putString(key,e.getText().toString().trim()).apply()).show();
        },false);
    }
    private void chooseApps(String key){
        Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        java.util.List<ResolveInfo> source=getPackageManager().queryIntentActivities(launcher,0);
        java.util.LinkedHashMap<String,String> app=new java.util.LinkedHashMap<>();
        for(ResolveInfo i:source){String pack=i.activityInfo.packageName;if(!pack.equals(getPackageName()))app.put(pack,String.valueOf(i.loadLabel(getPackageManager())));}
        java.util.List<String> pkgs=new java.util.ArrayList<>(app.keySet());pkgs.sort(java.util.Comparator.comparing(k->app.get(k),String.CASE_INSENSITIVE_ORDER));
        if(pkgs.isEmpty()){OverlayCommon.toast(this,"没有可列的桌面应用","No visible launcher apps");return;}
        String old=p.getString(key,"");
        String[] labels=new String[pkgs.size()];boolean[] selected=new boolean[pkgs.size()];
        for(int i=0;i<pkgs.size();i++){labels[i]=app.get(pkgs.get(i));selected[i]=OverlayCommon.inList(old,pkgs.get(i));}
        new AlertDialog.Builder(this).setTitle(key.equals("ov_notification_details")?tr("Summary apps","允许展示摘要的应用"):tr("Allowed notification apps","允许通知的应用"))
            .setMultiChoiceItems(labels,selected,(d,i,on)->selected[i]=on).setNegativeButton(tr("Cancel","取消"),null)
            .setPositiveButton(tr("Save","保存"),(d,w)->{
                java.util.Set<String> set=new java.util.LinkedHashSet<>();
                for(String k:old.split("[,，;；\\s]+"))if(!k.isEmpty()&&!app.containsKey(k))set.add(k);
                for(int j=0;j<selected.length;j++)if(selected[j])set.add(pkgs.get(j));
                p.edit().putString(key,String.join(",",set)).apply();
            }).show();
    }
    private void open(String mime,int req){try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE),req);}catch(Exception e){OverlayCommon.toast(this,"未找到系统文件选择器","No system file picker available");}}
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||(req!=PICK_PET&&req!=PICK_LRC))return;
        Uri uri=data.getData();
        new Thread(()->{
            try{
                if(req==PICK_PET){savePet(uri);p.edit().putLong("ov_pet_asset_tick",SystemClock.elapsedRealtime()).apply();}
                else{saveLyrics(uri);p.edit().putLong("ov_lyrics_tick",SystemClock.elapsedRealtime()).apply();}
                runOnUiThread(()->OverlayCommon.toast(this,"已保存到本机","Saved on this device"));
            }catch(Exception e){runOnUiThread(()->OverlayCommon.toast(this,"不能导入该文件","Unable to import this file"));}
        },"Christina import").start();
    }
    private void savePet(Uri u)throws IOException {
        Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),u),(d,info,src)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            if(w<=0||h<=0||w>16000||h>16000)throw new IllegalArgumentException("image bounds");
            int max=Math.max(w,h);d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            if(max>600)d.setTargetSize(Math.max(1,w*600/max),Math.max(1,h*600/max));
        });
        File dst=new File(getFilesDir(),PetService.IMPORT_FILE),tmp=File.createTempFile("pet",".png",getFilesDir());
        try{
            try(FileOutputStream o=new FileOutputStream(tmp)){if(!b.compress(Bitmap.CompressFormat.PNG,100,o))throw new IOException("PNG");}
            if(!tmp.renameTo(dst))throw new IOException("store image");
        }finally{tmp.delete();}
    }
    private void saveLyrics(Uri u)throws IOException {
        byte[] v;
        try(InputStream in=getContentResolver().openInputStream(u);ByteArrayOutputStream o=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("document");
            byte[] buf=new byte[4096];int n;
            while((n=in.read(buf))!=-1){if(o.size()+n>131072)throw new IOException("LRC size");o.write(buf,0,n);}
            v=o.toByteArray();
        }
        if(!LrcLyrics.validate(v))throw new IOException("LRC format");
        File tmp=File.createTempFile("lrc",".tmp",getFilesDir());
        try{try(FileOutputStream o=new FileOutputStream(tmp)){o.write(v);}
            if(!tmp.renameTo(new File(getFilesDir(),"island_lyrics.lrc")))throw new IOException("store LRC");
        }finally{tmp.delete();}
    }
}
