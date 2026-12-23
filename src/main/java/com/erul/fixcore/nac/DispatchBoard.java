package com.erul.fixcore.nac;

import java.util.*;
import net.minecraftforge.fluids.FluidStack;
import com.erul.fixcore.nac.OpticalPlan.Station;
import static com.erul.fixcore.nac.OpticalPlan.Station.*;

/** One immutable-by-convention layout per published recipe. Indices always follow GT's
 * item-then-fluid order, even when the surrounding panels use a different order. */
final class DispatchBoard {
    static final class Feed {
        final Map<Station,Integer> targets;
        final boolean fluid;
        final String detail;
        int x,y;
        Feed(Map<Station,Integer> targets,boolean fluid,Map<Station,Set<Station>> next) {
            this.targets=targets;
            this.fluid=fluid;
            if(targets.size()==1) {
                Station step=targets.keySet().iterator().next();
                Set<Station> visited=EnumSet.noneOf(Station.class);
                StringJoiner path=new StringJoiner("  →  ");
                while(visited.add(step)) {
                    path.add(step.label);
                    Set<Station> after=next.get(step);
                    if(step==MATRIX || after==null || after.size()!=1) break;
                    step=after.iterator().next();
                }
                detail=path.toString();
            } else {
                StringJoiner split=new StringJoiner("   /   ");
                targets.forEach((s,n)->split.add(s.label+"  "+amount(n,fluid)));
                detail=split.toString();
            }
        }
    }
    static String amount(long n,boolean fluid) {
        return String.format(Locale.ROOT,"%,d",n)+(fluid?" L":"");
    }
    enum Port { TOP_LEFT, TOP_RIGHT, LEFT, RIGHT, LOWER_RIGHT, LOWER_LEFT, BOTTOM, TOP }
    static final class Panel {
        final Port port;
        final String title;
        final int x,y,w,h;
        final List<Feed> feeds;
        final Set<Station> stations=EnumSet.noneOf(Station.class);
        Panel(Port port,String title,List<Feed> feeds,int cx,int cy,int cols) {
            this.port=port;
            this.title=title;
            this.feeds=feeds;
            w=cols==0?80:cols*22+8;
            h=cols==0?22:(1+(feeds.size()-1)/cols)*22+18;
            x=cx-w/2;
            y=cy-h/2;
            for(int i=0;i<feeds.size();i++) {
                Feed f=feeds.get(i);
                if(f.targets.size()==1) stations.addAll(f.targets.keySet());
                if(cols==0) { f.x=x+w-19; f.y=y+3; continue; }
                int row=i/cols, n=Math.min(cols,feeds.size()-row*cols);
                f.x=x+7+(cols-n)*11+(i%cols)*22;
                f.y=y+18+row*22;
            }
        }
        boolean active(Feed focus) {
            return focus!=null && (feeds.contains(focus) || !Collections.disjoint(stations,focus.targets.keySet()));
        }
    }
    final List<Feed> feeds=new ArrayList<>();
    final List<Panel> panels=new ArrayList<>();
    final String title,reward;
    final boolean optics;

