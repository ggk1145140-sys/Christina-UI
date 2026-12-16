package studio.guoug.christina.renderer;

import android.content.Context;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import java.util.IdentityHashMap;

/** Transparent non-touching layer. Callers continue drawing their sprite until first swap. */
public final class Pet3DLayer extends FrameLayout implements TextureView.SurfaceTextureListener {
    public interface Listener {void onFirstFrame();void onUnavailable();}
    private final Listener listener;
    private final boolean eco;
    private final TextureView texture;
    private final IdentityHashMap<SurfaceTexture,Session> sessions=new IdentityHashMap<>();
    private Session active;
    private boolean hostVisible=true,motionEnabled=true,attached,disposed,failed;
    private boolean loop=true;
    private String clip="Idle";
    private final Runnable deadline=()->{if(!disposed&&attached&&hostVisible&&(active==null||!active.ready))unavailable(active);};
    private static final class Session {
        final SurfaceTexture texture;
        final Surface surface;
        CharacterSurface engine;
        boolean ready,stopping,finished,releaseTexture;
        Session(SurfaceTexture t){texture=t;surface=new Surface(t);}
    }
    public Pet3DLayer(Context context,boolean eco,Listener listener){
        super(context);
        this.eco=eco;this.listener=listener;
        setClickable(false);setFocusable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setBackgroundColor(Color.TRANSPARENT);
        texture=new TextureView(context);
        texture.setOpaque(false);texture.setClickable(false);texture.setFocusable(false);
        texture.setSurfaceTextureListener(this);
        // Non-opaque TextureView has no content before its first buffer. Do not hide it by alpha
        // while attaching: HWUI can skip the draw that creates its SurfaceTexture.
        addView(texture,new FrameLayout.LayoutParams(-1,-1));
    }
    public void setHostVisible(boolean visible){
        if(hostVisible==visible)return;
        hostVisible=visible;reconcile();
    }
    public void setMotionEnabled(boolean enabled){
        motionEnabled=enabled;
        if(active!=null&&active.engine!=null)active.engine.setMotionEnabled(enabled);
    }
    public void play(String name,boolean repeat){
        String next=name==null?"Idle":name;
        if(next.equals(clip)&&repeat==loop&&repeat)return;
        clip=next;loop=repeat;
        if(active!=null&&active.engine!=null)active.engine.play(clip,loop);
    }
    public void dispose(){
        if(disposed)return;
        disposed=true; removeCallbacks(deadline);
        texture.setAlpha(0f);
        Session s=active; active=null;
        if(s!=null)stop(s,false);
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();attached=true;reconcile();
    }
    @Override protected void onDetachedFromWindow(){
        attached=false;reconcile();super.onDetachedFromWindow();
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(texture!=null)reconcile();
    }
    @Override protected void onVisibilityChanged(View changed,int visibility){
        super.onVisibilityChanged(changed,visibility);
        if(texture!=null)reconcile();
    }
    private boolean wanted(){return !disposed&&!failed&&attached&&hostVisible&&isShown()&&getWindowVisibility()==VISIBLE;}
    private void reconcile(){
        boolean want=wanted();
        if(active!=null&&active.engine!=null)active.engine.setVisible(want);
        texture.setAlpha(want?1f:0f);
        if(!want){
            if(active!=null)active.ready=false;
        }
        removeCallbacks(deadline);
        if(want&&(active==null||!active.ready))postDelayed(deadline,14000);
    }
    private void unavailable(Session s){
        if(disposed||failed||s!=null&&active!=s)return;
        failed=true;texture.setAlpha(0f);removeCallbacks(deadline);
        if(s!=null){active=null;stop(s,false);}
        if(listener!=null)listener.onUnavailable();
    }
    private void size(Session s,int width,int height){
        int cap=eco?192:320;
        float scale=Math.min(1f,cap/(float)Math.max(1,Math.max(width,height)));
        int w=Math.max(1,Math.round(width*scale)),h=Math.max(1,Math.round(height*scale));
        s.texture.setDefaultBufferSize(w,h);
        if(s.engine!=null)s.engine.resize(w,h);
    }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture output,int width,int height){
        if(disposed||failed)return;
        if(!isHardwareAccelerated()){unavailable(null);return;}
        Session s=new Session(output);sessions.put(output,s);active=s;
        s.engine=new CharacterSurface(getContext(),s.surface,eco,0,new CharacterSurface.Listener(){
            @Override public void onFirstFrame(){
                if(active!=s||!wanted())return;
                s.ready=true;texture.setAlpha(1f);removeCallbacks(deadline);
                if(listener!=null)listener.onFirstFrame();
            }
            @Override public void onUnavailable(){unavailable(s);}
        });
        size(s,width,height);s.engine.setMotionEnabled(motionEnabled);
        s.engine.play(clip,loop);reconcile();
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture output,int width,int height){
        Session s=sessions.get(output);
        if(s!=null&&!s.stopping)size(s,width,height);
    }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture output){
        Session s=sessions.get(output);
        if(s==null)return true;
        if(active==s)active=null;
        texture.setAlpha(0f);stop(s,true);
        if(!disposed&&!failed&&wanted()&&listener!=null)unavailable(null);
        // Return false: EGL must release its producer before releasing the consumer.
        return false;
    }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture output){}
    private void stop(Session s,boolean releaseTexture){
        s.releaseTexture|=releaseTexture;
        if(s.stopping){
            if(s.finished&&s.releaseTexture){sessions.remove(s.texture);s.texture.release();}
            return;
        }
        s.stopping=true;
        s.engine.dispose(()->{
            s.surface.release();s.finished=true;
            if(s.releaseTexture){sessions.remove(s.texture);s.texture.release();}
        });
    }
}
