package com.erul.fixcore.nac;

import com.gtnewhorizons.modularui.api.GlStateManager;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.opengl.GL11;

/** One reusable client texture per surface. No GL allocations on idle frames. */
final class NacAtlas {
    private DynamicTexture texture;
    private BufferedImage image;
    private String previous="";
    void update(CharSequence key,int width,int height,int scale,Consumer<Graphics2D> paint) {
        int w=width*scale,h=height*scale;
        boolean resized=image==null || image.getWidth()!=w || image.getHeight()!=h;
        if(resized) {
            if(texture!=null) texture.func_147631_c();
            image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            texture=new DynamicTexture(w,h);
        }
        if(resized || !previous.contentEquals(key)) {
            Graphics2D g=image.createGraphics();
            try {
                g.setComposite(AlphaComposite.Clear);
                g.fillRect(0,0,w,h);
                g.setComposite(AlphaComposite.SrcOver);
                g.scale(scale,scale);
                paint.accept(g);
            } finally { g.dispose(); }
            image.getRGB(0,0,w,h,texture.func_110565_c(),0,w);
            texture.func_110564_a();
            previous=key.toString();
        }
    }
    void bind() {
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE_MINUS_SRC_ALPHA);
        // Other GUIs and font renderers can bind a different texture between frames.
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D,texture.func_110552_b());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_LINEAR);
    }
    void draw(CharSequence key,int x,int y,int width,int height,int scale,Consumer<Graphics2D> paint) {
        update(key,width,height,scale,paint);
        bind();
        GlStateManager.color(1,1,1,1);
        Gui.func_146110_a(x,y,0,0,width,height,width,height);
        GlStateManager.color(1,1,1,1);
    }
}
