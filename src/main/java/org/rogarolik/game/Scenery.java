package org.rogarolik.game;

/**
 * Road in metres. Geometry uses +Z down the road, the rider is at z=0.
 * The horizon and the details on the moving road have separate scales.
 * All detail is deterministic at a given distance, including in stereo.
 */
public final class Scenery {
    private Scenery() {}
    private static final int INK=0x121322, TYRE=0x13101f, STEEL=0x433c55,
        EDGE=0x95839b, ROSE=0xff4550, SUN=0xffac58, GOLD=0xffd055,
        CYAN=0x29eefa, WHITE=0xfff5cb, TEAL=0x147c99;
    private static final int[] HOODS={0x1884a4,0xfee1ac,0x246585,0xce843b,0x4275a5};
    private static final int[] SAND={0xc7674e,0xa04644,0xbb5950,0xb46950};
    private static final int[] CLIFF={0x89414a,0x77384a,0x66334a,0x52304b};
    private static final float[] COS=new float[17], SIN=new float[17];
    static {
        for(int i=0;i<=16;i++){
            COS[i]=(float)Math.cos(i*Math.PI/8);
            SIN[i]=(float)Math.sin(i*Math.PI/8);
        }
    }

    public static float towHeight(Run.Obj o) { return o.anchor; }

    public static void draw(Geometry g, Run r, float time) {
        horizon(g);
        flats(g,r);
        road(g,r);
        for(int i=0;i<r.objects.size();i++) {
            Run.Obj o=r.objects.get(i);
            if(o.z < -15 || o.z > 165) continue;
            switch(o.type) {
                case Run.CAR: case Run.TRUCK: case Run.BIKE: case Run.BOSS:
                    vehicle(g,o,r.left==o || r.right==o,time); break;
                case Run.GATE: gate(g,o.z,time); break;
                case Run.BARRIER: barrier(g,o.x,o.z); break;
                case Run.COIN: case Run.MEDKIT: pickup(g,o,time); break;
                case Run.BULLET: shot(g,o); break;
                default: break;
            }
        }
    }

    // Noise indexed by the world strip, never by the eye or frame number.
    private static float noise(int n){
        n=(n<<13)^n;
        return ((n*(n*n*15731+789221)+1376312589) & 0x7fffffff) / 2147483648f;
    }

    private static int tint(int a,int b,float f){
        int r=(int)((a>>16)*(1-f)+(b>>16)*f);
        int g=(int)(((a>>8)&255)*(1-f)+((b>>8)&255)*f);
        int bl=(int)((a&255)*(1-f)+(b&255)*f);
        return (r<<16)|(g<<8)|bl;
    }

    /** Rectangle facing a rider looking along the road. */
    private static void panel(Geometry g,float x,float y,float z,float w,float h,int color) {
        float l=x-w*.5f, r=x+w*.5f, b=y-h*.5f, t=y+h*.5f;
        g.quad(l,b,z,r,b,z,r,t,z,l,t,z,color);
    }

    /** Horizontal rectangle, ordered by near edge. */
    private static void strip(Geometry g,float x,float y,float z,float w,float d,int color) {
        float l=x-w*.5f, r=x+w*.5f;
        g.quad(l,y,z,r,y,z,r,y,z+d,l,y,z+d,color);
    }

    private static void stripe(Geometry g,float x,float y,float z,float w,float h,float shift,int color){
        float l=x-w*.5f,r=x+w*.5f;
        g.quad(l,y,z,r,y,z,r+shift,y+h,z,l+shift,y+h,z,color);
    }

