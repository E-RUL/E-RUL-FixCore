package com.erul.fixcore.nac;

import com.gtnewhorizons.modularui.api.GlStateManager;
import java.awt.Color;
import java.awt.RadialGradientPaint;
import org.lwjgl.opengl.GL11;

/** Tiny reusable sprites, in PanelCanvas design coordinates. The page atlas stays static. */
final class NacOrbit {
    private static final NacAtlas LIGHT=new NacAtlas();
    private static final double TURN=2*Math.PI;
    private static final long START=System.nanoTime();

    private static void light() {
        LIGHT.update("light",32,32,2,g->{
            g.setPaint(new RadialGradientPaint(16,16,16,new float[]{0,.22f,.32f,.5f,1},
                new Color[]{Color.WHITE,Color.WHITE,new Color(255,255,255,140),
                    new Color(255,255,255,64),new Color(255,255,255,0)}));
            g.fillRect(0,0,32,32);
        });
        LIGHT.bind();
    }
    // One render-thread scratch space. Geometry is in design units; the GUI supplies its own scale.
    private static final NacOrbit DRAW=new NacOrbit();
    private static final double[] X={310,352,396,437,475,516,333,423,492};
    private static final double[] Y={54,26,45,32,59,32,67,66,16};
    private static final int[] PATH={0,1,2,3,4,5,8,4,7,2,6};
    private static final int N=96;
    private final double[] cos=new double[N+1],sin=new double[N+1];
    private final double[] x=new double[12],y=new double[12],z=new double[12];
    private final double[] vx=new double[12],vy=new double[12],vz=new double[12];
    private final int[] edges=new int[60],faces=new int[60];
    private double left,right,top,bottom,time,alpha;

