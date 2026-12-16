package studio.guoug.christina;

import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;

public final class GlassRenderer {
 public static final class Style{
   public final float opacity,gloss,blur,radius,refraction,saturation,brightness,tint,innerShadow,outerShadow,strokeWidth,strokeAlpha,noise,direction;
   Style(SharedPreferences p){
     opacity=read(p,"opacity",.67f);gloss=read(p,"gloss",.58f);blur=read(p,"blur",14);radius=read(p,"radius",26);
     refraction=read(p,"refraction",.3f);saturation=read(p,"saturation",1.08f);brightness=read(p,"brightness",1.02f);
     tint=read(p,"tint",.27f);innerShadow=read(p,"inner_shadow",.22f);outerShadow=read(p,"outer_shadow",.24f);
     strokeWidth=read(p,"stroke_width",1);strokeAlpha=read(p,"stroke_alpha",.42f);noise=read(p,"noise",.09f);direction=read(p,"highlight_direction",38);
   }
   private static float read(SharedPreferences p,String k,float v){return p.getFloat("glass_"+k,v);}
 }
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 private final Path clip=new Path();
 private RuntimeShader runtime;
 private boolean runtimeBad;
 private RenderNode cachedBlur;
 private Bitmap cachedSource;
 private float cachedRadius;
 private static final String SHADER="""
  uniform shader source;
  uniform float2 center;
  uniform float radius;
  uniform float lens;
  uniform float saturation;
  uniform float bright;
  half4 main(float2 pos) {
    float2 dv=pos-center;
    float2 point=pos+dv*lens*0.13;
    half4 colors=source.eval(point)*0.28;
    colors+=source.eval(point+float2(radius,0))*0.12;
    colors+=source.eval(point-float2(radius,0))*0.12;
    colors+=source.eval(point+float2(0,radius))*0.12;
    colors+=source.eval(point-float2(0,radius))*0.12;
    colors+=source.eval(point+float2(radius*.7,radius*.7))*0.06;
    colors+=source.eval(point-float2(radius*.7,radius*.7))*0.06;
    colors+=source.eval(point+float2(radius*.7,-radius*.7))*0.06;
    colors+=source.eval(point-float2(radius*.7,-radius*.7))*0.06;
    half lum=dot(colors.rgb,half3(.2126,.7152,.0722));
    return half4(clamp(mix(half3(lum),colors.rgb,half(saturation))*half(bright),0.0,1.0),1.0);
  }
 """;
 public static int alpha(int c,float a){return (Math.max(0,Math.min(255,Math.round(255*a)))<<24)|(c&0x00ffffff);}
 public static int mix(int x,int y,float t){return Color.rgb(Math.round(Color.red(x)+(Color.red(y)-Color.red(x))*t),Math.round(Color.green(x)+(Color.green(y)-Color.green(x))*t),Math.round(Color.blue(x)+(Color.blue(y)-Color.blue(x))*t));}
 static GradientDrawable surface(int fill,int tint,int radius,int stroke) {
   GradientDrawable draw=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{fill,tint});draw.setCornerRadius(radius);draw.setStroke(1,stroke);return draw;
 }
 /** Honest non-sampling material for cross-app windows. Callers can keep their own geometry. */
 public static GradientDrawable windowSurface(android.content.Context c,int color,float cornerPx,int explicitBorder){
   Style s=new Style(Themes.prefs(c));
   float d=c.getResources().getDisplayMetrics().density, original=(Color.alpha(color)/255f);
   float a=Math.max(.22f,original*(.62f+.38f*s.opacity));
   int tone=Themes.accent(c);
   int fill=alpha(mix(color,tone,s.tint*.27f),a);
   int top=alpha(mix(fill,Color.WHITE,s.gloss*.15f),a);
   int bottom=alpha(mix(fill,0xff181427,s.innerShadow*.31f),a);
   float angle=(s.direction+22.5f)%360;
   GradientDrawable.Orientation[] o={GradientDrawable.Orientation.LEFT_RIGHT,GradientDrawable.Orientation.TL_BR,GradientDrawable.Orientation.TOP_BOTTOM,GradientDrawable.Orientation.TR_BL,GradientDrawable.Orientation.RIGHT_LEFT,GradientDrawable.Orientation.BR_TL,GradientDrawable.Orientation.BOTTOM_TOP,GradientDrawable.Orientation.BL_TR};
   GradientDrawable g=new GradientDrawable(o[Math.min(7,(int)(angle/45))],new int[]{top,fill,bottom});g.setCornerRadius(cornerPx);
   if(s.strokeWidth>0){int border=explicitBorder!=0?alpha(explicitBorder,s.strokeAlpha):alpha(Color.WHITE,s.strokeAlpha*.63f);g.setStroke(Math.max(1,Math.round(s.strokeWidth*d)),border);}
   return g;
 }
 public void pane(Canvas c,RectF bounds, Bitmap background,int tone,Style s,float unit,float layerAlpha,String perf,float touchX,float touchY,float touch){
   float r=Math.min(bounds.height()/2,s.radius*unit);paint.setStyle(Paint.Style.FILL);paint.setShader(null);
   if(s.outerShadow>0){paint.setColor(alpha(0xff101024,s.outerShadow*.26f*layerAlpha));RectF soft=new RectF(bounds);soft.offset(0,unit*3);soft.inset(-unit*2,-unit);
      c.drawRoundRect(soft,r,r,paint);}
   c.save();clip.reset();clip.addRoundRect(bounds,r,r,Path.Direction.CW);c.clipPath(clip);
   float rad=s.blur*unit;
   if("eco".equals(perf))rad=0;else if("balanced".equals(perf))rad*=.65f;
   boolean refracted=false;
   if(background!=null&&Build.VERSION.SDK_INT>=33&&c.isHardwareAccelerated()&&!runtimeBad&&!"eco".equals(perf)){
     try {
       if(runtime==null)runtime=new RuntimeShader(SHADER);
       runtime.setInputShader("source",new BitmapShader(background,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP));
       runtime.setFloatUniform("center",bounds.centerX(),bounds.centerY());runtime.setFloatUniform("radius",rad);
       runtime.setFloatUniform("lens",s.refraction);runtime.setFloatUniform("saturation",s.saturation);runtime.setFloatUniform("bright",s.brightness);
       paint.setShader(runtime);paint.setAlpha(Math.round(255*layerAlpha*s.opacity));c.drawRect(bounds,paint);refracted=true;
     }catch(RuntimeException e){runtimeBad=true;}
     finally {paint.setShader(null);paint.setAlpha(255);}
   }
   if(!refracted&&background!=null&&rad>=1&&c.isHardwareAccelerated()){
     if(cachedBlur==null||cachedSource!=background||Math.abs(cachedRadius-rad)>.01f){
       cachedBlur=new RenderNode("Christina Glass Source");cachedBlur.setPosition(0,0,background.getWidth(),background.getHeight());
       Canvas rec=cachedBlur.beginRecording();rec.drawBitmap(background,0,0,paint);cachedBlur.endRecording();
       cachedBlur.setRenderEffect(RenderEffect.createBlurEffect(rad,rad,Shader.TileMode.CLAMP));cachedSource=background;cachedRadius=rad;
     }
     c.saveLayerAlpha(bounds,Math.round(255*layerAlpha*s.opacity));c.drawRenderNode(cachedBlur);c.restore();
   }
   paint.setColor(alpha(tone,layerAlpha*(background==null?s.opacity:.10f+.45f*s.tint)));
   c.drawRect(bounds,paint);
   float angle=(float)Math.toRadians(s.direction), cx=bounds.centerX(), cy=bounds.centerY(), w=bounds.width()/2, h=bounds.height()/2;
   float dx=(float)Math.cos(angle)*w,dy=(float)Math.sin(angle)*h;
   paint.setShader(new LinearGradient(cx-dx,cy-dy,cx+dx,cy+dy,new int[]{alpha(0xffffffff,s.gloss*.40f*layerAlpha),0x00ffffff,alpha(0xff242039,s.innerShadow*.24f*layerAlpha)},new float[]{0,.47f,1},Shader.TileMode.CLAMP));
   c.drawRect(bounds,paint);paint.setShader(null);
   if(s.noise>0&&!"eco".equals(perf)){
     paint.setColor(alpha(0xffffffff,s.noise*.28f*layerAlpha));
     for(int i=0;i<43;i++){float x=bounds.left+((i*37)%113)/113f*bounds.width(),y=bounds.top+((i*59)%127)/127f*bounds.height();c.drawCircle(x,y,unit*.34f,paint);}
   }
   if(touch>0&&bounds.contains(touchX,touchY)){
     paint.setShader(new RadialGradient(touchX,touchY,Math.max(1,bounds.width()*.34f),alpha(0xfff9f0ff,touch*.28f),0x00ffffff,Shader.TileMode.CLAMP));
     c.drawRect(bounds,paint);paint.setShader(null);
   }
   c.restore(); paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(.01f,unit*s.strokeWidth));
   paint.setColor(alpha(0xffffffff,s.strokeAlpha*layerAlpha));if(s.strokeWidth>0)c.drawRoundRect(bounds,r,r,paint);paint.setStyle(Paint.Style.FILL);
 }
}