    private static void horizon(Geometry g) {
        // Disc sliced into sunlit bands. Narrow gaps open toward the horizon.
        float x=101, y=88, z=460, radius=72;
        for(int i=0;i<28;i++){
            float a=-1+i/14f,b=a+1/14f;
            if(i<17 && (i&1)==0) a+=(17-i)*.0035f;
            float u=radius*(float)Math.sqrt(Math.max(0,1-a*a));
            float v=radius*(float)Math.sqrt(Math.max(0,1-b*b));
            int color=tint(0xff7644,0xfff8ac,Math.min(1,(i+4)/24f));
            float ya=y+radius*a,yb=y+radius*b;
            g.quad(x-u,ya,z,x+u,ya,z,x+v,yb,z,x-v,yb,z,color);
        }
        for(int i=0;i<29;i++){
            float cx=800*noise(i+40)-400, cy=35+186*noise(i+59), w=22+104*noise(17*i);
            float h=1+10*noise(i+42);
            int col=cy<87?0xff9067:cy<134?0xd05d76:0x9b4a79;
            g.quad(cx-w,cy,420,cx+w*.94f,cy,420,cx+w*.37f,cy+h,420,cx,cy+h,420,col);
            g.tri(cx-w,cy,420,cx+w,cy,420,cx+w*.05f,cy-h*.28f,420,cy<130?0xffb26d:0xed7271);
        }
        // A complete skyline is visible even when turning backwards in VR.
        for(int layer=0;layer<3;layer++){
            int count=88;
            float dist=350-layer*78;
            int dark=layer==0?0xdf7159:layer==1?0xb04c58:0x773e55;
            int light=layer==0?0xf68d5d:layer==1?0xd36455:0x9b4754;
            float lastX=0,lastZ=dist,lastH=5;
            for(int i=1;i<=count;i++){
                float angle=(float)(2*Math.PI*i/count);
                float nextX=(float)Math.sin(angle)*dist,nextZ=(float)Math.cos(angle)*dist;
                float ramp=Math.min(1,Math.abs(nextX)/dist*1.85f+.1f);
                float h=i==count?5:dist*(.018f+ramp*(.046f+.22f*noise(147*layer+3*i))*(1-layer*.23f));
                float mx=lastX*.68f+nextX*.32f,mz=lastZ*.68f+nextZ*.32f;
                float mh=Math.max(h,lastH)*.94f;
                g.quad(lastX,-5,lastZ,lastX,lastH,lastZ,mx,mh,mz,nextX,-5,nextZ,dark);
                g.tri(mx,mh,mz,nextX,h,nextZ,nextX,-5,nextZ,lastX<0?light:dark);
                if(i%4==0) {
                    float rimX=lastX*.58f+nextX*.42f,rimZ=lastZ*.58f+nextZ*.42f;
                    g.tri(lastX,lastH,lastZ,mx,mh,mz,rimX,.42f*mh,rimZ,light);
                }
                lastX=nextX; lastZ=nextZ; lastH=h;
            }
        }
        // Industrial silhouettes behind the highway.
        for(int i=0;i<76;i++) {
            float cx=(noise(208+i)-.5f)*360, h=(3+13*noise(i+347))*(.25f+.75f*Math.min(1,Math.abs(cx)/48));
            float cz=171+noise(i+1)*10;
            int c=i%3==0?0x6b3851:0x853f51;
            panel(g,cx,h*.5f-1,cz,4+noise(i)*10,h+2,c);
            if(i%4==0){
                panel(g,cx,h+2,cz,1.45f,8,c);
                panel(g,cx,h+6,cz,1.55f,.65f,0xff8662);
            }
        }
    }

    /** Staggered rock faces on either side, never intersecting drivable lanes. */
    private static void mesa(Geometry g,int side,float x,float z,float w,float h,int n) {
        int dark=CLIFF[n&3], mid=tint(dark,0xff8348,.23f), lit=tint(dark,0xff9b55,.66f);
        x*=side;
        float face=x-side*w*.39f, tip=x-side*w*.48f;
        g.quad(tip,-1,z-w*.42f,x,-1,z-w*.68f,x,h*.99f,z-w*.36f,face,h*.92f,z-w*.25f,dark);
        g.quad(tip,-1,z-w*.42f,face,h*.92f,z-w*.25f,face,h,z+w*.28f,tip,-1,z+w*.63f,mid);
        g.quad(x,-1,z-w*.68f,x+side*w,-1,z-w*.6f,x+side*w*.58f,h*.93f,z-w*.31f,x,h*.99f,z-w*.36f,dark);
        g.quad(face,h*.92f,z-w*.25f,x,h*.99f,z-w*.36f,x+side*w*.65f,h*.94f,z+w*.36f,face,h,z+w*.28f,lit);
        g.tri(tip,-1,z+w*.63f,face,h,z+w*.28f,x+side*w*.62f,-1,z+w*.65f,lit);
        g.tri(tip,-1,z-w*.42f,face,h*.92f,z-w*.25f,x-side*w*.59f,-1,z-w*.24f,mid);
        g.tri(face,h,z+w*.28f,tip,-1,z+w*.63f,x-side*w*.54f,-1,z+w*.58f,lit);
        g.tri(x,-1,z-w*.68f,face,h*.92f,z-w*.25f,x-side*w*.22f,-1,z-w*.67f,mid);
    }

