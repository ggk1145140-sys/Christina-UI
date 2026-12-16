package studio.guoug.christina.renderer;

import android.content.Context;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;

import java.io.InputStream;

/**
 * A single exclusive EGL producer for a native Surface.
 * A Surface previously locked for a Canvas or video is not supported.
 * Public methods are called on the main thread; Surface remains caller-owned.
 */
public final class CharacterSurface {
    public interface Listener {void onFirstFrame();void onUnavailable();}
    public static final String BUNDLED_LOW_ASSET="characters/Christina_Chibi_Low.glb";
    private final Context app;
    private final Surface target;
    private final Listener listener;
    private final HandlerThread thread;
    private final Handler work, main=new Handler(Looper.getMainLooper());
    private final CharacterPreview.Draw draw=new CharacterPreview.Draw(null);
    private final int period;
    private final int clear;
    private volatile boolean visible, motion=true, disposed, failed;
    private volatile int width=1,height=1;
    private volatile long visibilityEpoch;
    private String clip="Idle"; private boolean loop=true;
    private float elapsed;
    private long last;
    private long drawnVisibility=-1;
    private EGLDisplay display=EGL14.EGL_NO_DISPLAY;
    private EGLContext context=EGL14.EGL_NO_CONTEXT;
    private EGLSurface surface=EGL14.EGL_NO_SURFACE;

