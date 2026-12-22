package org.rogarolik.game;

import org.junit.Test;
import static org.junit.Assert.*;
import static org.rogarolik.game.Run.*;

public final class RunTest {
    private static void hold(Run r,int frames,boolean l,boolean right,boolean fire) {
        for(int i=0;i<frames;i++)
            r.step(1/60f,0,l,right,fire,false,false,0);
    }

    @Test public void twoTethersPullHarderAndStoreABurst() {
        Run one=new Run(8),two=new Run(8);
        hold(one,48,true,false,false);
        hold(two,48,true,true,false);
        assertTrue(one.x<0);
        assertTrue(two.left.x<0 && two.right.x>0);
        assertTrue(two.speed>one.speed);
        assertTrue(two.charge>one.charge);
        float speed=two.speed;
        hold(two,1,false,false,false);
        assertNull(two.left);
        assertNull(two.right);
        assertTrue(two.speed>speed+5);
        assertEquals(0,two.charge,0);
        assertTrue(two.boost>0);
        float fast=two.speed;
        hold(two,24,false,false,false);
        assertTrue(two.speed<fast && two.speed>speed);
    }

    @Test public void shootingReleasesDestroyedGrappleAndDropsLoot() {
        Run r=new Run(456);
        r.leftAim=0;
        hold(r,1,true,false,true);
        assertSame(r.target,r.left);
        Obj bike=r.left;
        assertEquals(BIKE,bike.type);
        assertEquals(2,bike.hp);
        hold(r,36,true,false,true);
        assertEquals(1,r.kills);
        assertFalse(r.objects.contains(bike));
        assertNotSame(bike,r.left);
        assertTrue(r.score>=125);
        int pickups=0;
        for(Obj obj:r.objects) if(obj.type==COIN || obj.type==MEDKIT) pickups++;
        assertEquals(4,pickups);
    }

    private static Run obstacle(int type,boolean jump,boolean duck) {
        Run r=new Run(11);
        r.objects.add(new Obj(type,0,5,0));
        for(int i=0;i<28;i++) r.step(1/60f,0,false,false,false,jump,duck,0);
        return r;
    }

    @Test public void obstacleTypesDemandDifferentReactions() {
        assertEquals(100,obstacle(BARRIER,true,false).hp);
        assertTrue(obstacle(BARRIER,false,true).hp<100);
        assertEquals(100,obstacle(GATE,false,true).hp);
        assertTrue(obstacle(GATE,true,false).hp<100);
        assertEquals(100,obstacle(BULLET,false,true).hp);
        assertTrue(obstacle(BULLET,false,false).hp<100);
    }

    @Test public void idleDeathIsTerminalAndNewRunResetsState() {
        Run r=new Run(8);
        for(int i=0;i<1200 && r.state!=DEAD;i++) {
            if(r.state==PICK) r.choose(0);
            r.step(.2f,0,false,false,false,false,false,0);
        }
        assertEquals(DEAD,r.state);
        float d=r.distance;
        hold(r,25,true,true,true);
        assertEquals(d,r.distance,0);
        Run reset=new Run(8);
        assertEquals(100,reset.hp);
        assertEquals(0,reset.score);
        for(int level:reset.levels) assertEquals(0,level);
    }

    @Test public void noSkippedCollisionsOnSlowFrame() {
        Run r=new Run(1);
        r.speed=49;
        r.objects.add(new Obj(BULLET,0,7,-13));
        r.step(.25f,0,false,false,false,false,false,0);
        assertEquals(92,r.hp);
    }

    @Test public void perksStackAndUnselectedChoicesHaveNoEffect() {
        Run r=new Run(1);
        r.choose(2);
        assertEquals(1,r.stage);
        for(int i=0;i<2;i++) {
            r.state=PICK;
            r.choices[1]=4;
            r.choose(-1);
            assertEquals(PICK,r.state);
            r.choose(1);
        }
        assertEquals(2,r.levels[4]);
        assertEquals(150,r.maxHp);
        assertEquals(150,r.hp);
        assertEquals(3,r.stage);
    }

    /** Exercise the production controls across every transition, without an invulnerable rider. */
    @Test public void seededRidesReachAndDefeatBossAtSeveralFrameRates() {
        for(int fps:new int[]{30,60,90}) {
            Run r=new Run(27);
            for(int frame=0;frame<fps*150 && r.state!=WON && r.state!=DEAD;frame++) {
                if(r.state==PICK) {
                    assertNotEquals(r.choices[0],r.choices[1]);
                    assertNotEquals(r.choices[1],r.choices[2]);
                    assertNotEquals(r.choices[0],r.choices[2]);
                    float distance=r.distance;
                    hold(r,2,true,true,true);
                    assertEquals(distance,r.distance,0);
                    r.choose(0);
                    continue;
                }
                boolean jump=false,duck=false;
                for(Obj o:r.objects) {
                    if(o.type==BARRIER && o.z>0 && o.z<r.speed*.4f) jump=true;
                    if(o.type==GATE && o.z>-.8f && o.z<r.speed*.3f) duck=true;
                    if(o.type==BULLET && o.z>-.8f && o.z<(r.speed+13)*.17f) duck=true;
                }
                boolean pull=r.charge<.97f;
                r.step(1f/fps,0,pull,pull,true,jump,duck,0);
                assertTrue(r.objects.size()<80);
                if(r.boss!=null) assertTrue(r.boss.z>5);
            }
            assertEquals("FPS="+fps,WON,r.state);
            assertEquals(5,r.stage);
            assertEquals(0,r.boss.hp);
            assertEquals(1,r.progress,0);
        }
    }
}
