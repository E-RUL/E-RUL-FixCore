package com.erul.fixcore.nac;

import com.gtnewhorizons.modularui.api.GlStateManager;
import java.awt.Color;
import java.awt.RadialGradientPaint;
import org.lwjgl.opengl.GL11;

/** Tiny reusable sprites, in PanelCanvas design coordinates. The page atlas stays static. */
final class NacOrbit {
    private static final NacAtlas WIRE=new NacAtlas(),LIGHT=new NacAtlas();
    private static final int[] X={302,348,389,431,478,522},Y={61,28,50,41,70,29};
    private static final double TURN=2*Math.PI;
    private static final long START=System.nanoTime();

    private static void light() {
        LIGHT.update("light",32,32,2,g->{
            g.setPaint(new RadialGradientPaint(16,16,16,new float[]{0,.22f,.32f,.5f,1},
                new Color[]{Color.WHITE,Color.WHITE,new Color(255,255,255,140),
                    new Color(255,255,255,64),new Color(255,255,255,0)}));
            g.fillRect(0,0,32,32);
        });
        LIGHT.bind();
    }
    static void header(long now,float header) {
        double sec=(now-START)*1e-9;
        if(header>0) {
            light();
            for(int i=1;i<5;i++) {
                float pulse=(float)(.5+.5*Math.sin(sec*2.6-i*1.7));
                gold(X[i],Y[i],4+pulse*3,header*(.18f+.5f*pulse));
            }
            // A short fading tail follows the same polyline as the printed constellation.
            for(int i=10;i>=0;i--) {
                double u=(sec%5)*1.25-i*.047;
                if(u<0 || u>=5) continue;
                int j=(int)u;
                double t=u-j;
                float strength=(float)((1-i/11f)*Math.min(1,Math.min(u,5-u)*4));
                gold(X[j]+t*(X[j+1]-X[j]),Y[j]+t*(Y[j+1]-Y[j]),i==0?7:3,header*strength);
            }
        }
        if(header<1) wheel(sec,448,40,.66f,1-header);
    }
    static void home(long now,float dx,float dy,float opacity) {
        wheel((now-START)*1e-9,495+dx,166+dy,.85f,opacity);
    }
    private static void wheel(double sec,float cx,float cy,float scale,float body) {
        WIRE.update("wire",120,120,2,PanelCanvas::rotatingWire);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(cx,cy,0);
            WIRE.bind();
            GlStateManager.color(1,1,1,body);
            GL11.glRotatef((float)(sec%36*10),0,0,1);
            sprite(0,0,60*scale);
        } finally {GlStateManager.popMatrix();}
        light();
        float pulse=(float)(.5+.5*Math.sin(sec*TURN/3.2));
        GlStateManager.color(1,.24f,.23f,body*(.08f+.32f*pulse));
        sprite(cx,cy,(13+pulse*6)*scale);
        planet(155,35,-19,sec*TURN/12,cx,cy,scale,body);
        planet(130,45,27,2.35-sec*TURN/16,cx,cy,scale,body);
        planet(44,94,32,4+sec*TURN/10,cx,cy,scale,body);
    }
    private static void planet(int a,int b,int tilt,double phase,float cx,float cy,float scale,float opacity) {
        double t=Math.toRadians(tilt),x=scale*a*Math.cos(phase),y=scale*b*Math.sin(phase);
        double px=x*Math.cos(t)-y*Math.sin(t),py=x*Math.sin(t)+y*Math.cos(t);
        boolean header=cy==40;
        double edge=header?Math.min(Math.min(px+153,80-px),37-Math.abs(py)):
            Math.min(Math.min(px+134,145-px),Math.min(69-Math.abs(py),py+cy-86));
        if(edge<=9)return;
        float alpha=opacity*(float)Math.min(1,(edge-9)/6);
        GlStateManager.color(.68f,.43f,.11f,alpha);
        sprite(px+cx,py+cy,9);
        GlStateManager.color(1,.95f,.69f,alpha);
        sprite(px+cx-.6,py+cy-.7,4);
    }
    // The orbits are anchored to the viewport. Only the transparent node layer scrolls.
    static void research(long now,float opacity) {
        double sec=(now-START)*1e-9;
        light();
        for(int i=0;i<70;i+=5) {
            float pulse=(float)(.5+.5*Math.sin(sec*2+i*1.4));
            double x=26+i*91%276,y=127+i*125%400;
            if(x>31 && x<291 && y>132) gold(x,y,3+pulse*3,opacity*.55f*pulse);
        }
        track(136,146,0,sec*TURN/18,opacity);
        track(94,164,49,1-sec*TURN/13,opacity);
        track(94,164,-49,3+sec*TURN/15,opacity);
    }
    private static void track(int a,int b,int angle,double phase,float opacity) {
        double t=Math.toRadians(angle),c=Math.cos(t),s=Math.sin(t);
        for(int i=9;i>=0;i--) {
            double u=phase-(angle==49?-1:1)*.021*i;
            double x=a*Math.cos(u),y=b*Math.sin(u);
            double px=164+x*c-y*s,py=(angle==0?292:290)+x*s+y*c;
            float fade=(float)Math.min(1,Math.min(px-30,292-px)/8);
            if(fade>0) gold(px,py,i==0?6:3,opacity*fade*(i==0?.92f:.52f-i*.05f));
        }
    }
    private static void gold(double x,double y,float r,float alpha) {
        GlStateManager.color(1,.65f,.08f,alpha);
        sprite(x,y,r);
    }
    private static void sprite(double x,double y,float r) {
        sprite(x,y,r,r);
    }
    static void sprite(double x,double y,float r,float h) {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0,1);GL11.glVertex2d(x-r,y+h);
        GL11.glTexCoord2f(1,1);GL11.glVertex2d(x+r,y+h);
        GL11.glTexCoord2f(1,0);GL11.glVertex2d(x+r,y-h);
        GL11.glTexCoord2f(0,0);GL11.glVertex2d(x-r,y-h);
        GL11.glEnd();
    }
}
