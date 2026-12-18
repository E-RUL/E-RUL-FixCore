package com.erul.fixcore.halo;

import static org.lwjgl.opengl.GL11.*;

import java.nio.FloatBuffer;
import java.util.EnumMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;

/** Upright world-space panels centred on the player. */
final class HaloRenderer {
    private static final int YELLOW=0xffffda3c, INK=0xff15242d, WHITE=0xffeef6fc;
    private static final ResourceLocation FOCUS=texture("panels/focus");
    private static final ResourceLocation IDLE=texture("panels/idle");
    private static final EnumMap<Ability,ResourceLocation> ICONS=new EnumMap<>(Ability.class);
    static {
        for (Ability a:Ability.ALL) if (a.icon!=null) ICONS.put(a,texture("icons/"+a.icon));
    }
    private static ResourceLocation texture(String path) { return new ResourceLocation("erulhalo","textures/gui/"+path+".png"); }

    private final Minecraft mc=Minecraft.func_71410_x();
    private final HaloClient client;
    private FontRenderer font;
    private int ink,secondary,key,line,fill;
    private boolean front;

    HaloRenderer(HaloClient client) { this.client=client; }

    private static final float BOARD_CENTER_HEIGHT=1.62f;
    private final FloatBuffer model=BufferUtils.createFloatBuffer(16);

    void render(EntityPlayerSP player,float partial,float originYaw,int center,long age,int duration) {
        font=mc.field_71466_p;
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        boolean firstPerson=mc.field_71474_y.field_74320_O==0;
        int distancePercent=client.slide!=null && client.slide.key==Settings.Value.VIEW_DISTANCE
            ? client.dragValue : client.settings().get(Settings.Value.VIEW_DISTANCE);
        float radius=Panel.radiusInPixels(distancePercent);
        float worldRadius=Panel.worldRadius(distancePercent);
        float scale=worldRadius/radius;
        float foot=BOARD_CENTER_HEIGHT/scale;
        glMatrixMode(GL_MODELVIEW);
        glPushMatrix();
        try {
            glDisable(GL_LIGHTING);
            // In F5 the avatar and nearby blocks are in front of the far panels.
            if (firstPerson) glDisable(GL_DEPTH_TEST);
            else glEnable(GL_DEPTH_TEST);
            glDisable(GL_CULL_FACE);
            glDisable(GL_FOG);
            glDepthMask(false);
            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
            glAlphaFunc(GL_GREATER,.01f);

            // Match the crafting halo's interpolated player origin in world render space.
            glTranslated(player.field_70169_q+(player.field_70165_t-player.field_70169_q)*partial-RenderManager.field_78725_b,
                player.field_70167_r+(player.field_70163_u-player.field_70167_r)*partial-RenderManager.field_78726_c,
                player.field_70166_s+(player.field_70161_v-player.field_70166_s)*partial-RenderManager.field_78723_d);
            glRotatef(180-originYaw,0,1,0);
            float t=Math.min(1f,age/(float)duration);
            boolean boot=duration==HaloClient.BOOT_MS && t<1;
            float feet=.025f+(float)(player.field_70121_D.field_72338_b-player.field_70163_u);
            if (boot) drawSweep(feet,t,worldRadius);
            float reveal=boot?progress(t,.83f,1):t;

            // Every panel is tangent to the same horizontal circle. Only the colour
            // and the selected cell change when the player looks around.
            glTranslatef(0,feet+BOARD_CENTER_HEIGHT,0);
            glScalef(scale,scale,scale);
            float power=boot?progress(t,0,.12f):reveal;
            drawBands(power,radius,foot);
            for (int idx=0;idx<client.panels.length;idx++) {
                boolean focus=idx==center;
                glPushMatrix();
                try {
                    glRotatef(-idx*Panel.ANGLE,0,1,0);
                    glTranslatef(0,0,-radius);
                    glScalef(1,-1,1);
                    glGetFloatv(GL_MODELVIEW_MATRIX,model);
                    // Outside the ring, the near boards face away. Leave a clear view
                    // of the avatar and the readable inner faces on the far side.
                    float facing=model.get(8)*model.get(12)+model.get(9)*model.get(13)+model.get(10)*model.get(14);
                    if (facing>=0) continue;
                    if (focus && !boot) locatePointer();
                    // Skip boards entirely behind the camera. F5 can see side panels
                    // beyond the first-person field of view.
                    float extent=Math.abs(model.get(2))*Panel.WIDTH/2+Math.abs(model.get(6))*Panel.HEIGHT/2;
                    if (model.get(14)>extent) continue;
                    int steps=Math.abs(idx-Panel.COMMON);
                    int distance=Math.min(steps,client.panels.length-steps);
                    drawStand(power,focus,foot);
                    if (boot) boot(t,idx,distance);
                    float start=.08f+.06f*distance;
                    float opening=progress(reveal,start,start+.62f);
                    if (opening==0) continue;
                    float fraction=1-(float)Math.pow(1-opening,3);
                    glScalef(fraction,.14f+.86f*fraction,1);
                    glTranslatef(-Panel.WIDTH/2f,-Panel.HEIGHT/2f,0);
                    drawPanel(client.panels[idx],focus);
                    if (opening<1) rect(14,22+(int)(211*opening),204,1,YELLOW);
                } finally { glPopMatrix(); }
            }
        } finally {
            glPopMatrix();
            glPopAttrib();
        }
    }