    private NacOrbit() {
        for(int i=0;i<=N;i++) {cos[i]=Math.cos(i*TURN/N);sin[i]=Math.sin(i*TURN/N);}
        // Icosahedron, with two staggered pentagons around its polar axis.
        vz[0]=1;vz[11]=-1;
        for(int i=0;i<10;i++) {
            double angle=i*TURN/10;
            vx[i+1]=2*Math.cos(angle)/Math.sqrt(5);
            vy[i+1]=2*Math.sin(angle)/Math.sqrt(5);
            vz[i+1]=(i%2==0?1:-1)/Math.sqrt(5);
        }
        int e=0,f=0;
        for(int i=0;i<12;i++) for(int j=0;j<i;j++) if(adjacent(i,j)) {
            edges[e++]=i;edges[e++]=j;
            for(int k=0;k<j;k++) if(adjacent(i,k)&&adjacent(j,k)) {
                faces[f++]=i;faces[f++]=j;faces[f++]=k;
            }
        }
    }
    private boolean adjacent(int i,int j) {return vx[i]*vx[j]+vy[i]*vy[j]+vz[i]*vz[j]>.4;}
    static void header(long now,float header) {
        double t=(now-START)*1e-9;
        if(header>0) DRAW.constellation(t,header);
        if(header<1) DRAW.wheel(t,448,40,.66f,1-header,true);
    }
    static void home(long now,float dx,float dy,float opacity) {
        DRAW.wheel((now-START)*1e-9,495+dx,166+dy,.85f,opacity,false);
    }
    private void begin(double sec,double opacity,double l,double r,double t,double b) {
        time=sec;alpha=opacity;left=l;right=r;top=t;bottom=b;
        light();
        GL11.glBegin(GL11.GL_QUADS);
    }
    private void ink(int rgb,double strength) {
        GlStateManager.color((rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f,(float)(alpha*strength));
    }
    private static void vertex(double px,double py,float v) {
        GL11.glTexCoord2f(.5f,v);GL11.glVertex2d(px,py);
    }
    // Stretch the diameter of the soft light sprite across a stroke. No hardware line smoothing.
    private void line(double a,double b,double c,double d,double width) {
        double dx=c-a,dy=d-b,len=Math.sqrt(dx*dx+dy*dy);
        if(len<.01)return;
        double u=0,v=1;
        if(Math.min(a,c)<left || Math.max(a,c)>right) {
            if(dx==0)return;
            u=Math.max(u,((dx>0?left:right)-a)/dx);v=Math.min(v,((dx>0?right:left)-a)/dx);
        }
        if(Math.min(b,d)<top || Math.max(b,d)>bottom) {
            if(dy==0)return;
            u=Math.max(u,((dy>0?top:bottom)-b)/dy);v=Math.min(v,((dy>0?bottom:top)-b)/dy);
        }
        if(u>=v)return;
        c=a+v*dx;d=b+v*dy;a+=u*dx;b+=u*dy;
        double nx=-dy*width/len,ny=dx*width/len;
        vertex(a+nx,b+ny,1);vertex(c+nx,d+ny,1);vertex(c-nx,d-ny,0);vertex(a-nx,b-ny,0);
    }
    private double margin(double a,double b) {return Math.min(Math.min(a-left,right-a),Math.min(b-top,bottom-b));}
    private void dot(double a,double b,double r,int color,double strength) {
        double m=margin(a,b);
        if(m<=0)return;
        ink(color,strength*Math.min(1,m/r));
        float size=(float)Math.min(m,r);
        quad(a,b,size,size);
    }
    private void star(double a,double b,double r,double angle,double glow) {
        glow*=Math.min(1,(margin(a,b)-r)/4);
        if(glow<=0)return;
        dot(a,b,r*1.45,0xffac21,.38*glow);
        double h=r*Math.cos(angle),k=r*Math.sin(angle);
        ink(0xb6710d,glow);
        line(a-h,b-k,a+h,b+k,1.18);line(a+k,b-h,a-k,b+h,1.18);
        dot(a,b,4,0xef9c11,glow);dot(a,b,1.9,0xfff8c7,glow);
    }
    private void constellation(double t,double weight) {
        begin(t,weight,303,526,7,77);
        try {
            dust(414,43,103,30,43);
            // Incommensurate frequencies keep neighbouring joints from moving in lockstep.
            for(int i=0;i<X.length;i++) {
                double phase=i*2.39;
                x[i]=X[i]+(i==0||i==5?5:11)*Math.sin(t*(.69+.047*i)+phase)+3*Math.sin(1.67*t-phase);
                y[i]=Y[i]+(i>=6?6:12)*Math.cos(t*(1.13-.053*i)-phase)+2.4*Math.sin(1.9*t+phase);
            }
            for(int i=1;i<PATH.length;i++) {
                int a=PATH[i-1],b=PATH[i];
                ink(0xae7019,.70+.14*Math.sin(t*2-i));line(x[a],y[a],x[b],y[b],1.24);
            }
            for(int i=0;i<3;i++) {
                int a=6+i,b=1+i;
                ink(0xc38822,.26+.25*Math.sin(i*2.1+t*1.24));line(x[a],y[a],x[b],y[b],1);
            }
            for(int i=0;i<X.length;i++) {
                double pulse=.5+.5*Math.sin(2.4*t+3*i);
                if(i==2||i==4||i==1)star(x[i],y[i],(i==2?8:4)+2*pulse,.45*Math.sin(t+i),.92);
                else dot(x[i],y[i],2.6+pulse,0xc27d13,.95);
            }
            trace(t*1.55,1);trace(10-((t*.98+1.7)%10),-1);
        } finally {GL11.glEnd();}
    }
    private void trace(double phase,int direction) {
        for(int i=12;i>=0;i--) {
            double s=(phase-direction*i*.028+10)%10;int j=(int)s,a=PATH[j],b=PATH[j+1];
            double f=s-j,px=x[a]+(x[b]-x[a])*f,py=y[a]+(y[b]-y[a])*f;
            double power=Math.min(1,Math.min(s,10-s)*3)*(1-i/13d);
            dot(px,py,i==0?7:2.8,0xffa311,power);
            if(i==0)dot(px,py,2.2,0xfff4ae,power);
        }
    }
    private void dust(double cx,double cy,double w,double h,int count) {
        for(int i=0;i<count;i++) {
            double u=time*(.42+.09*(i%4))+i*2.4;
            double a=cx+w*((i*71%137)/68.-1)+5*Math.cos(u),b=cy+h*((i*91%107)/53.-1)+4*Math.sin(u*1.31);
            double pulse=.52+.31*Math.sin(2*u);
            if(i%17==8)star(a,b,4+pulse*2,u*.31,pulse);
            else dot(a,b,1.45+pulse*.5,0xb78126,pulse);
        }
    }
    private void wheel(double t,float cx,float cy,float scale,float weight,boolean small) {
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(cx,cy,0);GlStateManager.scale(scale,scale,1);
            if(small)begin(t,weight,-228,118,-53,56);
            else begin(t,weight,-155,169,Math.max(-78,(88-cy)/scale),78);
            try {
                dust(small?-52:6,0,small?166:157,small?50:75,104);
                branch(-1,small?1.36:1);branch(1,1);
                // Tilt, projected eccentricity, and orbital speed are independent.
                ring(82,82,0,t*.29,0xc29242,.56,1.12);
                ring(99,99,0,-t*.21,0xc29242,.39,1.05);
                ticks(t*.31);
                for(int i=0;i<3;i++) satellite(i,false);
                project(t,small?51:55);
                wire(false);
                ticksInner(-t*.73);
                crystal(t);
                facets(small?51:55);
                wire(true);
                for(int i=0;i<3;i++) satellite(i,true);
            } finally {GL11.glEnd();}
        } finally {GlStateManager.popMatrix();}
    }
    private void branch(int side,double span) {
        double a=0,b=0;
        for(int i=0;i<6;i++) {
            double u=time*(.58+.09*i)+i*2.24+side;
            double c=side*(67+i*19+13*Math.sin(u))*span,d=39*Math.cos(i*1.71+side)+17*Math.sin(u*.97);
            if(i>0){ink(0xb38336,.51);line(a,b,c,d,1.08);}
            if(i==2 || i==4)star(c,d,5+Math.sin(u*2),u*.23,.76);
            else dot(c,d,2.6,0xbe8827,.8);
            a=c;b=d;
        }
    }
    private void ring(double a,double b,double angle,double phase,int color,double power,double width) {
        double c=Math.cos(angle),s=Math.sin(angle),u=Math.cos(phase),v=Math.sin(phase);
        double px=a*c,py=a*s;
        for(int i=1;i<=N;i++) {
            double xx=cos[i]*a*c-sin[i]*b*s,yy=cos[i]*a*s+sin[i]*b*c;
            double wave=Math.max(0,cos[i]*u+sin[i]*v);
            ink(color,power*(.7+.3*wave));line(px,py,xx,yy,width);
            px=xx;py=yy;
        }
    }
    private void ticks(double phase) {
        double c=Math.cos(phase),s=Math.sin(phase);
        for(int i=0;i<N;i++) {
            double a=cos[i]*c-sin[i]*s,b=cos[i]*s+sin[i]*c;
            boolean major=i%8==0;
            double inner=major?69:i%4==0?73:76;
            ink(0xb07b27,major?.9:.63);line(a*inner,b*inner,a*79,b*79,major?1.65:1.12);
            if(major)dot(86*a,86*b,2.5,0xb27115,.76);
            // Counter-rotating segments around the inner rim.
            if(i%24<16) {
                double p=cos[i]*c+sin[i]*s,q=sin[i]*c-cos[i]*s;
                double u=cos[i+1]*c+sin[i+1]*s,v=sin[i+1]*c-cos[i+1]*s;
                ink(0xb07817,.74);line(61*p,61*q,61*u,61*v,1.4);
                if(i%24==0)star(61*p,61*q,4,phase,.95);
            }
        }
    }
    private void ticksInner(double phase) {
        ring(27,27,0,phase,0xb77c1d,.87,1.24);
        for(int i=0;i<4;i++) {
            double p=phase+i*TURN/4,c=Math.cos(p),s=Math.sin(p);
            ink(0xa6680d,.88);line(25*c,25*s,30*c,30*s,1.42);
        }
    }
    // Split each ellipse at the sky plane so the far half travels behind the crystal.
    private void satellite(int i,boolean near) {
        double phase=time*(i==0?.94:i==1?-.76:1.17)+i*2.19;
        double angle=i==0?-.34+.23*Math.sin(.61*time):i==1?.45+.31*Math.cos(.52*time):1.24+.51*Math.sin(.48*time);
        double a=i==0?151:i==1?128:101,b=35+i*5+12*Math.cos(time*.84+i*2.32);
        double c=Math.cos(angle),s=Math.sin(angle);
        int first=near?0:N/2;
        double px=a*c*cos[first],py=a*s*cos[first];
        ink(i==1?0xa68c61:0xad751b,near?.77:.38);
        for(int j=first+1;j<=first+N/2;j++) {
            double xx=a*cos[j]*c-b*sin[j]*s,yy=a*cos[j]*s+b*sin[j]*c;
            line(px,py,xx,yy,near?1.4:1.23);px=xx;py=yy;
        }
        for(int k=13;k>=0;k--) {
            double f=phase-(i==1?-.017:.017)*k,depth=Math.sin(f);
            if((depth>=0)!=near)continue;
            double u=a*Math.cos(f),v=b*depth,xx=u*c-v*s,yy=u*s+v*c;
            double size=1+.22*depth;
            if(k>0) dot(xx,yy,3.3*size,0xee9f1d,(1-k/14.)*.57);
            else {
                dot(xx,yy,11*size,0xf3a01a,.56);
                dot(xx,yy,5.7*size,0x975b09,.98);
                dot(xx-.45,yy-.65,3.2*size,0xfff0aa,1);
            }
        }
    }
    // A separate, opaque double pyramid. Two stagger-free hexagons form the thin girdle.
    private static final int SIDES=6;
    private final double[] rx=new double[2*SIDES+2],ry=new double[2*SIDES+2],rz=new double[2*SIDES+2];
    private void crystal(double t) {
        double spin=.36-1.03*t,tilt=.18+.18*Math.sin(.89*t),roll=.125*Math.sin(.68*t+.8);
        double ca=Math.cos(tilt),sa=Math.sin(tilt),cb=Math.cos(roll),sb=Math.sin(roll);
        for(int i=0;i<rx.length;i++) {
            boolean tip=i>=2*SIDES;
            double angle=spin+(i%SIDES)*TURN/SIDES;
            double u=tip?0:10.2*Math.cos(angle),v=tip?(i==2*SIDES?-17:17):(i<SIDES?-.85:.85);
            double w=tip?0:10.2*Math.sin(angle),h=ca*v-sa*w;
            rz[i]=sa*v+ca*w;
            rx[i]=cb*u-sb*h;ry[i]=sb*u+cb*h;
        }
        dot(0,0,25,0xff973e,.32);
        dot(0,0,17,0xcd2244,.22);
        for(int i=0;i<SIDES;i++) {
            int j=(i+1)%SIDES;
            cut(2*SIDES,i,j,-1);
            cut(2*SIDES+1,j+SIDES,i+SIDES,1);
            cut(i,i+SIDES,j+SIDES,0);
            cut(i,j+SIDES,j,0);
        }
    }
    // Work in view space so the highlights stay tied to the light as the ruby turns.
    private void cut(int a,int b,int c,int band) {
        double ux=rx[b]-rx[a],uy=ry[b]-ry[a],uz=rz[b]-rz[a];
        double vx=rx[c]-rx[a],vy=ry[c]-ry[a],vz=rz[c]-rz[a];
        double nx=uy*vz-uz*vy,ny=uz*vx-ux*vz,nz=ux*vy-uy*vx;
        if(nz<=0)return;
        double inv=1/Math.sqrt(nx*nx+ny*ny+nz*nz);
        nx*=inv;ny*=inv;nz*=inv;
        double key=Math.max(0,-.59*nx-.66*ny+.46*nz);
        double glint=Math.pow(Math.max(0,-.42*nx-.43*ny+.799*nz),32);
        double bounce=Math.pow(Math.max(0,.76*nx+.43*ny+.48*nz),8);
        double tone=.16+.76*key+.52*bounce;
        int shade=band==0?mix(0x860d2a,0xffb486,.26+.66*nz*nz):
            mix(0x530c2b,0xff2447,tone);
        ink(mix(shade,0xffecd3,.92*glint),1);
        vertex(rx[a],ry[a],.5f);vertex(rx[c],ry[c],.5f);
        vertex(rx[b],ry[b],.5f);vertex(rx[b],ry[b],.5f);
        if(band==0)return;
        // A second, smaller reflecting plane runs from each tip to the girdle.
        ink(band<0?0xffc193:0xff6970,.10+.32*key+.23*bounce);
        vertex(rx[a],ry[a],.5f);vertex(rx[c],ry[c],.5f);
        vertex(rx[c]-.33*(rx[c]-rx[b]),ry[c]-.33*(ry[c]-ry[b]),.5f);
        vertex(rx[a],ry[a],.5f);
        ink(0xffe7ad,.12+.47*glint+.27*bounce);
        line(rx[a],ry[a],rx[c],ry[c],.77);
    }
    private static int mix(int a,int b,double f) {
        f=Math.min(1,f);
        int r=(int)((a>>16)*(1-f)+(b>>16)*f),g=(int)((a>>8&255)*(1-f)+(b>>8&255)*f);
        return r<<16|g<<8|(int)((a&255)*(1-f)+(b&255)*f);
    }
    private void project(double t,double radius) {
        double yaw=.78*t+.21*Math.sin(t*.8),pitch=.49*t+.32*Math.cos(.6*t),roll=.24*t+.2;
        double ca=Math.cos(yaw),sa=Math.sin(yaw),cb=Math.cos(pitch),sb=Math.sin(pitch),cc=Math.cos(roll),sc=Math.sin(roll);
        for(int i=0;i<12;i++) {
            double u=ca*vx[i]+sa*vz[i],v=ca*vz[i]-sa*vx[i];
            double w=cb*vy[i]-sb*v;
            z[i]=sb*vy[i]+cb*v;
            double perspective=radius/(1-.24*z[i]);
            x[i]=(u*cc-w*sc)*perspective;y[i]=(w*cc+u*sc)*perspective;
        }
    }
    private void facets(double radius) {
        // Soft facets catch a fixed upper-left light. Winding is clockwise in screen coordinates.
        for(int k=0;k<faces.length;k+=3) {
            int a=faces[k],b=faces[k+1],c=faces[k+2];
            double depth=(z[a]+z[b]+z[c])/3;
            if(depth<.16)continue;
            double light=depth*.72-(x[a]+x[b]+x[c]+y[a]+y[b]+y[c])/(radius*6);
            ink(0xf0a522,.03+.14*Math.max(0,light));
            if((x[b]-x[a])*(y[c]-y[a])>(x[c]-x[a])*(y[b]-y[a])){int swap=b;b=c;c=swap;}
            vertex(x[a],y[a],.5f);vertex(x[b],y[b],.5f);vertex(x[c],y[c],.5f);vertex(x[c],y[c],.5f);
        }
    }
    private void wire(boolean near) {
        // Equator-crossing edges project outside the central gem. Midpoint depth
        // suffices for ordering and keeps each edge a single continuous stroke.
        for(int k=0;k<edges.length;k+=2) {
            int a=edges[k],b=edges[k+1];double d=(z[a]+z[b])*.5;
            if((d>0)!=near)continue;
            ink(0x9c620c,.63+.4*d);line(x[a],y[a],x[b],y[b],1.58+.81*d);
            // A thin glint on the closest struts remains visible across the dark ruby.
            if(d>.52) {
                ink(0xffdf83,1.55*(d-.52));line(x[a],y[a],x[b],y[b],.91);
            }
        }
        for(int i=0;i<12;i++) {
            if((z[i]>0)!=near)continue;
            dot(x[i],y[i],3.55+1.5*z[i],0xae6d0d,.69+.3*z[i]);
            if(z[i]>.1) dot(x[i],y[i],2.6,0xffe392,z[i]);
        }
    }
    // The orbits are anchored to the viewport. Only the transparent node layer scrolls.
    static void research(long now,float opacity) {
        double sec=(now-START)*1e-9;
        light();
        for(int i=0;i<70;i+=5) {
            float pulse=(float)(.5+.5*Math.sin(sec*2+i*1.4));
            double x=26+i*91%276,y=127+i*125%400;
            if(x>31 && x<291 && y>132) gold(x,y,3+pulse*3,opacity*.55f*pulse);
        }
        track(136,146,0,sec*TURN/18,opacity);
        track(94,164,49,1-sec*TURN/13,opacity);
        track(94,164,-49,3+sec*TURN/15,opacity);
    }
    private static void track(int a,int b,int angle,double phase,float opacity) {
        double t=Math.toRadians(angle),c=Math.cos(t),s=Math.sin(t);
        for(int i=9;i>=0;i--) {
            double u=phase-(angle==49?-1:1)*.021*i;
            double x=a*Math.cos(u),y=b*Math.sin(u);
            double px=164+x*c-y*s,py=(angle==0?292:290)+x*s+y*c;
            float fade=(float)Math.min(1,Math.min(px-30,292-px)/8);
            if(fade>0) gold(px,py,i==0?6:3,opacity*fade*(i==0?.92f:.52f-i*.05f));
        }
    }
    private static void gold(double x,double y,float r,float alpha) {
        GlStateManager.color(1,.65f,.08f,alpha);
        sprite(x,y,r);
    }
    private static void sprite(double x,double y,float r) {
        sprite(x,y,r,r);
    }
    static void sprite(double x,double y,float r,float h) {
        GL11.glBegin(GL11.GL_QUADS);
        quad(x,y,r,h);
        GL11.glEnd();
    }
    private static void quad(double x,double y,float r,float h) {
        GL11.glTexCoord2f(0,1);GL11.glVertex2d(x-r,y+h);
        GL11.glTexCoord2f(1,1);GL11.glVertex2d(x+r,y+h);
        GL11.glTexCoord2f(1,0);GL11.glVertex2d(x+r,y-h);
        GL11.glTexCoord2f(0,0);GL11.glVertex2d(x-r,y-h);
    }
}
