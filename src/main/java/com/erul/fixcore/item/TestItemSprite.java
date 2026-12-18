package com.erul.fixcore.item;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import javax.imageio.ImageIO;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.data.AnimationMetadataSection;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

/** Bake both icons into the normal item atlas, including the frames seen by quest and NEI renderers. */
@SideOnly(Side.CLIENT)
public final class TestItemSprite extends TextureAtlasSprite {
    private static final ResourceLocation SOURCE = new ResourceLocation("erulfixcore", "textures/items/test_item.png");
    private static final int SIZE = 128;
    private static final int FRAMES = 48;
    private static final double TURN = Math.PI * 2;
    private final boolean animated;

    private TestItemSprite(String name, boolean animated) {
        super(name);
        this.animated = animated;
    }

    static IIcon register(IIconRegister atlas, boolean animated) {
        String name = animated ? "erulfixcore:test_item_fx" : "erulfixcore:test_item";
        if (atlas instanceof TextureMap) {
            try {
                // Forge adds this method at launch, after the offline SRG compile step.
                TextureMap.class.getMethod("setTextureEntry", String.class, TextureAtlasSprite.class)
                    .invoke(atlas, name, new TestItemSprite(name, animated));
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Unable to register " + name, failure);
            }
        }
        return atlas.func_94245_a(name);
    }

    public boolean hasCustomLoader(IResourceManager resources, ResourceLocation location) {
        return true;
    }

    public boolean load(IResourceManager resources, ResourceLocation location) {
        try (InputStream input = resources.func_110536_a(SOURCE).func_110527_b()) {
            BufferedImage sprite = render(ImageIO.read(input), animated);
            AnimationMetadataSection animation = animated
                ? new AnimationMetadataSection(Collections.emptyList(), SIZE, SIZE, 1) : null;
            func_147964_a(new BufferedImage[] {sprite}, animation, false);
            return false;
        } catch (IOException failure) {
            throw new IllegalStateException("Unable to load " + SOURCE, failure);
        }
    }

    static BufferedImage render(BufferedImage source, boolean animated) {
        BufferedImage emblem = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = emblem.createGraphics();
        try {
            int pad = source.getWidth() / 20;
            BufferedImage cropped = source.getSubimage(pad, pad, source.getWidth()-2*pad, source.getHeight()-2*pad);
            graphics.drawImage(cropped.getScaledInstance(SIZE, SIZE, Image.SCALE_AREA_AVERAGING), 0, 0, null);
        } finally {
            graphics.dispose();
        }
        int frames = animated ? FRAMES : 1;
        BufferedImage result = new BufferedImage(SIZE, SIZE * frames, BufferedImage.TYPE_INT_ARGB);
        for (int y=0; y<SIZE; y++) for (int x=0; x<SIZE; x++) {
            int color = emblem.getRGB(x, y);
            // Key the supplied emblem's midnight background and keep a fine rim on light slots.
            int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
            int contrast = Math.max(Math.abs(red-17), Math.max(Math.abs(green-21), Math.abs(blue-29)));
            int alpha = Math.min(color >>> 24, Math.max(0, contrast-3)*10);
            int base = alpha << 24 | color & 0xffffff;
            // Shape the lighting in a 64-unit coordinate system independent of atlas resolution.
            double dx = (x + 0.5 - SIZE/2) * 64 / SIZE;
            double dy = (y + 0.5 - SIZE/2) * 64 / SIZE;
            double angle = Math.atan2(dx,-dy);
            double radius = Math.hypot(dx,dy);
            for (int frame=0; frame<frames; frame++) {
                int pixel = animated ? illuminate(base, angle, radius, TURN*frame/FRAMES) : base;
                result.setRGB(x, y + frame*SIZE, pixel);
            }
        }
        return result;
    }

    private static int illuminate(int color, double angle, double radius, double phase) {
        double pulse = 0.5 + 0.5*Math.cos(phase*2);
        double core = Math.exp(-radius*radius/38) * (0.50 + 0.50*pulse);
        double shine = Math.max(0,1-Math.abs(radius-32*(phase/Math.PI%1))/4) * 68;
        double opacity = Math.max((color >>> 24)/255.0, core*0.7);
        // Unroll each half of the orbit into a strip, with extra room behind the star.
        double distance = phase-angle;
        double along = (Math.IEEEremainder(distance-1, Math.PI)+1)*26;
        double across = radius-26;
        boolean white = Math.cos(distance-along/26) >= 0;
        double edge = meteor(along, across);
        double fade = Math.min(1, Math.max(0, (62-along)/38));
        double ink = Math.max(0, Math.min(1, edge*2 + 0.5)) * fade;
        double rim = Math.max(0, Math.min(1, edge + 1.05)) * fade * 0.75;
        double mask = ink + rim*(1-ink);
        double alpha = mask + opacity*(1-mask);
        if (alpha == 0) return 0;
        double light = 255 * (white ? ink : rim*(1-ink));
        double base = opacity*(1-mask);
        int r = channel((light + base*((color >> 16 & 255) + 185*core + shine))/alpha);
        int g = channel((light + base*((color >> 8 & 255) + 50*core + shine))/alpha);
        int b = channel((light + base*((color & 255) + 72*core + shine))/alpha);
        return channel(255*alpha) << 24 | r << 16 | g << 8 | b;
    }

    private static double meteor(double along, double across) {
        // A four-point glint and two hairline streaks tapering around the crest.
        double edge = star(along, across, 1.3);
        if (along <= 0) return edge;
        double tail = Math.max(0, 1-along/60);
        edge = Math.max(edge, 0.88*tail*tail - Math.abs(across));
        if (along < 40) {
            double split = 1 - along/40;
            edge = Math.max(edge, 0.34*split - Math.abs(across-along*0.1));
        }
        edge = Math.max(edge, star(along-9, across+2.7, 0.55));
        edge = Math.max(edge, star(along-20, across-3.7, 0.42));
        return Math.max(edge, star(along-31, across+1.9, 0.35));
    }

    private static double star(double x, double y, double size) {
        double major = Math.max(Math.abs(x), Math.abs(y));
        double minor = Math.min(Math.abs(x), Math.abs(y));
        return size - 0.27*major - minor*(1 + major/size);
    }

    private static int channel(double value) {
        return (int)Math.min(255, value);
    }
}