    private void locatePointer() {
        // Intersect the centre ray (eye-space x=y=0) with the actual panel plane.
        float det=model.get(0)*model.get(5)-model.get(4)*model.get(1);
        if (Math.abs(det)<1e-9f) {
            client.point(Float.NaN,Float.NaN);
            return;
        }
        float x=(model.get(4)*model.get(13)-model.get(5)*model.get(12))/det;
        float y=(model.get(1)*model.get(12)-model.get(0)*model.get(13))/det;
        client.point(Panel.WIDTH*.5f+x,Panel.HEIGHT*.5f+y);
    }

    private static float progress(float t,float start,float end) {
        return Math.min(1,Math.max(0,(t-start)/(end-start)));
    }

    private static void drawSweep(float feet,float t,float radius) {
        float rise=progress(t,.04f,.85f);
        if (rise<=0 || rise>=1) return;
        float y=feet+3.2f*rise;
        glDisable(GL_TEXTURE_2D);
        glBegin(GL_QUAD_STRIP);
        for (int i=0;i<=120;i++) {
            double angle=i*Math.PI/60;
            double x=radius*Math.sin(angle),z=-radius*Math.cos(angle);
            color(0x00ffecbd);
            glVertex3d(x,y-.4,z);
            color(0x93ffe7a1);
            glVertex3d(x,y,z);
        }
        glEnd();
        glEnable(GL_TEXTURE_2D);
    }

    private static final int CYAN=0xff78ecff;
    private static final ResourceLocation BOOT_FRAME=texture("panels/boot");
    private static final int GOLD=0xffffd77c, IVORY=0xfffff8e6;
    private static final String BOOT_TITLE="「厄-瑞寰宇联结重工复合体」";
    private static final String[] BOOT_LINES={
        "「厄尔尼诺级权限」：已启用",
        "「厄律西翁级权限」：已启用",
        "「厄瑞波斯级权限」：已启用",
        "现实修改锚已连接",
        "本地因果链已脱离全域同步",
        "原始世界线已封存为回滚基准",
        "辖区物理常数已解除写保护",
        "改写生效后，历史记录将同步修订",
        "正在载入主控界面"
    };

    private void boot(float t,int index,int distance) {
        if (t>=.91f) return;
        glPushMatrix();
        try {
            float delay=.024f*distance;
            float unfold=progress(t,delay,.11f+delay)*(1-progress(t,.82f,.91f));
            if (unfold<=0) return;
            dataRain(t,index,unfold);
            glScalef(Math.min(1,2*unfold),Math.max(.01f,2*unfold-1),1);
            if (distance!=0) {
                module(t,index,delay);
                return;
            }
            rect(-109,-110,218,220,0x8a191813);
            image(BOOT_FRAME,-116,-117,232,234,0xffffffff);
            if (unfold<.95f) return;
            glPushMatrix();
            glTranslatef(-87,-87,0);
            glScalef(.48f,.48f,1);
            drawDial(t);
            glPopMatrix();
            text(BOOT_TITLE,-62,-91,156,IVORY);
            rect(-94,-67,188,1,0xafffe2a0);
            for (int i=0;i<BOOT_LINES.length;i++) {
                float typed=progress(t,.12f+i*.074f,.18f+i*.074f);
                if (typed<=0) break;
                int y=-56+i*14+(i>=3?7:0);
                String line=BOOT_LINES[i];
                int chars=(int)(typed*line.length());
                int ink=i<3 || i==BOOT_LINES.length-1?GOLD:IVORY;
                if (i==3) rect(-94,y-6,188,1,0x75ffe2a0);
                text(line.substring(0,chars)+(typed<1?"_":""),-92,y,187,ink);
            }
            float progress=progress(t,.06f,.78f);
            rect(-92,91,150,3,0x55fff2c0);
            rect(-92,91,Math.round(150*progress),3,GOLD);
            String percent=(int)(progress*100)+"%";
            text(percent,92-font.func_78256_a(percent),88,32,IVORY);
        } finally { glPopMatrix(); }
    }

