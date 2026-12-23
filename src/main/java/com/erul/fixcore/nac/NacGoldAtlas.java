package com.erul.fixcore.nac;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.IBlockAccess;
import org.apache.logging.log4j.LogManager;

/** The CTM renderer owns edge selection. Substitute its final sprite, never the input to CTM. */
public final class NacGoldAtlas extends TextureAtlasSprite {
    private static final String CTM="mcpatcher/ctm/blockcasings12/nanochipmeshinterfacecasing/";
    private static volatile Map<String,NacGoldAtlas> sprites=java.util.Collections.emptyMap();
    private static Block casing,dispatch;
    private final ResourceLocation source;
    private boolean loaded;

    private NacGoldAtlas(String id,ResourceLocation source) {
        super("erulfixcore:nac_gold/"+id);
        this.source=source;
    }
    static void register(IIconRegister icons) {
        if(!(icons instanceof TextureMap)) return;
        Map<String,NacGoldAtlas> next=new HashMap<>();
        try {
            Method add=TextureMap.class.getMethod("setTextureEntry",String.class,TextureAtlasSprite.class);
            for(int i=0;i<47;i++) {
                String path=CTM+i+".png";
                NacGoldAtlas tile=new NacGoldAtlas("mesh_"+i,new ResourceLocation("gregtech",path));
                add.invoke(icons,tile.func_94215_i(),tile);
                next.put("gregtech:"+path,tile);
                next.put("gregtech:"+CTM+i,tile);
            }
            for(String name:new String[]{"iconsets/NANOCHIP_MESH_INTERFACE_CASING",
                    "iconsets/NANOCHIP_FIREWALL_PROJECTION_CASING","iconsets/NANOCHIP_FIREWALL_PROJECTION_CASING_TOP",
                    "nac_dispatch","nac_dispatch_side","nac_dispatch_top","nac_dispatch_base","nac_dispatch_rear"}) {
                String mod=name.startsWith("iconsets/")?"gregtech":"erulfixcore";
                NacGoldAtlas tile=new NacGoldAtlas(name,new ResourceLocation(mod,"textures/blocks/"+name+".png"));
                add.invoke(icons,tile.func_94215_i(),tile);
                next.put(mod+":"+name,tile);
            }
            casing=gregtech.api.GregTechAPI.sBlockCasings12;
            dispatch=NacModule.block;
            sprites=next;
        } catch(ReflectiveOperationException e) {
            sprites=java.util.Collections.emptyMap();
            LogManager.getLogger("erulfixcore").warn("NAC gold atlas unavailable",e);
        }
    }
    public boolean hasCustomLoader(IResourceManager resources,ResourceLocation location) { return true; }
    public boolean load(IResourceManager resources,ResourceLocation location) {
        try(InputStream input=resources.func_110536_a(source).func_110527_b()) {
            BufferedImage src=ImageIO.read(input);
            if(src==null || src.getWidth()!=src.getHeight()) return true;
            int side=src.getWidth();
            BufferedImage dst=new BufferedImage(side,side,BufferedImage.TYPE_INT_ARGB);
            for(int v=0;v<side;v++) for(int u=0;u<side;u++) dst.setRGB(u,v,gold(src.getRGB(u,v)));
            func_147964_a(new BufferedImage[]{dst},null,false);
            loaded=true;
            return false;
        } catch(IOException e) {
            LogManager.getLogger("erulfixcore").warn("Using original NAC sprite for {}",source);
            return true;
        }
    }
    // Split the original cyan ramp into bronze shadows, gold traces and light ivory tips.
    static int gold(int pixel) {
        int r=pixel>>16&255,g=pixel>>8&255,b=pixel&255;
        int hi=Math.max(g,b),chroma=hi-r;
        if(chroma<19 || Math.min(g,b)<=r+9 || chroma*6<hi || hi<34) return pixel;
        int mid=r+chroma*(g>=b?68:78)/100;
        return (pixel&0xff000000)|(hi<<16)|(mid<<8)|r;
    }
    public static IIcon resolve(IIcon original,Block block,IBlockAccess view,int x,int y,int z) {
        if((block!=casing && block!=dispatch) || original==null || !NacGoldArea.contains(view,x,y,z)) return original;
        NacGoldAtlas tile=sprites.get(original.func_94215_i());
        return tile!=null && tile.loaded?tile:original;
    }
}