    private static void flats(Geometry g,Run r) {
        strip(g,0,-.34f,-350,790,760,0xa94c48);
        float p=r.distance;
        for(int s=-1;s<=1;s+=2){
            for(int i=-3;i<=6;i++){
                int n=(int)(p/28)+i;
                float z=n*28-p;
                int key=n*41+127*s;
                float h=4+(s>0?13:21)*noise(key+1);
                mesa(g,s,37+42*noise(key),z,26+16*noise(key+2),h,key);
                if(noise(key+7)>.45f) mesa(g,s,26+6*noise(key+13),z,14,2+h*.31f,key+2);
                if(z>100 || z< -31) continue;
                for(int j=0;j<6;j++){
                    float dz=z+noise(key+j*11)*27;
                    float x=10+noise(key+j*3)*9;
                    strip(g,s*x,-.31f+.004f*j,dz,.3f+noise(key+7*j)*2,3+noise(key+j)*5,SAND[(key+j)&3]);
                    mesa(g,s,x+1,dz,1+noise(key+j*5)*3,noise(key+j*7)*1.6f,key+j);
                }
            }
        }
        for(int i=-1;i<3;i++){
            int n=(int)(p/65)+i;
            float z=n*65+16-p;
            tower(g,-17,z);
            if(z<85) wire(g,-17,z);
            if(z<78 && z> -40) {
                if((n&3)==1) gantry(g,z+15);
                else billboard(g,13,z+18);
            }
        }
    }

    private static void tower(Geometry g,float x,float z){
        for(int s=-1;s<=1;s+=2) {
            g.beam(x+s*1.9f,-.4f,z,x+s*.31f,12,z,.22f,0x362337);
            g.beam(x+s*.34f,11.8f,z,x+s*3.5f,14.1f,z,.16f,0x41223a);
            g.beam(x+s*3.5f,14.1f,z,x+s*.28f,13.6f,z,.14f,0x35223a);
            g.beam(x+s*.32f,12,z,x,16,z,.19f,0x35223a);
            for(int j=0;j<4;j++){
                float a=1.85f-.39f*j;
                g.beam(x+s*a,3*j,z,x-s*(a-.39f),3*j+3,z,.09f,0x592c41);
            }
            g.box(x+s*3.35f,13.72f,z,.17f,.72f,.18f,0x2d2131);
        }
        g.box(x,16.1f,z,.21f,.26f,.21f,0xff4732);
    }

    private static void wire(Geometry g,float x,float z){
        for(int s=-1;s<=1;s+=2){
            float u=x+s*3.35f;
            for(int i=0;i<6;i++){
                float a=i/6f,b=(i+1)/6f;
                g.beam(u,13.5f-11*a*(1-a),z+65*a,u,13.5f-11*b*(1-b),z+65*b,.059f,0x3a2334);
            }
        }
    }

    private static void billboard(Geometry g,float x,float z){
        g.box(x,2,z,.4f,5,.4f,0x322236);
        g.box(x,5.2f,z,6.1f,3.2f,.22f,0x221b30);
        panel(g,x,5.2f,z-.15f,5.75f,2.9f,0x6a2b43);
        panel(g,x,5.2f,z-.19f,5.48f,2.68f,0x29182e);
        for(int j=-1;j<2;j++){
            stripe(g,x+j*1.53f,5.2f,z-.24f,.82f,1,.8f,j==0?WHITE:SUN);
            stripe(g,x+j*1.53f+.8f,4.2f,z-.24f,.82f,1,-.8f,j==0?WHITE:SUN);
        }
        g.box(x,6.88f,z-.21f,4.4f,.084f,.13f,0xff9e55);
    }

