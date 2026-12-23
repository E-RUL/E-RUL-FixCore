package com.erul.fixcore.nac;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import org.lwjgl.opengl.GL11;

/** Local +Z points along the aisle. A separate untextured batch for the complete instrument set. */
final class RoomRenderer extends TileEntitySpecialRenderer {
    private static final int INK=0x171519, STEEL=0x64492c, EDGE=0xe3b364, DIM=0x916026,
        GOLD=0xffb52d, IVORY=0xffecad, LIGHT=0xffce53, ALERT=0xff4925, RUBY=0xb91f3a;
    private static final long START=System.nanoTime();
    private final Tessellator batch=Tessellator.field_78398_a;

    @Override public void func_147500_a(TileEntity tile,double x,double y,double z,float partial) {
        int flags=((DispatchTile)tile).display, dir=flags&7;
        int front=tile.func_145832_p();
        if(front<2 || front>5) front=3;
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT|GL11.GL_CURRENT_BIT|GL11.GL_LIGHTING_BIT);
        try {
            GL11.glTranslated(x+.5,y,z+.5);
            GL11.glRotatef(front==3?180:front==4?90:front==5?-90:0,0,1,0);
            GL11.glScalef(-1,1,1);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            batch.func_78382_b();
            batch.func_78380_c(0xf000f0);
            boolean fault=(flags&DispatchTile.FAULT)!=0, active=(flags&DispatchTile.ACTIVE)!=0;
            int lamp=fault?ALERT:(flags&8)==0?0x534430:active?IVORY:LIGHT;
            for(int i=-4;i<=4;i++) {
                int c=lamp;
                panel(i/16.,.5,-.502,.0625,.063,c);
                panel(0,.5+i/16.,-.503,.063,.0625,c);
            }
            batch.func_78381_a();
            if(dir<2 || dir>5) return;
            GL11.glScalef(-1,1,1);
            GL11.glRotatef((dir==3?180:dir==4?90:dir==5?-90:0)-(front==3?180:front==4?90:front==5?-90:0),0,1,0);
            GL11.glScalef(-1,1,1);
            batch.func_78382_b();
            batch.func_78380_c(0xf000f0);
            double time=(System.nanoTime()-START)*1e-9;
            wall(flags,time);
            for(int side=-1;side<=1;side+=2) {
                rack(side*3,flags);
                rack(side*4,flags);
                desk(side*2.5,flags);
                strip(side*1.32,.085,.012,.56,8.43,DIM);
                strip(side*1.32,.031,.014,.56,8.43,LIGHT);
                for(int i=1;i<=8;i++) strip(side*1.21,.11,.014,i-.12,i+.12,i%4==0?IVORY:GOLD);
            }
            gate(time);
            batch.func_78381_a();
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    private void vertex(double x,double y,double z) { batch.func_78377_a(x,y,z); }
    private void panel(double x,double y,double z,double width,double height,int color) {
        batch.func_78378_d(color);
        double a=width/2,b=height/2;
        vertex(x-a,y-b,z); vertex(x+a,y-b,z); vertex(x+a,y+b,z); vertex(x-a,y+b,z);
    }
    private void strip(double x,double width,double y,double near,double far,int color) {
        batch.func_78378_d(color);
        double a=width/2;
        vertex(x-a,y,near); vertex(x+a,y,near); vertex(x+a,y,far); vertex(x-a,y,far);
    }
    // Solid quads keep the engraving the same width with or without shaders.
    private void stroke(double x,double y,double u,double v,double z,double w,int color) {
        double dx=u-x,dy=v-y,k=w*.5/Math.sqrt(dx*dx+dy*dy);
        double a=-dy*k,b=dx*k;
        batch.func_78378_d(color);
        vertex(x+a,y+b,z);vertex(x-a,y-b,z);vertex(u-a,v-b,z);vertex(u+a,v+b,z);
    }
    private void jewel(double x,double y,double z,double w,double h,int color) {
        batch.func_78378_d(color);
        vertex(x-w,y,z);vertex(x,y+h,z);vertex(x+w,y,z);vertex(x,y-h,z);
    }
    private void crystal(double x,double y,double z,double r) {
        jewel(x,y,z,r*.75,r*1.2,IVORY);
        jewel(x,y,z-.006,r*.62,r*1.05,RUBY);
        batch.func_78378_d(0xff8072);
        vertex(x-r*.62,y,z-.012);vertex(x,y+r*1.05,z-.012);
        vertex(x,y,z-.012);vertex(x-r*.62,y,z-.012);
    }
    // Matching star and facets on either side of the wordmark.
    private void seal(double x,double y,double z,double r,double phase) {
        for(int i=0;i<6;i++) {
            double a=phase+i*Math.PI/3,b=a+2*Math.PI/3;
            stroke(x+r*Math.cos(a),y+r*Math.sin(a),x+r*Math.cos(b),y+r*Math.sin(b),z,.028,GOLD);
        }
        crystal(x,y,z-.008,r*.41);
    }
    private void gate(double time) {
        double pulse=.5-.5*Math.cos(time*Math.PI/3);
        // Fine ivory lettering with a gold crossbar.
        double z=-.548;
        panel(-.66,5.46,z,.065,.42,IVORY);panel(-.34,5.46,z,.065,.42,IVORY);
        stroke(-.66,5.65,-.34,5.27,z,.063,IVORY);
        stroke(-.185,5.26,0,5.67,z,.067,IVORY);stroke(0,5.67,.185,5.26,z,.067,IVORY);
        panel(0,5.399,z-.004,.21,.05,GOLD);
        panel(.33,5.46,z,.064,.32,IVORY);
        for(int i=-1;i<=1;i+=2) {
            panel(.54,5.46+i*.18,z,.29,.06,IVORY);
            stroke(.327,5.46+i*.137,.402,5.46+i*.181,z,.061,IVORY);
            seal(i*1.12,5.46,-.532,.292,time*.19);
            // Two chamfered rails frame each jamb.
            for(int j=0;j<2;j++) {
                double x=i*(3.82+.31*j),y=5.29+.32*j;
                int c=j==0?GOLD:DIM;
                stroke(i*1.45,y,i*3.49,y,-.522,.034,c);
                stroke(i*3.49,y,x,4.96,-.522,.034,c);
                panel(x,2.62,-.522,.034,4.69,c);
                stroke(x,.29,i*3.975,.13,-.522,.034,GOLD);
            }
            panel(i*2.51,5.45,-.531,1.96,.046,GOLD);
            jewel(i*(1.61+1.77*pulse),5.45,-.543,.143,.069,IVORY);
            for(int k=0;k<17;k++)panel(i*(1.56+k*.115),5.52,-.532,.015,k%4==0?.081:.038,EDGE);
            for(int k=0;k<2;k++){
                double y=.51+4.25*k;
                jewel(i*3.975,y,-.535,.205,.276,GOLD);
                jewel(i*3.975,y,-.542,.158,.226,INK);
                crystal(i*3.975,y,-.55,.128);
            }
            panel(i*3.975,2.635,-.524,.045,3.64,DIM);
            for(int k=0;k<23;k++)panel(i*4.055,.94+.154*k,-.527,k%5==1?.102:.05,.017,EDGE);
            double y=.92+3.43*(.5-.5*Math.cos(time*Math.PI/2));
            panel(i*3.975,y,-.534,.05,.53,GOLD);
            jewel(i*3.975,y,-.547,.096,.193,IVORY);
            jewel(i*3.975,y,-.553,.038,.113,GOLD);
        }
    }
    private int station(int flags,int i) {
        if((flags&8)==0) return DIM;
        boolean ready=(flags&(1<<(5+i)))!=0;
        if((flags&(1<<(17+i)))!=0) return ready?IVORY:DIM;
        return ready?GOLD:ALERT;
    }
    private void rack(double x,int flags) {
        panel(x,2.5,4.49,.94,4.91,STEEL);
        panel(x,2.5,4.48,.87,4.78,INK);
        panel(x,4.69,4.46,.68,.055,IVORY);
        for(int i=0;i<9;i++) {
            double y=4.27-i*.47;
            panel(x,y,4.46,.78,.36,0x382e26);
            panel(x-.26,y,4.45,.12,.25,station(flags,i));
            for(int j=0;j<3;j++) panel(x+.055,y-.083+.083*j,4.45,.38,.042,INK);
            panel(x+.317,y+.055,4.45,.047,.068,(9+i+(int)x)%5==0?IVORY:GOLD);
            panel(x+.317,y-.055,4.45,.047,.045,EDGE);
        }
    }
    private void desk(double x,int flags) {
        panel(x,.56,1.485,1.92,.76,STEEL);
        panel(x,.56,1.475,1.81,.67,INK);
        panel(x,.87,1.46,1.69,.03,LIGHT);
        for(int i=0;i<9;i++) {
            double u=x+(i-4)*.18;
            int color=station(flags,i);
            panel(u,.51,1.46,.126,.29,DIM);
            panel(u,.51,1.45,.075,.24,color);
            strip(u,.125,1.018,1.61,1.75,color);
        }
        // Vertical display rests on the rear of the console, with a keyboard in front.
        panel(x,1.48,2.22,1.92,.96,STEEL);
        panel(x,1.48,2.21,1.82,.86,INK);
        panel(x,1.81,2.20,1.65,.035,GOLD);
        for(int i=0;i<9;i++) {
            double u=x+(i-4)*.18;
            panel(u,1.44,2.20,.125,.45,DIM);
            int color=station(flags,i);
            for(int j=0;j<4;j++) panel(u,1.27+j*.11,2.19,.095,.069,color);
            strip(u,.127,1.018,1.81,1.91,EDGE);
            strip(u,.127,1.018,1.95,2.05,STEEL);
        }
    }
    private static final int SEGMENTS=64;
    private static final double[] COS=new double[SEGMENTS+1],SIN=new double[SEGMENTS+1];
    static {
        for(int i=0;i<=SEGMENTS;i++) {
            double angle=i*2*Math.PI/SEGMENTS;
            COS[i]=Math.cos(angle); SIN[i]=Math.sin(angle);
        }
    }
    private void orbit(double a,double b,double angle,double phase,double z,int color) {
        double c=Math.cos(angle),s=Math.sin(angle),x=a*c,y=a*s;
        for(int i=1;i<=SEGMENTS;i++) {
            double u=c*a*COS[i]-s*b*SIN[i],v=s*a*COS[i]+c*b*SIN[i];
            stroke(x,2.55+y,u,2.55+v,z,.025,color);
            x=u;y=v;
        }
        double u=a*Math.cos(phase),v=b*Math.sin(phase);
        jewel(c*u-s*v,2.55+s*u+c*v,z-.04,.097,.097,IVORY);
    }
    private void dial(double time) {
        for(int i=0;i<SEGMENTS;i++) {
            double a=COS[i],b=SIN[i],r=i%4==0?1.63:1.75;
            stroke(1.84*a,2.55+1.84*b,r*a,2.55+r*b,8.435,i%4==0?.053:.031,i%4==0?IVORY:DIM);
        }
        orbit(1.56,1.56,0,time*.31,8.43,EDGE);
        orbit(2.05,.52,-.32,time*.55,8.42,GOLD);
        orbit(2.05,.52,.32,-time*.49,8.41,GOLD);
        double angle=time*.18;
        for(int i=0;i<6;i++) {
            double a=angle+i*Math.PI/3,b=a+Math.PI/3;
            stroke(1.24*Math.cos(a),2.55+1.24*Math.sin(a),1.24*Math.cos(b),2.55+1.24*Math.sin(b),8.39,.035,EDGE);
        }
        seal(0,2.55,8.37,1.24,angle);
    }
    private void wall(int flags,double time) {
        panel(0,2.55,8.485,7.65,4.87,STEEL);
        panel(0,2.55,8.47,7.47,4.72,INK);
        for(int i=-8;i<=8;i++) panel(i*.25,2.55,8.46,.012,4.03,0x392d25);
        for(int i=-8;i<=8;i++) panel(0,2.55+i*.25,8.46,4.03,.012,0x392d25);
        dial(time);
        panel(0,.52,8.4,1.36,.045,(flags&16)!=0?IVORY:(flags&8)!=0?GOLD:ALERT);
        for(int s=-1;s<=1;s+=2) {
            panel(s*2.86,2.55,8.445,1.36,4.25,0x3a3028);
            panel(s*2.86,4.55,8.43,1.22,.065,IVORY);
            for(int i=0;i<12;i++) {
                double y=4.24-.316*i;
                panel(s*2.86,y,8.43,1.22,.27,INK);
                panel(s*2.47,y,8.415,.25,.21,station(flags,i));
                panel(s*3.03,y+.06,8.415,.65,.04,EDGE);
                panel(s*3.03,y-.06,8.415,.65,.04,GOLD);
            }
        }
    }
}
