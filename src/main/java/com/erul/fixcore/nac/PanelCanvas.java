package com.erul.fixcore.nac;

import com.erul.fixcore.nac.DispatchPanel.Field;
import com.erul.fixcore.nac.NacUpgrades.Node;
import java.awt.*;
import java.awt.geom.*;
import java.io.File;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.EnumChatFormatting;

/** Client-only. Draw in the prototype's 666 x 640 design space, rasterize once per
 * changed snapshot at display resolution. Buttons and item stacks remain MUI widgets. */
final class PanelCanvas {
    static final int BUTTON=1, STATION=2;
    private static final int INK=0x172431, GOLD=0x915e11, DIM=0x54616e, LINE=0xe1d6bf,
        PAPER=0xfcfbf8, RED=0xae233f, FOIL=0xb18a42;
    private static final String[] CODE={"CONTROL","ROUTES","MODULES","MODULE","REQUIREMENTS","FLUIDS",
        "EVENTS","LOCATE","RESEARCH","POINTS","BATCH","DIAGNOSTICS","HOST","CALIBRATION","GUIDE","GREGOS"};
    private static final Font FONT=font();
    private static Font font() {
        File f=new File(Minecraft.func_71410_x().field_71412_D,"fonts/NotoSansSC-VF.ttf");
        if(f.isFile()) try { return Font.createFont(Font.TRUETYPE_FONT,f); }
        catch(java.io.IOException | FontFormatException ignored) { /* use system fallback */ }
        return new Font(Font.SANS_SERIF,Font.PLAIN,14);
    }
    private static ScaledResolution resolution() {
        Minecraft mc=Minecraft.func_71410_x();
        return new ScaledResolution(mc,mc.field_71443_c,mc.field_71440_d);
    }
    static int width() {
        ScaledResolution r=resolution();
        return Math.min(334,Math.min(r.func_78326_a()-6,(r.func_78328_b()-6)*333/320));
    }
    private static final NacMotion PANEL=new NacMotion();
    private static final NacAtlas EMBLEM=new NacAtlas(), RESEARCH=new NacAtlas();
    private static final StringBuilder key=new StringBuilder(1024);
    static void render(List<Field> fields,int page,Node focus,int completed,int unlocked,int signals,
                       int percent,int calibration,int scroll,Object viewId,float x,float y,int width,int height) {
        key.setLength(0);
        key.append(page).append('/').append(page==8?scroll:0).append('/').append(focus).append('/').append(completed).append('/').append(unlocked)
            .append('/').append(signals).append('/').append(percent).append('/').append(calibration);
        for(Field f:fields) if(f.page==page){
            if(f.local!=null) f.value=f.local.get();
            key.append('|').append(f.value);
        }
        PANEL.draw(viewId,page,focus.ordinal(),key,x,y,width,height,resolution().func_78325_e(),g->{
            g.scale(width/666d,height/640d);
            PanelCanvas canvas=new PanelCanvas(g);
            canvas.background(page,signals,percent,scroll);
            for(Field f:fields) if(f.page==page) canvas.field(f,page,signals);
            if(page==12) canvas.meter(38,475,590,calibration/1000d,false);
        },page==8?g->{
            // Keep bilinear samples at the edge of pale labels free of dark halos.
            g.setComposite(AlphaComposite.Src);
            g.setColor(new Color(250,248,241,0));
            g.fillRect(0,0,282,418);
            g.setComposite(AlphaComposite.SrcOver);
            g.translate(-24,-125);
            new PanelCanvas(g).nodes(focus,completed,unlocked,scroll);
        }:null);
    }

    static void material(com.gtnewhorizons.modularui.api.widget.Widget slot,
                         com.gtnewhorizons.modularui.api.drawable.ItemDrawable item,float partial) {
        PANEL.material(slot,item,partial);
    }