    private static void gantry(Geometry g,float z){
        for(int s=-1;s<=1;s+=2) {
            g.box(s*9.8f,4,z,.63f,8.7f,.62f,INK);
            g.beam(s*9.8f,4.7f,z,s*7.8f,7.2f,z,.3f,STEEL);
            g.box(s*9.8f,8.4f,z,.23f,.32f,.26f,ROSE);
        }
        g.box(0,7.17f,z,20,.27f,.42f,INK);
        g.box(0,8.16f,z,20,.2f,.42f,STEEL);
        for(int i=-9;i<10;i++)g.beam(i,(i&1)==1?7.17f:8.16f,z,i+1,(i&1)==1?8.16f:7.17f,z,.15f,STEEL);
        for(int i=-2;i<=2;i++){
            float x=i*3.5f;
            g.box(x,7.37f,z-.3f,2.95f,1.98f,.21f,0x12182b);
            panel(g,x,7.37f,z-.43f,2.65f,1.67f,0x19414f);
            panel(g,x,7.57f,z-.47f,.29f,.85f,CYAN);
            g.tri(x-.62f,7.4f,z-.47f,x+.62f,7.4f,z-.47f,x,6.76f,z-.47f,CYAN);
        }
    }

    private static void road(Geometry g,Run r) {
        float p=r.distance;
        // Short sections limit depth errors when the near plane cuts through
        // the asphalt. This matters on mobile GPUs at a shallow view angle.
        for(int j=-6;j<=6;j++){
            float start=32*j-4.3f;
            strip(g,0,0,start,18.9f,32,0x202032);
            for(int i=-2;i<=2;i++){
                float x=i*3.5f;
                strip(g,x,.003f,start,3.34f,32,0x332e43);
                strip(g,x,.005f,start,1.24f,32,0x3a334c);
                for(int s=-1;s<=1;s+=2)
                    strip(g,x+s*.88f,.005f,start,.4f,32,0x2c273e);
            }
        }
        for(int s=-1;s<=1;s+=2){
            strip(g,s*8.54f,.007f,-60,.16f,210,SUN);
            strip(g,s*8.29f,.007f,-60,.05f,210,GOLD);
            g.box(s*9.28f,.21f,28,.38f,.56f,229,0x503848);
            g.box(s*9.24f,.77f,28,.32f,.28f,229,0x33293f);
            g.box(s*9.24f,.93f,28,.33f,.055f,229,0xbb6c54);
        }
        for(int j=-4;j<=14;j++) {
            int n=(int)(p/8)+j;
            float z=8*n-p;
            for(int lane=-2;lane<2;lane++)
                strip(g,3.5f*lane+1.75f,.009f,z,.13f,3.85f,0xe9cead);
            for(int s=-1;s<=1;s+=2){
                strip(g,s*8.92f,.013f,z,.41f,3.85f,0xd56642);
                g.box(s*9.22f,.58f,z,.27f,1.25f,.27f,STEEL);
                g.box(s*9.21f,1.05f,z-.05f,.29f,.17f,.24f,(n&3)==0?WHITE:SUN);
                if(z<50){
                    for(int k=0;k<3;k++){
                        float q=z+k*2.2f;
                        float x=s*9.065f;
                        g.quad(x,.13f,q,x,.13f,q+1.10f,x,.46f,q+1.48f,x,.46f,q+.38f,n%3==0?SUN:0x9b5e53);
                    }
                }
            }
            if(z>60) continue;
            for(int k=0;k<9;k++){
                float x=16*noise(n*9+k)-8;
                strip(g,x,.007f,z+7*noise(k*79+n),.014f+noise(n+k)*.055f,noise(n*18-k)*4,k%2==0?0x453b51:0x242338);
            }
            if((n&7)==2 || (n&7)==3){
                for(int k=-1;k<=1;k++)for(int s=-1;s<=1;s++){
                    float x=k*7;
                    g.quad(x,.011f,z+1,x,.011f,z+1.55f,x+s*.91f,.011f,z+.55f,x+s*.91f,.011f,z,0x756276);
                }
            }
        }
    }

