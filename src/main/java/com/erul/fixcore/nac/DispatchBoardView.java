package com.erul.fixcore.nac;

import codechicken.nei.PositionedStack;
import codechicken.nei.guihook.GuiContainerManager;
import codechicken.nei.recipe.GuiRecipe;
import codechicken.nei.recipe.TemplateRecipeHandler;
import com.gtnewhorizons.modularui.api.GlStateManager;
import codechicken.nei.item.ItemFluidDisplay;
import gregtech.nei.GTNEIDefaultHandler.CachedDefaultRecipe;
import gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;
import java.awt.Point;
import com.erul.fixcore.nac.DispatchBoard.Feed;
import com.erul.fixcore.nac.DispatchBoard.Panel;

/** NAC production map only. The circuit traces are decor, every icon is an NEI stack. */
final class DispatchBoardView {
    private static final int BASE=0xfcfcfa, INK=0x202c38, EDGE=0xd9c9a9, BRIGHT=0x805916,
        AMBER=0xad243e, TYPE=0x171d26, DIM=0x525e6c, MINT=0x805916, LINE=0xb48639;
    private static final int CX=122, CY=132;

    static void position(DispatchBoard board,CachedDefaultRecipe cached) {
        for(int i=0;i<cached.mInputs.size();i++) {
            PositionedStack stack=cached.mInputs.get(i);
            Feed f=board.feeds.get(i);
            stack.relx=f.x;
            stack.rely=f.y;
        }
        cached.mOutputs.set(0,new Product(cached,cached.mOutputs.get(0).items));
    }
    // PositionedStack normally centers a 16px icon even when its hit area is enlarged.
    private static final class Product extends FixedPositionedStack {
        Product(CachedDefaultRecipe cached,ItemStack[] choices) {
            super(cached,choices,true,CX-16,CY-16,false);
            width=height=32;
        }
        @Override public void draw(int mouseX,int mouseY) {
            // RecipeWidget checks matrix depth across the entire stack list, including
            // inside drawItem. Apply the exact inverse without adding a stack level.
            GL11.glScalef(2,2,1);
            try { GuiContainerManager.drawItem(relx/2,rely/2,item); }
            finally { GL11.glScalef(0.5f,0.5f,1); }
        }
    }
    // Read the hovered slot only for the circuit traces. NEI owns every tooltip.
    private static int hovered(CachedDefaultRecipe cached) {
        if(!(Minecraft.func_71410_x().field_71462_r instanceof GuiRecipe)) return -1;
        GuiRecipe<?> gui=(GuiRecipe<?>)Minecraft.func_71410_x().field_71462_r;
        if(!(gui.getHandler() instanceof TemplateRecipeHandler)) return -1;
        TemplateRecipeHandler handler=(TemplateRecipeHandler)gui.getHandler();
        for(int page:gui.getRecipeIndices()) if(handler.arecipes.get(page)==cached)
            return hovered(gui,page,cached.mInputs);
        return -1;
    }
    private static int hovered(GuiRecipe<?> gui,int page,java.util.List<PositionedStack> inputs) {
        Point mouse=gui.getRecipeMousePosition(page);
        for(int i=0;i<inputs.size();i++) {
            PositionedStack s=inputs.get(i);
            if(mouse.x>=s.relx && mouse.x<s.relx+s.width && mouse.y>=s.rely && mouse.y<s.rely+s.height
                    && gui.isMouseOver(s,page)) return i;
        }
        return -1;
    }
    static void draw(DispatchBoard board,CachedDefaultRecipe cached) {
        int index=hovered(cached);
        Feed focus=index<0?null:board.feeds.get(index);
        GlStateManager.disableDepth();
        try {
            header(board);
            for(Panel p:board.panels) trace(p,p.active(focus)?AMBER:LINE);
            for(Panel p:board.panels) panel(p,focus);
            if(board.optics) {
                path(0xad873f,167,172,158,172,158,146,151,146);
                pin(151,146,MINT);
                center(196,168,"光学优化",MINT);
            }
            core(cached.mOutputs.get(0).item,focus==null?BRIGHT:AMBER);
            footer(focus);
        } finally {
            GlStateManager.enableDepth();
            GlStateManager.color(1,1,1,1);
        }
    }
    private static void header(DispatchBoard board) {
        stroke(0,0,244,268,0xbe9957,BASE);
        rect(10,26,224,1,EDGE);
        rect(10,26,25,1,BRIGHT);
        PanelCanvas.emblem();
        text(35,10,board.title,TYPE);
        text(232-width(board.reward),10,board.reward,MINT);
        for(int i=13;i<236;i+=12) for(int j=33;j<239;j+=12) rect(i,j,1,1,0xeee9df);
    }
    static void research(CachedDefaultRecipe cached) {
        NacUpgrades.Node n=NacUpgrades.Node.PATH[cached.mRecipe.mSpecialValue-1];
        GlStateManager.disableDepth();
        try {
            String[] names=new String[3];
            int[] counts=new int[3];
            for(int i=0;i<3;i++) {
                ItemStack item=cached.mInputs.get(i).item;
                names[i]=net.minecraft.util.EnumChatFormatting.func_110646_a(item.func_82833_r());
                counts[i]=item.field_77994_a;
            }
            PanelCanvas.research(n,names,counts);
        } finally {
            GlStateManager.enableDepth();
            GlStateManager.color(1,1,1,1);
        }
    }
    private static void trace(Panel panel,int c) {
        int x=panel.x+panel.w/2,y=panel.y+panel.h/2;
        switch(panel.port) {
            case TOP: path(c,x,y,x,112); break;
            case TOP_LEFT: case TOP_RIGHT:
                int end=x==CX?CX:x<CX?112:132;
                path(c,x,y,x,95,end,95,end,114);
                pin(x,95,c);
                break;
            case RIGHT:
                path(c,x,y,154,y,154,132,142,132);
                break;
            case LEFT:
                int sign=x<CX?-1:1;
                path(c,x,CY,CX+20*sign,CY);
                for(int i=0;i<4;i++) rect(CX+sign*(26+i),CY-i,1,i*2+1,c);
                break;
            case LOWER_RIGHT: path(c,x,y,154,y,154,142,141,142); break;
            case LOWER_LEFT: path(c,x,y,x,181,86,181,86,147,102,147); pin(86,181,c); break;
            case BOTTOM:
                int via=x>CX?154:85;
                path(c,x,y,x,179,via,179,via,147,x>CX?142:102,147);
                pin(via,179,c);
                break;
        }
    }
    private static void panel(Panel panel,Feed focus) {
        boolean active=panel.active(focus);
        int x=panel.x,y=panel.y,w=panel.w,h=panel.h;
        cut(x,y,w,h,active?0xf9ebd2:0xf3f2ee);
        int titleColor=active?AMBER:0x26303b;
        if(h==22) fit(x+7,y+7,panel.title,titleColor,w-29,false);
        else fit(x+w/2,y+5,panel.title,titleColor,w-4,true);
        if(active) { rect(x+4,y,w-8,1,AMBER); rect(x+4,y+h-1,w-8,1,AMBER); }
        for(Feed f:panel.feeds) {
            int edge=f==focus?AMBER:f.fluid?0x92acbd:0xc6a360;
            border(f.x-1,f.y-1,18,18,edge,f.fluid?0x354457:0x303b45);
            if(f.fluid) rect(f.x,f.y,4,1,0x97e1ff);
        }
    }
    private static void core(ItemStack product,int c) {
        for(int i=-12;i<16;i+=6) {
            rect(CX+i-1,CY-24,3,4,c); rect(CX+i-1,CY+21,3,4,c);
            rect(CX-24,CY+i-1,4,3,c); rect(CX+21,CY+i-1,4,3,c);
        }
        stroke(CX-21,CY-21,43,43,c,0xe2cfaa);
        stroke(CX-18,CY-18,37,37,0xbf9954,INK);
        rect(CX-34,CY+27,69,13,BASE);
        fit(CX,CY+29,product.func_82833_r(),TYPE,69,true);
    }
    private static void footer(Feed focus) {
        rect(10,239,224,1,EDGE);
        rect(209,239,25,1,focus==null?BRIGHT:AMBER);
        if(focus!=null) {
            fit(CX,249,focus.detail,TYPE,222,true);
            return;
        }
        text(14,249,"Shift + 滚轮",BRIGHT);
        text(78,249,"切换原料",DIM);
        rect(130,248,1,10,EDGE);
        text(149,249,"+  写入样板",MINT);
    }
    // NEI's default fluid counts can disappear against very bright liquids. Cover
    // the existing digits and use a high-contrast label, retaining the exact amount.
    static void fluidAmounts(CachedDefaultRecipe cached) {
        GlStateManager.disableDepth();
        try {
            for(PositionedStack s:cached.mInputs) {
                if(!(s.item.func_77973_b() instanceof ItemFluidDisplay)) continue;
                long amount=((ItemFluidDisplay)s.item.func_77973_b()).getAmountLong(s.item);
                String label=amount>=1000 && amount%1000==0?amount/1000+"k":Long.toString(amount);
                rect(s.relx,s.rely+10,16,6,INK);
                GlStateManager.pushMatrix();
                try {
                    GlStateManager.translate(s.relx+16,s.rely+10,0);
                    float scale=Math.min(0.72f,16f/width(label));
                    GlStateManager.scale(scale,scale,1);
                    text(-width(label),0,label,0xb3e5ff);
                } finally { GlStateManager.popMatrix(); }
            }
        } finally {
            GlStateManager.enableDepth();
            GlStateManager.color(1,1,1,1);
        }
    }
    private static FontRenderer font() { return Minecraft.func_71410_x().field_71466_p; }
    private static int width(String s) { return font().func_78256_a(s); }
    private static void text(int x,int y,String s,int c) { font().func_78276_b(s,x,y,c); }
    private static void center(int x,int y,String s,int c) { text(x-width(s)/2,y,s,c); }
    private static void fit(int x,int y,String s,int c,int max,boolean centered) {
        int w=width(s);
        float scale=w<=max?1f:(float)max/w;
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x,y,0);
            GlStateManager.scale(scale,scale,1);
            text(centered?-w/2:0,0,s,c);
        } finally { GlStateManager.popMatrix(); }
    }
    private static void rect(int x,int y,int w,int h,int c) {
        Gui.func_73734_a(x,y,x+w,y+h,c|0xff000000);
    }
    private static void border(int x,int y,int w,int h,int c,int in) {
        rect(x,y,w,h,c); rect(x+1,y+1,w-2,h-2,in);
    }
    private static void cut(int x,int y,int w,int h,int c) {
        rect(x+3,y,w-6,h,c); rect(x+1,y+2,w-2,h-4,c); rect(x,y+3,w,h-6,c);
    }
    private static void stroke(int x,int y,int w,int h,int c,int in) {
        cut(x,y,w,h,c); cut(x+1,y+1,w-2,h-2,in);
    }
    private static void pin(int x,int y,int c) { rect(x-1,y-1,3,3,c); rect(x,y,1,1,BASE); }
    private static void path(int c,int... coords) {
        for(int i=2;i<coords.length;i+=2) {
            int x=coords[i-2],y=coords[i-1],x2=coords[i],y2=coords[i+1];
            rect(Math.min(x,x2),Math.min(y,y2),Math.abs(x2-x)+1,Math.abs(y2-y)+1,c);
        }
    }
}
