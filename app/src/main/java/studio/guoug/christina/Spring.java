package studio.guoug.christina;

import android.animation.*;
import android.content.Context;
import android.view.View;
import android.view.animation.Interpolator;

public final class Spring {
 static float speed(Context c){return Themes.prefs(c).getBoolean("reduced_motion",false)?0:Themes.prefs(c).getFloat("anim_speed",1);}
 public static final Interpolator SOFT = t->Math.min(1.025f,1f-(float)(Math.exp(-7.1*t)*Math.cos(t*9.2)));
 static void arrive(View v){float f=speed(v.getContext());if(f<=0)return;v.setAlpha(.25f);v.setTranslationY(9);
   v.animate().translationY(0).alpha(1).setDuration((long)(280/f)).setInterpolator(SOFT).start();}
 public static void tap(View v){float f=speed(v.getContext());if(f<=0)return;
   v.animate().cancel();v.animate().scaleX(.965f).scaleY(.965f).setDuration((long)(65/f)).withEndAction(()->v.animate().scaleX(1).scaleY(1).setDuration((long)(240/f)).setInterpolator(SOFT).start()).start();}
}