    private static void vehicle(Geometry g, Run.Obj o,boolean locked,float time) {
        float x=o.x,z=o.z,r=o.radius;
        boolean detail=z<52;
        strip(g,x,.02f,z-.31f,2*r+.13f,o.length+.59f,0x1a1529);
        if(detail) {
            g.quad(x-r,.021f,z,x+r,.021f,z,x+r-.36f,.021f,z-.69f,x-r-.21f,.021f,z-.69f,0x1a1529);
        }
        switch(o.type){
            case Run.BIKE: bike(g,o,detail); break;
            case Run.CAR: car(g,o,detail); break;
            case Run.TRUCK: truck(g,o,detail); break;
            case Run.BOSS: boss(g,o,detail); break;
            default: break;
        }
        // Recessed winch plate and its emissive attachment point.
        float size=o.type==Run.BOSS?.43f:o.type==Run.TRUCK?.35f:o.type==Run.BIKE?.14f:.22f;
        float y=towHeight(o);
        g.box(x,y,z-.05f,size*2.38f,size*1.97f,.14f,0x102132);
        int c=locked?WHITE:CYAN;
        for(int s=-1;s<=1;s+=2){
            stripe(g,x+s*size*.77f,y,z-.14f,size*.52f,size*.79f,-s*size*.77f,c);
            stripe(g,x+s*size*.77f,y,z-.14f,size*.52f,-size*.79f,-s*size*.77f,c);
        }
        if(locked)panel(g,x,y,z-.16f,size*.38f,size*.44f,CYAN);
        if(o.type==Run.BIKE || o.type==Run.BOSS) {
            float h=1.28f, w=o.type==Run.BOSS?.26f:.15f, warn=o.warning;
            g.box(x,h,z-.055f,w*1.6f,w*1.45f,.22f,INK);
            panel(g,x,h,z-.18f,w*1.23f,w,ROSE);
            panel(g,x,h,z-.2f,w*.65f,w*.65f,warn>.3f?WHITE:0x5a1c37);
            if(warn>.01f){
                float flare=warn*(1+.18f*(float)Math.sin(time*36));
                panel(g,x,h,z-.23f,w*(2+flare*11),w*.27f,0xff3827);
                panel(g,x,h,z-.25f,w*(1+flare*3),w*.49f,0xffeb80);
                panel(g,x,h,z-.25f,w*.43f,w*(1+flare*3),0xffeb80);
            }
        }
    }

    /** Tyre with an octagonal sidewall and an inset painted hub. */
    private static void wheel(Geometry g,float x,float z,float r,float width,boolean detail){
        if(!detail){g.box(x,r,z,width,2*r,1.9f*r,TYRE);return;}
        float a=x-width*.5f,b=x+width*.5f;
        for(int i=0;i<16;i+=2){
            float h=r+r*COS[i],k=r+r*COS[i+2], u=z+r*SIN[i],v=z+r*SIN[i+2];
            g.quad(a,h,u,b,h,u,b,k,v,a,k,v,i%4==0?TYRE:0x211b2a);
            g.tri(a,r,z,a,h,u,a,k,v,0x1a1827);
            g.tri(b,r,z,b,h,u,b,k,v,0x1a1827);
        }
        g.box(x,r,z,width+.024f,r*.91f,r*.91f,STEEL);
        g.box(x,r,z,width+.036f,r*.44f,r*.43f,0xa68473);
    }

