package studio.guoug.christina.renderer;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.*;
import java.util.Locale;
import java.util.Arrays;

/** Read-only rig preview, which does not need any system permissions. */
public final class CharacterPanel {
    private CharacterPanel(){}
    public static void show(Activity a){
        final boolean zh=a.getResources().getConfiguration().getLocales().get(0).getLanguage().equals("zh");
        final float dp=a.getResources().getDisplayMetrics().density;
        Dialog d=new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout base=new LinearLayout(a);base.setOrientation(LinearLayout.VERTICAL);
        base.setPadding((int)(15*dp),(int)(9*dp),(int)(15*dp),(int)(11*dp));
        base.setBackgroundColor(Color.rgb(28,25,38));
        TextView title=new TextView(a);title.setText(zh?"Christina · 角色查看器":"Christina · Character viewer");
        title.setTextColor(Color.rgb(240,232,249));title.setTextSize(21);title.setTypeface(null,Typeface.BOLD);
        base.addView(title,new LinearLayout.LayoutParams(-1,-2));
        TextView info=new TextView(a);info.setText(zh?"正在读取本地模型…":"Reading the local model…");
        info.setTextColor(Color.rgb(205,191,225));info.setTextSize(13);
        base.addView(info,new LinearLayout.LayoutParams(-1,-2));
        CharacterPreview view=new CharacterPreview(a);
        view.setFpsLimit(30);
        android.content.SharedPreferences prefs=a.getSharedPreferences("christina",0);
        view.setPlaybackRate(prefs.getFloat("anim_speed",1));
        view.setReducedMotion(prefs.getBoolean("reduced_motion",false)||prefs.getFloat("anim_speed",1)==0);
        base.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls=new LinearLayout(a);controls.setGravity(Gravity.CENTER_VERTICAL);
        Spinner clips=new Spinner(a,Spinner.MODE_DROPDOWN);clips.setEnabled(false);
        controls.addView(clips,new LinearLayout.LayoutParams(0,-2,1));
        Button pause=new Button(a);pause.setText(zh?"暂停":"Pause");pause.setEnabled(false);
        controls.addView(pause,new LinearLayout.LayoutParams(-2,-2));
        Button done=new Button(a);done.setText(zh?"关闭":"Close");done.setOnClickListener(v->d.dismiss());
        controls.addView(done,new LinearLayout.LayoutParams(-2,-2));
        base.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        Spinner expressions=new Spinner(a,Spinner.MODE_DROPDOWN);
        expressions.setEnabled(false);
        base.addView(expressions,new LinearLayout.LayoutParams(-1,-2));
        final String[] activeMorph={null};
        expressions.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,android.view.View row,int position,long id){
                if(activeMorph[0]!=null)view.clearExpression(activeMorph[0]);
                activeMorph[0]=position==0?null:String.valueOf(parent.getItemAtPosition(position));
                if(activeMorph[0]!=null)view.setExpression(activeMorph[0],1f);
            }
            @Override public void onNothingSelected(AdapterView<?> parent){
                if(activeMorph[0]!=null)view.clearExpression(activeMorph[0]);
                activeMorph[0]=null;
            }
        });
        final boolean[] paused={false};
        pause.setOnClickListener(v->{
            paused[0]=!paused[0];view.setAnimationPaused(paused[0]);
            pause.setText(paused[0]?(zh?"播放":"Play"):(zh?"暂停":"Pause"));
        });
        clips.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,android.view.View row,int position,long id){
                String name=String.valueOf(parent.getItemAtPosition(position));
                String key=name.toLowerCase(Locale.ROOT);
                boolean loop=Arrays.asList("idle","walk","run","sleep","music","wingflap","tailswing").contains(key);
                view.play(name,loop);paused[0]=false;pause.setText(zh?"暂停":"Pause");
            }
            @Override public void onNothingSelected(AdapterView<?> parent){}
        });
        d.setContentView(base);
        d.setOnDismissListener(x->{view.setAnimationPaused(true);view.onPause();});
        d.show();
        Window window=d.getWindow();
        if(window!=null)window.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels,(int)(540*dp)),
                Math.min((int)(a.getResources().getDisplayMetrics().heightPixels*.84f),(int)(710*dp)));
        view.onResume();
        view.loadAsset("characters/Christina_Chibi_Low.glb",new CharacterPreview.Listener(){
            @Override public void onReady(String[] animations,String[] bones,String[] morphs){
                if(!d.isShowing())return;
                info.setText(zh?"实时 3D · 拖动旋转 · "+animations.length+" 段动画":"Real-time 3D · Drag to orbit · "+animations.length+" clips");
                ArrayAdapter<String> adapter=new ArrayAdapter<String>(a,android.R.layout.simple_spinner_item,animations){
                    @Override public android.view.View getView(int position,android.view.View convertView,ViewGroup parent){
                        android.view.View v=super.getView(position,convertView,parent);
                        if(v instanceof TextView)((TextView)v).setTextColor(Color.WHITE);
                        return v;
                    }
                };
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);clips.setAdapter(adapter);
                pause.setEnabled(animations.length>0);clips.setEnabled(animations.length>0);
                String[] menu=new String[morphs.length+1];
                menu[0]=zh?"表情：跟随动画":"Expression: follow animation";
                System.arraycopy(morphs,0,menu,1,morphs.length);
                ArrayAdapter<String> faceAdapter=new ArrayAdapter<String>(a,android.R.layout.simple_spinner_item,menu){
                    @Override public android.view.View getView(int position,android.view.View convertView,ViewGroup parent){
                        android.view.View v=super.getView(position,convertView,parent);
                        if(v instanceof TextView)((TextView)v).setTextColor(Color.WHITE);
                        return v;
                    }
                };
                faceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                expressions.setAdapter(faceAdapter);expressions.setEnabled(morphs.length>0);
            }
            @Override public void onError(String msg){
                if(!d.isShowing())return;
                info.setText((zh?"暂时不能渲染 3D 模型：":"3D model unavailable: ")+msg);
            }
        });
    }
}
