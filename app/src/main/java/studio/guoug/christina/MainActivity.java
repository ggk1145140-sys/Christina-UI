package studio.guoug.christina;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public final class MainActivity extends Activity {
 SharedPreferences prefs;
 private LinearLayout root,body,controls;
 private FrameLayout content;
 private String[] tabs={"首页","美化","编辑器","主题库","设置"};
 private String[] glyphs={"✧","◈","⊞","▤","◉"};
 private static final String[] EN={"Home","Modules","Studio","Themes","Settings"};
 private boolean english,dark;
 private int tab,accent,secondary,surface,back,ink,muted,selected=-1,scrollY;
 private Layout layout;
 private final LinkedHashSet<Integer> group=new LinkedHashSet<>();
 private Layout.Layer pictureTarget;
 private ThemePreview preview;
 private ScrollView scroll;
 private final Deque<String> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private static final int IMPORT=401,EXPORT=402,CHAR=403,BACKDROP=404,LAYER_IMAGE=405;
 private Themes.Pack exporting;
 private final Handler ui=new Handler(Looper.getMainLooper());

 @Override public void onCreate(Bundle state){
   super.onCreate(state); Themes.configureOptional3dWallpaper(this); prefs=Themes.prefs(this); layout=Layout.from(prefs);
   if(state!=null){
     tab=state.getInt("tab",0);selected=state.getInt("selected",-1);
     int pending=state.getInt("pending_image",-1);
     if(pending>=0&&pending<layout.layers.size())pictureTarget=layout.layers.get(pending);
     int[] ids=state.getIntArray("group");
     if(ids!=null)for(int i:ids)if(i>=0&&i<layout.layers.size())group.add(i);
   }
   draw(false);
 }
 @Override public void onSaveInstanceState(Bundle s){
   s.putInt("tab",tab);s.putInt("selected",selected);s.putInt("pending_image",pictureTarget==null?-1:layout.layers.indexOf(pictureTarget));
   s.putIntArray("group",group.stream().mapToInt(Integer::intValue).toArray());super.onSaveInstanceState(s);
 }
 @Override protected void onResume(){super.onResume();if(prefs!=null&&(tab==0||tab==4))draw(false);}
 @Override protected void onDestroy(){io.shutdown();super.onDestroy();}
 private String tr(String cn,String en){return english?en:cn;}
 private int dp(float f){return (int)(getResources().getDisplayMetrics().density*f+.5f);}
 private void palette(){
   english=prefs.getString("language","zh").equals("en");
   int i=Themes.index(prefs.getString("theme","dream"));
   String mode=prefs.getString("mode","system");
   dark=mode.equals("dark")||(mode.equals("system")&&((getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES));
   accent=Themes.accent(this);secondary=prefs.getInt("secondary",Themes.SECOND[i]);
   surface=dark?Themes.DARK[i]:prefs.getInt("surface",Themes.LIGHT[i]);
   back=dark?prefs.getInt("background",Themes.BG[i]):GlassRenderer.mix(0xfff8f5fa,surface,.5f);
   ink=dark?0xfff5effb:0xff261c37;muted=dark?0xffc5b7d2:0xff645871;
 }
 private void draw(boolean keep){
   int saved=keep&&scroll!=null?scroll.getScrollY():0;
   palette();
   root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
   root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{
     GlassRenderer.mix(back,accent,dark?.13f:.18f),back,surface
   }));
   setContentView(root);getWindow().setStatusBarColor(Color.TRANSPARENT);getWindow().setNavigationBarColor(Color.TRANSPARENT);
   root.post(()->{
     WindowInsetsController bars=getWindow().getInsetsController();
     int flags=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
     if(bars!=null)bars.setSystemBarsAppearance(dark?0:flags,flags);
   });
   root.setOnApplyWindowInsetsListener((v,w)->{
     InsetsBridge.apply(v,w);return w;
   });
   FrameLayout h=new FrameLayout(this);h.setPadding(dp(22),dp(6),dp(22),dp(3));
   TextView title=text("✦  CHRISTINA",14,true);title.setLetterSpacing(.23f);
   FrameLayout.LayoutParams ht=new FrameLayout.LayoutParams(-2,dp(41),Gravity.START|Gravity.CENTER_VERTICAL);h.addView(title,ht);
   TextView version=text("STUDIO / 01",9,false);version.setTextColor(muted);version.setLetterSpacing(.21f);
   h.addView(version,new FrameLayout.LayoutParams(-2,dp(40),Gravity.END|Gravity.CENTER_VERTICAL));root.addView(h,new LinearLayout.LayoutParams(-1,dp(48)));
   content=new FrameLayout(this);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
   scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
   content.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
   body=vertical();body.setPadding(dp(22),dp(8),dp(22),dp(26));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
   switch(tab){case 1: modules();break;case 2: editor();break;case 3: library();break;case 4: settings();break;default: home();}
   LinearLayout nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER);nav.setPadding(dp(6),dp(5),dp(6),dp(4));
   nav.setBackground(GlassRenderer.surface(GlassRenderer.mix(surface,accent,dark?.12f:.14f),surface,dp(20),GlassRenderer.alpha(Color.WHITE,dark?.22f:.68f)));
   for(int i=0;i<5;i++){
     final int idx=i;LinearLayout b=vertical();b.setGravity(Gravity.CENTER);b.setPadding(0,dp(2),0,dp(3));
     if(idx==tab)b.setBackground(GlassRenderer.surface(GlassRenderer.mix(accent,surface,dark?.52f:.32f),GlassRenderer.mix(accent,surface,dark?.72f:.51f),dp(16),0x30ffffff));
     TextView mark=text(glyphs[i],17,false);mark.setGravity(Gravity.CENTER);b.addView(mark,new LinearLayout.LayoutParams(-1,dp(26)));
     TextView lt=text(english?EN[i]:tabs[i],10,idx==tab);lt.setGravity(Gravity.CENTER);lt.setSingleLine(true);b.addView(lt,new LinearLayout.LayoutParams(-1,dp(19)));
     b.setContentDescription((english?EN[i]:tabs[i])+(idx==tab?tr("，当前页面",", selected"):""));b.setSelected(idx==tab);b.setFocusable(true);b.setOnClickListener(v->{if(tab!=idx){tab=idx;draw(false);Spring.arrive(body);}});
     LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,dp(52),1);np.setMargins(dp(2),0,dp(2),0);nav.addView(b,np);
   }
   LinearLayout.LayoutParams bar=new LinearLayout.LayoutParams(-1,dp(63));bar.setMargins(dp(10),dp(3),dp(10),dp(5));root.addView(nav,bar);
   root.requestApplyInsets();if(saved>0)scroll.post(()->scroll.scrollTo(0,saved));
 }
 private static final class InsetsBridge{
   static void apply(View v,WindowInsets w){android.graphics.Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
     v.setPadding(i.left,i.top,i.right,Math.max(i.bottom,w.getInsets(WindowInsets.Type.ime()).bottom));}
 }
 private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private TextView text(String s,int sp,boolean bold){
   TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(ink);t.setGravity(Gravity.CENTER_VERTICAL);t.setIncludeFontPadding(false);
   if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
 }
 private void add(View v){body.addView(v,new LinearLayout.LayoutParams(-1,-2));}
 private void spacer(LinearLayout parent,int n){parent.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
 private void heading(String over,String title,String desc){
   TextView a=text(over,10,true);a.setTextColor(muted);a.setLetterSpacing(.17f);add(a);spacer(body,1);
   TextView b=text(title,33,true);b.setTypeface(Typeface.create("serif",Typeface.NORMAL));b.setPadding(0,dp(6),0,0);add(b);
   if(!desc.isEmpty()){TextView n=text(desc,13,false);n.setTextColor(muted);n.setLineSpacing(dp(2),1.1f);n.setPadding(0,dp(10),0,0);add(n);}spacer(body,17);
 }
 private void section(String title){TextView t=text(title,16,true);t.setPadding(0,dp(16),0,dp(8));add(t);}
 private void note(LinearLayout parent,String label){
   TextView s=text(label,12,false);s.setTextColor(muted);s.setPadding(0,dp(7),0,dp(7));s.setLineSpacing(dp(2),1.08f);parent.addView(s,new LinearLayout.LayoutParams(-1,-2));
 }
 private TextView button(String s,Runnable act){
   TextView x=text(s,13,true);x.setGravity(Gravity.CENTER);x.setMinHeight(dp(44));x.setPadding(dp(8),dp(8),dp(8),dp(8));
   x.setBackground(GlassRenderer.surface(GlassRenderer.mix(accent,surface,dark?.60f:.34f),GlassRenderer.mix(accent,surface,dark?.76f:.66f),dp(13),GlassRenderer.alpha(0xffffffff,dark?.22f:.57f)));
   x.setFocusable(true);x.setOnClickListener(v->{if(prefs.getBoolean("haptics",false))v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);Spring.tap(v);act.run();});return x;
 }
 private void action(LinearLayout parent,String s,Runnable a){
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));parent.addView(button(s,a),lp);
 }
 private void two(LinearLayout parent,String a,Runnable ar,String b,Runnable br){
   LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER);
   LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-2,1);l.setMargins(0,dp(3),dp(4),dp(3));
   row.addView(button(a,ar),l);
   LinearLayout.LayoutParams r=new LinearLayout.LayoutParams(0,-2,1);r.setMargins(dp(4),dp(3),0,dp(3));
   row.addView(button(b,br),r); parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
 }
 private void listRow(String title,String detail,Runnable action) {
   LinearLayout li=new LinearLayout(this);li.setGravity(Gravity.CENTER_VERTICAL);li.setPadding(dp(2),dp(12),dp(2),dp(12));
   LinearLayout labels=vertical();TextView a=text(title,16,true);labels.addView(a);TextView d=text(detail,12,false);d.setTextColor(muted);d.setPadding(0,dp(4),0,0);d.setLineSpacing(dp(1),1.06f);labels.addView(d);
   li.addView(labels,new LinearLayout.LayoutParams(0,-2,1));TextView arrow=text("↗",15,false);li.addView(arrow,new LinearLayout.LayoutParams(dp(23),-2));
   li.setOnClickListener(v->action.run());li.setFocusable(true);add(li);separator();
 }
 private void separator(){View v=new View(this);v.setBackgroundColor(GlassRenderer.alpha(muted,.15f));body.addView(v,new LinearLayout.LayoutParams(-1,1));}
 private String currentTheme(){String t=prefs.getString("active_pack_name","");return t.isEmpty()?Themes.NAMES[Themes.index(prefs.getString("theme","dream"))]:t;}
 private void jump(int index){tab=index;draw(false);}
 private void home(){
   heading(tr("01 / 个人空间","01 / PERSONAL SPACE"),currentTheme(),tr("让桌面像自己的房间。","Make your screen feel like your own space."));
   preview=new ThemePreview(this,layout,false);
   preview.onAction=this::runPreviewAction;
   body.addView(preview,new LinearLayout.LayoutParams(-1,dp(312)));spacer(body,12);
   two(body,tr("进入编辑器","Open studio"),()->jump(2),tr("浏览四套主题","Browse themes"),()->jump(3));
   section(tr("设备状态","Your device"));
   BatteryManager b=getSystemService(BatteryManager.class);int bat=b==null?-1:b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
   boolean overlay=Settings.canDrawOverlays(this);
   String info=(bat>=0&&bat<=100?tr("电量 ","Battery ")+bat+"% · ":"")+"Android "+Build.VERSION.RELEASE+" · "+(overlay?tr("已允许悬浮","overlay granted"):tr("未允许悬浮","overlay off"));
   note(body,info);
   listRow(tr("打开悬浮模块","Floating modules"),tr("灵动岛、桌宠和权限","Island, pet and permissions"),this::overlay);
   listRow(tr("原生桌面工具","Home tools"),tr("动态壁纸、组件和图标","Live wallpaper, widgets and icons"),this::desktop);
 }
 private void modules(){
   heading(tr("02 / 原生增强","02 / SYSTEM ENHANCEMENTS"),tr("美化模块","Modules"),tr("模块独立启停。保留原来的 OriginOS 桌面。","Enable modules separately without replacing your home screen."));
   listRow(tr("灵动岛与桌宠","Island & desktop pet"),tr("媒体会话、通知、悬浮位置与互动","Media sessions, notifications, position and interaction"),this::overlay);
   listRow(tr("壁纸、桌面组件和图标","Wallpaper, widgets & icons"),tr("系统动态壁纸、桌面小组件和固定快捷方式","Live wallpaper, app widgets and pinned shortcuts"),this::desktop);
   if (Themes.experimental3d(this))
      listRow(tr("知夏 · 3D 角色","Christina · 3D character"),tr("拖动旋转角色，切换骨骼动画","Orbit the character and select a skeletal animation"),()->launchPanel("studio.guoug.christina.renderer.CharacterPanel"));
   listRow(tr("导入角色图片","Import character art"),tr("文件选择器授权单张本地图片","Choose a single file; no broad storage access"),()->pick("image/*",CHAR));
   listRow(tr("预览背景图片","Studio background image"),tr("只用于本应用预览，可选从图片提色","Local studio backdrop; optional palette extraction"),()->pick("image/*",BACKDROP));
   listRow(tr("后台运行帮助","OriginOS compatibility"),tr("原子岛共存、权限和电池管理","System island coexistence, permissions and battery"),this::compatInfo);
 }
 private void overlay(){launchPanel("studio.guoug.christina.overlay.OverlayPanel");}
 private void desktop(){launchPanel("studio.guoug.christina.home.HomePanel");}
 private void launchPanel(String n){
   try{Class<?> cl=Class.forName(n);Method m=cl.getMethod("show",Activity.class);m.invoke(null,this);}
   catch(Exception e){alert(tr("模块未随本构建打包","Module not packaged"),tr("此按钮没有启动系统服务。","No system service was started."));}
 }
 private void syncWallpaperCharacter(){
   Layout.Layer found=null;
   for(Layout.Layer l:layout.layers)if(l.type.equals("character"))found=l;
   if(found==null){toast(tr("请先添加角色图层","Add a character layer first"));return;}
   final Layout.Layer layer=found;
   confirm(tr("同步角色到动态壁纸？","Sync character to the live wallpaper?"),
      tr("同步最上层角色的位置、大小、透明度和旋转，不会切换系统壁纸。桌面比例不同，实际显示以系统预览为准。","Copies the top character's position, size, opacity and rotation without changing the active wallpaper. Check the Android preview for its aspect ratio."),()->{
        prefs.edit().putBoolean("home_wall_character_on",true).putInt("home_wall_x",Math.round(layer.x*100)).putInt("home_wall_y",Math.round(layer.y*100))
           .putInt("home_wall_size",Math.max(15,Math.min(95,Math.round(layer.scale*98)))).putInt("home_wall_alpha",Math.round(layer.opacity*100))
           .putInt("home_wall_rotate",Math.max(-45,Math.min(45,Math.round(layer.rotation)))).apply();
        toast(tr("壁纸角色配置已更新","Wallpaper character updated"));
      });
 }
 private void editor(){
   heading(tr("03 / 配置工作台","03 / DESIGN STUDIO"),tr("主题编辑器","Theme studio"),tr("选中图层后拖动，或在下方精调。预览随配置更新。","Drag a layer or fine-tune it below. Changes are previewed live."));
   preview=new ThemePreview(this,layout,true);preview.choice=selected;preview.group.addAll(group);
   preview.onStart=this::checkpoint;
   preview.onEnd=()->{persistLayout();drawControls();};
   preview.onSelect=()->{selected=preview.choice;group.clear();group.addAll(preview.group);drawControls();};
   body.addView(preview,new LinearLayout.LayoutParams(-1,dp(298)));spacer(body,7);
   two(body,tr("撤销","Undo"),()->history(undo,redo),tr("重做","Redo"),()->history(redo,undo));
   two(body,tr("添加图层","Add layer"),this::addLayer,tr("图层列表","Layers"),this::selectLayer);
   two(body,tr("多选图层","Multi-select"),this::multiSelect,tr("试用按钮","Try buttons"),this::livePreview);
   boolean grid=prefs.getBoolean("editor_grid",true);
   two(body,grid?tr("关闭吸附","Disable snapping"):tr("启用吸附","Enable snapping"),()->{prefs.edit().putBoolean("editor_grid",!grid).apply();draw(true);},tr("保存配置","Save layout"),()->{persistLayout();toast(tr("已保存布局","Layout saved"));});
   controls=vertical();add(controls);drawControls();
   action(body,tr("同步角色到动态壁纸","Sync character to live wallpaper"),this::syncWallpaperCharacter);
   section(tr("玻璃材质","Glass material"));
   note(body,tr("预览内对背景真实采样；原生组件和悬浮窗使用近似玻璃，不读取其它应用画面。","The studio samples its own backdrop. Widgets and overlays approximate glass without capturing other apps."));
   for(Object[] item:new Object[][]{
     {"opacity",tr("透明度","Opacity"),.10f,1f,.67f},{"blur",tr("模糊","Blur"),0f,40f,14f},
     {"radius",tr("圆角","Corner radius"),0f,64f,26f},{"gloss",tr("光泽","Gloss"),0f,1f,.58f},
     {"refraction",tr("折射","Refraction"),0f,1f,.3f},{"tint",tr("染色","Tint"),0f,1f,.27f},
     {"saturation",tr("饱和度","Saturation"),0f,2f,1.08f},{"brightness",tr("亮度","Brightness"),.4f,1.8f,1.02f},
     {"inner_shadow",tr("内部阴影","Inner shadow"),0f,1f,.22f},{"outer_shadow",tr("外部阴影","Outer shadow"),0f,1f,.24f},
     {"stroke_width",tr("描边宽度","Stroke width"),0f,5f,1f},{"stroke_alpha",tr("描边透明度","Stroke opacity"),0f,1f,.42f},
     {"noise",tr("噪点","Grain"),0f,.35f,.09f},{"highlight_direction",tr("高光方向","Highlight angle"),0f,360f,38f}
   }){
     String k="glass_"+item[0];float d=(Float)item[4];slider(body,(String)item[1],(Float)item[2],(Float)item[3],prefs.getFloat(k,d),v->{prefs.edit().putFloat(k,v).apply();preview.invalidate();},null);
   }
   action(body,tr("恢复默认布局","Reset layout"),()->confirm(tr("恢复默认布局？","Reset layout?"),tr("可用撤销恢复修改。","Undo remains available."),()->{checkpoint();layout=Layout.defaults();group.clear();selected=-1;persistLayout();draw(true);}));
 }
 private void runPreviewAction(String a){
   switch(a){case "themes"->jump(3);case "modules"->jump(1);case "settings"->jump(4);case "home"->jump(0);default->{}}
 }
 private void livePreview(){
   ThemePreview view=new ThemePreview(this,layout,false);view.setMinimumHeight(dp(330));
   AlertDialog d=new AlertDialog.Builder(this).setTitle(tr("运行预览","Interactive preview")).setView(view).setNegativeButton(tr("返回编辑","Return to studio"),null).create();
   view.onAction=a->{d.dismiss();runPreviewAction(a);};
   d.show();
 }
 private void addLayer(){
   if(layout.layers.size()>=24){toast(tr("最多 24 个图层","24-layer limit"));return;}
   String[] types={"glass","clock","date","battery","text","character","image","shape","divider","progress","ring","icon","button","data"};
   String[] titles=Arrays.stream(types).map(this::pretty).toArray(String[]::new);
   new AlertDialog.Builder(this).setTitle(tr("添加图层","Add layer")).setItems(titles,(d,i)->{
       checkpoint();String type=types[i];String text=type.equals("icon")?"✦":type.equals("button")?tr("打开主题库","Open themes"):type.equals("text")?tr("新的文字","New text"):"";
       Layout.Layer fresh=new Layout.Layer(type,.5f,.5f,.8f,1,text);
       if(type.equals("button"))fresh.action="themes";if(type.equals("shape")||type.equals("progress")||type.equals("ring"))fresh.color=accent;
       layout.layers.add(fresh);group.clear();selected=layout.layers.size()-1;persistLayout();redrawEditor();
   }).show();
 }
 private String[] layerNames(){String[] a=new String[layout.layers.size()];for(int i=0;i<a.length;i++)a[i]=(i+1)+" · "+pretty(layout.layers.get(i).type);return a;}
 private void selectLayer(){
   if(layout.layers.isEmpty()){toast(tr("没有图层","No layers"));return;}
   new AlertDialog.Builder(this).setTitle(tr("选择图层","Select layer")).setSingleChoiceItems(layerNames(),selected,(d,i)->{group.clear();selected=i;d.dismiss();redrawEditor();}).setNegativeButton(tr("取消","Cancel"),null).show();
 }
 private void multiSelect(){
   if(layout.layers.isEmpty()){toast(tr("没有图层","No layers"));return;}
   boolean[] checked=new boolean[layout.layers.size()];
   for(int i:group)if(i>=0&&i<checked.length)checked[i]=true;
   if(group.isEmpty()&&selected>=0&&selected<checked.length)checked[selected]=true;
   new AlertDialog.Builder(this).setTitle(tr("多选图层","Select multiple layers")).setMultiChoiceItems(layerNames(),checked,(d,i,on)->checked[i]=on)
     .setNegativeButton(tr("取消","Cancel"),null).setPositiveButton(tr("选定","Select"),(d,x)->{
       group.clear();selected=-1;for(int i=0;i<checked.length;i++)if(checked[i]){group.add(i);selected=i;}
       if(group.size()==1)group.clear();redrawEditor();
     }).show();
 }
 private String pretty(String type){return switch(type){
   case "clock"->tr("时钟","Clock");case "date"->tr("日期","Date");case "battery"->tr("电量","Battery");case "text"->tr("文本","Text");case "character"->tr("角色","Character");case "image"->tr("图像","Image");
   case "shape"->tr("形状","Shape");case "divider"->tr("分割线","Divider");case "progress"->tr("横向进度","Progress bar");case "ring"->tr("圆形进度","Progress ring");
   case "icon"->tr("符号图标","Icon");case "button"->tr("交互按钮","Action button");case "data"->tr("动态变量","Live variable");default->tr("玻璃","Glass");};
 }
 private void groupControls(){
   note(controls,tr("已选中 ","Selected: ")+group.size()+tr(" 个图层。拖动其中一个可整体移动。"," layers. Drag any selected layer to move all."));
   two(controls,tr("对齐 X 中心","Align X centers"),()->groupAlign(true,false),tr("对齐 Y 中心","Align Y centers"),()->groupAlign(false,false));
   if(group.size()>2)two(controls,tr("横向等距","Distribute horizontally"),()->groupAlign(true,true),tr("纵向等距","Distribute vertically"),()->groupAlign(false,true));
   two(controls,tr("批量复制","Duplicate group"),()->{
      if(layout.layers.size()+group.size()>24){toast(tr("最多 24 个图层","24-layer limit"));return;}
      checkpoint();List<Integer> ordered=new ArrayList<>(group);Collections.sort(ordered);group.clear();
      for(int i:ordered){Layout.Layer a=layout.layers.get(i).copy();a.x=Math.min(1,a.x+.03f);a.y=Math.min(1,a.y+.03f);layout.layers.add(a);group.add(layout.layers.size()-1);}
      selected=layout.layers.size()-1;updateLayout();redrawEditor();
   },tr("删除选中","Delete selection"),()->{
      checkpoint();List<Integer> ids=new ArrayList<>(group);ids.sort(Comparator.reverseOrder());
      for(int i:ids)layout.layers.remove(i);group.clear();selected=-1;updateLayout();redrawEditor();
   });
   action(controls,tr("取消多选","Clear selection"),()->{group.clear();selected=-1;redrawEditor();});
 }
 private void groupAlign(boolean x,boolean space){
   List<Layout.Layer> layers=new ArrayList<>();for(int i:group)layers.add(layout.layers.get(i));if(layers.size()<2)return;
   checkpoint();
   if(space){
     layers.sort(Comparator.comparingDouble(l->x?l.x:l.y));
     float first=x?layers.get(0).x:layers.get(0).y,last=x?layers.get(layers.size()-1).x:layers.get(layers.size()-1).y;
     for(int i=0;i<layers.size();i++){float v=first+(last-first)*i/(layers.size()-1f);if(x)layers.get(i).x=v;else layers.get(i).y=v;}
   }else {
     float sum=0;for(Layout.Layer l:layers)sum+=x?l.x:l.y;
     for(Layout.Layer l:layers){if(x)l.x=sum/layers.size();else l.y=sum/layers.size();}
   }
   updateLayout();redrawEditor();
 }
 private void layerChoice(String title,String[] labels,String[] ids,String picked,java.util.function.Consumer<String> setter){
   new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(labels,Arrays.asList(ids).indexOf(picked),(d,i)->{
     d.dismiss();checkpoint();setter.accept(ids[i]);updateLayout();drawControls();
   }).setNegativeButton(tr("取消","Cancel"),null).show();
 }
 private void extraLayerControls(Layout.Layer l){
   if(l.type.equals("shape"))action(controls,tr("形状","Shape"),()->layerChoice(tr("形状","Shape"),
     new String[]{tr("圆角矩形","Rounded"),tr("矩形","Rectangle"),tr("圆形","Circle"),tr("菱形","Diamond")},new String[]{"rounded","rectangle","circle","diamond"},l.shape,v->l.shape=v));
   if(l.type.equals("image"))two(controls,tr("选图层图片","Choose layer image"),()->{pictureTarget=l;pick("image/*",LAYER_IMAGE);},
          tr("使用预览背景","Use backdrop"),()->{checkpoint();l.ref="";updateLayout();});
   if(l.type.equals("icon"))action(controls,tr("选符号","Choose icon"),()->{
     String[] items={"✦","☾","♡","♪","◇","☀","✿","⊙"};layerChoice(tr("选择符号","Choose icon"),items,items,l.text,v->l.text=v);});
   if(l.type.equals("button"))action(controls,tr("按钮动作","Button action"),()->layerChoice(tr("只允许应用内动作","In-app actions only"),
     new String[]{tr("无","None"),tr("首页","Home"),tr("美化","Modules"),tr("主题库","Themes"),tr("设置","Settings")},new String[]{"none","home","modules","themes","settings"},l.action,v->l.action=v));
   boolean progress=l.type.equals("progress")||l.type.equals("ring");
   if(progress||l.type.equals("data")){
     String[] ids=progress?new String[]{"battery","day","manual"}:new String[]{"battery","time","date","charge","theme","music","artist","playing","manual"};
     String[] labels=progress?new String[]{tr("真实电量","Battery"),tr("当天时间进度","Day progress"),tr("固定值","Fixed value")}:
       new String[]{tr("真实电量","Battery"),tr("当前时间","Time"),tr("当前日期","Date"),tr("充电中","Charging"),tr("当前主题","Theme"),tr("当前歌曲","Track"),tr("当前艺术家","Artist"),tr("播放状态","Playback"),tr("固定值","Fixed value")};
     action(controls,tr("选择数据来源","Choose data source"),()->layerChoice(tr("选择数据来源","Choose data source"),labels,ids,l.source,v->l.source=v));
     if(l.source.equals("manual"))slider(controls,tr("固定值","Fixed value"),0,1,l.value,v->{l.value=v;updateLayout();},this::checkpoint);
     if(Set.of("music","artist","playing").contains(l.source))note(controls,tr("仅显示经授权的媒体会话数据；不可用时显示「—」。","Uses authorized MediaSession data, otherwise shows —."));
   }
 }
 private void drawControls(){
   if(controls==null)return;controls.removeAllViews();
   if(group.size()>1){groupControls();return;}
   if(selected<0||selected>=layout.layers.size()){note(controls,tr("点击预览或图层列表，选中一个图层。","Tap the preview or layer list to select an item."));return;}
   Layout.Layer l=layout.layers.get(selected);note(controls,tr("当前图层：","Selected: ")+pretty(l.type));
   slider(controls,"X",0,1,l.x,v->{l.x=v;updateLayout();},this::checkpoint);
   slider(controls,"Y",0,1,l.y,v->{l.y=v;updateLayout();},this::checkpoint);
   slider(controls,tr("大小","Scale"),.10f,2,l.scale,v->{l.scale=v;updateLayout();},this::checkpoint);
   slider(controls,tr("不透明度","Opacity"),0,1,l.opacity,v->{l.opacity=v;updateLayout();},this::checkpoint);
   slider(controls,tr("旋转","Rotation"),-180,180,l.rotation,v->{l.rotation=v;updateLayout();},this::checkpoint);
   if(l.type.equals("text")||l.type.equals("button")) action(controls,tr("编辑文字","Edit text"),()->input(tr("自定义文字","Custom text"),l.text,96,v->{checkpoint();l.text=v;updateLayout();}));
   extraLayerControls(l);
   two(controls,tr("精确位置","Exact position"),()->input("X / Y (0–1)",String.format(Locale.ROOT,"%.3f, %.3f",l.x,l.y),24,v->{
      try{String[] s=v.split("[，,]");if(s.length!=2)throw new IllegalArgumentException();float x=Float.parseFloat(s[0].trim()),y=Float.parseFloat(s[1].trim());if(!Float.isFinite(x)||!Float.isFinite(y)||x<0||x>1||y<0||y>1)throw new IllegalArgumentException();
         checkpoint();l.x=x;l.y=y;updateLayout();drawControls();}catch(Exception e){toast(tr("请输入 0–1 之间的 X,Y","Enter X,Y between 0 and 1"));}
   }),tr("图层颜色","Layer color"),()->input("HEX",Themes.color(l.color==0?0xffffffff:l.color),7,v->{try{int q=parseColor(v);checkpoint();l.color=q;updateLayout();}catch(Exception ex){toast("HEX: #RRGGBB");}}));
   two(controls,tr("上移一层","Move up"),()->moveLayer(1),tr("下移一层","Move down"),()->moveLayer(-1));
   two(controls,tr("复制图层","Duplicate"),()->{if(layout.layers.size()>=24)return;checkpoint();Layout.Layer du=l.copy();du.x=Math.min(1,l.x+.02f);du.y=Math.min(1,l.y+.02f);
     layout.layers.add(++selected,du);persistLayout();redrawEditor();},tr("删除图层","Delete"),()->{checkpoint();layout.layers.remove(selected);selected=-1;persistLayout();redrawEditor();});
 }
 private void moveLayer(int n){if(selected+n<0||selected+n>=layout.layers.size())return;checkpoint();Collections.swap(layout.layers,selected,selected+n);selected+=n;persistLayout();redrawEditor();}
 private void redrawEditor(){preview.choice=selected;preview.group.clear();preview.group.addAll(group);preview.bind(layout);drawControls();}
 private void updateLayout(){persistLayout();preview.invalidate();}
 private void persistLayout(){prefs.edit().putString("editor",layout.json().toString()).apply();}
 private void checkpoint(){if(undo.size()>=30)undo.removeFirst();undo.addLast(layout.json().toString());redo.clear();}
 private void history(Deque<String> source,Deque<String> backup){
   if(source.isEmpty()){toast(tr("没有可恢复的修改","No changes to restore"));return;}
   try{backup.addLast(layout.json().toString());layout=Layout.parse(source.removeLast(),true);group.clear();selected=-1;persistLayout();redrawEditor();}catch(Exception ignored){}
 }
 private interface Value {void use(float v);}
 private void slider(LinearLayout parent,String label,float low,float high,float initial,Value use,Runnable start){
   LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);TextView t=text(label,12,false);TextView number=text("",11,false); number.setTextColor(muted);
   row.addView(t,new LinearLayout.LayoutParams(0,-2,1));row.addView(number,new LinearLayout.LayoutParams(-2,-2));parent.addView(row);
   number.setText(String.format(Locale.ROOT,"%.2f",initial));
   SeekBar bar=new SeekBar(this);bar.setMax(1000);bar.setProgress(Math.round(Math.min(1,Math.max(0,(initial-low)/(high-low)))*1000));
   bar.setContentDescription(label);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GlassRenderer.mix(accent,ink,.3f)));
   bar.setThumbTintList(android.content.res.ColorStateList.valueOf(GlassRenderer.mix(accent,ink,.27f)));
   bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onStartTrackingTouch(SeekBar b){if(start!=null)start.run();}
    public void onStopTrackingTouch(SeekBar b){}
    public void onProgressChanged(SeekBar b,int x,boolean from){if(!from)return;float v=low+(high-low)*(x/1000f);number.setText(String.format(Locale.ROOT,"%.2f",v));use.use(v);}
   });parent.addView(bar,new LinearLayout.LayoutParams(-1,dp(37)));
 }
 private void library(){
   heading(tr("04 / 主题收藏","04 / LOCAL COLLECTION"),tr("主题库","Theme library"),tr("主题保存在这台设备上，可按模块导入。","Themes are stored on-device and can be applied by module."));
   for(int i=0;i<4;i++){final int idx=i;String[] descriptions={tr("香芋紫与银白","Lavender and silver"),tr("深紫星空","Deep violet night"),tr("樱粉与浅绿","Petal pink and soft green"),tr("清冷冰蓝","Clear ice blue")};
     listRow(Themes.NAMES[i],descriptions[i],()->{Themes.builtIn(this,idx);layout=Layout.from(prefs);undo.clear();redo.clear();group.clear();selected=-1;draw(true);toast(tr("主题已应用","Theme applied"));});
   }
   section(tr("本地主题包","On-device packs"));
   two(body,tr("导入 .christina","Import .christina"),()->pick("*/*",IMPORT),tr("导出当前主题","Export theme"),this::export);
   File[] stored=Themes.packDir(this).listFiles((d,n)->n.endsWith(".christina")&&!n.startsWith("."));
   if(stored==null||stored.length==0){note(body,tr("还没有导入主题。","No imported themes yet."));return;}
   Arrays.sort(stored,Comparator.comparing(File::getName));
   for(File f:stored){
     String id=f.getName().substring(0,f.getName().length()-10);
     listRow(id,".christina  •  "+(f.length()/1024)+" KB",()->storedPack(id));
   }
 }
 private void storedPack(String id){
   work(()->{Themes.Pack p=Themes.open(this,id);ui.post(()->new AlertDialog.Builder(this).setTitle(p.name).setMessage(p.author+"\n"+p.description)
       .setPositiveButton(tr("选择应用模块","Apply modules"),(d,w)->chooseModules(p)).setNegativeButton(tr("删除","Delete"),(d,w)->confirm(tr("删除本地主题包？","Delete local theme?"),tr("当前已应用的设置保留。","Applied settings are retained."),()->{
        try{Themes.themeFile(this,id).delete();if(id.equals(prefs.getString("active_pack","")))prefs.edit().remove("active_pack").remove("active_pack_name").apply();draw(true);}catch(Exception e){failure(e);}
       })).setNeutralButton(tr("关闭","Close"),null).show());});
 }
 private void chooseModules(Themes.Pack p){
   String[][] available={{"colors.json",tr("颜色与玻璃","Colors and glass")},{"editor.json",tr("预览布局","Studio layout")},{Themes.CHARACTER,tr("角色图片","Character image")},{Themes.WALL,tr("预览背景","Studio backdrop")},{"animations.json",tr("动画设置","Animation settings")},{Themes.ISLAND,tr("灵动岛外观","Island appearance")},{Themes.WALL_LAYOUT,tr("动态壁纸布局","Live wallpaper layout")}};
   List<String> labels=new ArrayList<>();List<Integer> ids=new ArrayList<>();boolean[] flags=new boolean[7];
   for(int i=0;i<available.length;i++)if(p.data.containsKey(available[i][0])){ids.add(i);labels.add(available[i][1]);flags[i]=true;}
   if(ids.isEmpty()){toast(tr("没有可应用的模块","No supported modules"));return;}
   boolean[] marks=new boolean[ids.size()];Arrays.fill(marks,true);
   new AlertDialog.Builder(this).setTitle(p.name).setMultiChoiceItems(labels.toArray(new String[0]),marks,(d,i,on)->flags[ids.get(i)]=on)
      .setPositiveButton(tr("应用","Apply"),(d,w)->work(()->{
        Themes.apply(this,p,flags[0],flags[1],flags[2],flags[3],flags[4],flags[5],flags[6]);
        ui.post(()->{layout=Layout.from(prefs);undo.clear();redo.clear();group.clear();selected=-1;draw(true);toast(tr("所选主题模块已应用","Selected modules applied"));});
      })).setNegativeButton(tr("取消","Cancel"),null).show();
 }
 private void settings(){
   heading(tr("05 / 设备与权限","05 / PREFERENCES"),tr("设置","Settings"),tr("默认离线，不上传通知、照片或使用数据。","Offline by default. Notifications, photos and usage stay on this device."));
   listRow(tr("显示模式","Appearance"),prefs.getString("mode","system"),()->option(tr("浅色 / 深色 / 跟随系统","Light / Dark / System"),new String[]{tr("跟随系统","System"),tr("浅色","Light"),tr("深色","Dark")},new String[]{"system","light","dark"},"mode","system"));
   listRow(tr("本应用语言","App language"),english?"English":"简体中文",()->option(tr("显示语言","Language"),new String[]{"简体中文","English"},new String[]{"zh","en"},"language","zh"));
   listRow(tr("性能档位","Rendering profile"),perfName(),()->option(tr("玻璃性能档位","Glass profile"),new String[]{tr("省电","Eco"),tr("均衡","Balanced"),tr("高画质","High quality"),tr("自定义","Custom")},new String[]{"eco","balanced","high","custom"},"performance","balanced"));
   listRow(tr("全局动画速度","Animation speed"),prefs.getFloat("anim_speed",1)+"×",this::speed);
   check(tr("减少动态效果","Reduce motion"),"reduced_motion",false);
   check(tr("允许轻触震动反馈","Touch haptics"),"haptics",false);
   section(tr("主题颜色","Theme colors"));
   for(String[] v:new String[][]{{"accent",tr("主色","Accent")},{"secondary",tr("辅助色","Secondary")},{"surface",tr("浅色组件","Light surfaces")},{"background",tr("深色背景","Dark backdrop")}}){
     int color=switch(v[0]){case "accent"->accent;case "secondary"->secondary;case "surface"->prefs.getInt("surface",Themes.LIGHT[Themes.index(prefs.getString("theme","dream"))]);default->prefs.getInt("background",Themes.BG[Themes.index(prefs.getString("theme","dream"))]);};
     listRow(v[1],Themes.color(color),()->input(v[1]+" · HEX",Themes.color(color),7,raw->{
       try{prefs.edit().putInt(v[0],parseColor(raw)).apply();draw(true);}catch(Exception ex){toast("HEX: #RRGGBB");}
     }));
   }
   listRow(tr("从本地预览背景提色","Extract backdrop color"),tr("只处理你主动导入的图片","Uses only the image you choose"),()->{
     Bitmap bm=Themes.backdrop(this);if(bm==null){pick("image/*",BACKDROP);return;}extract(bm);
   });
   listRow(tr("从正在播放的专辑封面提色","Extract current album colors"),tr("只读取授权媒体会话提供的封面","Reads album art through the authorized media session"),this::extractAlbum);
   section(tr("系统权限","System permissions"));
   listRow(tr("悬浮窗权限","Overlay access"),Settings.canDrawOverlays(this)?tr("已允许","Granted"):tr("未允许","Not granted"),()->safeStart(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));
   String listeners=Settings.Secure.getString(getContentResolver(),"enabled_notification_listeners");
   boolean listener=false;if(listeners!=null)for(String token:listeners.split(":")){ComponentName n=ComponentName.unflattenFromString(token);if(n!=null&&getPackageName().equals(n.getPackageName()))listener=true;}
   listRow(tr("通知读取权限","Notification access"),listener?tr("已允许，内容不上传","Granted, content stays local"):tr("选用；音乐会话和通知岛才需要","Optional; for media sessions and notification island"),()->safeStart(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
   listRow(tr("通知发送权限","App notification permission"),tr("用于运行提醒。系统页面也可撤销。","Used for service status; revoke any time in system settings."),()->{
      if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},7);
      else safeStart(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
   });
   listRow(tr("OriginOS 运行指引","OriginOS guide"),tr("自启动、后台限制与原子岛","Startup, background limits and the system island"),this::compatInfo);
   section(tr("本地资料","Local data"));
   listRow(tr("备份主题与布局","Export theme and layout"),tr("保存 .christina，不含通知、应用清单或历史","Saves .christina without notifications, app lists or history"),this::export);
   action(body,tr("恢复默认角色和预览背景","Reset custom character and backdrop"),()->confirm(tr("移除当前自定义素材？","Remove custom visuals?"),tr("只移除本应用的关联，不改动原始图片。","Only this app's selection is cleared; source files are unchanged."),()->{prefs.edit().remove("character_file").remove("theme_wallpaper_file").apply();draw(true);}));
   note(body,"Christina UI 1.0 · GuouG Studio");
 }
 private void check(String label,String key,boolean defaultV){
   Switch v=new Switch(this);v.setText(label);v.setTextColor(ink);v.setMinHeight(dp(44));v.setChecked(prefs.getBoolean(key,defaultV));v.setOnCheckedChangeListener((b,on)->prefs.edit().putBoolean(key,on).apply());add(v);
 }
 private void option(String title,String[] labels,String[] values,String key,String def){
   int which=Arrays.asList(values).indexOf(prefs.getString(key,def));
   new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(labels,which,(d,i)->{
      prefs.edit().putString(key,values[i]).apply(); d.dismiss();draw(true);
   }).setNegativeButton(tr("取消","Cancel"),null).show();
 }
 private String perfName(){return switch(prefs.getString("performance","balanced")){case "eco"->tr("省电","Eco");case "high"->tr("高画质","High");case "custom"->tr("自定义","Custom");default->tr("均衡","Balanced");};}
 private void speed(){
   String[] names={tr("关闭","Off"),"0.5×","0.75×","1.0×","1.25×","1.5×","2.0×",tr("自定义","Custom")};float[] vals={0,.5f,.75f,1,1.25f,1.5f,2};
   new AlertDialog.Builder(this).setTitle(tr("动画速度","Animation speed")).setItems(names,(d,i)->{
     if(i==7)input(tr("动画速度 0–3","Animation speed 0–3"),String.valueOf(prefs.getFloat("anim_speed",1)),6,s->{try{float f=Float.parseFloat(s);if(f<0||f>3||!Float.isFinite(f))throw new IllegalArgumentException();prefs.edit().putFloat("anim_speed",f).apply();draw(true);}catch(Exception e){toast(tr("请填写 0 到 3","Enter 0 to 3"));}});
     else {prefs.edit().putFloat("anim_speed",vals[i]).apply();draw(true);}
   }).show();
 }
 private void compatInfo(){
   new AlertDialog.Builder(this).setTitle(tr("OriginOS · 兼容设置","OriginOS compatibility"))
     .setMessage(tr("在手机设置里搜索「悬浮窗」「通知使用权」「自启动」或「后台耗电」，不同 OriginOS 版本菜单位置可能不同。先在美化模块里开启需要的服务，再按需放宽后台限制。系统原子岛不由本应用控制；有重叠时，在灵动岛设置降低位置或关闭其中一个。第三方窗口不会替换安全锁屏。","Search your device Settings for overlay, notification access, autostart and background battery. Exact names vary. Start only the services you want and adjust background restrictions if needed. Christina does not control the system island or replace the secure lock screen."))
     .setPositiveButton(tr("打开应用设置","App settings"),(d,w)->safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))))
     .setNegativeButton(tr("知道了","Done"),null).show();
 }
 private void extractAlbum(){
   try {
      android.media.session.MediaSessionManager mgr=getSystemService(android.media.session.MediaSessionManager.class);
      ComponentName listener=new ComponentName(this,"studio.guoug.christina.overlay.IslandNotificationListener");
      for(android.media.session.MediaController c:mgr.getActiveSessions(listener)){
        android.media.MediaMetadata metadata=c.getMetadata();
        if(metadata==null)continue;
        for(String key:new String[]{android.media.MediaMetadata.METADATA_KEY_ALBUM_ART,android.media.MediaMetadata.METADATA_KEY_ART,android.media.MediaMetadata.METADATA_KEY_DISPLAY_ICON}){
            Bitmap b=metadata.getBitmap(key);
            if(b!=null){
               Bitmap copy=Bitmap.createScaledBitmap(b,Math.max(1,Math.min(b.getWidth(),160)),Math.max(1,Math.min(b.getHeight(),160)),true);
               if(copy==b)copy=b.copy(Bitmap.Config.ARGB_8888,false);
               if(copy!=null){extract(copy);return;}
            }
        }
      }
      toast(tr("当前媒体没有提供可用封面","No available artwork in active media"));
   } catch(SecurityException e){
      alert(tr("需要通知使用权","Notification access required"),tr("到设置中的通知读取权限授权，应用不保存或上传封面。","Grant notification access in Settings. Album art is not saved or uploaded."));
   } catch(RuntimeException ex){toast(tr("当前媒体没有提供可用封面","No available artwork in active media"));}
 }
 private void extract(Bitmap b){
   long r=0,g=0,bl=0,n=0;int step=Math.max(1,Math.max(b.getWidth(),b.getHeight())/45);
   for(int y=0;y<b.getHeight();y+=step)for(int x=0;x<b.getWidth();x+=step){int q=b.getPixel(x,y);if(Color.alpha(q)<128)continue;
      int ma=Math.max(Color.red(q),Math.max(Color.green(q),Color.blue(q))),mi=Math.min(Color.red(q),Math.min(Color.green(q),Color.blue(q)));
      int wt=Math.max(1,ma-mi);r+=Color.red(q)*wt;g+=Color.green(q)*wt;bl+=Color.blue(q)*wt;n+=wt;
   }
   b.recycle();if(n==0){toast(tr("图片没有可用颜色","No usable colors"));return;}
   int color=Color.rgb((int)(r/n),(int)(g/n),(int)(bl/n));
   confirm(tr("应用提取到的颜色？","Apply extracted color?"),Themes.color(color),()->{prefs.edit().putInt("accent",color).apply();draw(true);});
 }
 private static int parseColor(String v){if(!v.matches("#[A-Fa-f0-9]{6}"))throw new IllegalArgumentException();return Color.parseColor(v);}
 private void pick(String type,int request){
   try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type);startActivityForResult(i,request);}
   catch(ActivityNotFoundException e){toast(tr("系统文件选择器不可用","File picker unavailable"));}
 }
 private void export(){
   input(tr("导出名称","Export name"),currentTheme(),64,s->{
     work(()->{Themes.Pack p=Themes.export(this,s.trim().isEmpty()?"Christina theme":s.trim());
       ui.post(()->{exporting=p;try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"Christina_Theme.christina"),EXPORT);}
        catch(ActivityNotFoundException e){toast(tr("系统文件选择器不可用","File picker unavailable"));}});
     });
   });
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
   super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();
   if(request==IMPORT)work(()->{Themes.Pack p=Themes.read(getContentResolver().openInputStream(u));Themes.install(this,p);ui.post(()->{jump(3);chooseModules(p);});});
   else if(request==EXPORT&&exporting!=null){
     Themes.Pack p=exporting;exporting=null;
     work(()->{Themes.write(p.data,getContentResolver().openOutputStream(u,"w"));ui.post(()->toast(tr("已导出 .christina","Theme exported")));});
   }else if(request==LAYER_IMAGE){
     Layout.Layer layer=pictureTarget;pictureTarget=null;
     if(layer==null)return;
     work(()->{String id=Themes.importLayerImage(this,getContentResolver().openInputStream(u));ui.post(()->{
       if(!layout.layers.contains(layer))return;checkpoint();layer.ref=id;persistLayout();if(tab==2)redrawEditor();toast(tr("图层图片已保存","Layer image saved"));
     });});
   }else if(request==CHAR||request==BACKDROP)work(()->{File f=Themes.importImage(this,request==CHAR?"character":"wallpaper_theme",getContentResolver().openInputStream(u));
     prefs.edit().putString(request==CHAR?"character_file":"theme_wallpaper_file",f.getAbsolutePath()).apply();ui.post(()->{draw(true);toast(tr("已导入本地图片","Image imported"));});
   });
 }
 private interface Job {void run()throws Exception;}
 private void work(Job j){io.execute(()->{try{j.run();}catch(Exception e){ui.post(()->failure(e));}});}
 private void failure(Exception e){String message=e.getMessage();alert(tr("未能完成","Could not complete"),message==null?tr("请检查文件类型或权限。","Check file type or permissions."):message);}
 private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 private void alert(String t,String s){if(!isFinishing()&&!isDestroyed())new AlertDialog.Builder(this).setTitle(t).setMessage(s).setPositiveButton(tr("确定","OK"),null).show();}
 private void confirm(String t,String s,Runnable r){new AlertDialog.Builder(this).setTitle(t).setMessage(s).setPositiveButton(tr("确定","OK"),(d,w)->r.run()).setNegativeButton(tr("取消","Cancel"),null).show();}
 private interface Reply{void say(String s);}
 private void input(String title,String old,int len,Reply callback){
   EditText text=new EditText(this);text.setSingleLine(true);text.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(len)});text.setText(old==null?"":old);text.setSelection(text.length());
   FrameLayout frame=new FrameLayout(this);frame.setPadding(dp(20),dp(8),dp(20),0);frame.addView(text);
   AlertDialog d=new AlertDialog.Builder(this).setTitle(title).setView(frame).setPositiveButton(tr("应用","Apply"),(x,w)->callback.say(text.getText().toString()))
       .setNegativeButton(tr("取消","Cancel"),null).create();d.show();if(d.getWindow()!=null)d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);text.requestFocus();
 }
 private void safeStart(Intent i){try{startActivity(i);}catch(Exception e){toast(tr("此设备没有对应的系统入口","Settings entry unavailable on this device"));}}
}
