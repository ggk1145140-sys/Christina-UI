package studio.guoug.christina.home;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public final class IconPanel extends Activity {
 private LocalApps.Entry app;
 private Bitmap imported;
 private EditText label,color,corner;
 private ImageView preview;
 private CheckBox highlight,border,mark;
 private Spinner shape;
 @Override protected void onCreate(Bundle b){
  super.onCreate(b);
  LinearLayout main=HomeUi.page(this,"图标编辑器","用自定义快捷方式保留系统桌面，不替换 OriginOS 图标。");
  preview=new ImageView(this);preview.setContentDescription("自定义图标预览");preview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
  main.addView(preview,new LinearLayout.LayoutParams(-1,HomeUi.dp(this,112)));
  final TextView[] chooser=new TextView[1];
  chooser[0]=HomeUi.button(main,"选择应用",()->LocalApps.pick(this,e->{app=e;label.setText(e.label);chooser[0].setText("已选择："+e.label);render();}));
  HomeUi.button(main,"导入 PNG / WebP / SVG",()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","image/svg+xml","application/xml"}),71);}catch(Exception e){HomeUi.toast(this,"文件选择器不可用");}});
  label=HomeUi.edit(main,"应用快捷方式名称","");
  color=HomeUi.edit(main,"颜色 #AARRGGBB",String.format("#%08X",HomeUi.accent(this)));
  corner=HomeUi.edit(main,"圆角 0–50","27");corner.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  shape=new Spinner(this);shape.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"自定圆角","圆形","方形","六边形"}));main.addView(shape);
  shape.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> parent,View item,int pos,long i){render();}public void onNothingSelected(AdapterView<?> a){}});
  highlight=check(main,"玻璃高光",true);border=check(main,"边缘描边",true);mark=check(main,"角色小饰标",false);
  TextWatcherAdapter watch=new TextWatcherAdapter(this::render);color.addTextChangedListener(watch);corner.addTextChangedListener(watch);
  HomeUi.button(main,"添加到桌面",this::pin);
  HomeUi.button(main,"恢复应用默认图标和名称",()->{imported=null;color.setText(String.format("#%08X",HomeUi.accent(this)));corner.setText("27");shape.setSelection(0);highlight.setChecked(true);border.setChecked(true);mark.setChecked(false);if(app!=null)label.setText(app.label);render();});
  main.addView(HomeUi.body(this,"系统会先显示添加确认。若桌面屏蔽了自定义快捷方式，应用无法强制替换系统图标。"));
  render();
 }
 private CheckBox check(LinearLayout l,String t,boolean initial){CheckBox c=new CheckBox(this);c.setText(t);c.setTextColor(Color.WHITE);c.setChecked(initial);c.setOnCheckedChangeListener((v,ck)->render());l.addView(c);return c;}
 private void render(){if(preview!=null&&mark!=null&&shape!=null)preview.setImageBitmap(icon());}
 @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(r!=71||result!=RESULT_OK||data==null||data.getData()==null)return;
  android.net.Uri u=data.getData();
  new Thread(()->{
   try{
    Bitmap b;
    String type=getContentResolver().getType(u);
    if("image/svg+xml".equals(type)||"application/xml".equals(type)){
     try(java.io.InputStream in=getContentResolver().openInputStream(u)){b=SafeSvg.load(in);}
    }else{
     try{b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),u),(decoder,info,source)->HomeMedia.size(decoder,info,320));}
     catch(Exception notRaster){try(java.io.InputStream in=getContentResolver().openInputStream(u)){b=SafeSvg.load(in);}}
    }
    final Bitmap iconBitmap=b;
    runOnUiThread(()->{imported=iconBitmap;render();});
   }catch(Exception e){runOnUiThread(()->HomeUi.toast(this,"无法读取此图像"));}
  },"ChristinaIconImport").start();
 }
 private Bitmap icon(){
  int n=192,base=HomeUi.accent(this);float radius=45f;
  try{base=Color.parseColor(color.getText().toString().trim());}catch(Exception ignored){}
  try{radius=Math.max(0,Math.min(50,Integer.parseInt(corner.getText().toString())))*1.76f;}catch(Exception ignored){}
  Bitmap bitmap=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(bitmap);Paint p=new Paint(3);
  RectF q=new RectF(9,9,n-9,n-9);Path clip=new Path();int selected=shape.getSelectedItemPosition();
  if(selected==1)clip.addOval(q,Path.Direction.CW);
  else if(selected==3){for(int j=0;j<6;j++){double a=Math.PI/3*j-Math.PI/2;float x=96f+(float)Math.cos(a)*93,y=96f+(float)Math.sin(a)*89;if(j==0)clip.moveTo(x,y);else clip.lineTo(x,y);}clip.close();}
  else clip.addRoundRect(q,selected==2?0:radius,selected==2?0:radius,Path.Direction.CW);
  p.setColor(base);c.drawPath(clip,p);
  c.save();c.clipPath(clip);
  if(highlight.isChecked()){p.setShader(new LinearGradient(0,12,35,n,new int[]{0xbfffffff,0x00ffffff,0x66161428},new float[]{0f,.57f,1f},Shader.TileMode.CLAMP));c.drawRect(q,p);p.setShader(null);}
  if(imported!=null){float scale=Math.min(114f/imported.getWidth(),114f/imported.getHeight());float dx=imported.getWidth()*scale/2,dy=imported.getHeight()*scale/2;p.setColor(Color.WHITE);c.drawBitmap(imported,null,new RectF(96-dx,96-dy,96+dx,96+dy),p);}
  else if(app!=null){try{Drawable d=app.ri.loadIcon(getPackageManager());d.setBounds(43,43,149,149);d.draw(c);}catch(Exception ignored){}}
  else{p.setColor(0xff514066);p.setTextSize(53);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);c.drawText("C",96,115,p);}
  if(mark.isChecked()){
    Bitmap a=HomeMedia.character(this,128);p.setColor(0xffe8daf5);c.drawCircle(148,148,24,p);
    if(a!=null){Path mask=new Path();mask.addCircle(148,148,23,Path.Direction.CW);c.save();c.clipPath(mask);c.drawBitmap(a,null,new RectF(125,125,171,171),p);c.restore();}
  }
  c.restore();
  if(border.isChecked()){p.setColor(0xbfffffff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);c.drawPath(clip,p);}
  return bitmap;
 }
 private void pin(){
  if(app==null){HomeUi.toast(this,"先选择一个应用");return;}
  String caption=HomeUi.tidy(label.getText().toString(),30);if(caption.isEmpty())caption=HomeUi.tidy(app.label,30);
  if(caption.isEmpty())caption="应用";
  ShortcutManager sm=getSystemService(ShortcutManager.class);
  if(sm==null||!sm.isRequestPinShortcutSupported()){HomeUi.toast(this,"当前桌面不支持固定自定义快捷方式");return;}
  try{
   Intent dest=new Intent(this,ShortcutTarget.class).setAction(Intent.ACTION_VIEW).putExtra("app",app.comp.flattenToString());
   String id="home_"+Integer.toUnsignedString(app.comp.flattenToString().hashCode(),36)+"_"+Long.toUnsignedString(System.currentTimeMillis(),36);
   ShortcutInfo si=new ShortcutInfo.Builder(this,id).setShortLabel(caption).setIcon(Icon.createWithBitmap(icon())).setIntent(dest).build();
   if(!sm.requestPinShortcut(si,null))HomeUi.toast(this,"桌面没有接受添加请求");
  }catch(Exception e){HomeUi.toast(this,"无法创建此快捷方式");}
 }
 static final class TextWatcherAdapter implements android.text.TextWatcher {
  final Runnable r;TextWatcherAdapter(Runnable r){this.r=r;}
  public void beforeTextChanged(CharSequence s,int start,int count,int after){}
  public void onTextChanged(CharSequence s,int start,int before,int count){r.run();}
  public void afterTextChanged(android.text.Editable e){}
 }
}
