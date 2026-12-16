package studio.guoug.christina.home;

import android.graphics.*;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Strict SVG icon rasterizer: basic shapes/paths only, no URI, style sheet, image, DTD or code loading. */
final class SafeSvg {
 private SafeSvg(){}
 static final Pattern NUM=Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");
 static final Pattern TOK=Pattern.compile("[MmLlHhVvCcSsQqTtZzAa]|"+NUM.pattern());
 static final Pattern TRANSFORM=Pattern.compile("(translate|scale|rotate|matrix)\\s*\\(([^)]*)\\)");
 static Bitmap load(InputStream src) throws Exception{
  if(src==null)throw new IOException("Missing SVG");
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] bf=new byte[4096];
  for(int n;(n=src.read(bf))!=-1;){if(out.size()+n>256*1024)throw new IOException("SVG too large");out.write(bf,0,n);}
  String xml=out.toString("UTF-8");
  if(xml.contains("<!")||xml.contains("&")||xml.length()<15)throw new IOException("External or special markup is not supported");
  XmlPullParser x=Xml.newPullParser();x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);x.setInput(new StringReader(xml));
  Bitmap b=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);int count=0,shapes=0;boolean root=false;
  ArrayDeque<Style> styles=new ArrayDeque<>();styles.push(new Style());
  for(int event=x.getEventType();event!=XmlPullParser.END_DOCUMENT;event=x.next()){
   if(event==XmlPullParser.START_TAG){
    String name=x.getName();
    if(++count>256||x.getDepth()>14)throw new IOException("Too many SVG nodes");
    if(name.equals("title")||name.equals("desc")){x.nextText();continue;}
    if(!Set.of("svg","g","rect","circle","ellipse","line","polygon","polyline","path").contains(name))throw new IOException("Unsupported SVG element: "+name);
    for(int j=0;j<x.getAttributeCount();j++){
      String k=x.getAttributeName(j);String v=x.getAttributeValue(j);
      if(k.equals("style")||k.equals("href")||k.startsWith("on")||v.contains("url("))throw new IOException("SVG references are not supported");
    }
    if(!root && !name.equals("svg"))throw new IOException("Invalid SVG root");
    if(root&&name.equals("svg"))throw new IOException("Nested SVG is not supported");
    c.save();Style style=new Style(styles.peek(),x);styles.push(style);
    if(name.equals("svg")){
     root=true;float[] z=nums(attr(x,"viewBox",""));float xx=0,yy=0,w=get(x,"width",24),h=get(x,"height",24);
     if(z.length==4){xx=z[0];yy=z[1];w=z[2];h=z[3];}
     if(w<=0||h<=0)throw new IOException("Invalid SVG geometry");
     float k=Math.min(320/w,320/h);c.translate((320-w*k)/2f,(320-h*k)/2f);c.scale(k,k);c.translate(-xx,-yy);
    }else{
     transform(c,attr(x,"transform",""));
     Path p=new Path();
     switch(name){
      case "g":continue;
      case "rect":{float s=get(x,"x",0),t=get(x,"y",0),w=get(x,"width",0),h=get(x,"height",0);float rx=get(x,"rx",0),ry=get(x,"ry",rx);p.addRoundRect(s,t,s+w,t+h,rx,ry,Path.Direction.CW);break;}
      case "circle":p.addCircle(get(x,"cx",0),get(x,"cy",0),get(x,"r",0),Path.Direction.CW);break;
      case "ellipse":{float s=get(x,"cx",0),t=get(x,"cy",0),r=get(x,"rx",0),q=get(x,"ry",0);p.addOval(s-r,t-q,s+r,t+q,Path.Direction.CW);break;}
      case "line":p.moveTo(get(x,"x1",0),get(x,"y1",0));p.lineTo(get(x,"x2",0),get(x,"y2",0));break;
      case "polygon":case "polyline":{float[] list=nums(attr(x,"points",""));if(list.length<4||(list.length&1)!=0)throw new IOException("Invalid polygon");p.moveTo(list[0],list[1]);for(int j=2;j<list.length;j+=2)p.lineTo(list[j],list[j+1]);if(name.equals("polygon"))p.close();break;}
      case "path":p=path(attr(x,"d",""));break;
     }
     if("evenodd".equals(attr(x,"fill-rule","")))p.setFillType(Path.FillType.EVEN_ODD);
     style.draw(c,p);shapes++;
    }
   }else if(event==XmlPullParser.END_TAG){if(styles.size()>1){styles.pop();c.restore();}}
  }
  if(!root||shapes==0)throw new IOException("SVG has no supported shapes");
  return b;
 }
 static final class Style {
  int fill=0xff000000,stroke=0; float width=1,opacity=1,fo=1,so=1;
  Paint.Cap cap=Paint.Cap.BUTT;Paint.Join join=Paint.Join.MITER;
  Style(){}
  Style(Style a,XmlPullParser p)throws IOException{
   fill=colour(attr(p,"fill",null),a.fill);stroke=colour(attr(p,"stroke",null),a.stroke);
   width=get(p,"stroke-width",a.width);opacity=a.opacity*get(p,"opacity",1);fo=get(p,"fill-opacity",a.fo);so=get(p,"stroke-opacity",a.so);
   String ca=attr(p,"stroke-linecap",""),jo=attr(p,"stroke-linejoin","");
   cap=ca.equals("round")?Paint.Cap.ROUND:ca.equals("square")?Paint.Cap.SQUARE:a.cap;
   join=jo.equals("round")?Paint.Join.ROUND:jo.equals("bevel")?Paint.Join.BEVEL:a.join;
  }
  void draw(Canvas c,Path path){
   Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   if(Color.alpha(fill)>0){p.setColor(fill);p.setAlpha(alpha(fill,opacity*fo));c.drawPath(path,p);}
   if(Color.alpha(stroke)>0&&width>0){p.setColor(stroke);p.setAlpha(alpha(stroke,opacity*so));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setStrokeCap(cap);p.setStrokeJoin(join);c.drawPath(path,p);}
  }
  static int alpha(int c,float f){return Math.round(Color.alpha(c)*Math.max(0,Math.min(1,f)));}
 }
 static int colour(String s,int fallback)throws IOException{
  if(s==null||s.equals("inherit"))return fallback;
  if(s.equals("none"))return 0;
  if(s.equals("currentColor"))return fallback==0?0xff000000:fallback;
  try{
   if(s.startsWith("rgb(")){float[] a=nums(s);if(a.length!=3)throw new IllegalArgumentException();return Color.rgb((int)a[0],(int)a[1],(int)a[2]);}
   if(s.length()==4&&s.charAt(0)=='#')s="#"+s.charAt(1)+s.charAt(1)+s.charAt(2)+s.charAt(2)+s.charAt(3)+s.charAt(3);
   if(s.length()==9&&s.charAt(0)=='#')s="#"+s.substring(7)+s.substring(1,7);
   return Color.parseColor(s);
  }catch(Exception e){throw new IOException("Unsupported SVG color");}
 }
 static String attr(XmlPullParser x,String k,String fallback){String v=x.getAttributeValue(null,k);return v==null?fallback:v;}
 static float get(XmlPullParser x,String k,float def)throws IOException{
  String v=attr(x,k,null);if(v==null)return def;
  if(v.endsWith("px"))v=v.substring(0,v.length()-2);
  try{return checked(Float.parseFloat(v));}catch(Exception e){throw new IOException("Unsupported SVG numeric attribute");}
 }
 static float checked(float f)throws IOException{if(!Float.isFinite(f)||Math.abs(f)>1000000)throw new IOException("SVG coordinate out of range");return f;}
 static float[] nums(String s)throws IOException{
  if(s.length()>32768)throw new IOException("SVG geometry too large");List<Float> f=new ArrayList<>();
  Matcher m=NUM.matcher(s);while(m.find()){if(f.size()>4096)throw new IOException("SVG geometry too dense");f.add(checked(Float.parseFloat(m.group())));}
  float[] a=new float[f.size()];for(int i=0;i<a.length;i++)a[i]=f.get(i);return a;
 }
 static void transform(Canvas c,String s)throws IOException{
  Matcher m=TRANSFORM.matcher(s);
  while(m.find()){float[] a=nums(m.group(2));switch(m.group(1)){
   case "translate":if(a.length>0)c.translate(a[0],a.length>1?a[1]:0);break;
   case "scale":if(a.length>0)c.scale(a[0],a.length>1?a[1]:a[0]);break;
   case "rotate":if(a.length==3)c.rotate(a[0],a[1],a[2]);else if(a.length>0)c.rotate(a[0]);break;
   case "matrix":if(a.length==6){Matrix b=new Matrix();b.setValues(new float[]{a[0],a[2],a[4],a[1],a[3],a[5],0,0,1});c.concat(b);}break;
  }}
 }
 static Path path(String s)throws IOException{
  if(s.length()>32768)throw new IOException("Path too large");
  List<String> list=new ArrayList<>();Matcher t=TOK.matcher(s);int end=0;
  while(t.find()){
   if(!s.substring(end,t.start()).matches("[\\s,]*")||list.size()>6000)throw new IOException("Unsupported SVG path");
   list.add(t.group());end=t.end();
  }
  if(!s.substring(end).matches("[\\s,]*"))throw new IOException("Malformed SVG path");
  Path p=new Path();int i=0;boolean started=false;
  char cmd=' ',prev=' ';
  float x=0,y=0,mx=0,my=0,cx=0,cy=0;
  while(i<list.size()){
   String tok=list.get(i);
   if(tok.length()==1&&Character.isLetter(tok.charAt(0))){cmd=tok.charAt(0);i++;}
   char verb=Character.toUpperCase(cmd);boolean rel=Character.isLowerCase(cmd);
   if(verb=='Z'){if(!started)throw new IOException("Missing move");p.close();x=mx;y=my;cmd=' ';prev='Z';continue;}
   int n=verb=='H'||verb=='V'?1:verb=='M'||verb=='L'||verb=='T'?2:verb=='S'||verb=='Q'?4:verb=='C'?6:verb=='A'?7:0;
   if(n==0||i+n>list.size()||(!started&&verb!='M'))throw new IOException("Invalid path");
   float[] a=new float[n];for(int k=0;k<n;k++){try{a[k]=checked(Float.parseFloat(list.get(i++)));}catch(NumberFormatException e){throw new IOException("Invalid path");}}
   float dx=rel?x:0,dy=rel?y:0;
   switch(verb){
    case 'M':x=dx+a[0];y=dy+a[1];mx=x;my=y;p.moveTo(x,y);started=true;cmd=rel?'l':'L';break;
    case 'L':x=dx+a[0];y=dy+a[1];p.lineTo(x,y);break;
    case 'H':x=dx+a[0];p.lineTo(x,y);break;
    case 'V':y=dy+a[0];p.lineTo(x,y);break;
    case 'C':cx=dx+a[2];cy=dy+a[3];x=dx+a[4];y=dy+a[5];p.cubicTo(dx+a[0],dy+a[1],cx,cy,x,y);break;
    case 'S':{float ax=(prev=='C'||prev=='S')?2*x-cx:x,ay=(prev=='C'||prev=='S')?2*y-cy:y;cx=dx+a[0];cy=dy+a[1];x=dx+a[2];y=dy+a[3];p.cubicTo(ax,ay,cx,cy,x,y);break;}
    case 'Q':cx=dx+a[0];cy=dy+a[1];x=dx+a[2];y=dy+a[3];p.quadTo(cx,cy,x,y);break;
    case 'T':cx=(prev=='Q'||prev=='T')?2*x-cx:x;cy=(prev=='Q'||prev=='T')?2*y-cy:y;x=dx+a[0];y=dy+a[1];p.quadTo(cx,cy,x,y);break;
    case 'A':{float ex=dx+a[5],ey=dy+a[6];arc(p,x,y,Math.abs(a[0]),Math.abs(a[1]),a[2],a[3]!=0,a[4]!=0,ex,ey);x=ex;y=ey;break;}
   }prev=verb;
  }return p;
 }
 static void arc(Path p,double x,double y,double rx,double ry,double phi,boolean large,boolean sweep,double xx,double yy){
   if(rx==0||ry==0){p.lineTo((float)xx,(float)yy);return;}if(x==xx&&y==yy)return;
   double angle=Math.toRadians(phi%360),c=Math.cos(angle),s=Math.sin(angle);
   double x0=c*(x-xx)/2+s*(y-yy)/2,y0=-s*(x-xx)/2+c*(y-yy)/2;
   double ratio=x0*x0/(rx*rx)+y0*y0/(ry*ry);
   if(ratio>1){rx*=Math.sqrt(ratio);ry*=Math.sqrt(ratio);}
   double t0=rx*rx*y0*y0+ry*ry*x0*x0,z=t0==0?0:Math.sqrt(Math.max(0,(rx*rx*ry*ry-t0)/t0))*(large==sweep?-1:1);
   double xp=z*rx*y0/ry,yp=-z*ry*x0/rx;
   double cx=c*xp-s*yp+(x+xx)/2,cy=s*xp+c*yp+(y+yy)/2;
   double start=Math.atan2((y0-yp)/ry,(x0-xp)/rx),end=Math.atan2((-y0-yp)/ry,(-x0-xp)/rx),delta=end-start;
   if(!sweep&&delta>0)delta-=Math.PI*2;else if(sweep&&delta<0)delta+=Math.PI*2;
   int n=Math.min(32,Math.max(3,(int)Math.ceil(Math.abs(delta)*5)));
   for(int j=1;j<n;j++){double a=start+delta*j/n;double q=rx*Math.cos(a),w=ry*Math.sin(a);p.lineTo((float)(cx+c*q-s*w),(float)(cy+s*q+c*w));}
   p.lineTo((float)xx,(float)yy);
 }
}
