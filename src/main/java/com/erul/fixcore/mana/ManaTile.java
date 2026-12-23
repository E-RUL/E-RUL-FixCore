package com.erul.fixcore.mana;

import java.util.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;


public final class ManaTile extends TileEntity {
    public static final int MAX=1_000_000_000;
    String owner="",id=UUID.randomUUID().toString();
    final Map<String,String> users=new LinkedHashMap<>();
    final Map<String,ManaPoint> points=new LinkedHashMap<>();
    boolean onDemand;
    int mana;
    long in,out;
    boolean infinite;
    private int rotation;
    private final ArrayList<ManaPoint> sinks=new ArrayList<>(), sources=new ArrayList<>();
    private final Map<ManaPoint,TileEntity> live=new IdentityHashMap<>();
    private static final Comparator<ManaPoint> ORDER=(a,b)->Integer.compare(b.priority,a.priority);

    boolean mayUse(EntityPlayer p) {
        String user=p.func_110124_au().toString();
        return user.equals(owner) || users.containsKey(user);
    }
    boolean bind(ManaPoint p) {
        ManaPoint prior=points.get(p.key);
        if (prior!=null && !prior.broken) return false;
        points.put(p.key,p);
        func_70296_d();
        return true;
    }
    @Override public void func_145845_h() {
        if (field_145850_b.field_72995_K) return;
        for (ManaPoint p:points.values()) {
            if (p.isFlower() && p.mode==ManaPoint.SOURCE && !p.broken) {
                FlowerPriority.queue(this);
                return;
            }
        }
        transfer();
    }
    void transfer() {
        in=out=0;
        infinite=false;
        long need=0;
        for (ManaPoint p:points.values()) {
            try {
                TileEntity r=p.resolve(this);
                if (r==null || p.mode==ManaPoint.WAIT) continue;
                if (p.mode==ManaPoint.SOURCE) {
                    if (p.unlimited()) { infinite=true; continue; }
                    p.withdrawn=0;
                    sources.add(p);
                }
                else {
                    p.demand=p.space(r);
                    if (p.demand==0) continue;
                    need+=p.demand;
                    sinks.add(p);
                }
                live.put(p,r);
            } catch (RuntimeException ex) { p.status="接口异常"; }
        }
        if (infinite) {
            // Keep the finite reserve untouched and account independently for every receiver.
            for (ManaPoint p:sinks) {
                try { out+=p.push(live.get(p),p.demand); }
                catch (RuntimeException ex) { p.status="接口异常"; }
            }
            in=out;
            sinks.clear(); sources.clear(); live.clear();
            return;
        }
        int goal=onDemand?(int)Math.min(MAX,need):MAX;
        for (ManaPoint p:sources) {
            if (mana>=goal) break;
            try {
                int received=p.withdrawn=p.pull(live.get(p),goal-mana);
                mana+=received; in+=received;
            } catch (RuntimeException ex) { p.status="接口异常"; }
        }
        sinks.sort(ORDER);
        for (int i=0,j;i<sinks.size() && mana>0;i=j) {
            j=i+1;
            while (j<sinks.size() && sinks.get(i).priority==sinks.get(j).priority) j++;
            distribute(i,j);
        }
        // IManaReceiver can accept less than requested and need not expose capacity.
        // In demand mode put any overestimate back into the very same sources.
        if (onDemand && mana>0 && in>0) {
            for (int i=sources.size()-1;i>=0 && mana>0;i--) {
                ManaPoint p=sources.get(i);
                if (p.withdrawn<=0) continue;
                try {
                    int returned=p.refund(live.get(p),Math.min(p.withdrawn,mana));
                    mana-=returned; in-=returned;
                } catch (RuntimeException ex) { p.status="退回失败"; }
            }
        }
        rotation=(rotation+1)&Integer.MAX_VALUE;
        sinks.clear(); sources.clear(); live.clear();
        if (in!=0 || out!=0) func_70296_d();
    }
    // Water filling: capped receivers return their unused share to the same priority first.
    private void distribute(int start,int end) {
        int size=end-start, active=size;
        while (active>0 && mana>0) {
            int share=mana/active, extra=mana%active;
            for (int j=0;j<size && mana>0;j++) {
                ManaPoint p=sinks.get(start+(j+rotation%size)%size);
                if (p.demand<=0) continue;
                int offer=Math.min(p.demand,share+(extra-- > 0?1:0));
                if (offer==0) continue;
                try {
                    int sent=p.push(live.get(p),offer);
                    out+=sent; mana-=sent;
                    p.demand=sent<offer?0:p.demand-sent;
                } catch (RuntimeException ex) { p.status="接口异常"; p.demand=0; }
                if (p.demand==0) active--;
            }
        }
    }
    NBTTagCompound settings() {
        NBTTagCompound t=new NBTTagCompound();
        t.func_74778_a("owner",owner); t.func_74778_a("hub",id);
        t.func_74768_a("mana",mana); t.func_74757_a("demand",onDemand);
        NBTTagList nodes=new NBTTagList(), access=new NBTTagList();
        for (ManaPoint p:points.values()) nodes.func_74742_a(p.save());
        users.forEach((uuid,name)->{
            NBTTagCompound a=new NBTTagCompound();
            a.func_74778_a("uuid",uuid); a.func_74778_a("name",name); access.func_74742_a(a);
        });
        t.func_74782_a("points",nodes); t.func_74782_a("access",access);
        return t;
    }
    void restore(NBTTagCompound t) {
        owner=t.func_74779_i("owner");
        if (t.func_74764_b("hub")) id=t.func_74779_i("hub");
        mana=Math.max(0,Math.min(MAX,t.func_74762_e("mana")));
        onDemand=t.func_74767_n("demand");
        users.clear(); points.clear();
        NBTTagList nodes=t.func_150295_c("points",10),access=t.func_150295_c("access",10);
        for (int i=0;i<nodes.func_74745_c();i++) {
            ManaPoint p=new ManaPoint(nodes.func_150305_b(i)); points.put(p.key,p);
        }
        for (int i=0;i<access.func_74745_c();i++) {
            NBTTagCompound a=access.func_150305_b(i);
            users.put(a.func_74779_i("uuid"),a.func_74779_i("name"));
        }
    }
    @Override public void func_145839_a(NBTTagCompound t) { super.func_145839_a(t); restore(t.func_74775_l("Hub")); }
    @Override public void func_145841_b(NBTTagCompound t) { super.func_145841_b(t); t.func_74782_a("Hub",settings()); }
}