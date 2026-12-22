package org.rogarolik.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.*;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;

/** Shared screen and floating stereo HUD. The same layout is used for touch hit tests. */
final class Hud implements Disposable {
    private static final int GOLD=0xffbd38,MINT=0x59f6e6,PAPER=0xfff8e7,RED=0xff504f,INK=0x100f20;
    private final SpriteBatch batch=new SpriteBatch();
    private final BitmapFont font=new BitmapFont(Gdx.files.internal("road.fnt"));
    private final GlyphLayout label=new GlyphLayout();
    private final Texture white;
    private final float[] x=new float[8],y=new float[8];
    private final String[] buttons={"←","→","ЛЕВ.","ПРАВ.","↑","↓","ОГОНЬ","ОБА"};
    float w,h;
    private float bw;
    Hud(){
        font.getRegion().getTexture().setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
        font.setUseIntegerPositions(false);
        Pixmap p=new Pixmap(2,2,Pixmap.Format.RGBA8888);
        p.setColor(Color.WHITE);p.fill();
        white=new Texture(p);p.dispose();
    }
    void layout(float aspect,boolean vr){
        h=Math.max(600,730/aspect);w=aspect*h;
        bw=Math.min(102,w*.115f);
        x[0]=x[2]=bw*.72f;x[1]=x[3]=x[0]+bw*1.05f;x[7]=x[1]+bw*1.05f;
        x[4]=x[5]=w-x[0];x[6]=w-x[1];
        for(int i=0;i<8;i++)y[i]=i==2||i==3||i==4?137:54;
    }
    boolean pauseHit(float mx,float my){return mx>1-82/w && my<85/h;}
    int control(float mx,float my){
        for(int i=0;i<8;i++){
            if(Math.abs(mx*w-x[i])<=bw*.52f&&Math.abs((1-my)*h-y[i])<43)return i;
        }
        return -1;
    }
    int pick(float mx,float my){
        float v=(.5f-my)*h;
        if(Math.abs(mx-.5f)*w>330)return -1;
        for(int i=0;i<3;i++)if(Math.abs(v-(82-i*94))<42)return i;
        return -1;
    }
    private void rect(float x,float y,float width,float height,int c,float alpha){
        batch.setColor(((c>>16)&255)/255f,((c>>8)&255)/255f,(c&255)/255f,alpha);
        batch.draw(white,x,y,width,height);
    }
    private void text(String msg,float x,float y,float size,int c,boolean center){
        font.getData().setScale(size/38);
        font.setColor(((c>>16)&255)/255f,((c>>8)&255)/255f,(c&255)/255f,1);
        label.setText(font,msg);
        font.draw(batch,label,x-(center?label.width*.5f:0),y+label.height*.5f+size*.30f);
    }
    private void mid(String msg,float y,float size,int c){text(msg,w/2,y,size,c,true);}
    void draw(Ride a,Matrix4 projection,float halfX){
        if(a.title && a.web && !a.xr)return;
        batch.setProjectionMatrix(projection);batch.begin();
        float c=w/2,v=h/2;
        Run r=a.run;
        boolean mobile=a.touch&&!a.xr;
        if(a.title){
            rect(0,0,w,h,INK,.48f);
            rect(c-317,v-152,634,304,INK,.89f);
            rect(c-317,v+148,634,5,GOLD,1);
            mid("ROGAROLIK     /     01",v+108,16,MINT);
            mid("НА БУКСИРЕ",v+50,63,PAPER);
            mid(a.xr?"Боковые кнопки — тросы, курки — огонь":"Два троса дают разгон. Отпусти оба для рывка.",v-9,20,PAPER);
            mid(a.xr?"Наклон или стик — поворот, A — вверх, X — вниз":"Нажми «ОБА», чтобы зацепиться за две машины",v-41,18,PAPER);
            mid(a.xr?"НАЖМИ КУРОК":"КОСНИСЬ ЭКРАНА",v-104,25,GOLD);
        } else if(r.state==Run.PICK){
            rect(0,0,w,h,INK,.74f);
            mid("ЭТАП 0"+r.stage+"   /   05       +12 ПРОЧНОСТИ",v+205,17,MINT);
            mid("ВЫБЕРИ УЛУЧШЕНИЕ",v+158,34,PAPER);
            for(int i=0;i<3;i++){
                int idx=r.choices[i];float yy=v+82-i*94;
                boolean focus=a.selected==i;
                rect(c-330,yy-41,660,82,focus?GOLD:0x262437,.98f);
                rect(c-313,yy-26,52,52,INK,.92f);
                text("0"+(1+i),c-287,yy,22,focus?GOLD:PAPER,true);
                text(Run.NAMES[idx],c-240,yy+14,24,focus?INK:PAPER,false);
                text(Run.DESCS[idx],c-240,yy-16,18,focus?INK:MINT,false);
                text("УР. "+(r.levels[idx]+1),c+262,yy,17,focus?INK:GOLD,true);
            }
            mid(a.xr?"Правый стик и курок":mobile?"Коснись улучшения":"Клавиши 1 / 2 / 3 или щелчок мышью",v-207,19,PAPER);
        } else if(a.paused || r.state!=Run.PLAY){
            rect(0,0,w,h,INK,.78f);
            mid("ROGAROLIK      /      0"+r.stage+"   ИЗ   05",v+148,18,MINT);
            mid(a.paused?"ПАУЗА":r.state==Run.DEAD?"ЗАЕЗД ОКОНЧЕН":"КОЛОННА РАЗБИТА",v+79,49,PAPER);
            mid((int)r.distance+" М      /      "+r.score+" ОЧКОВ      /      РЕКОРД "+a.best,v+15,19,GOLD);
            mid(a.paused?(a.xr?"Y — звук, правый стик нажать для центровки":mobile?"Тросы дают заряд. Отпусти оба для рывка":"Q / E   Тросы      A / D   Руль      F   Огонь      M   Звук"):"Уничтожено целей   "+r.kills+"       Подобрано   "+r.pickups,v-23,18,PAPER);
            rect(c-236,v-110,472,60,GOLD,1);
            mid((a.xr?"КУРОК  /  ":mobile?"":"ENTER  /  ")+(a.paused?"ПРОДОЛЖИТЬ":"НОВЫЙ ЗАЕЗД"),v-80,22,INK);
            mid(a.xr?"B   /   В МЕНЮ":mobile?"В МЕНЮ":"ESC   /   В МЕНЮ",v-h*.27f,19,PAPER);
        } else {
            if(r.hurt>0){
                rect(0,0,w,12,RED,r.hurt);rect(0,h-12,w,12,RED,r.hurt);
                rect(0,0,12,h,RED,r.hurt);rect(w-12,0,12,h,RED,r.hurt);
            }
            rect(19,h-87,190,68,INK,.86f);
            text(""+(int)(r.speed*3.6f),32,h-47,40,r.boost>0?MINT:PAPER,false);
            text("КМ/Ч",128,h-49,17,GOLD,false);
            rect(32,h-77,163,7,PAPER,.23f);
            rect(32,h-77,163*r.charge,7,r.charge>.95f?GOLD:MINT,1);
            rect(w-245,h-87,162,68,INK,.86f);
            text("+  "+r.hp+" / "+r.maxHp,w-230,h-46,18,PAPER,false);
            rect(w-230,h-72,133,9,PAPER,.2f);
            rect(w-230,h-72,133*r.hp/r.maxHp,9,r.hp>30?MINT:RED,1);
            rect(w-76,h-87,57,68,INK,.85f);
            for(int i=0;i<2;i++)rect(w-57+i*12,h-65,6,25,PAPER,1);
            rect(c-112,h-68,224,49,INK,.83f);
            mid(r.boss!=null?"БОСС   /   "+r.boss.hp:"0"+r.stage+" / 05     "+(int)r.distance+" М",h-41,18,PAPER);
            rect(c-112,h-68,224*(r.boss==null?r.progress:1-r.progress),5,r.boss==null?GOLD:RED,1);
            mid(""+r.score,h-91,21,r.loot>0?MINT:PAPER);
            if(!a.xr){
                float cross=r.target==null?a.aim:(r.target.x-r.x)/r.target.z;
                float px=c+cross*c/halfX,py=h*.55f;
                if(r.target!=null)py+=(1.28f-1.69f-r.y+(r.ducking?.98f:0))*c/(halfX*r.target.z);
                int col=r.target!=null?RED:PAPER;
                for(int i=-1;i<=1;i+=2){
                    rect(px+11*i-4,py-1.5f,8,3,col,1);
                    rect(px-1.5f,py+11*i-4,3,8,col,1);
                }
            }
            String alert=null;
            for(int i=0;i<r.objects.size();i++){
                Run.Obj o=r.objects.get(i);
                if(o.z<0 || o.z>r.speed*1.35f)continue;
                if(o.type==Run.GATE) alert="ПРИГНИСЬ";
                if(o.type==Run.BARRIER && Math.abs(o.x-r.x)<1.9f)alert="ПРЫЖОК";
            }
            String hint=r.time<4 && r.charge<.12f?(a.xr?"ЗАЖМИ БОКОВЫЕ КНОПКИ":mobile?"УДЕРЖИВАЙ ОБА":"ЗАЖМИ Q + E") :
                    r.boost>.1f?"РАЗГОН":r.charge>.96f?"ОТПУСТИ ТРОСЫ":null;
            if(alert!=null||hint!=null){
                float yy=mobile?Math.max(211,h*.29f):h*.25f;
                rect(c-182,yy-20,364,40,INK,.88f);
                mid(alert==null?hint:alert,yy,19,alert!=null?0xff8650:MINT);
            }
            if(mobile){
                for(int i=0;i<8;i++){
                    boolean held=a.pressed(i);
                    int col=i==6||i==4?GOLD:MINT;
                    rect(x[i]-bw*.49f,y[i]-38,bw*.98f,76,held?col:INK,held?.9f:.69f);
                    rect(x[i]-bw*.49f,y[i]-38,bw*.98f,4,col,.94f);
                    text(buttons[i],x[i],y[i],i<2||i==4||i==5?32:18,held?INK:PAPER,true);
                }
            } else if(!a.xr){
                rect(c-330,14,660,36,INK,.78f);
                mid("Q E   Тросы     A D   Руль     F   Огонь     Пробел   Прыжок     S   Подкат",32,15,PAPER);
            }
        }
        batch.end();
    }
    @Override public void dispose(){batch.dispose();font.dispose();white.dispose();}
}
