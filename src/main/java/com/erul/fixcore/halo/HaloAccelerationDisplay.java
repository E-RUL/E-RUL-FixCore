/*
 * Adapted from TenkeiTech 1.1.7 UniversalWandAccelerationRenderer for FixCore's Halo channel.
 * SPDX-FileCopyrightText: 2026 TenkeiTech
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.HaloAcceleration.SHORT_DURATION;
import static com.erul.fixcore.halo.HaloAcceleration.SYNC_INTERVAL;
import static org.lwjgl.opengl.GL11.*;

import com.erul.fixcore.halo.HaloAcceleration.Target;
import io.netty.buffer.ByteBuf;
import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/** The client tick thread owns this cache. A missed removal expires after three heartbeats. */
final class HaloAccelerationDisplay {
    private final Map<Target, Display> displays = new HashMap<>();

    void clear() {
        displays.clear();
    }

    void receive(ByteBuf packet, EntityPlayerSP player) {
        if (packet.readableBytes() != 25) return;
        Target target = new Target(packet.readInt(), packet.readInt(), packet.readInt(), packet.readInt());
        if (target.dimension != player.field_71093_bK) return;
        int rate = packet.readInt();
        int remaining = packet.readInt();
        boolean throttled = packet.readBoolean();
        if (rate <= 0 || remaining == 0 || remaining < -1 || remaining > SHORT_DURATION) {
            displays.remove(target);
            return;
        }
        displays.put(target, new Display(rate, remaining, throttled, player.field_70173_aa));
    }

    void expire(int tick) {
        if (displays.isEmpty()) return;
        displays.values().removeIf(display -> {
            int age = tick - display.received;
            return age >= 3 * SYNC_INTERVAL || (display.remaining > 0 && age >= display.remaining);
        });
    }

    void render(Minecraft mc, int tick, float partial) {
        World world = mc.field_71441_e;
        if (displays.isEmpty() || world == null || mc.field_71451_h == null) return;
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        try {
            glDisable(GL_LIGHTING);
            glEnable(GL_DEPTH_TEST);
            glDepthMask(false);
            glDisable(GL_CULL_FACE);
            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            glLineWidth(2);
            float hue = ((tick % 400) + partial) * .0075f;
            for (Map.Entry<Target, Display> entry : displays.entrySet()) {
                Target target = entry.getKey();
                if (!target.near(mc.field_71451_h)
                        || !world.func_72863_F().func_73149_a(target.x >> 4, target.z >> 4)
                        || world.func_147437_c(target.x, target.y, target.z)) continue;
                Display display = entry.getValue();
                float left = display.remaining - (tick - display.received) - partial;
                if (display.remaining > 0 && left <= 0) continue;
                glPushMatrix();
                try {
                    double x = target.x + .5 - RenderManager.field_78725_b;
                    double y = target.y + .5 - RenderManager.field_78726_c;
                    double z = target.z + .5 - RenderManager.field_78723_d;
                    glTranslated(x, y, z);
                    frame(hue);
                    for (ForgeDirection face : ForgeDirection.VALID_DIRECTIONS) {
                        // The first-person eye only sees faces on its side of each plane.
                        if (mc.field_71474_y.field_74320_O == 0
                                && x * face.offsetX + y * face.offsetY + z * face.offsetZ >= -.5) continue;
                        display.drawFace(mc.field_71466_p, face, left);
                    }
                } finally {
                    glPopMatrix();
                }
            }
        } finally {
            glPopAttrib();
        }
    }

    private static void frame(float hue) {
        glDisable(GL_TEXTURE_2D);
        glBegin(GL_LINES);
        float edge = .506f;
        for (int a = -1; a <= 1; a += 2) {
            for (int b = -1; b <= 1; b += 2) {
                float u = a * edge, v = b * edge;
                float phase = hue + (a + b) * .06f;
                edgeColor(phase);
                glVertex3f(-edge, u, v);
                glVertex3f(edge, u, v);
                edgeColor(phase + 1f / 3);
                glVertex3f(u, -edge, v);
                glVertex3f(u, edge, v);
                edgeColor(phase + 2f / 3);
                glVertex3f(u, v, -edge);
                glVertex3f(u, v, edge);
            }
        }
        glEnd();
    }

    private static void edgeColor(float hue) {
        int rgb = Color.HSBtoRGB(hue, .9f, 1);
        glColor3f((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
    }

    private static final class Display {
        final int remaining, received, color;
        final String speed;
        private int seconds;
        private String duration = "永久";

        Display(int rate, int remaining, boolean throttled, int received) {
            this.remaining = remaining;
            this.received = received;
            speed = "×" + rate;
            color = throttled ? 0xff88aa88 : remaining < 0 ? 0xffffa60d : 0xff33d9ff;
        }

        void drawFace(FontRenderer font, ForgeDirection face, float left) {
            glPushMatrix();
            try {
                if (face.offsetY != 0) glRotatef(-90 * face.offsetY, 1, 0, 0);
                else if (face.offsetX != 0) glRotatef(90 * face.offsetX, 0, 1, 0);
                else if (face == ForgeDirection.NORTH) glRotatef(180, 0, 1, 0);
                glTranslatef(0, 0, .506f);
                glScalef(.02f, -.02f, .02f);
                int fill = 36;
                if (remaining > 0) {
                    int current = (int) Math.ceil(left / 20);
                    if (seconds != current) {
                        seconds = current;
                        duration = seconds + " 秒";
                    }
                    fill = Math.round(36 * left / SHORT_DURATION);
                }
                HaloRenderer.rect(-18, -13, 36, 25, 0xb0101920);
                HaloRenderer.rect(-18, 12, 36, 3, 0xf2303030);
                HaloRenderer.rect(-18, 12, fill, 3, color);
                glEnable(GL_TEXTURE_2D);
                glColor4f(1, 1, 1, 1);
                font.func_78276_b(speed, -font.func_78256_a(speed) / 2, -10, 0xffffffff);
                font.func_78276_b(duration, -font.func_78256_a(duration) / 2, 1, color);
            } finally {
                glPopMatrix();
            }
        }
    }
}
