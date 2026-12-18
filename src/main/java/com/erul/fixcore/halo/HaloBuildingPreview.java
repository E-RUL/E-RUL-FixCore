package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.BUILD;
import static com.erul.fixcore.halo.Ability.SUPPLY;
import static org.lwjgl.opengl.GL11.GL_ALL_ATTRIB_BITS;
import static org.lwjgl.opengl.GL11.GL_BLEND;
import static org.lwjgl.opengl.GL11.GL_DEPTH_TEST;
import static org.lwjgl.opengl.GL11.GL_LIGHTING;
import static org.lwjgl.opengl.GL11.GL_LINES;
import static org.lwjgl.opengl.GL11.GL_LINE_SMOOTH;
import static org.lwjgl.opengl.GL11.GL_LINE_WIDTH;
import static org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.glBlendFunc;
import static org.lwjgl.opengl.GL11.glColor4f;
import static org.lwjgl.opengl.GL11.glDisable;
import static org.lwjgl.opengl.GL11.glEnable;
import static org.lwjgl.opengl.GL11.glLineWidth;
import static org.lwjgl.opengl.GL11.glPopAttrib;
import static org.lwjgl.opengl.GL11.glPushAttrib;

import java.util.List;
import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;

/** Client-side range preview for the ring's own building implementation. */
final class HaloBuildingPreview {
    private static final int QUERY_INTERVAL = 8;
    private static final int REPLY_TIMEOUT = 30;
    private static final int COUNT_LIFETIME = 24;
    private ItemStack requestedMaterial;
    private int x, y, z, side;
    private int sequence, lastQuery, count, countUntil;
    private boolean waiting;

    void reset() {
        requestedMaterial = null;
        waiting = false;
        count = 0;
        countUntil = 0;
    }

    void receive(ByteBuf reply, int tick) {
        if (!waiting || reply.readableBytes() < 10 || reply.readInt() != sequence) return;
        int available = reply.readInt();
        ItemStack material = ByteBufUtils.readItemStack(reply);
        if (InventorySupplier.sameMaterial(requestedMaterial, material)) {
            count = Math.max(0, Math.min(BuildingContext.MAX_BLOCKS, available));
            countUntil = tick + COUNT_LIFETIME;
        } else {
            count = 0;
        }
        waiting = false;
    }

    void render(EntityPlayerSP player, HaloClient client) {
        Minecraft mc = Minecraft.func_71410_x();
        Halo.Session session = Halo.session(player);
        MovingObjectPosition hit = mc.field_71476_x;
        if (session == null || !session.settings.usable(BUILD,player)
                || player.func_70093_af() || mc.field_71462_r != null || mc.field_71474_y.field_74319_N) {
            reset();
            return;
        }

        BuildingContext context = BuildingContext.create(player, session, hit);
        if (context == null) {
            reset();
            return;
        }
        ItemStack material = context.core == 2 ? null : InventorySupplier.material(context);
        int meCount = meCount(context, material, client);
        List<BuildingSnapshot> snapshots = new BuildingJob(context, material, meCount).snapshots();
        if (snapshots.isEmpty()) return;

        glPushAttrib(GL_ALL_ATTRIB_BITS);
        glDisable(GL_TEXTURE_2D);
        glDisable(GL_LIGHTING);
        glEnable(GL_BLEND);
        glEnable(GL_LINE_SMOOTH);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glLineWidth(1.7f);
        glColor4f(.55f, .92f, 1.0f, .9f);
        for (BuildingSnapshot snapshot : snapshots) {
            BuildingContext.Position position = snapshot.getPosition();
            AxisAlignedBB box = AxisAlignedBB.func_72330_a(position.x + .002, position.y + .002, position.z + .002,
                position.x + .998, position.y + .998, position.z + .998)
                .func_72325_c(-RenderManager.field_78725_b, -RenderManager.field_78726_c, -RenderManager.field_78723_d);
            RenderGlobal.func_147590_a(box, 0x7EEBFF);
        }
        glPopAttrib();
    }

    private int meCount(BuildingContext context, ItemStack material, HaloClient client) {
        if (context.core != 0 || material == null || !context.session.settings.on(SUPPLY)
                || context.player.field_71075_bZ.field_75098_d) {
            reset();
            return 0;
        }
        int tick = context.player.field_70173_aa;
        BuildingContext.Position origin = context.origin;
        int face = context.face.ordinal();
        if (!InventorySupplier.sameMaterial(requestedMaterial, material)
                || x != origin.x || y != origin.y || z != origin.z || side != face) {
            reset();
            requestedMaterial = material;
            x = origin.x;
            y = origin.y;
            z = origin.z;
            side = face;
        }
        int elapsed = tick - lastQuery;
        if (elapsed < 0 || elapsed >= (waiting ? REPLY_TIMEOUT : QUERY_INTERVAL)) {
            lastQuery = tick;
            waiting = true;
            client.send(Halo.BUILDING_SUPPLY_QUERY, x, y, z, side, ++sequence);
        }
        return tick < countUntil ? count : 0;
    }
}
