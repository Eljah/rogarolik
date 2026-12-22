package org.rogarolik.game;

import java.util.ArrayList;
import java.util.Random;

/**
 * Shared simulation, in metres and seconds. +x is right, +z is forward.
 * Vehicles are positioned by their rear bumper. Camera motion and game
 * presentation are independent of physics and use this same model in both eyes.
 */
public final class Run {
    public static final int PLAY=0, PICK=1, DEAD=2, WON=3;
    public static final int CAR=0, TRUCK=1, BIKE=2, BARRIER=3, GATE=4,
            MEDKIT=5, COIN=6, BOSS=7, BULLET=8;
    public static final String[] NAMES = {
        "ЛЕБЁДКА", "МАХОВИК", "РЕФЛЕКСЫ", "ФОРСАЖ", "ПАНЦИРЬ",
        "МАГНИТ", "ОБРЕЗ", "РАЗРЯД", "ПОДШИПНИКИ", "РЕМКОМПЛЕКТ"
    };
    public static final String[] DESCS = {
        "+35% к тяге тросов", "+4 м/с за сброс тросов",
        "+30% к темпу огня", "Жетоны ускоряют", "+25 прочности и ремонт",
        "+1,6 м к сбору", "+1 урон на разгоне", "Трос бьёт врага током",
        "Меньше потерь скорости", "+5 за каждый жетон"
    };
    private static final int WINCH=0, FLYWHEEL=1, TRIGGER=2, NITRO=3, ARMOR=4,
            MAGNET=5, BUCKSHOT=6, ARC=7, BEARINGS=8, REPAIR=9;
    private static final float[] END = {0, 520, 1170, 1930, 2810};
    public static final class Obj {
        public final int type;
        public float x,y,z,speed,hit,radius,length,anchor,warning;
        public int hp,maxHp;
        private float vx,cooldown;
        private final float cruise;
        private boolean spent;
        Obj(int type,float x,float z,float speed) {
            this.type=type; this.x=x; this.z=z; this.speed=cruise=speed;
            switch(type) {
                case CAR: radius=1; length=4; anchor=.85f; break;
                case TRUCK: radius=1.3f; length=6; anchor=1.6f; break;
                case BIKE: radius=.6f; length=2; anchor=.9f; hp=3; break;
                case BOSS: radius=2; length=7; anchor=1.6f; hp=64; break;
                case BARRIER: radius=1.45f; length=.35f; break;
                case GATE: radius=9; y=1.15f; break;
                case BULLET: radius=.22f; y=1.28f; break;
                default: radius=.45f; y=.9f;
            }
            maxHp=hp;
        }
    }

    public int state=PLAY,stage=1,hp=100,maxHp=100,score,kills,pickups;
    public float distance,x,speed=16,y,time,progress,hurt,flash,boost,charge,loot;
    public boolean ducking;
    public float leftAim=Float.NaN, rightAim=Float.NaN;
    public final ArrayList<Obj> objects = new ArrayList<Obj>();
    public final int[] choices = new int[3],levels = new int[NAMES.length];
    public Obj left,right,boss,target;
    private final Random random;
    private float nextTrap=90, nextCoin=50, nextBike=155, nextTraffic=0;
    private float vx,vy,fireDelay,arcDelay,grace,hookDelay;
    private int bonus, laneStep=1;
    private boolean jumpLatch;

    public Run(int seed) {
        random=new Random(seed);
        add(TRUCK,3.5f,9,24);
        add(CAR,-3.5f,13,27);
        add(BIKE,0,20,21).cooldown=4.2f;
        add(CAR,7,51,23);
        add(TRUCK,-7,75,18);
        for(int i=0;i<3;i++) add(COIN,0,14+5*i,0);
        target=objects.get(2);
    }

    private Obj add(int type,float x,float z,float speed) {
        Obj obj=new Obj(type,x,z,speed);
        objects.add(obj);
        return obj;
    }

