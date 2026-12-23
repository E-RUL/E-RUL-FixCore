package com.erul.fixcore.nac;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import org.lwjgl.opengl.GL11;

/** One client-only target, automatically invalidated on world change or timeout. */
public final class RoomLocator {
    private static World world;
    private static long until;
    private static int x,y,z;
    static void highlight(String location) {
        Minecraft mc=Minecraft.func_71410_x();
        if(location.isEmpty() || mc.field_71439_g==null) return;
        String[] parts=location.split(",");
        x=Integer.parseInt(parts[0]); y=Integer.parseInt(parts[1]); z=Integer.parseInt(parts[2]);
        world=mc.field_71441_e;
        until=System.nanoTime()+15000000000L;
        mc.field_71439_g.func_71053_j();
    }
    @SubscribeEvent public void draw(RenderWorldLastEvent event) {
        if(world==null) return;
        Minecraft mc=Minecraft.func_71410_x();
        if(world!=mc.field_71441_e || System.nanoTime()-until>=0) { world=null; return; }
        EntityLivingBase eye=mc.field_71451_h;
        if(eye==null) return;
        double t=event.partialTicks;
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT|GL11.GL_CURRENT_BIT|GL11.GL_LINE_BIT|GL11.GL_DEPTH_BUFFER_BIT);
        try {
            GL11.glTranslated(x-eye.field_70142_S-(eye.field_70165_t-eye.field_70142_S)*t,
                y-eye.field_70137_T-(eye.field_70163_u-eye.field_70137_T)*t,
                z-eye.field_70136_U-(eye.field_70161_v-eye.field_70136_U)*t);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDepthMask(false);
            GL11.glLineWidth(3f);
            GL11.glColor3f(.1f,1f,.95f);
            GL11.glBegin(GL11.GL_LINES);
            for(int i=0;i<8;i++) for(int axis=1;axis<=4;axis*=2) if((i&axis)==0) {
                corner(i); corner(i|axis);
            }
            GL11.glVertex3d(.5,1.2,.5); GL11.glVertex3d(.5,2.8,.5);
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }
    private static void corner(int bits) {
        GL11.glVertex3d((bits&1)==0?-.06:1.06,(bits&2)==0?-.06:1.06,(bits&4)==0?-.06:1.06);
    }
}
