package studio.guoug.christina;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
public final class ChristinaSmokeInstrumentation extends Instrumentation {
    private final Bundle result = new Bundle();
    private int passed=0;
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
       try {
           Context ctx=getTargetContext();
           for(String id:Themes.IDS){
               try(InputStream f=getContext().getAssets().open("qa-theme/"+id+".christina")){
                    Themes.Pack p=Themes.read(f);
                    require(p.id.equals(id),"preset "+id);
               }
           }
           checkReject("../attack.txt",bytes("data"), "path-traversal");
           checkReject("audio/test.apk",bytes("data"), "unexpected-executable");
           checkReject("colors.json",bytes("{\"accent\":\"bad\"}"), "invalid-color");
           checkReject("animations.json",bytes("{\"speed\":99}"), "out-of-range-animation");
           checkReject("characters/christina.png",bytes("not a real image"), "invalid-image");
           checkReject("colors.json",new byte[70_000],"oversize-uncompressed-json");
           checkReject("characters/christina.png",new byte[8*1024*1024+1],"oversize-uncompressed-image");
           checkReject("images/../../private.webp",bytes("data"), "invalid-layer-image-path");
           checkReject("images/000000000000000000000000.webp",bytes("fake image"), "invalid-layer-image-body");
           checkReject("island/config.json",bytes("{\"width\":999}"),"out-of-range-island-config");
           verifyStudio(ctx);
           SharedPreferences p=Themes.prefs(ctx);
           int orig=p.getInt("accent",Themes.ACC[0]);boolean had=p.contains("accent");
           try (InputStream f=getContext().getAssets().open("qa-theme/dream.christina")){
               Themes.Pack pack=Themes.read(f);
               Themes.apply(ctx,pack,true,false,false,false,false);
               require(Themes.accent(ctx)==Themes.ACC[0],"apply dream color");
               require(Themes.character(ctx)!=null,"default character decodes");
           } finally {
               if(had) p.edit().putInt("accent",orig).commit(); else p.edit().remove("accent").commit();
           }
           for(String test:studio.guoug.christina.home.HomeSmokeChecks.run(this,ctx))require(true,test);
           result.putString("stream","\nChristina smoke: "+passed+" checks passed\n"+result.getString("detail",""));
           finish(Activity.RESULT_OK,result);
       } catch(Throwable e) {
           result.putString("stream","\nChristina smoke failed after "+passed+": "+ android.util.Log.getStackTraceString(e));
           finish(Activity.RESULT_CANCELED,result);
       }
    }
    private void verifyStudio(Context c)throws Exception{
        android.graphics.Bitmap img=android.graphics.Bitmap.createBitmap(12,12,android.graphics.Bitmap.Config.ARGB_8888);
        img.eraseColor(0xffa694d3);ByteArrayOutputStream bitmap=new ByteArrayOutputStream();
        img.compress(android.graphics.Bitmap.CompressFormat.PNG,100,bitmap);img.recycle();
        String ref=Themes.importLayerImage(c,new ByteArrayInputStream(bitmap.toByteArray()));
        SharedPreferences p=Themes.prefs(c);String prior=p.getString("editor",null);
        try{
            Layout data=new Layout();
            Layout.Layer image=new Layout.Layer("image",.23f,.31f,.9f,.8f,"");image.ref=ref;data.layers.add(image);
            Layout.Layer ring=new Layout.Layer("ring",.3f,.7f,.65f,1,"");ring.source="manual";ring.value=.31f;data.layers.add(ring);
            Layout.Layer link=new Layout.Layer("button",.7f,.8f,.7f,1,"Go");link.action="themes";data.layers.add(link);
            p.edit().putString("editor",data.json().toString()).commit();
            Themes.Pack pack=Themes.export(c,"Editor fixture");ByteArrayOutputStream zipped=new ByteArrayOutputStream();
            Themes.write(pack.data,zipped);
            Themes.Pack decoded=Themes.read(new ByteArrayInputStream(zipped.toByteArray()));
            Layout saved=Layout.parse(Themes.json(decoded.data.get("editor.json")).toString(),true);
            require(saved.layers.size()==3&&saved.layers.get(0).ref.equals(ref),"editor image round-trip");
            require(saved.layers.get(1).source.equals("manual")&&Math.abs(saved.layers.get(1).value-.31f)<.0001,"editor progress round-trip");
            require(saved.layers.get(2).action.equals("themes"),"editor in-app action round-trip");
            boolean bug=false;link.action="adb";try{Layout.parse(data.json().toString(),true);}catch(IllegalArgumentException ex){bug=true;}
            require(bug,"arbitrary layer action rejected");
            require(ThemePreview.hit(new android.graphics.RectF(0,0,100,20),90,50,38)&&!ThemePreview.hit(new android.graphics.RectF(0,0,100,20),90,20,10),"rotated-layer hit target");
        }finally{
            if(prior==null)p.edit().remove("editor").commit();else p.edit().putString("editor",prior).commit();
            Themes.layerFile(c,ref).delete();
        }
    }
    private void checkReject(String name,byte[] data,String label)throws Exception{
       byte[] zip=zipWith(name,data);
       boolean rejected=false;
       try {Themes.read(new ByteArrayInputStream(zip));}catch(IOException ex){rejected=true;}
       require(rejected,label);
    }
    private void require(boolean ok,String label){
       if(!ok)throw new AssertionError(label);
       passed++;result.putString("detail",result.getString("detail","")+"PASS "+label+"\n");
    }
    private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private static byte[] zipWith(String entry,byte[] b)throws IOException{
       ByteArrayOutputStream out=new ByteArrayOutputStream();
       try(ZipOutputStream zip=new ZipOutputStream(out)){
           zip.putNextEntry(new ZipEntry("manifest.json"));
           zip.write(bytes("{\"schema\":1,\"id\":\"qa\",\"name\":\"QA\",\"version\":\"1\"}"));
           zip.closeEntry();zip.putNextEntry(new ZipEntry(entry));zip.write(b);zip.closeEntry();
       }
       return out.toByteArray();
    }
}