    static void emblem() {
        EMBLEM.draw("brand",9,3,22,22,resolution().func_78325_e(),g->new PanelCanvas(g).mark(11,11,.42));
    }
    static void research(Node n,String[] names,int[] counts) {
        String id=n.name()+java.util.Arrays.toString(names);
        RESEARCH.draw(id,0,0,244,196,resolution().func_78325_e(),g->{
            g.scale(.5,.5);
            PanelCanvas c=new PanelCanvas(g);
            c.card(PAPER,FOIL,0,0,488,392);c.mark(37,28,.8);
            c.label("科研升级材料",70,28,205,18,true,INK,false);
            c.label((n.ordinal()+1)+" / "+Node.PATH.length,393,28,82,15,true,GOLD,true);
            c.fill(LINE,19,53,450,1);c.fill(FOIL,19,52,40,3);
            c.card(0xf9f7ef,LINE,18,65,452,272);
            c.pen(0xdfc99a,.9);c.ellipse(244,268,133,25,10);c.ellipse(244,268,133,25,-10);
            c.ellipse(244,268,51,51,0);
            for(int i=0;i<3;i++){
                int x=100+144*i,tip=244+36*(i-1);
                c.card(0xfffefa,FOIL,x-24,74,48,48);c.fill(0x273749,x-21,77,42,42);
                c.label(String.format(java.util.Locale.ROOT,"× %,d",counts[i]),x-63,136,126,15,true,GOLD,true);
                c.label(names[i],x-66,159,132,14,false,INK,true);
                c.pen(FOIL,1.35);c.line(x,180,x,195,tip,228);
                g.fillOval(x-2,178,4,4);
                AffineTransform old=g.getTransform();g.translate(tip,228);
                g.rotate(Math.atan2(x-tip,33));
                g.fill(c.path(-4,-5,4,-5,0,6));g.setTransform(old);
            }
            c.card(0xf9f7ef,0xf9f7ef,132,305,224,25);
            c.label(n.title,132,317,224,17,true,INK,true);
            c.label("所需科研点",25,363,142,15,false,DIM,false);
            c.label(String.format(java.util.Locale.ROOT,"%,d 点",n.price.cost),341,363,130,17,true,GOLD,true);
            c.pen(FOIL,1.3);c.ellipse(244,268,34,34,0);
            g.setColor(new Color(PAPER));g.fillOval(213,237,62,62);
            c.pen(GOLD,1.6);c.ellipse(244,268,30,30,0);
            if(n==Node.THEFT)c.orbits(244,268,19,GOLD);
            else if(n==Node.WIRELESS)c.mark(244,268,1);
            else c.icon(new String[]{"power","fluid","speed"}[n.branch.ordinal()],244,268,36,GOLD);
        });
    }
    private final Graphics2D g;
    private PanelCanvas(Graphics2D g) {
        this.g=g;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }
    private void pen(int color,double weight) {
        g.setColor(new Color(color));
        g.setStroke(new BasicStroke((float)weight,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
    }
    private void fill(int c,double x,double y,double w,double h) {
        g.setColor(new Color(c));g.fill(new Rectangle2D.Double(x,y,w,h));
    }
    private void card(int c,int edge,double x,double y,double w,double h) {
        fill(c,x,y,w,h);
        pen(edge,1);g.draw(new Rectangle2D.Double(x+.5,y+.5,w-1,h-1));
    }
    private Path2D path(double... v) {
        Path2D p=new Path2D.Double();
        p.moveTo(v[0],v[1]);
        for(int i=2;i<v.length;i+=2) p.lineTo(v[i],v[i+1]);
        return p;
    }
    private void line(double... v) { g.draw(path(v)); }
    private void ellipse(double x,double y,double a,double b,double angle) {
        AffineTransform old=g.getTransform();
        g.rotate(Math.toRadians(angle),x,y);
        g.draw(new Ellipse2D.Double(x-a,y-b,a*2,b*2));g.setTransform(old);
    }
    private void star(double x,double y,double r) {
        g.fill(path(x,y-r,x+1,y-1,x+r,y,x+1,y+1,x,y+r,x-1,y+1,x-r,y,x-1,y-1));
    }
    private void mark(double x,double y,double scale) {
        AffineTransform old=g.getTransform();g.translate(x,y);g.scale(scale,scale);g.translate(-24,-24);
        pen(INK,3.1);
        line(15,18,24,3,30,13);line(34,20,42,34,30,34);line(23,34,6,34,12,24);
        line(33,30,24,45,18,35);line(14,28,6,14,18,14);line(25,14,42,14,36,24);
        pen(FOIL,1.9);line(2,24,18,24,22,18,26,18,30,24,46,24);line(18,24,22,30,26,30,30,24);
        pen(RED,1);g.fill(path(24,18,27.5,24,24,30,20.5,24));g.setTransform(old);
    }
    private void wire() {
        pen(0xb28a45,1.05);
        line(-48,-27,48,-27,0,55,-48,-27);line(-48,27,48,27,0,-55,-48,27);
        line(0,-55,48,-27,48,27,0,55,-48,27,-48,-27,0,-55);
        pen(0xc4a463,.8);line(0,-55,24,-14,48,-27,24,14,48,27,0,27,0,55,-24,14,-48,27,-24,-14,-48,-27,0,-27,0,-55);
        line(-48,-27,48,27);line(48,-27,-48,27);line(0,-55,0,55);
    }
    static void rotatingWire(Graphics2D g) {
        g.translate(60,60);
        Area ring=new Area(new Rectangle2D.Double(-60,-60,120,120));
        ring.subtract(new Area(new Ellipse2D.Double(-18,-18,36,36)));
        g.clip(ring);
        new PanelCanvas(g).wire();
    }
    private void orbit(double x,double y,double scale) {
        AffineTransform old=g.getTransform();g.translate(x,y);g.scale(scale,scale);
        pen(0xd9c29b,.85);
        for(int i=0;i<129;i++) {
            double a=(i*157%341)-170,b=(i*i*19%181)-90;
            if(i%17==0) star(a,b,6); else fill(0xd7b677,a,b,1.3,1.3);
        }
        line(-176,-65,-138,-32,-117,-44,-93,22,-145,13,-176,35);
        line(67,56,131,26,103,2,85,-43,109,-67,174,-40);
        ellipse(0,0,99,99,0);ellipse(0,0,81,81,0);ellipse(0,0,57,57,0);
        for(int i=0;i<72;i++) {line(0,-78,0,i%6==0?-71:-75);g.rotate(Math.PI/36);}
        ellipse(0,0,44,94,32);pen(0xb4aca0,.9);ellipse(0,0,130,45,27);
        pen(0xb28a45,1.05);ellipse(0,0,155,35,-19);
        pen(0xc4a463,.8);
        ellipse(0,0,27,27,0);g.setColor(new Color(0xfffcf4));g.fillOval(-17,-17,34,34);
        pen(FOIL,1.1);ellipse(0,0,17,17,0);line(-24,0,24,0);line(0,-24,0,24);
        pen(RED,1);g.fill(path(0,-12,7,0,0,12,-7,0));
        pen(0xe96673,1);g.fill(path(0,-12,0,0,-7,0));g.setTransform(old);
    }
    private void meter(int x,int y,int width,double value,boolean warning) {
        int step=width/20;
        for(int i=0;i<20;i++) fill(i<value*20?(warning?RED:0xaa7c2f):0xe1e0db,x+i*step,y,step-3,6);
    }
    private void background(int page,int signals,int percent,int scroll) {
        Path2D outer=path(1,18,18,1,629,1,636,8,665,8,665,622,648,639,37,639,30,632,1,632,1,18);
        g.setColor(new Color(PAPER));g.fill(outer);pen(0xc49f60,1.6);g.draw(outer);
        for(int i=0;i<47;i++) {
            int c=i%5==0?0xe8d9bc:0xf1ecde;
            fill(c,6,111+i*10,3,9);fill(c,657,120+i*10,3,9);
        }
        Shape clip=g.getClip();g.clipRect(295,3,233,90);
        if(page==0||page==12) {
            pen(0xc5a365,.85);line(302,61,348,28,389,50,431,41,478,70,522,29);
            line(322,77,389,50,417,80,478,70,497,15,522,29);
            star(389,50,10);star(478,70,5);star(348,28,4);
            for(int i=0;i<48;i++)fill(0xd0b06e,313+i*43%203,16+i*29%57,1.2,1.2);
        } else orbit(448,40,.66);
        g.setClip(clip);mark(48,41,.98);
        label("N A C    /    "+CODE[page],84,26,210,11,true,GOLD,false);
        fill(0xd5c197,24,80,618,1);fill(FOIL,24,79,43,3);
        fill(0xd5c197,24,558,618,1);fill(0xdabd7d,260,629,66,2);fill(RED,330,628,6,3);fill(0xdabd7d,340,629,66,2);
        if(page==0) {
            g.setPaint(new GradientPaint(24,98,new Color(0xfbfaf6),642,233,new Color(0xf5efdf)));
            g.fillRect(24,96,618,140);pen(LINE,1);g.drawRect(24,96,618,140);
            g.clipRect(360,97,281,138);orbit(495,166,.85);g.setClip(clip);
            meter(44,204,320,percent/100d,(signals&(1<<24))!=0);
            pen(FOIL,1);line(47,112,55,120,47,128,39,120,47,112);g.fill(path(47,116,51,120,47,124,43,120));
            fill(0xdccfb9,120,309,395,1);
        }
        if(page==8) tree(scroll);
    }
    private void label(String s,double x,double y,double w,float size,boolean bold,int color,boolean centered) {
        if(s.isEmpty()) return;
        Font font=FONT.deriveFont(Font.BOLD,size);
        double span=font.getStringBounds(s,g.getFontRenderContext()).getWidth();
        if(span>w) { font=font.deriveFont((float)(size*w/span)); span=w; }
        g.setFont(font);g.setColor(new Color(color));
        float px=(float)(centered?x+(w-span)/2:x),py=(float)(y+font.getSize2D()*.36);
        g.drawString(s,px,py);
        if(bold) g.drawString(s,px+.48f,py);
    }
    private static String iconFor(String value) {
        switch(value) {
            case "组装矩阵":case "主机":return "matrix";
            case "元件预处理":return "parts";
            case "全板浸没":return "board";
            case "精度切割":return "cut";
            case "导线追踪":return "wire";
            case "超导分离":return "super";
            case "光学优化":return "optic";
            case "卷材卷绕":return "foil";
            case "机箱卷绕":return "box";
            case "蚀刻阵列":return "etch";
            case "生物协调":return "bio";
            case "特殊板浸没":return "clean";
            case "模块管理":return "modules";
            case "运行记录":case "科研点":return "log";
            case "暂停分配":return "pause";
            case "启用分配":return "play";
            case "常供流体":return "fluid";
            case "科研升级":return "research";
            case "生产诊断":return "diagnosis";
            case "重新检测":case "更新结构":return "refresh";
            case "返回":case "首页":return "back";
            default:return "";
        }
    }
    private void orbits(int x,int y,int r,int color) {
        pen(color,1.65);
        ellipse(x,y,r,r*.46,38); ellipse(x,y,r,r*.46,-38);
        g.setColor(new Color(0xb84638));
        g.fill(path(x,y-5,x+4,y,x,y+5,x-4,y));
    }
    private void nodes(Node selected,int completed,int unlocked,int scroll) {
        g.clipRect(24,125,281,417);
        g.translate(0,-scroll);
        for(Node n:Node.PATH) {
            int i=n.ordinal();
            boolean paid=(completed&(1<<i))!=0, ready=(unlocked&(1<<i))!=0,focus=selected==n;
            boolean terminal=n==Node.WIRELESS || n==Node.THEFT;
            int x=DispatchPanel.nodeX(n);
            int y=DispatchPanel.nodeY(n);
            if(!terminal) {
                pen(paid?FOIL:0xbab6ad,paid?1.8:1);
                if(!paid)g.setStroke(new BasicStroke(1,0,0,1,new float[]{3,3},0));
                line(x,y+39,n.rank==3?164:x,n.rank==3?458:y+86);
            } else if(n==Node.THEFT) {
                pen(ready||paid?FOIL:0xbab6ad,1.5);
                line(164,529,164,562);line(158,555,164,562,170,555);
            }
            int r=terminal?23:19;
            int c=paid?0xffffff:ready?GOLD:DIM;
            g.setColor(new Color(paid?0x996d28:0xfffdf8));g.fillOval(x-r,y-r,2*r,2*r);
            pen(ready||paid?FOIL:0xb9bdbe,1.1);ellipse(x,y,r+2,r+2,0);
            if(focus) {
                pen(FOIL,1.35);
                line(x-23,y-9,x-32,y,x-23,y+9);line(x+23,y-9,x+32,y,x+23,y+9);
                ellipse(x,y,r+5,r+5,0);
            }
            if(n==Node.THEFT) orbits(x,y,15,c);
            else if(n==Node.WIRELESS) mark(x,y,.77);
            else icon(ready||paid?new String[]{"power","fluid","speed"}[n.branch.ordinal()]:"lock",x,y,20,c);
            if(paid){
                g.setColor(new Color(INK));g.fillOval(x+8,y+5,16,16);
                pen(0xffffff,1.6);line(x+13,y+13,x+16,y+16,x+20,y+10);
            }
            int half=n==Node.THEFT?79:29;
            fill(focus?INK:0xfaf8f1,x-half,y+r+3,2*half,18);
            label(n.title,x-half+1,y+r+12,2*half-2,13,true,focus?0xffffff:paid||ready?GOLD:DIM,true);
        }
    }
    private void tree(int scroll) {
        card(0xfaf8f1,LINE,23,124,283,419);
        Shape clip=g.getClip();
        g.clipRect(24,125,281,417);
        pen(0xe4d6ba,.8);
        ellipse(164,292,136,146,0);ellipse(164,290,94,164,49);ellipse(164,290,94,164,-49);
        line(69,166,259,166,259,389,164,464,69,389,69,166);
        for(int i=0;i<70;i++) fill(0xd8bb82,26+i*91%276,127+i*125%400,1.25,1.25);
        g.setClip(clip);
        fill(0xe6decd,298,137,3,393);
        fill(FOIL,297,137+scroll,5,285);
        pen(GOLD,1.3);
        if(scroll>0) line(294,135,299,130,304,135);
        if(scroll<DispatchPanel.TREE_SCROLL) line(294,532,299,537,304,532);
    }
    private void field(Field f,int page,int signals) {
        DispatchPanel.Bounds r=new DispatchPanel.Bounds(page,f.x,f.y,f.w,f.h);
        int x=r.x,y=r.y,w=r.w,h=r.h;
        boolean home=page==0,tree=page==8;
        if(f.color<0) {
            if(tree && (f.y==47 || f.y==189))return;
            if(tree && f.y==91) y-=1;
            fill(f.color,x,y,w,f.h==1?1:h);
            return;
        }
        if(f.value.isEmpty())return;
        String s=EnumChatFormatting.func_110646_a(f.value);
        int c=f.value.startsWith("§c")||f.value.startsWith("§6")?RED:
            f.value.startsWith("§7")?DIM:f.value.startsWith("§a")||f.value.startsWith("§b")||f.value.startsWith("§e")?GOLD:f.color;
        if(f.y==7 && f.x==31){label(s,84,51,305,21,true,INK,false);return;}
        if(f.color==BUTTON) {
            boolean main=(home||tree)&&f.y==224&&f.x==10;
            boolean gilt=f.y==5&&home || page>=12&&f.y==29&&(f.x-10)/54==page-12;
            int color=main?0xffffff:gilt?GOLD:INK;
            if(f.y!=5 || home)card(main?INK:gilt?0xfbf5e6:0xfffefc,main?INK:gilt?0xd5ae68:0xd9d9d5,x,y,w,h);
            String icon=iconFor(s);
            if(s.endsWith("▼")){
                label(s.replace("▼",""),x+13,y+h/2,w-45,14,false,INK,false);
                icon("down",x+w-21,y+h/2,15,DIM);
            } else {
                int extra=icon.isEmpty()?0:21;
                if(extra>0)icon(icon,x+(w-Math.min(s.length()*14,w-extra-10)-extra)/2+8,y+h/2,16,color);
                label(s,x+5+extra,y+h/2,w-10-extra,14,main||gilt,color,true);
            }
            return;
        }
        if(f.color==STATION) {
            int k=((f.y-(home?125:50))/16)*2+(f.x==11?0:1),state=signals>>>(k*2)&3;
            boolean active=state==2 || state==3;
            int color=state==3?RED:active||state==0?GOLD:DIM;
            card(active?0xfcf9f1:0xf7f7f5,active?0xe7d7b4:0xe6e6e3,x,y,w,h);
            if(active)fill(color,x,y,2,h);
            icon(iconFor(s),x+19,y+h/2,17,color);
            label(s,x+35,y+h/2,138,14,false,state==0?GOLD:INK,false);
            label("›",x+w-17,y+h/2,12,17,false,DIM,false);return;
        }
        if((home||page==2)&&f.w==29){label(s,x-14,y+17,80,13,false,c,true);return;}
        if(home) {
            switch(f.y) {
                case 30:label(s,f.x==15?62:264,120,106,13,f.x==15,f.x==15?GOLD:DIM,false);return;
                case 43:label(s,44,152,330,21,true,INK,false);return;
                case 56:label(s,300,185,65,17,true,c,true);return;
                case 68:label(s,44,185,250,13,false,c==RED?RED:DIM,false);return;
                case 107:
                    if(f.x==12){icon("research",32,309,17,GOLD);label(s,48,309,65,15,true,INK,false);}
                    else label(s,522,309,116,14,true,GOLD,true);
                    return;
            }
        }
        if(page==12 && (f.y==64||f.y==83)&&f.x==15) {
            icon(f.y==64?"power":"modules",x+9,y+17,18,INK);
            label(s,x+28,y+17,w-28,15,false,INK,false);return;
        }
        if(tree) {
            if(f.y==201){icon("research",34,102,18,INK);label(s,52,102,215,14,true,INK,false);return;}
            if(f.y==32){label(s,410,102,226,15,true,GOLD,true);return;}
            if(f.y==49){
                if(f.x==113) label(s,324,154,218,21,true,INK,false);
                else label(s,547,154,80,14,false,c,true);
                return;
            }
            if(f.y==63){card(0xf4f3ef,0xf4f3ef,319,174,310,44);label(s,330,196,288,16,true,c,false);return;}
            if(f.y==76){label(s,325,235,292,15,true,c,false);return;}
        }
        String[] lines=s.split("\\n");
        for(int i=0;i<lines.length;i++) label(lines[i],x,y+h/2+(i-(lines.length-1)*.5)*20,w,
            tree?14:15,tree&&f.y==93,c,f.center);
    }
    // The prototype uses a 24-unit viewBox for all its stroke icons.
    private void icon(String id,int x,int y,int size,int color) {
        AffineTransform old=g.getTransform();
        g.translate(x,y);g.scale(size/24d,size/24d);g.translate(-12,-12);
        pen(color,1.7);
        Path2D p=new Path2D.Double();
        switch(id) {
            case "power":
                p.moveTo(13,2); p.lineTo(4,14); p.lineTo(11,14); p.lineTo(10,22);
                p.lineTo(20,9); p.lineTo(12,9); p.closePath(); break;
            case "fluid":
                p.moveTo(12,2); p.quadTo(5,11,5,15); arc(p,7,7,1,0,19,15); p.quadTo(19,11,12,2);
                p.closePath(); p.moveTo(8,15); p.quadTo(8,18,11,18); break;
            case "speed":
                p.moveTo(3,8); p.lineTo(20,8); p.lineTo(15,3); p.moveTo(21,16);
                p.lineTo(4,16); p.lineTo(9,21); break;
            case "arrow":
                p.moveTo(5,12); p.lineTo(19,12); p.moveTo(13,6); p.lineTo(19,12);
                p.lineTo(13,18); break;
            case "back":
                p.moveTo(20,12); p.lineTo(4,12); p.lineTo(10,6); p.moveTo(4,12);
                p.lineTo(10,18); break;
            case "down":
                p.moveTo(5,9); p.lineTo(12,16); p.lineTo(19,9); break;
            case "target":
                p.moveTo(12,2); p.lineTo(12,7); p.moveTo(12,17); p.lineTo(12,22);
                p.moveTo(2,12); p.lineTo(7,12); p.moveTo(17,12); p.lineTo(22,12);
                p.moveTo(4,12); arc(p,8,8,1,0,20,12); arc(p,8,8,1,0,4,12); p.moveTo(10,12);
                p.lineTo(14,12); break;
            case "log":
                p.moveTo(5,3); p.lineTo(19,3); p.lineTo(19,21); p.lineTo(5,21);
                p.closePath(); p.moveTo(9,8); p.lineTo(15,8); p.moveTo(9,12);
                p.lineTo(15,12); p.moveTo(9,16); p.lineTo(13,16); break;
            case "pause":
                p.moveTo(6,5); p.lineTo(9,5); p.lineTo(9,19); p.lineTo(6,19);
                p.closePath(); p.moveTo(15,5); p.lineTo(18,5); p.lineTo(18,19);
                p.lineTo(15,19); p.closePath(); break;
            case "play":
                p.moveTo(6,4); p.lineTo(6,20); p.lineTo(20,12); p.closePath(); break;
            case "modules":
                p.moveTo(3,3); p.lineTo(10,3); p.lineTo(10,10); p.lineTo(3,10);
                p.closePath(); p.moveTo(14,3); p.lineTo(21,3); p.lineTo(21,10);
                p.lineTo(14,10); p.closePath(); p.moveTo(3,14); p.lineTo(10,14);
                p.lineTo(10,21); p.lineTo(3,21); p.closePath(); p.moveTo(14,14);
                p.lineTo(21,14); p.lineTo(21,21); p.lineTo(14,21); p.closePath(); break;
            case "refresh":
                p.moveTo(20,9); arc(p,8,8,1,0,19,17); p.moveTo(20,4); p.lineTo(20,9);
                p.lineTo(15,9); break;
            case "research":
                p.moveTo(12,2); p.lineTo(22,12); p.lineTo(12,22); p.lineTo(2,12);
                p.closePath(); p.moveTo(12,6); p.lineTo(16,12); p.lineTo(12,18);
                p.lineTo(8,12); p.closePath(); p.moveTo(1,12); p.lineTo(8,12);
                p.moveTo(16,12); p.lineTo(23,12); break;
            case "diagnosis":
                p.moveTo(2,12); p.lineTo(7,12); p.lineTo(10,4); p.lineTo(14,20);
                p.lineTo(17,12); p.lineTo(22,12); break;
            case "lock":
                p.moveTo(5,10); p.lineTo(19,10); p.lineTo(19,21); p.lineTo(5,21);
                p.closePath(); p.moveTo(8,10); p.lineTo(8,7); arc(p,4,4,0,1,16,7);
                p.lineTo(16,10); p.moveTo(12,14); p.lineTo(12,17); break;
            case "matrix":
                p.moveTo(5,5); p.lineTo(19,5); p.lineTo(19,19); p.lineTo(5,19);
                p.closePath(); p.moveTo(9,9); p.lineTo(15,9); p.lineTo(15,15);
                p.lineTo(9,15); p.closePath(); p.moveTo(8,2); p.lineTo(8,5);
                p.moveTo(16,2); p.lineTo(16,5); p.moveTo(8,19); p.lineTo(8,22);
                p.moveTo(16,19); p.lineTo(16,22); p.moveTo(2,8); p.lineTo(5,8);
                p.moveTo(2,16); p.lineTo(5,16); p.moveTo(19,8); p.lineTo(22,8);
                p.moveTo(19,16); p.lineTo(22,16); break;
            case "parts":
                p.moveTo(3,8); p.lineTo(12,3); p.lineTo(21,8); p.lineTo(12,13);
                p.closePath(); p.moveTo(3,12); p.lineTo(12,17); p.lineTo(21,12);
                p.moveTo(3,16); p.lineTo(12,21); p.lineTo(21,16); break;
            case "board":
                p.moveTo(3,6); p.lineTo(3,20); p.lineTo(21,20); p.lineTo(21,6);
                p.moveTo(2,12); p.quadTo(4,9,7,12); p.quadTo(10,15,12,12); p.quadTo(14,9,17,12);
                p.quadTo(20,15,22,12); p.moveTo(12,2); p.lineTo(12,8); p.moveTo(9,5);
                p.lineTo(12,8); p.lineTo(15,5); break;
            case "cut":
                p.moveTo(3,19); p.lineTo(21,19); p.moveTo(4,4); p.lineTo(20,4);
                p.lineTo(15,11); p.lineTo(9,11); p.closePath(); p.moveTo(12,11);
                p.lineTo(12,16); p.moveTo(8,14); p.lineTo(6,16); p.moveTo(16,14);
                p.lineTo(18,16); break;
            case "wire":
                p.moveTo(3,4); p.lineTo(8,4); p.lineTo(16,20); p.lineTo(21,20);
                p.moveTo(3,20); p.lineTo(8,20); p.lineTo(16,4); p.lineTo(21,4);
                p.moveTo(3,12); p.lineTo(7,12); p.moveTo(17,12); p.lineTo(21,12); break;
            case "super":
                p.moveTo(12,3); p.lineTo(12,21); p.moveTo(3,7); p.lineTo(21,17);
                p.moveTo(3,17); p.lineTo(21,7); p.moveTo(9,3); p.lineTo(12,6);
                p.lineTo(15,3); p.moveTo(9,21); p.lineTo(12,18); p.lineTo(15,21); break;
            case "optic":
                p.moveTo(2,12); p.quadTo(12,-3,22,12); p.quadTo(12,27,2,12); p.closePath();
                p.moveTo(9,12); arc(p,3,3,1,0,15,12); arc(p,3,3,1,0,9,12); break;
            case "foil":
                p.moveTo(5,5); p.lineTo(16,5); arc(p,5,7,0,1,16,19); p.lineTo(5,19);
                p.moveTo(2,12); arc(p,4,7,1,0,10,12); arc(p,4,7,1,0,2,12); p.moveTo(6,10);
                p.lineTo(6,14); p.moveTo(11,15); p.lineTo(20,15); break;
            case "box":
                p.moveTo(12,2); p.lineTo(3,7); p.lineTo(3,17); p.lineTo(12,22);
                p.lineTo(21,17); p.lineTo(21,7); p.closePath(); p.moveTo(3,7);
                p.lineTo(12,12); p.lineTo(21,7); p.moveTo(12,12); p.lineTo(12,22);
                p.moveTo(7,5); p.lineTo(17,10); break;
            case "etch":
                p.moveTo(4,4); p.lineTo(20,4); p.moveTo(12,4); p.lineTo(12,15);
                p.moveTo(8,9); p.lineTo(12,15); p.lineTo(16,9); p.moveTo(3,15);
                p.lineTo(3,20); p.lineTo(21,20); p.lineTo(21,15); break;
            case "clean":
                p.moveTo(5,3); p.lineTo(19,3); p.moveTo(8,3); p.lineTo(8,10);
                p.lineTo(3,19); p.quadTo(3,21,5,21); p.lineTo(19,21); p.quadTo(21,21,21,19);
                p.lineTo(16,10); p.lineTo(16,3); p.moveTo(7,14); p.lineTo(17,14); break;
            case "bio":
                p.moveTo(6,2); p.curveTo(6,12,18,12,18,22); p.moveTo(18,2); p.curveTo(18,12,6,12,6,22);
                p.moveTo(7,5); p.lineTo(17,5); p.moveTo(8,9); p.lineTo(16,9);
                p.moveTo(8,15); p.lineTo(16,15); p.moveTo(7,19); p.lineTo(17,19); break;
            case "add":
                p.moveTo(12,4); p.lineTo(12,20); p.moveTo(4,12); p.lineTo(20,12); break;
        }
        g.draw(p);g.setTransform(old);
    }
    private static void arc(Path2D p,double a,double b,int large,int sweep,double x,double y) {
        Point2D s=p.getCurrentPoint();
        double dx=(s.getX()-x)/(2*a),dy=(s.getY()-y)/(2*b);
        double k=(large==sweep?-1:1)*Math.sqrt(Math.max(0,1/(dx*dx+dy*dy)-1));
        double cx=(s.getX()+x)/2+k*a*dy,cy=(s.getY()+y)/2-k*b*dx;
        double start=Math.atan2((s.getY()-cy)/b,(s.getX()-cx)/a);
        double span=Math.atan2((y-cy)/b,(x-cx)/a)-start;
        if(sweep==1&&span<0)span+=2*Math.PI;
        if(sweep==0&&span>0)span-=2*Math.PI;
        for(int i=1;i<=24;i++)p.lineTo(cx+a*Math.cos(start+span*i/24),cy+b*Math.sin(start+span*i/24));
    }
}