    private static final String[] DIGITS="0123456789ABCDEF".split("");

    private void dataRain(float t,int index,float power) {
        for (int column=0;column<20;column++) {
            int seed=index*137+column*31;
            float head=(seed*17+t*(325+seed%7*75))%364-132;
            int x=-113+column*12;
            for (int row=0;row<13;row++) {
                int y=Math.round(head)-row*11;
                if (y< -132 || y>123) continue;
                int brightness=Math.abs(y)<62?98:248;
                int alpha=(int)(power*brightness*(1-row*.075f));
                if (alpha<5) continue;
                int color=(alpha<<24)|(row==0?0xfffdf4:0xffd465);
                text(DIGITS[(seed+row*7+(int)(t*31))&15],x,y,10,color);
            }
        }
    }

    private void module(float t,int index,float delay) {
        float load=progress(t,.12f+delay,.68f+delay);
        glScalef(.88f,.88f,1);
        rect(-121,-63,242,126,0x68191813);
        image(BOOT_FRAME,-129,-68,258,136,0xeaffffff);
        text(Panel.NAMES[index],-110,-52,128,IVORY);
        text(load==1?"就绪":"同步中",75,-52,40,load==1?GOLD:IVORY);
        Ability[] group=index==Panel.COMMON?client.settings().pins:Panel.GROUPS[index];
        for (int row=0;row<group.length;row++) {
            Ability ability=group[row];
            int y=-31+row*12;
            text("> "+ability.name(),-110,y,165,IVORY);
            boolean ready=load*group.length>=row+1;
            String state=ready?(client.settings().permits(ability)?"授权":"禁用"):"...";
            text(state,75,y,40,ready?GOLD:IVORY);
        }
        rect(-110,49,220,2,0x55fff2c0);
        rect(-110,49,Math.round(220*load),2,GOLD);
    }

    private void drawDial(float t) {
        glDisable(GL_TEXTURE_2D);
        glPushMatrix();
        glRotatef(t*540,0,0,1);
        glBegin(GL_LINES);
        for (int i=0;i<60;i++) {
            double angle=i*Math.PI/30;
            double x=Math.cos(angle),y=Math.sin(angle);
            color(i%5==0?IVORY:0x98ffde86);
            double inner=i%5==0?28:31;
            glVertex2d(x*inner,y*inner);
            glVertex2d(x*34,y*34);
        }
        glEnd();
        for (int ring=0;ring<2;ring++) {
            glRotatef(-t*1150,0,0,1);
            int radius=ring==0?24:18;
            color(ring==0?IVORY:GOLD);
            for (int segment=0;segment<3;segment++) {
                glBegin(GL_QUAD_STRIP);
                for (int i=0;i<=24;i++) {
                    double a=Math.toRadians(segment*120+i*4);
                    double x=Math.cos(a),y=Math.sin(a);
                    glVertex2d(x*radius,y*radius);
                    glVertex2d(x*(radius+2),y*(radius+2));
                }
                glEnd();
            }
        }
        diamond(0,0,6,YELLOW);
        glPopMatrix();
    }

    private static void drawStand(float power,boolean focus,float footHeight) {
        glDisable(GL_TEXTURE_2D);
        int foot=Math.round(footHeight);
        int accent=focus?YELLOW:CYAN;
        int half=Math.round(104*power);
        rect(-half,foot-2,half*2,2,accent);
        rect(-half,foot-6,half*2,4,0x4278ecff);
        for (int sign=-1;sign<=1;sign+=2) {
            int x=sign*half*3/4;
            rect(x-1,Panel.HEIGHT/2,2,foot-Panel.HEIGHT/2,focus?0x99ffda3c:0x7778ecff);
        }
    }