    public void choose(int index) {
        if(state!=PICK || index<0 || index>=choices.length) return;
        int item=choices[index];
        levels[item]++;
        if(item==ARMOR) maxHp+=25;
        hp=Math.min(maxHp,hp+(item==ARMOR?42:12));
        stage++;
        state=PLAY;
        progress=0;
        grace=1.6f;
        if(stage==5) {
            objects.clear();
            left=right=target=null;
            charge=0;
            boss=add(BOSS,0,36,speed);
            boss.cooldown=2;
            add(CAR,-7,16,27);
            add(CAR,7,16,27);
            nextBike=distance+155; nextTrap=distance+100;
        }
    }

    private void pick() {
        state=PICK;
        for(int i=0;i<choices.length;i++) {
            int candidate;
            do {
                candidate=random.nextInt(NAMES.length);
            } while((i>0 && candidate==choices[0]) || (i>1 && candidate==choices[1]));
            choices[i]=candidate;
        }
    }

    private static float clamp(float v,float min,float max) {
        return Math.max(min,Math.min(max,v));
    }

    /** Held inputs. Steering is -1..1. Aim is horizontal ray slope dx / dz. */
    public void step(float dt,float steer,boolean pullL,boolean pullR,
                     boolean fire,boolean jump,boolean duck,float aim) {
        if(state!=PLAY || !(dt>0)) return;
        dt=Math.min(.25f,dt);
        int steps=(int)Math.ceil(dt*90);
        for(int i=0;i<steps && state==PLAY;i++)
            tick(dt/steps,clamp(steer,-1,1),pullL,pullR,fire,jump,duck,aim);
    }

