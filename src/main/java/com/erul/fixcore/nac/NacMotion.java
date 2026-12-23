package com.erul.fixcore.nac;

import com.gtnewhorizons.modularui.api.GlStateManager;
import com.gtnewhorizons.modularui.api.drawable.ItemDrawable;
import com.gtnewhorizons.modularui.api.widget.Widget;
import java.awt.Graphics2D;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

/** Client renderer. Navigation and hit testing always operate on the current page. */
final class NacMotion {
    private static final int TREE=8,HOST=12;
    private static final int[] DEPTH={0,1,1,2,3,1,1,3,1,2,2,2,1,1,1,1};
    private static final float RIGHT=650, BOTTOM=552;
    private static final class Layer {
        final NacAtlas atlas=new NacAtlas();
        final NacAtlas nodes=new NacAtlas();
        int page;
        float dx,dy,opacity,weight;
        float startX,startY,startOpacity,startWeight;
        void freeze() {
            startX=dx; startY=dy; startOpacity=opacity; startWeight=weight;
        }
    }
    // Retain the visible mix during rapid navigation. No framebuffer readback or queued clicks.
    private final Layer[] layers={new Layer(),new Layer(),new Layer()};
    private int count,page=-1,node=-1,scale;
    private Object owner;
    private long started;
    private int duration;
    private float fromX,fromY,left,top,tab,tabStart,tabEnd;
    private static float ease(float t) {
        t=Math.max(0,Math.min(1,t));
        return t*t*(3-2*t);
    }
    private void begin(int next,int focus) {
        boolean detail=next==TREE && page==TREE;
        boolean tabs=next>=HOST && page>=HOST;
        int direction=Integer.compare(DEPTH[next],DEPTH[page]);
        left=detail?314:16;
        top=detail?124:tabs?138:86;
        duration=detail?130:tabs?175:direction<0?145:165;
        fromX=detail?Math.signum(focus-node)*16:direction==0?Math.signum(next-page)*46:0;
        fromY=direction*24;
        tabStart=tab;
        for(int i=0;i<count;i++) layers[i].freeze();
        // The oldest snapshot has the least remaining influence on a third interruption.
        Layer spare=layers[layers.length-1];
        for(int i=layers.length-1;i>0;i--)layers[i]=layers[i-1];
        layers[0]=spare;
        count=Math.min(count+1,layers.length);
    }
    private void advance(float t) {
        Layer active=layers[0];
        float move=1-(1-t)*(1-t);
        active.dx=fromX*(1-move);active.dy=fromY*(1-move);
        active.opacity=ease(t/.94f);
        active.weight=ease(t);
        tab=tabStart+(tabEnd-tabStart)*ease(t);
        for(int i=1;i<count;i++) {
            Layer old=layers[i];
            old.dx=old.startX-fromX*.62f*ease(t);
            old.dy=old.startY-fromY*.62f*ease(t);
            old.opacity=old.startOpacity*(1-ease(t/.96f));
            old.weight=old.startWeight*(1-active.weight);
        }
        if(t>=1) count=1;
    }
    void draw(Object view,int next,int focus,CharSequence key,float x,float y,int width,int height,
              int factor,Consumer<Graphics2D> paint,Consumer<Graphics2D> nodes) {
        boolean reset=owner!=view || factor!=scale;
        boolean change=!reset && (page!=next || next==TREE && node!=focus);
        if(reset) {
            count=1;owner=view;scale=factor;started=0;duration=1;fromX=fromY=0;
        } else if(change) begin(next,focus);
        tabEnd=next>=HOST?101+155*(next-HOST):0;
        if(reset || page<HOST || next<HOST) tabStart=tabEnd;
        page=next;node=focus;
        layers[0].page=next;
        layers[0].atlas.update(key,width,height,factor,paint);
        if(nodes!=null) layers[0].nodes.update(key,282,418,Math.max(1,(factor+1)/2),nodes);
        // Start only after the new page has been rasterized and uploaded.
        long now=System.nanoTime();
        if(change) started=now;
        float t=count==1?1:Math.min(1,(now-started)/(duration*1000000f));
        advance(t);
        boolean alpha=GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(Math.round(x),Math.round(y),0);
            GlStateManager.scale(width/666f,height/640f,1);
            GlStateManager.disableAlpha();
            layers[0].atlas.bind();
            texture(0,0,666,640,0,0,1);
            if(count>1) {
                // Keep the cut corners, frame and navigation stationary while the body moves.
                for(int i=1;i<count;i++) {
                    Layer old=layers[i];
                    old.atlas.bind();
                    texture(0,0,666,640,0,0,old.weight);
                }
                paper(left,top,RIGHT,BOTTOM,1);
                for(int i=count-1;i>=0;i--) {
                    Layer l=layers[i];
                    if(l.opacity<=0)continue;
                    l.atlas.bind();
                    texture(left+Math.max(0,l.dx),top+Math.max(0,l.dy),
                        RIGHT+Math.min(0,l.dx),BOTTOM+Math.min(0,l.dy),l.dx,l.dy,l.opacity);
                    if(left==16) body(l,now,l.dx,l.dy,l.opacity);
                }
            }
            if(count==1 || left!=16) body(layers[0],now,0,0,1);
            float stars=0;
            for(int i=0;i<count;i++) if(layers[i].page==0 || layers[i].page==HOST) stars+=layers[i].weight;
            NacOrbit.header(now,Math.min(1,stars));
            if(next>=HOST) {
                GlStateManager.disableTexture2D();
                GlStateManager.color(.68f,.47f,.16f,1);
                quad(tab-38,135,tab+38,137,0,0);
                GlStateManager.enableTexture2D();
            }
        } finally {
            GlStateManager.color(1,1,1,1);
            if(alpha) GlStateManager.enableAlpha();
            GlStateManager.popMatrix();
        }
    }
    private static void body(Layer layer,long now,float dx,float dy,float opacity) {
        if(layer.page==0) NacOrbit.home(now,dx,dy,opacity);
        if(layer.page==TREE) {
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(dx,dy,0);
                NacOrbit.research(now,opacity);
                layer.nodes.bind();
                GlStateManager.color(1,1,1,opacity);
                NacOrbit.sprite(165,334,141,209);
            } finally {GlStateManager.popMatrix();}
        }
    }
    private static void paper(float x,float y,float r,float b,float opacity) {
        GlStateManager.disableTexture2D();
        GlStateManager.color(252/255f,251/255f,248/255f,opacity);
        quad(x,y,r,b,0,0);
        GlStateManager.enableTexture2D();
    }
    private static void texture(float x,float y,float r,float b,float dx,float dy,float opacity) {
        GlStateManager.color(1,1,1,opacity);
        quad(x,y,r,b,dx,dy);
    }
    private static void quad(float x,float y,float r,float b,float dx,float dy) {
        float u=(x-dx)/666,v=(y-dy)/640,u1=(r-dx)/666,v1=(b-dy)/640;
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(u,v1);GL11.glVertex2f(x,b);
        GL11.glTexCoord2f(u1,v1);GL11.glVertex2f(r,b);
        GL11.glTexCoord2f(u1,v);GL11.glVertex2f(r,y);
        GL11.glTexCoord2f(u,v);GL11.glVertex2f(x,y);
        GL11.glEnd();
    }

    void material(Widget slot,ItemDrawable item,float partial) {
        Layer current=layers[0];
        if(current.opacity<.05f)return;
        int side=Math.min(slot.getSize().width,slot.getSize().height);
        int size=Math.round(side*.8f);
        float dx=current.dx*side/51f,dy=current.dy*side/51f;
        int x=slot.getAbsolutePos().x+Math.round(dx),y=slot.getAbsolutePos().y+Math.round(dy);
        // A few GT items draw a glow well outside their nominal item rectangle.
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        GlStateManager.pushMatrix();
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(x*scale,Minecraft.func_71410_x().field_71440_d-(y+side)*scale,side*scale,side*scale);
            float inset=(side-size)*.5f;
            GlStateManager.translate(dx+inset,dy+inset,0);
            item.draw(0,0,size,size,partial);
            if(current.opacity<1) {
                GlStateManager.enableBlend();
                GlStateManager.blendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE_MINUS_SRC_ALPHA);
                paper(-inset,-inset,side-inset,side-inset,1-current.opacity);
            }
        } finally {
            GlStateManager.color(1,1,1,1);
            GlStateManager.popMatrix();
            GL11.glPopAttrib();
        }
    }
}