    DispatchBoard(OpticalPlan plan) {
        title=plan.route.label+(plan.route==OpticalPlan.Route.SPECIAL?"生产线":"电路生产线");
        int score=NacUpgrades.score(plan.product);
        reward=score>0?"+"+score+" 科研点":"中间件";
        Map<Station,Set<Station>> next=new EnumMap<>(Station.class);
        plan.producer.forEach((part,from)->{
            Map<Station,Integer> uses=plan.demands.get(part);
            if(uses!=null) next.computeIfAbsent(from,k->EnumSet.noneOf(Station.class)).addAll(uses.keySet());
        });
        plan.raw.forEach((part,n)->feeds.add(new Feed(plan.demands.get(part),false,next)));
        for(FluidStack liquid:plan.liquids) {
            Map<Station,Integer> targets=new EnumMap<>(Station.class);
            plan.byStation.forEach((s,list)->{
                for(FluidStack f:list) if(f.isFluidEqual(liquid)) targets.put(s,f.amount);
            });
            feeds.add(new Feed(targets,true,next));
        }
        optics=plan.route==OpticalPlan.Route.OPTICAL && select(OPTICS).isEmpty() && select(BOARD,ETCH,WIRE).isEmpty();
        layout();
    }
    private List<Feed> select(Station... stations) {
        List<Feed> result=new ArrayList<>();
        for(Feed f:feeds) for(Station s:stations) {
            // A shared input is billed once. Its other destinations light up on hover.
            if(f.targets.size()==1?f.targets.containsKey(s):s==MATRIX) { result.add(f); break; }
        }
        return result;
    }
    private void panel(Port port,String label,List<Feed> list,int cx,int cy,int cols) {
        if(list.isEmpty()) return;
        panels.add(new Panel(port,label,list,cx,cy,cols));
    }
    private void layout() {
        List<Feed> part=select(PART), casing=select(CASE), foil=select(FOIL), cut=select(CUT);
        List<Feed> top=casing.isEmpty()?foil:casing;
        boolean extra=!casing.isEmpty() && !foil.isEmpty();
        if(feeds.size()==2 && !select(OPTICS).isEmpty() && !select(ETCH).isEmpty()) {
            panel(Port.LEFT,OPTICS.label,select(OPTICS),45,132,3);
            panel(Port.RIGHT,ETCH.label,select(ETCH),199,132,3);
            return;
        }
        if(!feeds.isEmpty() && feeds.size()<=6 && feeds.get(0).targets.size()==1) {
            Station only=feeds.get(0).targets.keySet().iterator().next();
            if(select(only).size()==feeds.size()) {
                panel(Port.TOP,only.label,feeds,122,63,Math.max(4,feeds.size()));
                return;
            }
        }
        // Reposition stacks without changing their NEI ingredient indices.
        List<Station> right=new ArrayList<>();
        for(Station s:new Station[]{BOARD,CLEAN,ETCH,BIO,OPTICS,WIRE,SUPER})
            if(!select(s).isEmpty()) right.add(s);
        Station upper=casing.isEmpty()?FOIL:CASE;
        if(top.isEmpty() && right.size()>1) {
            upper=right.remove(0);
            top=select(upper);
        }
        boolean compact=right.size()>2;
        int height=0;
        for(Station s:right) height+=rowHeight(select(s).size(),compact)+2;
        List<Feed> direct=select(MATRIX);
        boolean tall=height>96;
        if(part.size()>12 || top.size()>6 || cut.size()>9 || height>140 || (tall && direct.size()>4)
                || direct.size()>(extra?6:9) || (extra && foil.size()>2)) {
            overflow();
            return;
        }
        int cols=part.size()>6?6:Math.max(3,part.size());
        panel(Port.TOP_LEFT,PART.label,part,top.isEmpty()?122:cols==6?80:74,63,cols);
        panel(Port.TOP_RIGHT,upper.label,top,part.isEmpty()?122:cols==6?198:188,63,top.size()==4?2:3);
        panel(Port.LEFT,CUT.label,cut,46,cut.size()>6?146:135,3);
        int y=Math.max(97,(right.size()==1?134:145)-height/2);
        for(Station s:right) {
            List<Feed> group=select(s);
            int h=rowHeight(group.size(),compact);
            panel(y+h/2>150?Port.LOWER_RIGHT:Port.RIGHT,s.label,group,198,y+h/2,h==22?0:3);
            y+=h+2;
        }
        if(extra) panel(Port.LOWER_LEFT,FOIL.label,foil,30,213,2);
        List<Feed> shared=new ArrayList<>();
        for(Feed f:direct) if(f.targets.size()>1) shared.add(f);
        direct.removeAll(shared);
        int cx=tall?108:extra?128:122;
        int width=Math.max(3,direct.size());
        panel(Port.BOTTOM,MATRIX.label,direct,shared.isEmpty()?cx:108,213,width);
        if(!shared.isEmpty()) panel(Port.BOTTOM,shared.stream().allMatch(f->f.fluid)?"共用流体":"共用原料",
            shared,198,213,Math.max(3,shared.size()));
    }
    private static int rowHeight(int size,boolean compact) {
        return compact && size==1?22:18+22*((size+2)/3);
    }
    // Nonstandard pack recipes: 18 + 9 + 9 + 9 slots cover the 32 + 12 input limit.
    private void overflow() {
        int from=0;
        for(Port port:new Port[]{Port.TOP,Port.LEFT,Port.RIGHT,Port.BOTTOM}) {
            int to=Math.min(feeds.size(),from+(port==Port.TOP?18:9));
            if(from==to) break;
            boolean side=port==Port.LEFT || port==Port.RIGHT;
            panel(port,"分配原料",feeds.subList(from,to),side?(port==Port.LEFT?46:198):122,
                side?146:port==Port.TOP?63:213,side?3:9);
            from=to;
        }
    }
}