    private void tick(float dt,float steer,boolean pullL,boolean pullR,
                      boolean fire,boolean jump,boolean duck,float aim) {
        time+=dt;
        grace-=dt; fireDelay-=dt; hookDelay-=dt; arcDelay-=dt;
        hurt=Math.max(0,hurt-dt*2.3f);
        flash=Math.max(0,flash-dt*10);
        boost=Math.max(0,boost-dt*1.5f);
        loot=Math.max(0,loot-dt*3);
        if(jump && !jumpLatch && !duck && y==0) vy=6.6f;
        jumpLatch=jump;
        vy-=17*dt;
        y+=vy*dt;
        if(y<=0) { y=0; vy=0; }
        ducking=duck && y==0;

        boolean hadHook=left!=null || right!=null;
        if(!pullL) left=null;
        if(!pullR) right=null;
        if(hadHook && !pullL && !pullR) {
            if(charge>.12f) burst(charge*(9+4*levels[FLYWHEEL]));
            charge=0;
        }
        if(hookDelay<=0) {
            if(pullL && left==null) left=hook(-1,leftAim,right);
            if(pullR && right==null) right=hook(1,rightAim,left);
        }
        if(left!=null || right!=null) {
            boolean dual=left!=null && right!=null;
            float desired=dual?Math.max(towSpeed(left),towSpeed(right))+3:towSpeed(left!=null?left:right);
            float thrust=(dual?17:11)*(1+.35f*levels[WINCH]);
            if(speed<desired) speed=Math.min(desired,speed+thrust*dt);
            else speed-=dt*(boost>0?1:3)/(1+.6f*levels[BEARINGS]);
            charge=Math.min(1,charge+dt*(dual?.88f:.46f));
            float center=dual?(left.x+right.x)*.5f:(left!=null?left:right).x;
            vx+=clamp((center-x)*5,-17,17)*dt*(1-Math.abs(steer));
        } else {
            speed-=dt*(boost>0?.65f:2.35f)/(1+.65f*levels[BEARINGS]);
            charge=Math.max(0,charge-dt);
        }
        speed=clamp(speed,11,49);
        vx+=(steer*10-vx)*dt*(steer==0?5:8);
        x+=vx*dt;
        if(Math.abs(x)>8.32f) {x=clamp(x,-8.32f,8.32f); vx=0;}
        distance+=speed*dt;

        boolean arc=levels[ARC]>0 && arcDelay<=0;
        if(arc) arcDelay=.45f;
        target=null;
        float best=Float.MAX_VALUE;
        int n=objects.size();
        for(int i=0;i<n;i++) {
            Obj obj=objects.get(i);
            obj.hit=Math.max(0,obj.hit-dt*5);
            if(obj==boss) {
                obj.x=4.7f*(float)Math.sin(time*.74f);
                // A tow-release sprint must never carry the player past the boss.
                obj.speed=clamp(speed+(24-obj.z)*.95f,8,55);
            } else if(obj.anchor>0) {
                // Stay a full bumper length behind the next vehicle in this lane.
                obj.speed=Math.min(obj.cruise,obj.speed+6*dt);
                for(int k=0;k<n;k++) {
                    Obj ahead=objects.get(k);
                    if(ahead.anchor==0 || ahead==obj || ahead.z<=obj.z ||
                       Math.abs(ahead.x-obj.x)>1) continue;
                    float gap=ahead.z-obj.z-obj.length;
                    obj.speed=Math.min(obj.speed,Math.max(0,ahead.speed+(gap-4)*.8f));
                }
            }
            obj.z+=(obj.speed-speed)*dt;
            obj.x+=obj.vx*dt;
            if(obj==left || obj==right) {
                if(obj.z<4 || obj.z>82) unhook(obj);
                else if(arc && obj.hp>0) damage(obj,levels[ARC]);
            }
            if(obj.spent || obj.z < -obj.length-6 || obj.z>165) continue;
            if(obj.hp>0 && obj.z>2 && obj.z<75) {
                float error=Math.abs(obj.x-x-aim*obj.z);
                float rank=error+.027f*obj.z;
                if(error<obj.radius+1.75f+.105f*obj.z && rank<best) {
                    target=obj; best=rank;
                }
                obj.cooldown-=dt;
                obj.warning=clamp(1-obj.cooldown/.78f,0,1);
                if(obj.cooldown<=0) {
                    shootAtPlayer(obj);
                    obj.cooldown=obj==boss?1.5f:3.6f+random.nextFloat();
                }
            }
            if(obj.z<=(obj.anchor>0?1.25f:.35f) && obj.z>=-obj.length-.6f) collide(obj);
        }
        if(fire && fireDelay<=0) {
            flash=1;
            fireDelay=.24f/(1+levels[TRIGGER]*.3f);
            if(target!=null) damage(target,1+(speed>=29?levels[BUCKSHOT]:0));
        }
        for(int i=objects.size()-1;i>=0;i--) {
            Obj obj=objects.get(i);
            if(obj!=boss && (obj.spent || obj.z < -obj.length-6 || obj.z>165 ||
                    (obj.anchor>0 && obj.z>105 && obj.speed>speed))) {
                unhook(obj);
                if(obj==target) target=null;
                objects.remove(i);
            }
        }
        score=(int)distance+bonus;
        if(hp<=0) {state=DEAD; return;}
        if(boss!=null) {
            progress=1-boss.hp/(float)boss.maxHp;
            if(boss.hp==0) {state=WON; return;}
        } else {
            progress=clamp((distance-END[stage-1])/(END[stage]-END[stage-1]),0,1);
            if(progress>=1) {pick(); return;}
        }
        spawn();
    }