    public CharacterSurface(Context context,Surface surface,boolean eco,int clearColor,Listener callback){
        this.app=context.getApplicationContext();this.target=surface;this.listener=callback;this.clear=clearColor;
        this.period=eco?100:66;
        thread=new HandlerThread("Christina real-time GL",android.os.Process.THREAD_PRIORITY_DISPLAY);
        thread.start();work=new Handler(thread.getLooper());
    }
    public void resize(int w,int h){
        width=Math.max(1,w);height=Math.max(1,h);kick();
    }
    public void setVisible(boolean value){
        if(visible==value)return;
        visibilityEpoch++;
        visible=value;
        work.removeCallbacks(frame);
        work.post(()->{last=0;if(value)kick();});
    }
    public void setMotionEnabled(boolean value){
        motion=value;
        if(!value){work.removeCallbacks(frame);}
        work.post(()->{last=0;kick();});
    }
    public void play(String name,boolean repeat){
        work.post(()->{
            clip=name==null?"Idle":name;loop=repeat;elapsed=0;last=0;kick();
        });
    }
    private void kick(){
        if(!disposed&&!failed&&visible){work.removeCallbacks(frame);work.post(frame);}
    }
    private final Runnable frame=()->renderOnce();
    private void renderOnce(){
        if(!visible||disposed||failed)return;
        final long epoch=visibilityEpoch;
        try{
            if(surface==EGL14.EGL_NO_SURFACE)start();
            if(!visible||disposed||epoch!=visibilityEpoch)return;
            long now=SystemClock.uptimeMillis();
            if(motion&&last!=0)elapsed+=Math.min(250,now-last)*.001f;
            last=now;
            int[] vx=new int[1],vy=new int[1];
            boolean dim=EGL14.eglQuerySurface(display,surface,EGL14.EGL_WIDTH,vx,0)
                &&EGL14.eglQuerySurface(display,surface,EGL14.EGL_HEIGHT,vy,0)&&vx[0]>0&&vy[0]>0;
            draw.onSurfaceChanged(null,dim?vx[0]:width,dim?vy[0]:height);
            draw.clip=clip;draw.loop=loop;draw.time=elapsed;
            draw.onDrawFrame(null);
            int error=GLES20.glGetError();
            if(error!=GLES20.GL_NO_ERROR||!draw.loaded)throw new IllegalStateException("3D GLES frame error: "+error);
            if(!visible||disposed||epoch!=visibilityEpoch)return;
            if(!EGL14.eglSwapBuffers(display,surface))throw error("swap");
            if(drawnVisibility!=epoch){
                drawnVisibility=epoch;
                main.post(()->{if(!disposed&&!failed&&visible&&visibilityEpoch==epoch&&listener!=null)listener.onFirstFrame();});
            }
            if(visible&&!disposed&&motion&&visibilityEpoch==epoch&&draw.hasMotion()){
                long next=now+period;work.postAtTime(frame,Math.max(next,SystemClock.uptimeMillis()+1));
            }
        }catch(Exception | OutOfMemoryError t){
            // Small embedded model and bounded sizes; recover rather than crash a background service.
            fail(t);
        }
    }
    private void start() throws Exception {
        if(!target.isValid())throw new IllegalStateException("No valid rendering surface");
        try(InputStream stream=app.getAssets().open(BUNDLED_LOW_ASSET)){
            GltfModel model=GltfModel.read(stream);
            if(disposed||!visible)return;
            display=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if(display==EGL14.EGL_NO_DISPLAY||!EGL14.eglInitialize(display,new int[1],0,new int[1],0))throw error("initialize");
            if(!EGL14.eglBindAPI(EGL14.EGL_OPENGL_ES_API))throw error("bind API");
            int[] choose={EGL14.EGL_RENDERABLE_TYPE,EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE,EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE,8,EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,EGL14.EGL_ALPHA_SIZE,8,
                    EGL14.EGL_DEPTH_SIZE,16,EGL14.EGL_NONE};
            EGLConfig[] configurations=new EGLConfig[1];
            int[] n=new int[1];
            if(!EGL14.eglChooseConfig(display,choose,0,configurations,0,1,n,0)||n[0]<1)throw error("configuration");
            context=EGL14.eglCreateContext(display,configurations[0],EGL14.EGL_NO_CONTEXT,
                    new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION,2,EGL14.EGL_NONE},0);
            if(context==EGL14.EGL_NO_CONTEXT)throw error("context");
            surface=EGL14.eglCreateWindowSurface(display,configurations[0],target,new int[]{EGL14.EGL_NONE},0);
            if(surface==EGL14.EGL_NO_SURFACE)throw error("window surface");
            if(!EGL14.eglMakeCurrent(display,surface,surface,context))throw error("make current");
            draw.clearColor=clear;draw.onSurfaceCreated(null,null);
            if(draw.program==0)throw new IllegalStateException("Unable to initialize 3D shader",draw.failure);
            draw.install(model,false);
        }
    }
    private IllegalStateException error(String name){return new IllegalStateException("3D EGL "+name+": 0x"+Integer.toHexString(EGL14.eglGetError()));}
    private void fail(Throwable t){
        if(disposed||failed)return;
        failed=true; visible=false;
        android.util.Log.w("Christina3D","3D surface fallback",t);
        if(listener!=null)main.post(()->{if(!disposed)listener.onUnavailable();});
        closeGles();
    }
    public void dispose(){dispose(null);}
    void dispose(Runnable afterThread){
        if(disposed){if(afterThread!=null)main.post(afterThread);return;}
        disposed=true;visible=false;
        work.removeCallbacksAndMessages(null);
        work.post(()->{
            try{closeGles();}finally{
                thread.quitSafely();
                if(afterThread!=null)main.post(afterThread);
            }
        });
    }
    private void closeGles(){
        if(display!=EGL14.EGL_NO_DISPLAY){
            if(surface!=EGL14.EGL_NO_SURFACE&&context!=EGL14.EGL_NO_CONTEXT&&EGL14.eglGetCurrentContext().equals(context))draw.closeGl();
            EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT);
            if(surface!=EGL14.EGL_NO_SURFACE)EGL14.eglDestroySurface(display,surface);
            if(context!=EGL14.EGL_NO_CONTEXT)EGL14.eglDestroyContext(display,context);
            EGL14.eglTerminate(display);
        }
        EGL14.eglReleaseThread();
        display=EGL14.EGL_NO_DISPLAY;surface=EGL14.EGL_NO_SURFACE;context=EGL14.EGL_NO_CONTEXT;
    }
}