    private static void car(Geometry g,Run.Obj o,boolean detail){
        float x=o.x,z=o.z;
        int c=HOODS[(int)(o.speed*3)%HOODS.length];
        g.box(x,.56f,z+2,1.97f,.58f,3.95f,c);
        g.box(x,.93f,z+1.96f,1.88f,.26f,3.67f,c);
        g.box(x,1.18f,z+2.24f,1.63f,.41f,1.97f,0x172239);
        g.box(x,1.4f,z+2.23f,1.62f,.085f,1.45f,c);
        g.box(x,.66f,z+.026f,2.01f,.35f,.11f,0x242035);
        g.box(x,.37f,z+.095f,2.04f,.14f,.19f,STEEL);
        for(int s=-1;s<=1;s+=2){
            float u=x+s*.87f;
            wheel(g,u,z+.78f,.36f,.36f,detail);
            wheel(g,u,z+3.22f,.36f,.36f,detail);
            g.box(x+s*.68f,.68f,z-.06f,.51f,.16f,.09f,ROSE);
            panel(g,x+s*.68f,.68f,z-.11f,.4f,.055f,0xffc598);
            if(!detail)continue;
            g.box(x+s*.75f,.3f,z,.29f,.14f,.24f,INK);
            g.box(x+s*.56f,1.09f,z+.32f,.079f,.32f,.1f,STEEL);
            g.box(x+s*.99f,.61f,z+2,.069f,.16f,1.45f,INK);
            g.box(x+s*.84f,1.18f,z+1.89f,.06f,.4f,.1f,c);
            g.box(x+s*.91f,1.15f,z+3,.32f,.13f,.18f,STEEL);
            g.box(x+s*.72f,1.13f,z+3.73f,.44f,.11f,.09f,WHITE);
        }
        g.box(x,1.235f,z+.34f,2.08f,.09f,.28f,INK);
        if(detail){
            for(int j=0;j<3;j++)g.box(x,1.15f+j*.08f,z+1.17f,1.6f,.04f,.17f,STEEL);
            for(int j=0;j<2;j++)stripe(g,x-.14f+j*.15f,.56f,z-.065f,.075f,.2f,.073f,GOLD);
        }
    }

    private static void truck(Geometry g,Run.Obj o,boolean detail){
        float x=o.x,z=o.z;
        g.box(x,.64f,z+3,2.52f,.56f,5.95f,INK);
        g.box(x,1.89f,z+2.09f,2.56f,2.19f,4.11f,0x3c4358);
        g.box(x,3.012f,z+2.03f,2.63f,.087f,4.13f,0xd78b61);
        g.box(x,1.41f,z+5.05f,2.55f,1.18f,1.78f,TEAL);
        g.box(x,2.31f,z+5.05f,2.48f,.7f,1.65f,INK);
        g.box(x,2.72f,z+5.05f,2.54f,.15f,1.73f,0x5899ad);
        panel(g,x,1.93f,z-.005f,2.32f,1.93f,0x192238);
        panel(g,x,2.38f,z-.012f,2.09f,.66f,0x26445c);
        g.box(x,.62f,z-.025f,2.6f,.27f,.12f,STEEL);
        g.box(x,1.17f,z-.006f,2.6f,.08f,.065f,EDGE);
        for(int s=-1;s<=1;s+=2) {
            float u=x+1.07f*s;
            wheel(g,u,z+.74f,.483f,.45f,detail);
            wheel(g,u,z+1.9f,.483f,.45f,detail);
            wheel(g,u,z+5.1f,.483f,.45f,detail);
            g.box(x+s*1.2f,1.96f,z-.025f,.121f,1.94f,.13f,0xc18c72);
            g.box(x+s*.95f,.78f,z-.06f,.47f,.19f,.14f,ROSE);
            panel(g,x+s*.95f,.82f,z-.149f,.39f,.055f,WHITE);
            panel(g,x+s*1.054f,2.82f,z-.1f,.22f,.077f,SUN);
            stripe(g,x+s*.48f,2.12f,z-.035f,.32f,.54f,-s*.44f,CYAN);
            if(!detail)continue;
            g.box(x+s*.81f,1.91f,z-.041f,.048f,1.62f,.08f,EDGE);
            g.box(x+s*1.27f,1.66f,z+2.08f,.053f,.15f,4.02f,CYAN);
            g.box(x+s*1.13f,2.62f,z+4.24f,.18f,1.5f,.18f,STEEL);
            for(int j=0;j<6;j++)
                g.box(x+s*1.271f,1.97f,z+.42f+j*.64f,.043f,1.96f,.11f,0x535976);
        }
        for(int i=-3;i<3;i++)stripe(g,x+i*.24f,.52f,z-.11f,.12f,.18f,.12f,SUN);
    }

