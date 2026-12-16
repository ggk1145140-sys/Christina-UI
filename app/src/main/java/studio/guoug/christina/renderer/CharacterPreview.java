package studio.guoug.christina.renderer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PixelFormat;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.io.*;
import java.nio.FloatBuffer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import static android.opengl.GLES20.*;

/** Offline GLES2 view for bundled assets. Calls to public controls belong on main thread. */
public final class CharacterPreview extends GLSurfaceView {
    public interface Listener {
        void onReady(String[] animations,String[] bones,String[] expressions);
        void onError(String message);
    }
    private final Draw renderer;
    private boolean playing=true,hostVisible=true,attached,reduced;
    private volatile int generation=0;
    private int fps=30;
    private long mark=SystemClock.uptimeMillis();
    private float rate=1,stored=0,lastX,lastY;
    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(!shouldDraw())return;
            renderer.time=currentTime(); requestRender();
            if(playing&&!reduced && renderer.hasMotion())postDelayed(this,1000/fps);
        }
    };
    public CharacterPreview(Context c){
        super(c);
        setEGLContextClientVersion(2);
        setEGLConfigChooser(8,8,8,8,16,0);
        getHolder().setFormat(PixelFormat.TRANSLUCENT);
        setZOrderOnTop(true);
        setPreserveEGLContextOnPause(false);
        renderer=new Draw(this);
        setRenderer(renderer);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
        setContentDescription("Christina 3D character");
    }
    /** Read only from assets, not from untrusted external URIs/payloads. */
    public void loadAsset(String assetPath,Listener listener){
        final int requested=++generation;
        renderer.callback=listener;
        Thread t=new Thread(()->{
            try(InputStream in=getContext().getAssets().open(assetPath)){
                GltfModel model=GltfModel.read(in);
                post(()->{
                    if(requested!=generation)return;
                    renderer.next=model; renderer.loaded=false; renderer.overrideExpressions.clear();renderer.overrideRotations.clear();
                    resetClock(); reschedule();
                });
            }catch(Exception ex){
                post(()->{if(requested==generation&&listener!=null)listener.onError(ex.getMessage()==null?"Unable to read model":ex.getMessage());});
            }
        },"Christina GLB asset");
        t.setDaemon(true);t.start();
    }
    public void play(String clip,boolean loop){
        renderer.clip=clip;renderer.loop=loop;playing=true;resetClock();reschedule();
    }
    public void setPlaybackRate(float f){
        freezeClock();rate=Float.isFinite(f)?Math.min(2,Math.max(0.25f,f)):1;mark=SystemClock.uptimeMillis();reschedule();
    }
    public void setFpsLimit(int limit){fps=limit>=60?60:limit>=30?30:15;reschedule();}
    public void setReducedMotion(boolean flag){freezeClock();reduced=flag;mark=SystemClock.uptimeMillis();reschedule();}
    public void setAnimationPaused(boolean flag){freezeClock();playing=!flag;mark=SystemClock.uptimeMillis();reschedule();}
    /** Call when the shortcut/pet is hidden; this never requests continuous background renders. */
    public void setHostVisible(boolean visible){
        freezeClock();hostVisible=visible;mark=SystemClock.uptimeMillis();reschedule();
    }
    /** Additional rotation in local bone axes, relative to the animated local pose. */
    public void setBoneRotation(String bone,float pitch,float yaw,float roll){
        if(bone==null||!Float.isFinite(pitch)||!Float.isFinite(yaw)||!Float.isFinite(roll))return;
        float x=(float)Math.toRadians(pitch)*.5f,y=(float)Math.toRadians(yaw)*.5f,z=(float)Math.toRadians(roll)*.5f;
        float sx=(float)Math.sin(x), cx=(float)Math.cos(x), sy=(float)Math.sin(y),cy=(float)Math.cos(y),sz=(float)Math.sin(z),cz=(float)Math.cos(z);
        renderer.overrideRotations.put(bone,new float[]{sx*cy*cz-cx*sy*sz,cx*sy*cz+sx*cy*sz,cx*cy*sz-sx*sy*cz,cx*cy*cz+sx*sy*sz});
        reschedule();
    }
    public void clearBoneRotation(String bone){if(bone!=null)renderer.overrideRotations.remove(bone);reschedule();}
    /** Overrides named morphs on each mesh with that name. */
    public void setExpression(String morph,float strength){
        if(morph!=null&&Float.isFinite(strength)){renderer.overrideExpressions.put(morph,Math.max(0,Math.min(1,strength)));reschedule();}
    }
    public void clearExpression(String morph){if(morph!=null)renderer.overrideExpressions.remove(morph);reschedule();}
    public void rotate(float yaw,float pitch){
        if(Float.isFinite(yaw)&&Float.isFinite(pitch)){renderer.yaw=yaw%360;renderer.pitch=Math.max(-35,Math.min(35,pitch));reschedule();}
    }
    public boolean isModelReady(){return renderer.loaded;}
    @Override public void onResume(){super.onResume();setHostVisible(true);}
    @Override public void onPause(){setHostVisible(false);super.onPause();}
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();attached=true;mark=SystemClock.uptimeMillis();reschedule();
    }
    @Override protected void onDetachedFromWindow(){
        freezeClock();attached=false;removeCallbacks(tick);super.onDetachedFromWindow();
    }
    @Override protected void onWindowVisibilityChanged(int v){
        super.onWindowVisibilityChanged(v);
        if(renderer==null)return;
        if(v!=View.VISIBLE)stored=renderer.time;
        mark=SystemClock.uptimeMillis();reschedule();
    }
    @Override protected void onVisibilityChanged(View view,int v){
        super.onVisibilityChanged(view,v);
        if(renderer==null)return;
        if(v!=View.VISIBLE)stored=renderer.time;
        mark=SystemClock.uptimeMillis();reschedule();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                lastX=e.getX();lastY=e.getY();return true;
            case MotionEvent.ACTION_MOVE:
                float x=e.getX(),y=e.getY();
                rotate(renderer.yaw+(x-lastX)*.37f,renderer.pitch+(y-lastY)*.28f);
                lastX=x;lastY=y;return true;
            case MotionEvent.ACTION_UP:performClick();return true;
            case MotionEvent.ACTION_CANCEL:return true;
            default:return true;
        }
    }
    @Override public boolean performClick(){return super.performClick();}
    private boolean shouldDraw(){return attached&&hostVisible&&isShown()&&getWindowVisibility()==VISIBLE;}
    private float currentTime(){return !reduced&&playing&&shouldDraw()?stored+(SystemClock.uptimeMillis()-mark)*.001f*rate:stored;}
    private void freezeClock(){stored=currentTime();}
    private void resetClock(){stored=0;mark=SystemClock.uptimeMillis();}
    private void reschedule(){removeCallbacks(tick);if(shouldDraw())post(tick);}
    private void activated(GltfModel m){
        String[] clips=new String[m.clips.length];for(int i=0;i<clips.length;i++)clips[i]=m.clips[i].name;
        LinkedHashSet<String> bones=new LinkedHashSet<>(), expressions=new LinkedHashSet<>();
        for(GltfModel.Skin s:m.skins)for(int i:s.joints)bones.add(m.nodes[i].name);
        for(GltfModel.Mesh me:m.meshes)Collections.addAll(expressions,me.targetNames);
        post(()->{if(renderer.callback!=null)renderer.callback.onReady(clips,bones.toArray(new String[0]),expressions.toArray(new String[0]));reschedule();});
    }
    private static final class DrawItem{
        GltfModel.Pr primitive;GltfModel.Node node;int nodeIndex;
        FloatBuffer pos,norm;float[] localPos,localNorm,jointMat;
        boolean skinned;
    }
    static final class Draw implements Renderer {
        final CharacterPreview owner;
        volatile GltfModel next;
        GltfModel model;
        volatile Listener callback;
        volatile String clip="Idle";volatile boolean loop=true,loaded=false;
        volatile float time,yaw=0,pitch=0;
        int clearColor=0;
        Exception failure;
        final ConcurrentHashMap<String,Float> overrideExpressions=new ConcurrentHashMap<>();
        final ConcurrentHashMap<String,float[]> overrideRotations=new ConcurrentHashMap<>();
        int[] texIds=new int[0]; int program,w=1,h=1;
        int aPos,aNormal,aUv,uModel,uVp,uColor,uTex,uAlpha,uCutoff,uHasTex;
        final ArrayList<DrawItem> items=new ArrayList<>();
        final float[] view=new float[16],proj=new float[16],vp=new float[16];
        final float[] inv=new float[16],eye=new float[3];
        private static final String VS="attribute vec3 aPos,aNormal;attribute vec2 aUv;uniform mat4 uModel,uVP; varying vec3 n;varying vec2 uv;void main(){n=mat3(uModel)*aNormal;uv=aUv;gl_Position=uVP*uModel*vec4(aPos,1.0);}";
        private static final String FS="precision mediump float;varying vec3 n;varying vec2 uv;uniform vec4 uColor;uniform sampler2D uTex;uniform float uAlpha,uCutoff,uHasTex;"+
                "void main(){vec4 pixel=mix(vec4(1.0),texture2D(uTex,uv),uHasTex);float a=pixel.a*uColor.a;"+
                "if(uAlpha>0.5&&uAlpha<1.5&&a<uCutoff)discard;if(uAlpha<1.5)a=1.0;"+
                "vec3 norm=normalize(n);if(!gl_FrontFacing)norm=-norm;"+
                "float light=smoothstep(-0.12,0.30,dot(norm,normalize(vec3(-0.48,0.81,0.56))));"+
                "vec3 tone=mix(vec3(0.62,0.55,0.76),vec3(1.0,0.99,1.0),light);"+
                "vec3 color=pow(max(vec3(0.0),uColor.rgb),vec3(0.4545))*pixel.rgb*tone;gl_FragColor=vec4(color*a,a);}";
        Draw(CharacterPreview view){owner=view;}
        boolean hasMotion(){
            GltfModel m=model;if(!loaded||m==null)return false;
            int i=clipIndex(m,clip);
            return i>=0&&(loop||time<=m.clips[i].duration);
        }
        static int clipIndex(GltfModel m,String name){
            if(m.clips.length==0)return -1;
            if(name!=null)for(int i=0;i<m.clips.length;i++)if(name.equalsIgnoreCase(m.clips[i].name))return i;
            for(int i=0;i<m.clips.length;i++)if(m.clips[i].name.equalsIgnoreCase("Idle"))return i;
            return 0;
        }
        int shader(int type,String src){
            int id=glCreateShader(type);glShaderSource(id,src);glCompileShader(id);
            int[] ok={0};glGetShaderiv(id,GL_COMPILE_STATUS,ok,0);
            if(ok[0]==0){String log=glGetShaderInfoLog(id);glDeleteShader(id);throw new IllegalStateException(log);}
            return id;
        }
        void error(Exception e){failure=e;if(owner==null)return;owner.post(()->{Listener l=callback;if(l!=null)l.onError(e.getMessage()==null?"OpenGL setup failed":e.getMessage());});}
        @Override public void onSurfaceCreated(GL10 gl,EGLConfig conf){
            program=0; texIds=new int[0];loaded=false;
            float alpha=android.graphics.Color.alpha(clearColor)/255f;
            glClearColor(android.graphics.Color.red(clearColor)*alpha/255f,android.graphics.Color.green(clearColor)*alpha/255f,android.graphics.Color.blue(clearColor)*alpha/255f,alpha);glEnable(GL_DEPTH_TEST);glDepthFunc(GL_LEQUAL);
            glFrontFace(GL_CCW);
            try{
                int vs=shader(GL_VERTEX_SHADER,VS),fs=shader(GL_FRAGMENT_SHADER,FS);
                program=glCreateProgram();glAttachShader(program,vs);glAttachShader(program,fs);glLinkProgram(program);
                glDeleteShader(vs);glDeleteShader(fs);
                int[] status={0};glGetProgramiv(program,GL_LINK_STATUS,status,0);
                if(status[0]==0){String log=glGetProgramInfoLog(program);glDeleteProgram(program);program=0;throw new IllegalStateException(log);}
                aPos=glGetAttribLocation(program,"aPos");aNormal=glGetAttribLocation(program,"aNormal");aUv=glGetAttribLocation(program,"aUv");
                uModel=glGetUniformLocation(program,"uModel");uVp=glGetUniformLocation(program,"uVP");
                uColor=glGetUniformLocation(program,"uColor");uTex=glGetUniformLocation(program,"uTex");
                uAlpha=glGetUniformLocation(program,"uAlpha");uCutoff=glGetUniformLocation(program,"uCutoff");uHasTex=glGetUniformLocation(program,"uHasTex");
                if(model!=null&&next==null)install(model,false);
            }catch(Exception ex){error(ex);}
        }
        @Override public void onSurfaceChanged(GL10 gl,int w,int h){this.w=Math.max(w,1);this.h=Math.max(h,1);glViewport(0,0,w,h);}
        void install(GltfModel m,boolean announce) throws IOException{
            glDeleteTextures(texIds.length,texIds,0);texIds=new int[m.textures.length];
            glGenTextures(texIds.length,texIds,0);
            final int[] max={0};glGetIntegerv(GL_MAX_TEXTURE_SIZE,max,0);
            for(int i=0;i<texIds.length;i++){
                GltfModel.Texture t=m.textures[i];byte[] data=m.images[t.image];
                BitmapFactory.Options check=new BitmapFactory.Options();check.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(data,0,data.length,check);
                if(check.outWidth<1||check.outHeight<1||check.outWidth>4096||check.outHeight>4096)throw new IOException("Invalid model texture dimensions");
                BitmapFactory.Options flags=new BitmapFactory.Options();flags.inPreferredConfig=Bitmap.Config.ARGB_8888;flags.inPremultiplied=false;
                flags.inSampleSize=1;
                while(Math.max(check.outWidth,check.outHeight)/flags.inSampleSize>Math.min(2048,max[0]))flags.inSampleSize*=2;
                Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,flags);
                if(b==null)throw new IOException("Failed to decode embedded texture");
                boolean pot=(b.getWidth()&(b.getWidth()-1))==0&&(b.getHeight()&(b.getHeight()-1))==0;
                glBindTexture(GL_TEXTURE_2D,texIds[i]);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,pot?t.min:GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,t.mag);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,pot?t.wrapS:GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,pot?t.wrapT:GL_CLAMP_TO_EDGE);
                GLUtils.texImage2D(GL_TEXTURE_2D,0,b,0);b.recycle();
                if(pot&&t.min!=GL_NEAREST&&t.min!=GL_LINEAR)glGenerateMipmap(GL_TEXTURE_2D);
                int error=glGetError();if(error!=GL_NO_ERROR)throw new IOException("OpenGL texture error "+error);
            }
            model=m; items.clear();
            for(int i=0;i<m.nodes.length;i++){
                GltfModel.Node n=m.nodes[i];if(!n.render||n.mesh<0)continue;
                for(GltfModel.Pr p:m.meshes[n.mesh].prim){
                    DrawItem d=new DrawItem();d.primitive=p;d.node=n;d.nodeIndex=i;
                    d.skinned=p.joints!=null&&n.skin>=0;
                    d.pos=GltfModel.fb(p.pos);d.norm=GltfModel.fb(p.norm);
                    if(d.skinned||p.morphPos.length>0){d.localPos=new float[p.pos.length];d.localNorm=new float[p.norm.length];}
                    if(d.skinned)d.jointMat=new float[m.skins[n.skin].joints.length*16];
                    items.add(d);
                }
            }
            loaded=true;if(owner!=null){if(announce)owner.activated(m);else owner.post(owner::reschedule);}
        }
        void closeGl(){
            if(texIds.length>0)glDeleteTextures(texIds.length,texIds,0);
            texIds=new int[0];items.clear();if(program!=0)glDeleteProgram(program);program=0;loaded=false;model=null;
        }
        @Override public void onDrawFrame(GL10 gl){
            glDepthMask(true);glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
            if(program==0)return;
            GltfModel pending=next;
            if(pending!=null){
                next=null;
                try{install(pending,true);}catch(Exception e){loaded=false;error(e);}
            }
            if(!loaded||model==null)return;
            GltfModel m=model; m.restAndSample(clipIndex(m,clip),time,loop);
            for(GltfModel.Node n:m.nodes){
                float[] q=overrideRotations.get(n.name);
                if(q!=null)GltfModel.multiplyRot(n.q,q[0],q[1],q[2],q[3]);
                if(n.mesh>=0)for(int i=0;i<n.w.length;i++){
                    Float value=overrideExpressions.get(m.meshes[n.mesh].targetNames[i]);if(value!=null)n.w[i]=value;
                }
            }
            m.worlds();
            float far=Math.max(.25f,Math.max(m.height,Math.max(m.width,m.depth)));
            double y=Math.toRadians(yaw),p=Math.toRadians(pitch);
            float r=far*3;eye[0]=m.center[0]+r*(float)(Math.cos(p)*Math.sin(y));eye[1]=m.center[1]+r*(float)Math.sin(p);
            eye[2]=m.center[2]+r*(float)(Math.cos(p)*Math.cos(y));
            Matrix.setLookAtM(view,0,eye[0],eye[1],eye[2],m.center[0],m.center[1],m.center[2],0,1,0);
            float aspect=w/(float)h;
            float horizontal=(float)(Math.abs(Math.cos(y))*m.width+Math.abs(Math.sin(y))*m.depth);
            float half=Math.max(m.height, horizontal/aspect)*.595f;
            if(Math.abs(pitch)>12)half*=1.12f;
            half=Math.max(.08f,half);
            Matrix.orthoM(proj,0,-half*aspect,half*aspect,-half,half,far*.02f,far*6);
            Matrix.multiplyMM(vp,0,proj,0,view,0);
            glUseProgram(program);glUniformMatrix4fv(uVp,1,false,vp,0);glUniform1i(uTex,0);glActiveTexture(GL_TEXTURE0);
            glEnableVertexAttribArray(aPos);glEnableVertexAttribArray(aNormal);glEnableVertexAttribArray(aUv);
            glDisable(GL_BLEND);
            for(DrawItem i:items)if(m.materials[i.primitive.mat].alpha<2)render(i);
            glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA);glDepthMask(false);
            ArrayList<DrawItem> blend=new ArrayList<>();
            for(DrawItem i:items)if(m.materials[i.primitive.mat].alpha==2)blend.add(i);
            blend.sort(Comparator.comparingDouble(this::sortDistance).reversed());
            for(DrawItem i:blend)render(i);
            glDepthMask(true);glDisable(GL_BLEND);
        }
        private double sortDistance(DrawItem i){
            return Math.pow(i.node.world[12]-eye[0],2)+Math.pow(i.node.world[13]-eye[1],2)+Math.pow(i.node.world[14]-eye[2],2);
        }
        private void render(DrawItem item){
            GltfModel.Pr p=item.primitive; GltfModel.Mat ma=model.materials[p.mat];
            GltfModel.Node node=item.node;
            if(item.localPos!=null)update(item);
            glUniformMatrix4fv(uModel,1,false,item.skinned?GltfModel.ID:node.world,0);
            glUniform4fv(uColor,1,ma.color,0);glUniform1f(uAlpha,ma.alpha);glUniform1f(uCutoff,ma.cutoff);
            glUniform1f(uHasTex,ma.tex<0?0:1);
            glBindTexture(GL_TEXTURE_2D,ma.tex<0?0:texIds[ma.tex]);
            if(ma.doubleSide)glDisable(GL_CULL_FACE);else{glEnable(GL_CULL_FACE);glCullFace(GL_BACK);}
            glVertexAttribPointer(aPos,3,GL_FLOAT,false,0,item.pos);
            glVertexAttribPointer(aNormal,3,GL_FLOAT,false,0,item.norm);
            glVertexAttribPointer(aUv,2,GL_FLOAT,false,0,p.tex);
            glDrawElements(GL_TRIANGLES,p.count,GL_UNSIGNED_SHORT,p.elements);
        }
        private void update(DrawItem item){
            GltfModel.Pr p=item.primitive;GltfModel.Node n=item.node;
            float[] op=item.localPos,on=item.localNorm;
            System.arraycopy(p.pos,0,op,0,op.length);System.arraycopy(p.norm,0,on,0,on.length);
            for(int j=0;j<p.morphPos.length;j++){
                float wt=n.w[j];if(Math.abs(wt)<.00005)continue;
                float[] pp=p.morphPos[j],nn=p.morphNorm[j];
                if(pp!=null)for(int x=0;x<op.length;x++)op[x]+=wt*pp[x];
                if(nn!=null)for(int x=0;x<on.length;x++)on[x]+=wt*nn[x];
            }
            if(item.skinned){
                GltfModel.Skin skin=model.skins[n.skin];float[] matrices=item.jointMat;
                for(int j=0;j<skin.joints.length;j++){
                    Matrix.multiplyMM(matrices,j*16,model.nodes[skin.joints[j]].world,0,skin.inv,j*16);
                }
                for(int i=0,k=0;i<op.length;i+=3,k+=4){
                    float x=op[i],y=op[i+1],z=op[i+2],nx=on[i],ny=on[i+1],nz=on[i+2];
                    float a=0,b=0,c=0,na=0,nb=0,nc=0,sw=0;
                    for(int j=0;j<4;j++){
                        float wt=p.weights[k+j];if(wt<=.000001)continue;
                        int m=p.joints[k+j]*16; sw+=wt;
                        a+=wt*GltfModel.transform(matrices,m,0,x,y,z,true);
                        b+=wt*GltfModel.transform(matrices,m,1,x,y,z,true);
                        c+=wt*GltfModel.transform(matrices,m,2,x,y,z,true);
                        na+=wt*GltfModel.transform(matrices,m,0,nx,ny,nz,false);
                        nb+=wt*GltfModel.transform(matrices,m,1,nx,ny,nz,false);
                        nc+=wt*GltfModel.transform(matrices,m,2,nx,ny,nz,false);
                    }
                    if(sw<=.000001){
                        a=GltfModel.transform(n.world,0,0,x,y,z,true);b=GltfModel.transform(n.world,0,1,x,y,z,true);c=GltfModel.transform(n.world,0,2,x,y,z,true);
                        na=GltfModel.transform(n.world,0,0,nx,ny,nz,false);nb=GltfModel.transform(n.world,0,1,nx,ny,nz,false);nc=GltfModel.transform(n.world,0,2,nx,ny,nz,false);sw=1;
                    }
                    op[i]=a/sw;op[i+1]=b/sw;op[i+2]=c/sw;
                    on[i]=na;on[i+1]=nb;on[i+2]=nc;
                }
            }
            item.pos.position(0);item.pos.put(op).position(0);
            item.norm.position(0);item.norm.put(on).position(0);
        }
    }
}