    private static float towSpeed(Obj o) {
        return Math.min(38,o.speed+clamp((o.z-9)*.55f,-3,9));
    }
    private void burst(float extra) {
        boost=1;
        speed=Math.min(49,speed+extra);
    }
    private Obj hook(int side,float slope,Obj other) {
        Obj result=null;
        float best=Float.MAX_VALUE;
        for(int i=0;i<objects.size();i++) {
            Obj o=objects.get(i);
            if(o.anchor==0 || o==other || o.z<6 || o.z>72) continue;
            float dx=o.x-x;
            float rank=o.z*.22f+Math.abs(dx-side*3.5f)+(side*dx<-.5f?16:0);
            if(!Float.isNaN(slope))
                rank=o.z*.05f+Math.abs(dx/o.z-slope)*48;
            if(rank<best){ result=o; best=rank; }
        }
        return result;
    }
    private void unhook(Obj o) {
        if(o==left) left=null;
        if(o==right) right=null;
    }
    private void damage(Obj o,int damage) {
        if(o.hp<=0) return;
        o.hit=1;
        o.hp=Math.max(0,o.hp-damage);
        if(o.hp==0) {
            o.spent=true;
            kills++;
            bonus+=o==boss?2000:125;
            unhook(o);
            if(o!=boss) add(random.nextInt(7)==0?MEDKIT:COIN,o.x,o.z,0);
        }
    }
    private void shootAtPlayer(Obj from) {
        float t=from.z/(13+speed);
        int count=from==boss?1:0;
        for(int i=-count;i<=count;i++) {
            Obj b=add(BULLET,from.x,from.z,-13);
            b.vx=(x-from.x+2.15f*i)/t;
        }
    }
    private void collide(Obj o) {
        if(o.type==MEDKIT || o.type==COIN) {
            if(Math.abs(x-o.x) > 1.35f+levels[MAGNET]*1.6f) return;
            o.spent=true; pickups++; loot=1;
            hp=Math.min(maxHp,hp+(o.type==MEDKIT?22:5*levels[REPAIR]));
            if(o.type==COIN && levels[NITRO]>0) burst(3*levels[NITRO]);
            bonus+=50;
            return;
        }
        if(Math.abs(x-o.x)>o.radius+.33f) return;
        if(o.type==GATE && ducking || o.type==BARRIER && y>.75f ||
            o.type==BULLET && ducking) return;
        if(o.type==BULLET || o.type==BARRIER || o.type==GATE) o.spent=true;
        if(o==boss) return;
        if(o.anchor>0) {
            // A glancing impact always separates the bodies, even during
            // invulnerability. Steer the rider clear without teleporting the head.
            float side=x>=o.x?1:-1;
            if(Math.abs(o.x)>6) side=o.x>0?-1:1;
            vx=side*11;
            if(grace<=0) speed=Math.min(speed,o.speed+3.5f);
        }
        if(grace>0) return;
        hp=Math.max(0,hp-(o.type==BULLET?8:14));
        hurt=1; grace=1.3f;
        if(o.type!=BULLET) {
            speed*=.73f;
            left=right=null; charge=0; hookDelay=.35f;
        }
    }

    private float lane() { return 3.5f*(random.nextInt(5)-2); }
    private boolean clear(float x,float z,float space) {
        for(int i=0;i<objects.size();i++) {
            Obj o=objects.get(i);
            if(o.anchor>0 && Math.abs(o.x-x)<3 && Math.abs(o.z-z)<space) return false;
        }
        return true;
    }
    private void spawn() {
        if(time>=nextTraffic) {
            int nearby=0;
            for(int i=0;i<objects.size();i++) {
                Obj o=objects.get(i);
                if(o.anchor>0 && o.z>=6 && o.z<56) nearby++;
            }
            if(nearby<3) {
                float z=nearby==0?20:34+random.nextFloat()*20;
                for(int i=0;i<6;i++) {
                    float x=3.5f*laneStep*(1+random.nextInt(2));
                    laneStep=-laneStep;
                    if(!clear(x,z,17)) continue;
                    int type=random.nextBoolean()?CAR:TRUCK;
                    add(type,x,z,(type==CAR?26:21)+random.nextFloat()*4);
                    break;
                }
            }
            nextTraffic=time+.68f;
        }
        if(distance>=nextBike) {
            float v=lane();
            if(clear(v,63,13)) add(BIKE,v,63,Math.min(21,speed*.72f)+random.nextFloat()*3).cooldown=2.5f;
            nextBike=distance+Math.max(100,212-20*stage)+random.nextFloat()*60;
        }
        if(distance>=nextTrap) {
            if(stage>1 && random.nextInt(4)==0) add(GATE,0,88,0);
            else {
                // Mix random hazards with ones in the rider's lane. Even at
                // maximum speed the warning distance gives 1.79 s to react.
                float v=random.nextInt(3)==0?3.5f*Math.round(x/3.5f):lane();
                add(BARRIER,v,88,0);
                if(stage>=3 && random.nextBoolean())
                    add(BARRIER,v+(v>0?-3.5f:3.5f),88,0);
            }
            nextTrap=distance+Math.max(70,167-stage*22)+random.nextFloat()*56;
        }
        if(distance>=nextCoin) {
            float v=lane();
            if(random.nextInt(5)==0) add(MEDKIT,v,74,0);
            else for(int i=0;i<3;i++) add(COIN,v,74+5*i,0);
            nextCoin=distance+85+random.nextFloat()*54;
        }
    }
}