    private static void bike(Geometry g,Run.Obj o,boolean detail) {
        float x=o.x,z=o.z;
        int body=tint(0xe02e35,WHITE,o.hit);
        wheel(g,x,z+.37f,.37f,.34f,detail);
        wheel(g,x,z+1.64f,.36f,.29f,detail);
        g.box(x,.65f,z+1,.41f,.45f,1.68f,INK);
        g.box(x,.84f,z+.51f,.72f,.33f,.94f,body);
        g.box(x,.88f,z+1.44f,.55f,.56f,.84f,body);
        panel(g,x,.62f,z,.41f,.13f,ROSE);
        for(int s=-1;s<=1;s+=2){
            g.box(x+s*.32f,.54f,z+.49f,.17f,.17f,.84f,STEEL);
            panel(g,x+s*.32f,.54f,z+.06f,.11f,.11f,SUN);
            g.beam(x+s*.32f,.94f,z+.89f,x+s*.39f,.43f,z+1.12f,.211f,INK);
            g.beam(x+s*.27f,1.32f,z+.8f,x+s*.46f,1.12f,z+1.58f,.17f,INK);
            g.box(x+s*.29f,1.35f,z+.86f,.23f,.22f,.38f,body);
            g.box(x+s*.49f,1.21f,z+1.57f,.17f,.14f,.21f,body);
        }
        g.box(x,1.19f,z+.86f,.49f,.52f,.52f,0x3d243a);
        g.box(x,1.61f,z+.99f,.43f,.39f,.47f,body);
        g.box(x,1.6f,z+.95f,.44f,.12f,.45f,INK);
        panel(g,x,1.62f,z+.71f,.34f,.047f,SUN);
        g.box(x,1.26f,z+.29f,.18f,.17f,.81f,STEEL);
    }

    private static void boss(Geometry g,Run.Obj o,boolean detail){
        float x=o.x,z=o.z;
        int armor=tint(0xab2432,0xffb768,o.hit);
        g.box(x,1.28f,z+3.49f,3.7f,1.31f,6.96f,INK);
        g.box(x,2.34f,z+3.47f,3.63f,1.58f,6.8f,armor);
        g.box(x,3.13f,z+3.56f,3.54f,.36f,6.42f,STEEL);
        g.box(x,3.24f,z+5.95f,3.56f,.44f,1.73f,INK);
        g.box(x,2.66f,z+.053f,2.56f,.97f,.17f,INK);
        for(int s=-1;s<=1;s+=2) {
            for(int j=0;j<4;j++)wheel(g,x+s*1.63f,z+.86f+j*1.73f,.8f,.78f,detail);
            g.box(x+s*1.66f,1.95f,z+3.45f,.68f,.68f,6.95f,STEEL);
            g.box(x+s*1.62f,2.51f,z+.069f,.73f,.98f,.26f,0x291d2a);
            for(int j=0;j<3;j++)panel(g,x+s*1.59f,2.18f+.3f*j,z-.12f,.51f,.14f,ROSE);
            stripe(g,x+s*.32f,2.38f,z-.085f,.49f,.42f,s*.56f,SUN);
            g.box(x+s*1.38f,3.37f,z+1.46f,.29f,.98f,.42f,INK);
            g.box(x+s*1.38f,3.82f,z+1.46f,.33f,.16f,.49f,STEEL);
            g.box(x+s*.86f,1.2f,z,.76f,.41f,.17f,armor);
            g.box(x+s*.86f,1.2f,z-.124f,.62f,.13f,.079f,ROSE);
            g.box(x+s*1.43f,3.36f,z+3.04f,.58f,.23f,1,ROSE);
            for(int j=0;j<6;j++) {
                g.box(x+s*1.84f,2.53f,z+.51f+j*.98f,.29f,.87f,.14f,STEEL);
                g.box(x+s*1.88f,2.83f,z+.93f+j*.98f,.14f,.11f,.66f,SUN);
            }
        }
        for(int j=-5;j<=4;j++)stripe(g,x+j*.27f,.69f,z-.1f,.15f,.29f,.16f,GOLD);
        g.box(x,1.92f,z-.034f,2.98f,.16f,.1f,INK);
        float life=(float)o.hp/o.maxHp;
        panel(g,x-1.38f*(1-life),1.92f,z-.114f,2.76f*life,.08f,ROSE);
    }

