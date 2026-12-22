package org.rogarolik.game;

import com.badlogic.gdx.*;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.*;
import static com.badlogic.gdx.Input.Keys.*;

/** One simulation tick and one mesh upload per displayed frame, even in stereo. */
public class Ride extends ApplicationAdapter {
    public final float[] frameData=new float[66];
    private final Matrix4 projection=new Matrix4(),vp=new Matrix4(),view=new Matrix4(),hudProjection=new Matrix4();
    private final Vector3 origin=new Vector3(),head=new Vector3(),camera=new Vector3();
    private final Vector3[] hands={new Vector3(),new Vector3()},rays={new Vector3(),new Vector3()};
    private final Quaternion heading=new Quaternion(),rotation=new Quaternion();
    private final Sound[] sounds=new Sound[8];
    private Preferences prefs;
    private Geometry scene;
    private Hud hud;
    Run run;
    boolean title=true,paused,touch,xr,web,muted;
    int best,selected;
    float clock,aim;
    private float previousAxis,duckAmount,lock,aspect,halfX,headHeight,baseHeight;
    private boolean resetHead,seenTouch;
    private int lastMask;
    private final boolean[] touchKeys=new boolean[8];
    private final Vector3 tmp=new Vector3();

    @Override public void create(){
        scene=new Geometry();
        hud=new Hud();
        web=Gdx.app.getType()==Application.ApplicationType.WebGL;
        touch=Gdx.input.isPeripheralAvailable(Input.Peripheral.MultitouchScreen) ||
                Gdx.app.getType()==Application.ApplicationType.Android;
        prefs=Gdx.app.getPreferences("rogarolik");
        best=prefs.getInteger("best",0);
        muted=prefs.getBoolean("muted",false);
        String[] files={"hook","boost","bang","hit","coin","upgrade","jump","end"};
        for(int i=0;i<files.length;i++) {
            try { sounds[i]=Gdx.audio.newSound(Gdx.files.internal(files[i]+".wav")); }
            catch(RuntimeException ignored) { Gdx.app.log("Ride","No audio for "+files[i]); }
        }
        Gdx.input.setCatchKey(BACK,true);
        lobby();
    }
    public void menu(boolean shown) { }
    protected void exitVR() { }
    private void lobby() {
        title=true; paused=false;
        run=new Run(41);
        run.left=run.objects.get(1);run.right=run.objects.get(0);
        run.objects.get(1).z=8.1f;run.objects.get(0).z=7.2f;
        run.objects.get(2).z=10;
        run.charge=.8f;
        duckAmount=aim=0;
        menu(true);
    }
    public void start(){
        run=new Run((int)System.currentTimeMillis());
        title=paused=false;duckAmount=aim=0;
        selected=0;lock=.22f;menu(false);
        sound(5);
    }
    private void sound(int i){
        if(!muted && sounds[i]!=null) sounds[i].play(i==2?.35f:.58f);
    }
    private void mute(){
        muted=!muted;
        prefs.putBoolean("muted",muted);prefs.flush();
        if(!muted) sound(4);
    }
    private boolean down(int key){return Gdx.input.isKeyPressed(key);}
    private boolean hit(int key){return Gdx.input.isKeyJustPressed(key);}
    private boolean in(int mask,int bits){return (mask&bits)!=0;}
    private void update(float dt){
        clock+=dt;lock-=dt;
        int mask=xr?(int)frameData[2]:0, press=mask & ~lastMask;
        lastMask=mask;
        boolean inactive=xr && in((int)frameData[3],4);
        if(inactive && !title && run.state==Run.PLAY)paused=true;
        float axis=xr?frameData[1]:0;
        boolean leftMove=hit(LEFT)||hit(A)||(axis<-.55f && previousAxis>=-.55f);
        boolean rightMove=hit(RIGHT)||hit(D)||(axis>.55f && previousAxis<=.55f);
        previousAxis=axis;
        boolean tap=!xr && Gdx.input.justTouched();
        float mx=Gdx.input.getX()/(float)Math.max(1,Gdx.graphics.getWidth());
        float my=Gdx.input.getY()/(float)Math.max(1,Gdx.graphics.getHeight());
        if(!xr && touch && tap)seenTouch=true;
        boolean confirm=hit(ENTER)||hit(SPACE)||in(press,1|128|512);
        boolean back=hit(ESCAPE)||hit(BACK)||in(press,2);
        if(hit(M)||in(press,8))mute();
        if(xr && in(press,256))resetHead=true;
        if(title){
            run.distance+=dt*12f;
            if(back && xr)exitVR();
            if((!web || xr) && (confirm || tap))start();
            return;
        }
        if(run.state==Run.PICK){
            if(leftMove)selected=(selected+2)%3;
            if(rightMove)selected=(selected+1)%3;
            if(lock<=0){
                int option=tap?hud.pick(mx,my):-1;
                if(confirm)option=selected;
                if(hit(NUM_1))option=0;
                if(hit(NUM_2))option=1;
                if(hit(NUM_3))option=2;
                if(option>=0){
                    run.choose(option);sound(5);lock=.2f;
                }
            }
            return;
        }
        if(run.state!=Run.PLAY) {
            if(lock<=0) {
                if(back || tap && my>.72f) lobby();
                else if(confirm || tap || hit(R))start();
            }
            return;
        }
        if(inactive)return;
        if(paused){
            if(back || hit(HOME) || tap && my>.72f) {lobby();return;}
            if(confirm || tap || hit(P)){paused=false;lock=.2f;}
            return;
        }
        if(back || hit(P) || tap && hud.pauseHit(mx,my)){
            paused=true;return;
        }
        for(int i=0;i<touchKeys.length;i++)touchKeys[i]=false;
        if(!xr && touch && seenTouch){
            for(int i=0;i<Math.min(10,Gdx.input.getMaxPointers());i++){
                if(Gdx.input.isTouched(i)){
                    int key=hud.control(Gdx.input.getX(i)/(float)Gdx.graphics.getWidth(),
                                        Gdx.input.getY(i)/(float)Gdx.graphics.getHeight());
                    if(key>=0)touchKeys[key]=true;
                }
            }
        }
        float steer=(down(D)||down(RIGHT)||touchKeys[1]?1:0)-(down(A)||down(LEFT)||touchKeys[0]?1:0);
        boolean gripL=down(Q)||touchKeys[2]||touchKeys[7]||in(mask,32);
        boolean gripR=down(E)||touchKeys[3]||touchKeys[7]||in(mask,16);
        boolean jump=down(SPACE)||down(W)||down(UP)||touchKeys[4]||in(mask,1);
        boolean duck=down(S)||down(DOWN)||down(SHIFT_LEFT)||touchKeys[5]||in(mask,4);
        boolean fire=down(F)||touchKeys[6]||in(mask,128|512)||
                (!xr && !touch && Gdx.input.isButtonPressed(Input.Buttons.LEFT));
        if(xr) {
            float lean=MathUtils.clamp(head.x*3,-1,1);
            steer+=Math.abs(frameData[19])>.14f?frameData[19]:Math.abs(lean)>.14f?lean:0;
            duck|=head.y<-.26f;
            run.leftAim=tracked(0)?slope(0):Float.NaN;
            run.rightAim=tracked(1)?slope(1):Float.NaN;
            aim=in(mask,512)&&!in(mask,128)?slope(0):slope(1);
        } else {
            run.leftAim=run.rightAim=Float.NaN;
            aim=!touch&&Gdx.input.isButtonPressed(Input.Buttons.LEFT)?(mx*2-1)*halfX:0;
        }
        Run.Obj l=run.left,r=run.right;
        float oldHp=run.hp,oldPickups=run.pickups,flash=run.flash,boost=run.boost,y=run.y;
        if(lock>0){jump=fire=gripL=gripR=false;}
        run.step(dt,steer,gripL,gripR,fire,jump,duck,aim);
        duckAmount+=(run.ducking?1-duckAmount:-duckAmount)*Math.min(1,dt*15);
        if(run.left!=null&&run.left!=l || run.right!=null&&run.right!=r)sound(0);
        if(run.boost>boost)sound(1);
        if(run.flash>flash)sound(2);
        if(run.hp<oldHp)sound(3);
        if(run.pickups>oldPickups)sound(4);
        if(y==0&&run.y>0)sound(6);
        if(run.state!=Run.PLAY){
            if(run.score>best){best=run.score;prefs.putInteger("best",best);prefs.flush();}
            lock=.38f;selected=0;
            sound(run.state==Run.DEAD?7:5);
        }
    }
    boolean pressed(int k){return touchKeys[k];}
    private boolean tracked(int i){return in((int)frameData[3],1<<i);}
    private float slope(int i){
        Vector3 d=rays[i];
        return d.z>-.12f?0:MathUtils.clamp(d.x/-d.z,-1.8f,1.8f);
    }
    private void prepare(){
        baseHeight=1.69f+run.y-(xr&&head.y<-.26f?Math.max(0,1.01f+head.y):.98f)*duckAmount;
        headHeight=baseHeight+(xr?head.y:0);
        scene.begin();
        Scenery.draw(scene,run,clock);
        for(int i=0;i<2;i++) {
            int side=i==0?-1:1;
            Vector3 hand=hands[i],ray=rays[i];
            if(!xr || !tracked(i)) {
                float spread=xr?.31f:Math.min(.4f,halfX*.34f);
                hand.set(side*spread,-.247f,-.43f);
                ray.set(aim*.45f-side*.16f,.10f,-1).nor();
            }
            float targetX=hand.x+run.x, targetY=hand.y+baseHeight;
            if(xr&&!tracked(i))targetY+=head.y;
            rig(i,targetX,targetY,-hand.z,ray.x,ray.y,-ray.z);
        }
        scene.upload();
    }
    private void rig(int i,float x,float y,float z,float dx,float dy,float dz){
        Run.Obj o=i==0?run.left:run.right;
        int accent=i==0?0x2ff5ec:0xffb73c;
        float kick=run.flash*.046f;
        x-=kick*dx; y+=kick*.24f;z-=kick*dz;
        float X=x+dx*.23f,Y=y+dy*.23f,Z=z+dz*.23f;
        scene.beam(x-dx*.18f,y-dy*.18f-.12f,z-dz*.18f,x,y,z,.117f,0x212037);
        scene.beam(x-dx*.09f,y-dy*.09f-.06f,z-dz*.09f,x-dx*.064f,y-dy*.064f-.044f,z-dz*.064f,.13f,accent);
        scene.beam(x,y,z,X,Y,Z,.106f,0x292338);
        scene.beam(x,y+.018f,z,x+dx*.135f,y+dy*.135f+.018f,z+dz*.135f,.105f,0x494358);
        scene.beam(x,y+.075f,z,x+dx*.11f,y+dy*.11f+.075f,z+dz*.11f,.012f,accent);
        scene.beam(X-dx*.048f,Y-dy*.048f,Z-dz*.048f,X,Y,Z,.118f,accent);
        scene.beam(X,Y,Z,X+dx*.034f,Y+dy*.034f,Z+dz*.034f,.082f,0x161628);
        if(o!=null){
            float end=o.z-.13f,h=Scenery.towHeight(o);
            scene.beam(X,Y,Z,o.x,h,end,.028f,0x131124);
            scene.beam(X,Y+.011f,Z,o.x,h+.011f,end,.020f,accent);
            for(int j=0;j<7;j++){
                float t=(j+(1-clock*2%1))/7;
                float a=X+t*(o.x-X),b=Y+t*(h-Y),c=Z+t*(end-Z);
                scene.beam(a,b,c,a+(o.x-X)*.018f,b+(h-Y)*.018f,c+(end-Z)*.018f,.034f,0xfff3c0);
            }
        }
        if(run.flash>.4f){
            Run.Obj target=run.target;
            scene.beam(X,Y,Z,target!=null?target.x:run.x+aim*58,target!=null?1.28f:1.2f,target!=null?target.z:58,.014f,0xffe183);
            scene.box(X+dx*.07f,Y+dy*.07f,Z+dz*.07f,.095f,.10f,.09f,0xffde64);
        }
    }
    @Override public void render(){
        xr=false;
        int w=Gdx.graphics.getWidth(),h=Gdx.graphics.getHeight();
        if(w<=0 || h<=0)return;
        aspect=w/(float)h;
        float fov=aspect<1?85:MathUtils.clamp(86-aspect*13,54,73);
        halfX=aspect*MathUtils.tanDeg(fov*.5f);
        hud.layout(aspect,false);
        update(Math.min(.085f,Gdx.graphics.getDeltaTime()));
        prepare();
        Gdx.gl.glViewport(0,0,w,h);
        Gdx.gl.glClearColor(1,.6f,.34f,1);
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT|GL20.GL_DEPTH_BUFFER_BIT);
        projection.setToProjection(.045f,720f,fov,aspect);
        if(title&&web&&aspect>1.14f)projection.val[Matrix4.M02]=-.31f;
        projection.val[Matrix4.M12]=title?-.04f:-.10f;
        camera.set(run.x,headHeight,0);
        vp.set(projection).translate(-camera.x,-camera.y,0);
        scene.draw(vp,camera);
        hudProjection.setToOrtho2D(0,0,hud.w,hud.h);
        hud.draw(this,hudProjection,halfX);
    }

    /** Eye-local space is recentered in yaw only. Head tracking never rolls the roadway. */
    public void recenter(){resetHead=true;lastMask=0;}
    public void endVR(){xr=false;if(!title&&run.state==Run.PLAY)paused=true;menu(title);}
    private Quaternion pose(int offset){
        float[] a=frameData;
        return rotation.set(a[offset+3],a[offset+4],a[offset+5],a[offset+6]);
    }
    private Vector3 local(Vector3 out,int i){
        return heading.transform(out.set(frameData[i],frameData[i+1],frameData[i+2]).sub(origin));
    }
    public void beginFrame(){
        xr=true;
        float[] f=frameData;
        if(resetHead){
            origin.set((f[20]+f[43])*.5f,(f[21]+f[44])*.5f,(f[22]+f[45])*.5f);
            heading.setFromAxis(Vector3.Y,-pose(20).getYaw());
            resetHead=false;
        }
        local(head,20).add(local(tmp,43)).scl(.5f);
        for(int i=0;i<2;i++){
            int index=4+7*i;
            local(hands[i],index);
            pose(index).mulLeft(heading).transform(rays[i].set(0,0,-1));
        }
        hud.layout(1.65f,true);
        update(MathUtils.clamp(f[18],0,.075f));
        prepare();
    }
    public void eye(int eye){
        int index=20+23*eye;
        local(camera,index).add(run.x,baseHeight,0);
        view.set(camera,pose(index).mulLeft(heading)).inv();
        System.arraycopy(frameData,index+7,projection.val,0,16);
        vp.set(projection).mul(view);
        scene.draw(vp,camera);
        float scale=.00255f;
        hudProjection.set(vp).translate(run.x-hud.w*.5f*scale,headHeight-hud.h*.5f*scale,-1.95f)
                     .scale(scale,scale,scale);
        hud.draw(this,hudProjection,1);
    }
    @Override public void pause(){if(!title && run.state==Run.PLAY)paused=true;}
    @Override public void dispose(){
        for(Sound s:sounds)if(s!=null)s.dispose();
        if(hud!=null)hud.dispose();
        if(scene!=null)scene.dispose();
    }
}
