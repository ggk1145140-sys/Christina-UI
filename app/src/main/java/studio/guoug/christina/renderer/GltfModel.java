package studio.guoug.christina.renderer;

import org.json.*;
import android.opengl.Matrix;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Deliberately narrow glTF 2 reader for bundled, Blender-exported GLBs. */
final class GltfModel {
    static final int CAP = 48 * 1024 * 1024, MAX_NODES = 2048;
    static final float[] ID={1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1};
    final Node[] nodes; final Mesh[] meshes; final Skin[] skins;
    final Mat[] materials; final byte[][] images; final Texture[] textures;
    final Clip[] clips;
    final float[] center = new float[3]; float width, height, depth;
    private final JSONObject doc; private final ByteBuffer bin;
    private final int[] roots;
    private final int[] walk;
    static final class Node {
        String name;
        int mesh, skin;
        int[] children;
        int parent=-1; boolean render;
        float[] t,q,s,w,tm;
        float[] ot,oq,os,ow;
        final float[] local=new float[16], world=new float[16];
        void reset(){
            System.arraycopy(ot,0,t,0,3);
            System.arraycopy(oq,0,q,0,4);
            System.arraycopy(os,0,s,0,3);
            System.arraycopy(ow,0,w,0,w.length);
        }
    }
    static final class Mesh { Pr[] prim; float[] weights; String[] targetNames; }
    static final class Pr {
        float[] pos, norm, uv, weights;
        float[][] morphPos,morphNorm;
        int[] joints;
        ShortBuffer elements; int count, mat;
        FloatBuffer tex;
    }
    static final class Skin { int[] joints; float[] inv; }
    static final class Mat {
        float[] color;
        int tex;
        boolean doubleSide;
        int alpha; float cutoff;
    }
    static final class Texture { int image, mag, min, wrapS, wrapT; }
    static final class Clip { String name; Track[] tracks; float duration; }
    static final class Track {
        int node,components, mode, path; // path: translation, rotation, scale, weights
        float[] times, values;
    }
    private static JSONArray arr(JSONObject j,String k){JSONArray a=j.optJSONArray(k);return a==null?new JSONArray():a;}
    private static float[] fv(JSONArray a,float... defaults) throws IOException {
        if(a==null)return defaults.clone();
        if(a.length()!=defaults.length)throw new IOException("Bad vector length");
        float[] r=new float[a.length()];
        for(int i=0;i<r.length;i++){r[i]=(float)a.optDouble(i,Double.NaN);if(!Float.isFinite(r[i]))throw new IOException("Nonfinite value");}
        return r;
    }
    private static int[] ints(JSONArray a) throws JSONException{
        if(a==null)return new int[0];
        int[] r=new int[a.length()];for(int i=0;i<r.length;i++)r[i]=a.getInt(i);return r;
    }
    static ByteBuffer bytes(int n){return ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder());}
    static FloatBuffer fb(float[] v){FloatBuffer b=bytes(v.length*4).asFloatBuffer();b.put(v).position(0);return b;}
    private static byte[] consume(InputStream in) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] b=new byte[16384];int n;
        while((n=in.read(b))!=-1){
            if(out.size()+n>CAP)throw new IOException("GLB exceeds 48 MiB");
            out.write(b,0,n);
        }
        return out.toByteArray();
    }
    static GltfModel read(InputStream in) throws Exception {
        ByteBuffer bb=ByteBuffer.wrap(consume(in)).order(ByteOrder.LITTLE_ENDIAN);
        if(bb.remaining()<20||bb.getInt()!=0x46546c67||bb.getInt()!=2||bb.getInt()!=bb.limit())throw new IOException("Expected GLB 2.0");
        String json=null; ByteBuffer binary=null;
        while(bb.hasRemaining()){
            if(bb.remaining()<8)throw new IOException("Truncated chunk");
            int n=bb.getInt(), type=bb.getInt();
            if(n<0||n>bb.remaining()||(n&3)!=0)throw new IOException("Bad GLB chunk length");
            if(type==0x4e4f534a && json==null){
                if(n>1024*1024*5)throw new IOException("JSON too large");
                byte[] b=new byte[n];bb.get(b);json=new String(b,StandardCharsets.UTF_8).trim();
            }else if(type==0x004e4942 && binary==null){
                binary=bb.slice().order(ByteOrder.LITTLE_ENDIAN);binary.limit(n);bb.position(bb.position()+n);
            }else bb.position(bb.position()+n);
        }
        if(json==null||binary==null)throw new IOException("No embedded binary glTF data");
        return new GltfModel(new JSONObject(json),binary);
    }
    private GltfModel(JSONObject j,ByteBuffer b) throws Exception{
        doc=j;bin=b;
        JSONArray buf=arr(j,"buffers");
        if(buf.length()!=1||buf.getJSONObject(0).has("uri")||buf.getJSONObject(0).getInt("byteLength")>b.limit())
            throw new IOException("Only embedded GLBs are supported");
        JSONArray ex=arr(j,"extensionsRequired");
        for(int i=0;i<ex.length();i++){
            String e=ex.getString(i);
            if(!e.equals("KHR_materials_unlit"))throw new IOException("Unsupported required extension: "+e);
        }
        JSONArray ia=arr(j,"images"); images=new byte[ia.length()][];
        for(int i=0;i<images.length;i++){
            JSONObject a=ia.getJSONObject(i);
            String mime=a.getString("mimeType");
            if(!mime.equals("image/png")&&!mime.equals("image/jpeg"))throw new IOException("Only embedded PNG/JPEG textures are supported");
            JSONObject vv=view(a.getInt("bufferView"));
            int start=vv.optInt("byteOffset",0),len=vv.getInt("byteLength");
            if(len>16*1024*1024)throw new IOException("Embedded image too large");
            images[i]=new byte[len];ByteBuffer cp=bin.duplicate();cp.position(start);cp.get(images[i]);
        }
        JSONArray tx=arr(j,"textures"), samples=arr(j,"samplers");
        textures=new Texture[tx.length()];
        for(int i=0;i<textures.length;i++){
            JSONObject a=tx.getJSONObject(i);Texture out=new Texture();
            out.image=a.getInt("source"); if(out.image<0||out.image>=images.length)throw new IOException("Invalid image index");
            JSONObject p=samples.optJSONObject(a.optInt("sampler",-1));
            if(p==null)p=new JSONObject();
            out.mag=p.optInt("magFilter",9729);out.min=p.optInt("minFilter",9729);out.wrapS=p.optInt("wrapS",10497);out.wrapT=p.optInt("wrapT",10497);
            textures[i]=out;
        }
        JSONArray ma=arr(j,"materials");materials=new Mat[ma.length()+1];
        for(int i=0;i<materials.length;i++){
            JSONObject a=ma.optJSONObject(i);
            if(a==null)a=new JSONObject();
            Mat m=new Mat();JSONObject p=a.optJSONObject("pbrMetallicRoughness");
            if(p==null)p=new JSONObject();
            m.color=fv(p.optJSONArray("baseColorFactor"),1,1,1,1);
            JSONObject image=p.optJSONObject("baseColorTexture");m.tex=image==null?-1:image.getInt("index");
            if(m.tex>=textures.length||m.tex< -1) throw new IOException("Invalid material texture");
            if(image!=null&&image.optInt("texCoord",0)!=0)throw new IOException("Only TEXCOORD_0 base color is supported");
            m.doubleSide=a.optBoolean("doubleSided",false);
            String alpha=a.optString("alphaMode","OPAQUE");m.alpha=alpha.equals("BLEND")?2:alpha.equals("MASK")?1:0;
            m.cutoff=(float)a.optDouble("alphaCutoff",0.5f);
            materials[i]=m;
        }
        JSONArray me=arr(j,"meshes");meshes=new Mesh[me.length()];
        int total=0;
        for(int i=0;i<meshes.length;i++){
            JSONObject a=me.getJSONObject(i);JSONArray p=a.getJSONArray("primitives");
            Mesh m=new Mesh();m.prim=new Pr[p.length()];
            int targets=-1;
            for(int k=0;k<m.prim.length;k++){
                JSONObject q=p.getJSONObject(k);
                if(q.optInt("mode",4)!=4)throw new IOException("Only triangle primitives are supported");
                JSONObject at=q.getJSONObject("attributes");Pr r=new Pr();
                r.pos=access(at.getInt("POSITION"),3);
                int vn=r.pos.length/3;
                if(vn<3||vn>65535||(total+=vn)>350000)throw new IOException("Vertex limit exceeded");
                r.norm=at.has("NORMAL")?length(access(at.getInt("NORMAL"),3),vn*3):null;
                r.uv=at.has("TEXCOORD_0")?length(access(at.getInt("TEXCOORD_0"),2),vn*2):new float[vn*2];
                r.tex=fb(r.uv);
                if(at.has("JOINTS_0")&&at.has("WEIGHTS_0")){
                    float[] jj=length(access(at.getInt("JOINTS_0"),4),vn*4);r.joints=new int[jj.length];
                    for(int x=0;x<jj.length;x++){if(jj[x]<0||jj[x]>(MAX_NODES-1)||jj[x]!=(int)jj[x])throw new IOException("Invalid joint index");r.joints[x]=(int)jj[x];}
                    r.weights=length(access(at.getInt("WEIGHTS_0"),4),vn*4);
                }
                float[] idx=q.has("indices")?access(q.getInt("indices"),1):null;
                r.count=idx==null?vn:idx.length;
                if(r.count%3!=0)throw new IOException("Bad triangle index count");
                r.elements=bytes(r.count*2).asShortBuffer();
                for(int x=0;x<r.count;x++){
                    float f=idx==null?x:idx[x];if(f<0||f>=vn||f!=(int)f)throw new IOException("Invalid triangle index");
                    r.elements.put((short)(int)f);
                }
                r.elements.position(0);
                if(r.norm==null)r.norm=makeNormals(r);
                JSONArray tg=arr(q,"targets");if(tg.length()>64)throw new IOException("Too many morph targets");
                if(targets>=0&&targets!=tg.length())throw new IOException("Inconsistent morph targets");
                targets=tg.length();
                r.morphPos=new float[targets][];r.morphNorm=new float[targets][];
                for(int x=0;x<targets;x++){
                    JSONObject t=tg.getJSONObject(x);
                    if(t.has("POSITION"))r.morphPos[x]=length(access(t.getInt("POSITION"),3),vn*3);
                    if(t.has("NORMAL"))r.morphNorm[x]=length(access(t.getInt("NORMAL"),3),vn*3);
                }
                r.mat=q.optInt("material",ma.length());if(r.mat<0||r.mat>=materials.length)throw new IOException("Bad material index");
                m.prim[k]=r;
            }
            m.weights=fv(a.optJSONArray("weights"),new float[Math.max(targets,0)]);
            JSONObject exs=a.optJSONObject("extras");JSONArray names=exs==null?null:exs.optJSONArray("targetNames");
            m.targetNames=new String[m.weights.length];
            for(int z=0;z<m.targetNames.length;z++)m.targetNames[z]=names==null?"Morph_"+z:names.optString(z,"Morph_"+z);
            meshes[i]=m;
        }
        JSONArray no=arr(j,"nodes");
        if(no.length()<1||no.length()>MAX_NODES)throw new IOException("Bad node count");
        nodes=new Node[no.length()];
        for(int i=0;i<nodes.length;i++){
            JSONObject a=no.getJSONObject(i);Node o=new Node();
            o.name=a.optString("name","Node_"+i);o.mesh=a.optInt("mesh",-1);o.skin=a.optInt("skin",-1);
            o.children=ints(a.optJSONArray("children"));
            if(o.mesh< -1||o.mesh>=meshes.length)throw new IOException("Bad mesh index");
            o.ot=fv(a.optJSONArray("translation"),0,0,0);o.oq=fv(a.optJSONArray("rotation"),0,0,0,1);o.os=fv(a.optJSONArray("scale"),1,1,1);
            normq(o.oq,0);
            o.ow=fv(a.optJSONArray("weights"),o.mesh>=0?meshes[o.mesh].weights:new float[0]);
            o.t=o.ot.clone();o.q=o.oq.clone();o.s=o.os.clone();o.w=o.ow.clone();
            if(a.has("matrix"))o.tm=fv(a.getJSONArray("matrix"),ID);
            nodes[i]=o;
        }
        for(int i=0;i<nodes.length;i++)for(int sub:nodes[i].children){
            checkedNode(sub);if(nodes[sub].parent!=-1||sub==i)throw new IOException("Invalid node hierarchy");nodes[sub].parent=i;
        }
        JSONArray scenes=arr(j,"scenes");
        JSONObject scene=scenes.optJSONObject(j.optInt("scene",0));
        if(scene==null)throw new IOException("No default scene");
        roots=ints(scene.getJSONArray("nodes"));
        int[] visit=new int[nodes.length];ArrayList<Integer> seq=new ArrayList<>();
        for(int r:roots){checkedNode(r);traverse(r,visit,seq,true,0);}
        for(int r=0;r<nodes.length;r++)if(nodes[r].parent==-1&&visit[r]==0)traverse(r,visit,seq,false,0);
        if(seq.size()!=nodes.length)throw new IOException("Node cycle");
        walk=new int[seq.size()];for(int i=0;i<walk.length;i++)walk[i]=seq.get(i);
        JSONArray sk=arr(j,"skins");skins=new Skin[sk.length()];
        for(int i=0;i<skins.length;i++){
            JSONObject a=sk.getJSONObject(i);Skin t=new Skin();t.joints=ints(a.getJSONArray("joints"));
            for(int index:t.joints)checkedNode(index);
            if(a.has("inverseBindMatrices"))t.inv=length(access(a.getInt("inverseBindMatrices"),16),t.joints.length*16);
            else {
                t.inv=new float[t.joints.length*16];for(int n=0;n<t.joints.length;n++)System.arraycopy(ID,0,t.inv,n*16,16);
            }
            skins[i]=t;
        }
        for(Node n:nodes)if(n.skin!=-1&&(n.skin<0||n.skin>=skins.length||n.mesh<0))
            throw new IOException("Bad skin index");
        for(Node n:nodes) if(n.mesh>=0 && n.skin>=0)for(Pr pr:meshes[n.mesh].prim)if(pr.joints!=null)
            for(int joint:pr.joints)if(joint>=skins[n.skin].joints.length)throw new IOException("Skin joint mapping out of range");
        JSONArray an=arr(j,"animations");clips=new Clip[an.length()];
        for(int i=0;i<clips.length;i++){
            JSONObject a=an.getJSONObject(i);JSONArray channels=a.getJSONArray("channels"),sam=a.getJSONArray("samplers");
            Clip c=new Clip();c.name=a.optString("name","Animation "+(i+1));
            c.tracks=new Track[channels.length()];
            for(int k=0;k<c.tracks.length;k++){
                JSONObject ch=channels.getJSONObject(k), t=ch.getJSONObject("target"), sm=sam.getJSONObject(ch.getInt("sampler"));
                Track tr=new Track();tr.node=t.getInt("node");checkedNode(tr.node);
                Node node=nodes[tr.node];String path=t.getString("path");
                switch(path){
                    case "translation":tr.path=0;tr.components=3;break;
                    case "rotation":tr.path=1;tr.components=4;break;
                    case "scale":tr.path=2;tr.components=3;break;
                    case "weights":tr.path=3;tr.components=node.w.length;break;
                    default:throw new IOException("Unsupported animation path: "+path);
                }
                String mode=sm.optString("interpolation","LINEAR");
                tr.mode=mode.equals("STEP")?1:mode.equals("CUBICSPLINE")?2:0;
                tr.times=access(sm.getInt("input"),1);
                if(tr.times.length==0||tr.times[0]<0||tr.components<1)throw new IOException("Bad animation channel");
                for(int x=1;x<tr.times.length;x++)if(tr.times[x]<=tr.times[x-1])throw new IOException("Animation times are not increasing");
                c.duration=Math.max(c.duration,tr.times[tr.times.length-1]);
                tr.values=length(access(sm.getInt("output"),tr.path==3?1:tr.components),
                        tr.times.length*tr.components*(tr.mode==2?3:1));
                c.tracks[k]=tr;
            }
            clips[i]=c;
        }
        worlds();
        float[] lo={Float.POSITIVE_INFINITY,Float.POSITIVE_INFINITY,Float.POSITIVE_INFINITY},hi={-lo[0],-lo[1],-lo[2]};
        for(Node n:nodes)if(n.render&&n.mesh>=0)for(Pr p:meshes[n.mesh].prim){
            for(int k=0;k<p.pos.length;k+=3)for(int axis=0;axis<3;axis++){
                float x=transform(n.world,0,axis,p.pos[k],p.pos[k+1],p.pos[k+2],true);
                lo[axis]=Math.min(x,lo[axis]);hi[axis]=Math.max(x,hi[axis]);
            }
        }
        if(!Float.isFinite(lo[0]))throw new IOException("No renderable meshes");
        for(int i=0;i<3;i++)center[i]=(lo[i]+hi[i])*.5f;
        width=hi[0]-lo[0];height=hi[1]-lo[1];depth=hi[2]-lo[2];
    }
    private void checkedNode(int i) throws IOException {if(i<0||i>=nodes.length)throw new IOException("Bad node index");}
    private void traverse(int r,int[] visit,List<Integer> out,boolean visible,int depth) throws IOException {
        if(depth>128||visit[r]==1)throw new IOException("Invalid node hierarchy");
        if(visit[r]==2)return;
        visit[r]=1;nodes[r].render=visible;out.add(r);
        for(int v:nodes[r].children)traverse(v,visit,out,visible,depth+1);
        visit[r]=2;
    }
    private JSONObject view(int i) throws Exception {
        JSONObject v=doc.getJSONArray("bufferViews").getJSONObject(i);
        int start=v.optInt("byteOffset",0),n=v.getInt("byteLength");
        if(v.getInt("buffer")!=0||start<0||n<0||(long)start+n>bin.limit())throw new IOException("Invalid buffer view");
        return v;
    }
    private static float[] length(float[] v,int len) throws IOException{
        if(v.length!=len)throw new IOException("Accessor length mismatch");return v;
    }
    private float[] access(int i,int expected) throws Exception {
        JSONObject a=doc.getJSONArray("accessors").getJSONObject(i);
        int n=a.getInt("count"),type=a.getInt("componentType");
        String sn=a.getString("type");
        int c=sn.equals("SCALAR")?1:sn.equals("VEC2")?2:sn.equals("VEC3")?3:sn.equals("VEC4")?4:sn.equals("MAT4")?16:-1;
        if(c!=expected||n<0||(long)n*c>3_000_000)throw new IOException("Unsupported accessor shape");
        float[] out=new float[n*c];int sz=sizeOf(type);boolean normalized=a.optBoolean("normalized",false);
        if(a.has("bufferView")){
            JSONObject v=view(a.getInt("bufferView"));int stride=v.optInt("byteStride",sz*c),ofs=a.optInt("byteOffset",0);
            int start=range(v,ofs,n,stride,sz*c);
            for(int k=0;k<n;k++)for(int x=0;x<c;x++)out[k*c+x]=num(start+k*stride+x*sz,type,normalized);
        }
        JSONObject sparse=a.optJSONObject("sparse");
        if(sparse!=null){
            int count=sparse.getInt("count");if(count<0||count>n)throw new IOException("Bad sparse accessor");
            JSONObject ix=sparse.getJSONObject("indices"),vx=sparse.getJSONObject("values");
            int it=ix.getInt("componentType"),is=sizeOf(it);
            if(it!=5121&&it!=5123&&it!=5125)throw new IOException("Bad sparse index type");
            int is0=range(view(ix.getInt("bufferView")),ix.optInt("byteOffset",0),count,is,is);
            int vs0=range(view(vx.getInt("bufferView")),vx.optInt("byteOffset",0),count,c*sz,c*sz);
            for(int k=0;k<count;k++){
                int dst=(int)num(is0+k*is,it,false);
                if(dst<0||dst>=n)throw new IOException("Bad sparse index");
                for(int x=0;x<c;x++)out[dst*c+x]=num(vs0+(k*c+x)*sz,type,normalized);
            }
        }
        return out;
    }
    private static int range(JSONObject view,int off,int count,int stride,int piece) throws Exception {
        if(off<0||stride<piece||((long)off+(count==0?0:(long)(count-1)*stride+piece))>view.getInt("byteLength"))
            throw new IOException("Out-of-bounds accessor");
        return view.optInt("byteOffset",0)+off;
    }
    private static int sizeOf(int t) throws IOException {
        switch(t){case 5120:case 5121:return 1;case 5122:case 5123:return 2;case 5125:case 5126:return 4;default:throw new IOException("Unknown component type");}
    }
    private float num(int off,int t,boolean normalized) throws IOException{
        switch(t){
            case 5120:{int v=bin.get(off);return normalized?Math.max(-1,v/127f):v;}
            case 5121:{int v=bin.get(off)&255;return normalized?v/255f:v;}
            case 5122:{int v=bin.getShort(off);return normalized?Math.max(-1,v/32767f):v;}
            case 5123:{int v=bin.getShort(off)&65535;return normalized?v/65535f:v;}
            case 5125:return (float)Integer.toUnsignedLong(bin.getInt(off));
            case 5126:{float f=bin.getFloat(off);if(!Float.isFinite(f))throw new IOException("Nonfinite accessor value");return f;}
            default:throw new IOException("Unknown component type");
        }
    }
    private static float[] makeNormals(Pr x){
        float[] n=new float[x.pos.length];
        for(int i=0;i<x.count;i+=3){
            int a=(x.elements.get(i)&65535)*3,b=(x.elements.get(i+1)&65535)*3,c=(x.elements.get(i+2)&65535)*3;
            float ux=x.pos[b]-x.pos[a],uy=x.pos[b+1]-x.pos[a+1],uz=x.pos[b+2]-x.pos[a+2];
            float vx=x.pos[c]-x.pos[a],vy=x.pos[c+1]-x.pos[a+1],vz=x.pos[c+2]-x.pos[a+2];
            float xx=uy*vz-uz*vy, yy=uz*vx-ux*vz, zz=ux*vy-uy*vx;
            n[a]+=xx;n[a+1]+=yy;n[a+2]+=zz;n[b]+=xx;n[b+1]+=yy;n[b+2]+=zz;n[c]+=xx;n[c+1]+=yy;n[c+2]+=zz;
        }
        for(int i=0;i<n.length;i+=3){float d=(float)Math.sqrt(n[i]*n[i]+n[i+1]*n[i+1]+n[i+2]*n[i+2]);if(d>1e-6){n[i]/=d;n[i+1]/=d;n[i+2]/=d;}else n[i+2]=1;}
        return n;
    }
    static float transform(float[] m,int off,int axis,float x,float y,float z,boolean point){
        return m[off+axis]*x+m[off+4+axis]*y+m[off+8+axis]*z+(point?m[off+12+axis]:0);
    }
    void restAndSample(int index,float time,boolean loop){
        for(Node n:nodes)n.reset();
        if(index<0||index>=clips.length)return;
        Clip c=clips[index];
        float at=c.duration<=0?0:(loop?((time%c.duration)+c.duration)%c.duration:Math.max(0,Math.min(time,c.duration)));
        for(Track t:c.tracks){
            Node n=nodes[t.node];
            float[] dst=t.path==0?n.t:t.path==1?n.q:t.path==2?n.s:n.w;
            sample(t,at,dst);
        }
    }
    private static void sample(Track tr,float at,float[] dst){
        float[] ts=tr.times,v=tr.values;int m=tr.components, end=ts.length-1;
        int found=Arrays.binarySearch(ts,at);
        if(found>=0||at<=ts[0]||at>=ts[end]){
            int h=found>=0?found:at<=ts[0]?0:end;
            System.arraycopy(v,(tr.mode==2?h*3+1:h)*m,dst,0,m);
            if(tr.path==1)normq(dst,0);
            return;
        }
        int right=-found-1,i=right-1;
        float dt=ts[right]-ts[i], t=(at-ts[i])/dt;
        if(tr.mode==1)System.arraycopy(v,i*m,dst,0,m);
        else if(tr.mode==2){
            float t2=t*t,t3=t2*t;
            for(int j=0;j<m;j++){
                float u=v[(3*i+1)*m+j],w=v[(3*right+1)*m+j],a=v[(3*i+2)*m+j]*dt,b=v[3*right*m+j]*dt;
                dst[j]=(2*t3-3*t2+1)*u+(t3-2*t2+t)*a+(-2*t3+3*t2)*w+(t3-t2)*b;
            }
        }else if(tr.path==1){
            int a=i*m,b=right*m;
            float dot=0;for(int j=0;j<4;j++)dot+=v[a+j]*v[b+j];
            float sign=dot<0?-1:1;dot=Math.min(1,Math.abs(dot));
            float x=1-t,y=t*sign;
            if(dot<.9995f){double th=Math.acos(dot),sn=Math.sin(th);x=(float)(Math.sin((1-t)*th)/sn);y=(float)(Math.sin(t*th)/sn)*sign;}
            for(int j=0;j<4;j++)dst[j]=x*v[a+j]+y*v[b+j];
        }else for(int j=0;j<m;j++)dst[j]=v[i*m+j]+t*(v[right*m+j]-v[i*m+j]);
        if(tr.path==1)normq(dst,0);
    }
    static void normq(float[] q,int i){float s=0;for(int k=0;k<4;k++)s+=q[i+k]*q[i+k];
        if(s<1e-12){q[i]=q[i+1]=q[i+2]=0;q[i+3]=1;}else{float d=1/(float)Math.sqrt(s);for(int k=0;k<4;k++)q[i+k]*=d;}}
    static void multiplyRot(float[] q,float x,float y,float z,float w){
        float a=q[0],b=q[1],c=q[2],d=q[3];
        q[0]=d*x+a*w+b*z-c*y;q[1]=d*y-a*z+b*w+c*x;q[2]=d*z+a*y-b*x+c*w;q[3]=d*w-a*x-b*y-c*z;
        normq(q,0);
    }
    void worlds(){
        for(int i:walk){
            Node n=nodes[i];
            if(n.tm!=null)System.arraycopy(n.tm,0,n.local,0,16);
            else trs(n.local,n.t,n.q,n.s);
            if(n.parent<0)System.arraycopy(n.local,0,n.world,0,16);
            else Matrix.multiplyMM(n.world,0,nodes[n.parent].world,0,n.local,0);
        }
    }
    private static void trs(float[] m,float[] t,float[] q,float[] s){
        float x=q[0], y=q[1], z=q[2], w=q[3], xx=x*x,yy=y*y,zz=z*z;
        m[0]=(1-2*(yy+zz))*s[0];m[1]=2*(x*y+z*w)*s[0];m[2]=2*(x*z-y*w)*s[0];m[3]=0;
        m[4]=2*(x*y-z*w)*s[1];m[5]=(1-2*(xx+zz))*s[1];m[6]=2*(y*z+x*w)*s[1];m[7]=0;
        m[8]=2*(x*z+y*w)*s[2];m[9]=2*(y*z-x*w)*s[2];m[10]=(1-2*(xx+yy))*s[2];m[11]=0;
        m[12]=t[0];m[13]=t[1];m[14]=t[2];m[15]=1;
    }
}
