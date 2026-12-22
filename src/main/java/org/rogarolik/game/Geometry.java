package org.rogarolik.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;

/** One streaming triangle buffer, shared by both XR views. Game z grows down the highway. */
public final class Geometry implements Disposable {
    private static final String VS =
        "attribute vec3 a_position; attribute vec3 a_color;\n" +
        "uniform mat4 u_vp,u_inv; uniform vec3 u_eye;\n" +
        "varying vec3 tint; varying vec3 dir; varying float sky;\n" +
        "void main(){\n" +
        " sky = a_position.z < -9000. ? 1. : 0.;\n" +
        " if(sky > .5){ gl_Position=vec4(a_position.xy, .999999,1.);\n"+
        " vec4 p=u_inv*vec4(a_position.xy,0.,1.); dir=p.xyz-u_eye*p.w; tint=vec3(0.); }\n" +
        " else {gl_Position=u_vp*vec4(a_position,1.); dir=vec3(0.);\n"+
        " float fog=clamp((-a_position.z-65.)*.0011,0.,.158);\n"+
        " tint=mix(a_color,vec3(1.,.58,.35),fog); } }";
    private static final String FS =
        "#ifdef GL_ES\nprecision mediump float;\n#endif\n" +
        "varying vec3 tint; varying vec3 dir; varying float sky;\n" +
        "void main(){ if(sky>.5){float h=normalize(dir).y;\n" +
        " vec3 c=mix(vec3(1.,.60,.337),vec3(.784,.329,.467),smoothstep(-.02,.25,h));\n" +
        " c=mix(c,vec3(.263,.153,.376),smoothstep(.20,.54,h));\n" +
        " c=mix(c,vec3(.129,.086,.22),smoothstep(.54,1.,h));\n" +
        " gl_FragColor=vec4(c,1.); } else gl_FragColor=vec4(tint,1.); }";
    private final ShaderProgram shader=new ShaderProgram(VS,FS);
    private Mesh mesh;
    private float[] data=new float[95000*6];
    private int n;
    private final Matrix4 inv = new Matrix4();
    private final Vector3 d=new Vector3(), a=new Vector3(), b=new Vector3();

    public Geometry(){
        if(!shader.isCompiled()) throw new IllegalStateException(shader.getLog());
        newBuffer();
    }
    private void newBuffer(){
        if(mesh!=null) mesh.dispose();
        mesh=new Mesh(false,data.length/6,0,VertexAttribute.Position(),
                new VertexAttribute(VertexAttributes.Usage.ColorUnpacked,3,"a_color"));
    }
    public void begin(){
        n=0;
        tri(-1,-1,10000, 3,-1,10000, -1,3,10000,0);
    }
    public void upload(){mesh.setVertices(data,0,n);}
    public void draw(Matrix4 vp,Vector3 eye){
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glDepthFunc(GL20.GL_LEQUAL);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glDisable(GL20.GL_BLEND);
        shader.bind();
        shader.setUniformMatrix("u_vp",vp);
        shader.setUniformMatrix("u_inv",inv.set(vp).inv());
        shader.setUniformf("u_eye",eye);
        mesh.render(shader,GL20.GL_TRIANGLES,0,n/6);
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
    }
    private void v(float x,float y,float z,int c){
        if(n>=data.length){
            float[] grown=new float[data.length*2];
            System.arraycopy(data,0,grown,0,n);
            data=grown;
            newBuffer();
        }
        data[n++]=x; data[n++]=y; data[n++]=-z;
        data[n++]=((c>>16)&255)/255f; data[n++]=((c>>8)&255)/255f; data[n++]=(c&255)/255f;
    }
    public void tri(float x,float y,float z,float u,float w,float j,float l,float m,float k,int c){
        v(x,y,z,c);v(u,w,j,c);v(l,m,k,c);
    }
    public void quad(float x,float y,float z,float u,float w,float j,float l,float m,float k,float r,float s,float t,int c){
        tri(x,y,z,u,w,j,l,m,k,c);tri(x,y,z,l,m,k,r,s,t,c);
    }
    private int shade(int c,float f){
        return Math.min(255,(int)(((c>>16)&255)*f))<<16 |
               Math.min(255,(int)(((c>>8)&255)*f))<<8 | Math.min(255,(int)((c&255)*f));
    }
    public void box(float x,float y,float z,float w,float h,float depth,int c){
        float l=x-w*.5f,r=x+w*.5f,t=y+h*.5f,b=y-h*.5f,f=z-depth*.5f,k=z+depth*.5f;
        quad(l,t,f,r,t,f,r,b,f,l,b,f,c);
        quad(l,t,k,r,t,k,r,b,k,l,b,k,shade(c,.82f));
        quad(l,t,f,r,t,f,r,t,k,l,t,k,shade(c,1.1f));
        quad(l,b,f,r,b,f,r,b,k,l,b,k,shade(c,.5f));
        quad(l,t,f,l,b,f,l,b,k,l,t,k,shade(c,.72f));
        quad(r,t,f,r,b,f,r,b,k,r,t,k,shade(c,.87f));
    }
    /** Square cross-section, orthogonal to arbitrary direction. */
    public void beam(float x,float y,float z,float X,float Y,float Z,float w,int c) {
        d.set(X-x,Y-y,Z-z).nor();
        if(Math.abs(d.y)>.94f) a.set(1,0,0); else a.set(0,1,0);
        a.crs(d).nor().scl(w*.5f); b.set(d).crs(a);
        float i=a.x+b.x,j=a.y+b.y,k=a.z+b.z, p=a.x-b.x,q=a.y-b.y,r=a.z-b.z;
        int side=shade(c,.78f);
        quad(x+i,y+j,z+k,x+p,y+q,z+r,X+p,Y+q,Z+r,X+i,Y+j,Z+k,c);
        quad(x-i,y-j,z-k,x-p,y-q,z-r,X-p,Y-q,Z-r,X-i,Y-j,Z-k,c);
        quad(x+i,y+j,z+k,x-p,y-q,z-r,X-p,Y-q,Z-r,X+i,Y+j,Z+k,side);
        quad(x-i,y-j,z-k,x+p,y+q,z+r,X+p,Y+q,Z+r,X-i,Y-j,Z-k,side);
        quad(x+i,y+j,z+k,x+p,y+q,z+r,x-i,y-j,z-k,x-p,y-q,z-r,side);
        quad(X+i,Y+j,Z+k,X+p,Y+q,Z+r,X-i,Y-j,Z-k,X-p,Y-q,Z-r,c);
    }
    public void dispose(){mesh.dispose();shader.dispose();}
}