    private static void barrier(Geometry g,float x,float z){
        strip(g,x,.017f,z-.49f,2.98f,1.1f,0x191729);
        g.box(x,.25f,z,2.9f,.5f,.7f,0x58233c);
        g.box(x,.58f,z,2.85f,.44f,.61f,0x17172c);
        panel(g,x,.42f,z-.373f,2.86f,.58f,0xc72336);
        for(int i=-3;i<=3;i++)stripe(g,x+i*.38f-.12f,.15f,z-.409f,.19f,.54f,.27f,0xffd668);
        g.box(x,.79f,z,2.88f,.09f,.68f,ROSE);
        for(int s=-1;s<=1;s+=2) {
            g.box(x+s*1.3f,.87f,z,.17f,.14f,.14f,SUN);
            stripe(g,x+s*.415f,.21f,z-.46f,.39f,.4f,-s*.41f,INK);
            stripe(g,x+s*.39f,.28f,z-.49f,.23f,.33f,-s*.39f,WHITE);
        }
    }

    private static void gate(Geometry g,float z,float time){
        int color=(int)(time*9)%2==0?0xff2648:0xff5e60;
        for(int s=-1;s<=1;s+=2){
            g.box(s*8.92f,1.08f,z,.34f,2.23f,.38f,INK);
            g.box(s*8.86f,1.25f,z,.48f,.47f,.55f,color);
            g.box(s*8.86f,2.21f,z,.25f,.13f,.21f,color);
        }
        panel(g,0,1.24f,z,17.61f,.18f,color);
        panel(g,0,1.225f,z-.043f,17.61f,.057f,WHITE);
        panel(g,0,1.49f,z,17.61f,.032f,color);
        for(int i=-2;i<=2;i++)
            for(int s=-1;s<=1;s+=2)
                stripe(g,i*3.5f,.74f,z-.02f,.22f,.28f,s*.38f,color);
        strip(g,0,.021f,z-.16f,17.66f,.32f,0xaf2342);
    }

    private static void pickup(Geometry g,Run.Obj o,float time){
        float x=o.x,y=o.y+.085f*(float)Math.sin(time*3+o.x),z=o.z;
        boolean med=o.type==Run.MEDKIT;
        int accent=med?0x47f3a6:GOLD;
        strip(g,x,.018f,z-.22f,.64f,.44f,INK);
        strip(g,x,.02f,z-.08f,.38f,.16f,accent);
        if(med) {
            g.box(x,y,z,.89f,.66f,.41f,0x185259);
            g.box(x,y+.13f,z,.93f,.087f,.45f,accent);
            panel(g,x,y,z-.24f,.53f,.53f,0x143842);
            panel(g,x,y,z-.27f,.17f,.44f,accent);
            panel(g,x,y,z-.27f,.44f,.17f,accent);
            g.box(x,y+.37f,z,.37f,.11f,.18f,0x367374);
        } else {
            float f=.83f+.17f*(float)Math.cos(time*4+x);
            for(int i=0;i<16;i+=2){
                float a=COS[i]*f,b=SIN[i],c=COS[i+2]*f,d=SIN[i+2];
                float u=x+a*.42f,v=y+b*.42f,w=x+c*.42f,q=y+d*.42f;
                g.quad(u,v,z,w,q,z,w,q,z+.13f,u,v,z+.13f,0xee723a);
                g.quad(u,v,z,w,q,z,x+c*.28f,y+d*.28f,z,x+a*.28f,y+b*.28f,z,b>0?WHITE:GOLD);
                g.tri(x,y,z,x+c*.28f,y+d*.28f,z,x+a*.28f,y+b*.28f,z,0xd77421);
            }
            stripe(g,x-.075f,y-.21f,z-.022f,.17f,.42f,.15f,GOLD);
        }
    }

    private static void shot(Geometry g,Run.Obj o) {
        float x=o.x,y=o.y,z=o.z;
        g.box(x,y,z,.31f,.31f,.69f,ROSE);
        g.box(x,y,z+.61f,.14f,.15f,1.19f,SUN);
        panel(g,x,y,z-.38f,.203f,.206f,WHITE);
        panel(g,x,y,z-.41f,.67f,.06f,0xffb846);
        panel(g,x,y,z-.41f,.06f,.54f,0xffb846);
    }
}