    private static void drawBands(float t,float boardRadius,float foot) {
        glDisable(GL_TEXTURE_2D);
        double radius=boardRadius+6;
        glShadeModel(GL_SMOOTH);
        for (int side=-1;side<=1;side+=2) {
            glBegin(GL_QUAD_STRIP);
            for (int i=0;i<=180;i++) {
                double a=i*Math.PI/90;
                double x=Math.cos(a),z=Math.sin(a);
                color(0x7278ecff);
                glVertex3d(x*radius,-foot,z*radius);
                color(0x0078ecff);
                double edge=radius+side*34*t;
                glVertex3d(x*edge,-foot,z*edge);
            }
            glEnd();
        }
        for (int sign=-1;sign<=1;sign+=2) {
            float y=sign>0?(foot+Panel.HEIGHT*.5f+12)*t-foot:-foot;
            color(sign==1?0xbcf2fbff:0xe6ffda3c);
            glBegin(GL_LINE_STRIP);
            for (int i=0;i<=180;i++) {
                double a=i*Math.PI/90;
                glVertex3d(radius*Math.sin(a),y,-radius*Math.cos(a));
            }
            glEnd();
            glBegin(GL_LINES);
            for (int i=0;i<180;i++) {
                double a=i*Math.PI/90;
                double x=radius*Math.sin(a),z=-radius*Math.cos(a);
                int tick=i%18==0?11:i%3==0?7:4;
                glVertex3d(x,y,z);
                if (sign>0) glVertex3d(x,y+tick,z);
                else glVertex3d(x*(1-tick/radius),y,z*(1-tick/radius));
            }
            glEnd();
        }
        glEnable(GL_TEXTURE_2D);
    }

    private static void cross(int x,int y) {
        rect(x-3,y-1,7,3,INK);
        rect(x-1,y-3,3,7,INK);
        rect(x-3,y,7,1,WHITE);
        rect(x,y-3,1,7,WHITE);
    }

    private void drawPanel(Panel panel,boolean focus) {
        front=focus;
        ink=focus?WHITE:INK;
        key=focus?YELLOW:INK;
        line=focus?0x68c7dce6:0x67243741;
        fill=focus?0xad15242d:0x6feff8ff;
        secondary=focus?0xffc4d4da:0xff30424a;
        image(focus?FOCUS:IDLE,0,0,Panel.WIDTH,Panel.HEIGHT,0xffffffff);
        rect(16,19,3,11,key);
        text(panel.title,24,20,126,key);
        int tw=font.func_78256_a(panel.summary);
        if (tw>0) text(panel.summary,Math.max(125,215-tw),20,90,secondary);
        rect(16,35,200,1,line);
        for (Panel.Cell c:panel.cells) drawCell(c,focus && c==client.aim);
    }

