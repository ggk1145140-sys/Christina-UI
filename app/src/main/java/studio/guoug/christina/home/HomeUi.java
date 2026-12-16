package studio.guoug.christina.home;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class HomeUi {
 private HomeUi(){}
 static int dp(Context c,float n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
 static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("christina",Context.MODE_PRIVATE);}
 static int accent(Context c){switch(prefs(c).getString("theme","dream")){case "midnight":return prefs(c).getInt("accent",0xffa49bff);case "sakura":return prefs(c).getInt("accent",0xffe3aec5);case "crystal":return prefs(c).getInt("accent",0xff9ad5f0);default:return prefs(c).getInt("accent",0xffc8b8e8);}}
 static GradientDrawable bg(int color,int stroke,int rad,Context c){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(c,rad));if(stroke!=0)g.setStroke(dp(c,1),stroke);return g;}
 static TextView title(Context c,String value,int sp){TextView t=new TextView(c);t.setText(value);t.setTextColor(0xfff7efff);t.setTextSize(sp);if(sp>=23)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
 static TextView body(Context c,String value){TextView t=title(c,value,14);t.setTextColor(0xffd0c6db);t.setLineSpacing(dp(c,2),1);return t;}
 static LinearLayout col(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
 static LinearLayout page(Activity a,String hd,String sub){ScrollView sv=new ScrollView(a);sv.setFillViewport(true);LinearLayout host=col(a);host.setPadding(dp(a,20),dp(a,26),dp(a,20),dp(a,34));host.setBackgroundColor(0xff17151f);sv.addView(host,new ScrollView.LayoutParams(-1,-2));a.setContentView(sv);host.addView(title(a,hd,30));host.addView(body(a,sub));space(host,16);return host;}
 static void space(LinearLayout l,int height){View v=new View(l.getContext());l.addView(v,new LinearLayout.LayoutParams(1,dp(l.getContext(),height)));}
 static TextView button(LinearLayout owner,String text,Runnable r){Context c=owner.getContext();TextView b=title(c,text,15);b.setGravity(Gravity.CENTER_VERTICAL);b.setPadding(dp(c,15),dp(c,10),dp(c,15),dp(c,10));b.setMinHeight(dp(c,48));b.setBackground(bg(0xff282433,0xff534762,14,c));b.setOnClickListener(v->r.run());b.setFocusable(true);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(c,8);owner.addView(b,p);return b;}
 static void check(LinearLayout panel,String label,boolean enabled,java.util.function.Consumer<Boolean> callback){CheckBox c=new CheckBox(panel.getContext());c.setText(label);c.setTextColor(0xfff7efff);c.setChecked(enabled);c.setOnCheckedChangeListener((v,on)->callback.accept(on));panel.addView(c);}
 static EditText edit(LinearLayout l,String hint,String initial){EditText t=new EditText(l.getContext());t.setHint(hint);t.setText(initial);t.setTextColor(Color.WHITE);t.setHintTextColor(0xffb2a5c0);l.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
 static void toast(Context c,String t){Toast.makeText(c,t,Toast.LENGTH_SHORT).show();}
 static void launch(Activity a,Intent i){try{a.startActivity(i);}catch(ActivityNotFoundException|SecurityException e){toast(a,"这台设备没有开放这个系统入口。");}}
 static String tidy(String s,int n){s=(s==null?"":s.trim());return s.length()<=n?s:s.substring(0,n);}
 static boolean zh(Context c){return c.getResources().getConfiguration().getLocales().get(0).getLanguage().equals("zh");}
}