    private void drawCell(Panel.Cell c,boolean hit) {
        int x=c.x,y=c.y,w=c.w,h=c.h;
        Settings cfg=client.settings();
        if (c.kind==Panel.Kind.TEXT) {
            int offset=0;
            for (String line:c.text.split("\n")) {
                text(line,x,y+offset,w,offset==0?ink:secondary);
                offset+=10;
            }
            return;
        }
        if (c.kind==Panel.Kind.NOTE) {
            glEnable(GL_TEXTURE_2D);
            font.func_78279_b(c.text,x,y,w,secondary);
            return;
        }
        if (c.kind==Panel.Kind.SLIDE) {
            int value=client.slide==c ? client.dragValue : cfg.get(c.key);
            int max=client.slide==c ? client.dragMax : c.key.rail(value);
            String display=c.key.display(value);
            if (hit) outline(x-2,y-1,w+4,h+1,YELLOW);
            text(c.text,x+2,y+3,112,ink);
            text(display,x+w-3-font.func_78256_a(display),y+3,87,key);
            int length=(int)((long)(w-10)*(value-c.key.min)/(max-c.key.min));
            rect(x+5,y+20,w-10,2,line);
            if (length>0) rect(x+5,y+20,length,2,key);
            diamond(x+5+length,y+21,4,key);
            return;
        }
        boolean toggle=c.kind==Panel.Kind.TOGGLE || c.kind==Panel.Kind.TOOL_PIN;
        boolean heldOption=c.kind==Panel.Kind.HELD_OPTION;
        boolean selected=toggle ? cfg.on(c.ability) : c.kind==Panel.Kind.CHOICE && cfg.get(c.key)==c.id;
        if (heldOption) selected=cfg.allowsHeld(c.ability);
        if (c.kind==Panel.Kind.BINDING) selected=cfg.aeBindingArmed;
        boolean disabled=(toggle || heldOption) && !cfg.permits(c.ability);
        int accent=selected ? (front?INK:WHITE) : disabled ? secondary : ink;
        rect(x,y,w,h,selected?key:fill);
        outline(x,y,w,h,hit?(selected?WHITE:YELLOW):selected?key:line);
        if (hit) outline(x-1,y-1,w+2,h+2,selected?WHITE:YELLOW);
        int ty=y+(h-9)/2;
        if (heldOption) {
            text(c.text,x+6,ty,w-23,accent);
            text(disabled?"禁":selected?"开":"关",x+w-15,ty,14,accent);
        } else if (toggle) {
            if (c.ability.icon!=null) image(ICONS.get(c.ability),x+5,y+(h-12)/2,12,12,accent);
            else diamond(x+10,y+h/2,3,accent);
            if (c.kind==Panel.Kind.TOOL_PIN) {
                text(c.text,x+20,ty-5,w-42,accent);
                String name=c.ability.label;
                text(name.startsWith("GT ")?name.substring(3):name,x+20,ty+6,w-42,selected?accent:secondary);
            } else text(c.text,x+20,ty,w-42,accent);
            text(disabled?"禁":selected?"开":"关",x+w-15,ty,14,accent);
        } else {
            String value=c.kind==Panel.Kind.EDIT ? client.input+" _" : c.text;
            text(value,x+Math.max(3,(w-font.func_78256_a(value))/2),ty,w-4,accent);
        }
    }

    void hint(String message,int width,int height,boolean ringOpen) {
        if (message.isEmpty()) return;
        font=mc.field_71466_p;
        String s=font.func_78269_a(message,Math.max(60,width-16));
        int w=font.func_78256_a(s);
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        try {
            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
            glDisable(GL_DEPTH_TEST);
            int y=ringOpen ? 9 : height/2+24;
            if (ringOpen) cross(width/2,height/2);
            rect((width-w)/2-6,y-4,w+12,17,0xca101920);
            text(s,(width-w)/2,y,w+2,YELLOW);
        } finally { glPopAttrib(); }
    }

    private void text(String s,int x,int y,int max,int argb) {
        glEnable(GL_TEXTURE_2D);
        font.func_78276_b(font.func_78256_a(s)>max ? font.func_78269_a(s,max) : s,x,y,argb);
    }

    private static void color(int argb) {
        glColor4f((argb>>16&255)/255f,(argb>>8&255)/255f,(argb&255)/255f,(argb>>>24)/255f);
    }

    private void image(ResourceLocation id,int x,int y,int w,int h,int argb) {
        glEnable(GL_TEXTURE_2D);
        mc.func_110434_K().func_110577_a(id);
        color(argb);
        glBegin(GL_QUADS);
        glTexCoord2f(0,0); glVertex2f(x,y);
        glTexCoord2f(0,1); glVertex2f(x,y+h);
        glTexCoord2f(1,1); glVertex2f(x+w,y+h);
        glTexCoord2f(1,0); glVertex2f(x+w,y);
        glEnd();
    }

    static void rect(int x,int y,int w,int h,int argb) {
        glDisable(GL_TEXTURE_2D);
        color(argb);
        glBegin(GL_QUADS);
        glVertex2f(x,y); glVertex2f(x,y+h);
        glVertex2f(x+w,y+h); glVertex2f(x+w,y);
        glEnd();
    }

    private static void outline(int x,int y,int w,int h,int argb) {
        rect(x,y,w,1,argb); rect(x,y+h-1,w,1,argb);
        rect(x,y,1,h,argb); rect(x+w-1,y,1,h,argb);
    }

    private static void diamond(int x,int y,int r,int argb) {
        glDisable(GL_TEXTURE_2D);
        color(argb);
        glBegin(GL_QUADS);
        glVertex2f(x,y-r); glVertex2f(x+r,y);
        glVertex2f(x,y+r); glVertex2f(x-r,y);
        glEnd();
    }
}
