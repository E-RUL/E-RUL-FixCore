package com.erul.fixcore.nac;

import gregtech.common.misc.WirelessNetworkManager;
import gregtech.api.enums.ItemList;
import gregtech.api.interfaces.IItemContainer;
import tectech.thing.CustomItemList;
import goodgenerator.loader.Loaders;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSavedData;
import net.minecraftforge.common.DimensionManager;
import gregtech.common.tileentities.machines.multi.nanochip.MTENanochipAssemblyComplex;
import gregtech.common.tileentities.machines.multi.nanochip.MTENanochipAssemblyModuleBase;
import gregtech.common.tileentities.machines.multi.nanochip.util.CircuitComponent;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;

/** Host-local connection and switch. Player progress lives in the overworld save. */
public final class NacUpgrades {
    public interface Holder { NacUpgrades erul$nacUpgrades(); }
    private static final String KEY="erulfixcore.nac.upgrades";
    private static final int[] SAVING={0,10,25,50}, PERIOD={100,80,50,20};
    // Counts belong to the recipe. Never put an oversized stack into a real player slot.
    static final class Price {
        final int cost,tier,wraps,count,parts;
        final IItemContainer machine,component;
        Price(int cost,int tier,int wraps,IItemContainer machine,int count,IItemContainer component,int parts) {
            this.cost=cost; this.tier=tier; this.wraps=wraps;
            this.machine=machine; this.count=count; this.component=component; this.parts=parts;
        }
        ItemStack[] materials() {
            return new ItemStack[]{new ItemStack(Loaders.circuitWrap,wraps,tier),
                stack(machine,count),stack(component,parts)};
        }
        private static ItemStack stack(IItemContainer item,int amount) {
            ItemStack stack=item.get(1);
            stack.field_77994_a=amount;
            return stack;
        }
    }
    public enum Branch {
        POWER("能效",
            new Price(262144,11,2048,ItemList.NanoChipModule_SuperconductorSplitter,32,ItemList.Field_Generator_UEV,512),
            new Price(393216,12,1024,ItemList.Machine_Multi_PlasmaForge,8,ItemList.Field_Generator_UMV,256),
            new Price(524288,13,512,CustomItemList.Machine_Multi_ForgeOfGods,4,ItemList.Field_Generator_UXV,128)),
        FLUID("节液",
            new Price(262144,11,2048,ItemList.NanoChipModule_OpticalOrganizer,32,ItemList.Electric_Pump_UEV,512),
            new Price(393216,12,1024,ItemList.Machine_Multi_PurificationUnitParticleExtractor,16,ItemList.Electric_Pump_UMV,256),
            new Price(524288,13,512,CustomItemList.Machine_Multi_MoltenModule,8,ItemList.Electric_Pump_UXV,128)),
        SPEED("转换",
            new Price(262144,11,2048,ItemList.NanoChipModule_AssemblyMatrix,32,ItemList.Robot_Arm_UEV,512),
            new Price(393216,12,1024,ItemList.Machine_Multi_NanochipAssemblyComplex,4,ItemList.Robot_Arm_UMV,256),
            new Price(524288,13,512,CustomItemList.Machine_Multi_EyeOfHarmony,1,ItemList.Robot_Arm_UXV,128)),
        GRID("无线",new Price(1048576,14,128,CustomItemList.eM_energyWirelessMulti64_MAX,16,
            CustomItemList.Godforge_GravitonFlowModulatorTier3,4)),
        THEFT("跨时空电路并行刻印技术",new Price(16777216,14,256,CustomItemList.Machine_Multi_EyeOfHarmony,2,
            CustomItemList.astralArrayFabricator,1));
        final String title;
        final Price[] parts;
        Branch(String name,Price... items) { title=name; parts=items; }
        String effect(int level) {
            if(this==THEFT) return "成品电路产出 ×2，科研点不变";
            if(this==GRID) return level==0?"未解锁":"可接入 GT 无线电网";
            if(this==SPEED) return "主机及模块 "+(PERIOD[level]/20.0)+" 秒";
            return (this==POWER?"模块耗电":"常供消耗")+" −"+SAVING[level]+"%";
        }
    }
    /** Stable recipe IDs. Node order does not imply a research dependency. */
    enum Node {
        POWER_I(Branch.POWER,1), FLUID_I(Branch.FLUID,1), SPEED_I(Branch.SPEED,1),
        POWER_II(Branch.POWER,2), FLUID_II(Branch.FLUID,2), SPEED_II(Branch.SPEED,2),
        POWER_III(Branch.POWER,3), FLUID_III(Branch.FLUID,3), SPEED_III(Branch.SPEED,3),
        WIRELESS(Branch.GRID,1), THEFT(Branch.THEFT,1);

        static final Node[] PATH=values();
        final Branch branch;
        final int rank;
        final String title;
        final Price price;
        Node(Branch branch,int rank) {
            this.branch=branch; this.rank=rank;
            price=branch.parts[rank-1];
            title=branch==Branch.GRID?"无线供电":branch==Branch.THEFT?branch.title:branch.title+" "+"III".substring(0,rank);
        }
    }
    static final class Account {
        long points,total;
        final int[] levels=new int[Branch.values().length];
    }
    public static final class Accounts extends WorldSavedData {
        private final Map<UUID,Account> players=new HashMap<>();
        public Accounts(String name) { super(name); }
        Account get(UUID owner) { return players.computeIfAbsent(owner,id->new Account()); }
        @Override public void func_76184_a(NBTTagCompound root) {
            players.clear();
            NBTTagList list=root.func_150295_c("Players",10);
            for(int i=0;i<list.func_74745_c();i++) {
                NBTTagCompound tag=list.func_150305_b(i);
                UUID id=new UUID(tag.func_74763_f("Most"),tag.func_74763_f("Least"));
                Account a=new Account();
                a.total=Math.max(0L,tag.func_74763_f("Total"));
                a.points=Math.min(a.total,Math.max(0L,tag.func_74763_f("Points")));
                for(Branch b:Branch.values())
                    a.levels[b.ordinal()]=Math.max(0,Math.min(b.parts.length,tag.func_74762_e(b.name())));
                players.put(id,a);
            }
        }
        @Override public void func_76187_b(NBTTagCompound root) {
            NBTTagList list=new NBTTagList();
            players.forEach((id,a)->{
                if(a.total==0) return;
                NBTTagCompound tag=new NBTTagCompound();
                tag.func_74772_a("Most",id.getMostSignificantBits());
                tag.func_74772_a("Least",id.getLeastSignificantBits());
                tag.func_74772_a("Points",a.points); tag.func_74772_a("Total",a.total);
                for(Branch b:Branch.values()) tag.func_74768_a(b.name(),a.levels[b.ordinal()]);
                list.func_74742_a(tag);
            });
            root.func_74782_a("Players",list);
        }
    }
    private Accounts store;
    private Account account;
    private UUID ownerId;
    private String wirelessOwner="";
    private DispatchTile panel;
    private boolean insufficient;
    private java.math.BigInteger lastRequest;
    void resetRequest() { lastRequest=null; }
    java.math.BigInteger requested() { return lastRequest; }
    java.math.BigInteger balance() { return WirelessNetworkManager.getUserEU(ownerId); }

    static NacUpgrades of(MTENanochipAssemblyComplex host) {
        return host instanceof Holder?((Holder)host).erul$nacUpgrades():null;
    }
    void attach(DispatchTile t,UUID owner) {
        panel=t;
        if(owner!=null && owner.equals(ownerId) && account!=null) return;
        ownerId=owner; account=null; insufficient=false; resetRequest();
        WorldServer world=DimensionManager.getWorld(0);
        if(owner==null || world==null) return;
        store=(Accounts)world.func_72943_a(Accounts.class,KEY);
        if(store==null) {
            store=new Accounts(KEY);
            world.func_72823_a(KEY,store);
        }
        account=store.get(owner);
    }
    boolean belongsTo(UUID id) { return account!=null && ownerId.equals(id); }
    public static NacUpgrades active(MTENanochipAssemblyComplex host) {
        NacUpgrades u=of(host);
        return u!=null && u.panel!=null && u.panel.attached(host)
            && u.belongsTo(host.getBaseMetaTileEntity().getOwnerUuid()) ? u:null;
    }
    public static int scale(MTENanochipAssemblyModuleBase<?> module,int value,boolean fluid) {
        if(value<=0) return value;
        NacUpgrades u=active(module.getBaseMulti());
        if(u==null) return value;
        return u.adjust(value,fluid?Branch.FLUID:Branch.POWER);
    }
    public static NacUpgrades dispatchPower(MTENanochipAssemblyModuleBase<?> module) {
        NacUpgrades u=active(module.getBaseMulti());
        return u!=null && u.wireless(u.ownerId) && u.panel.manages(module)?u:null;
    }
    public static gregtech.api.util.GTRecipe partRecipe(MTENanochipAssemblyModuleBase<?> module,
            java.util.List<ItemStack> items,gregtech.api.util.GTRecipe original) {
        if(module.getRecipeMap()!=OpticalPlan.Station.PART.map) return original;
        NacUpgrades u=active(module.getBaseMulti());
        if(u==null || !u.panel.manages(module)) return original;
        return u.panel.currentPlan().partRecipe(items,original);
    }
    public boolean payDifference(java.math.BigInteger amount) {
        if(amount.signum()<=0) return true;
        lastRequest=amount;
        insufficient=!WirelessNetworkManager.addEUToGlobalEnergyMap(ownerId,amount.negate());
        return !insufficient;
    }
    int adjust(int n,Branch b) {
        return (int)(((long)n*(100-SAVING[level(b)])+99)/100);
    }
    public static FluidStack water(MTENanochipAssemblyModuleBase<?> module,FluidStack input) {
        if(input==null) return null;
        int n=scale(module,input.amount,true);
        if(n==input.amount) return input;
        FluidStack result=input.copy(); result.amount=n;
        return result;
    }
    public int cycle() { return PERIOD[level(Branch.SPEED)]; }
    public int moduleTicks(int original) {
        int rank=level(Branch.SPEED);
        if(rank==0) return original;
        return rank==3?cycle():Math.min(original,cycle());
    }
    int level(Branch b) { return account==null?0:account.levels[b.ordinal()]; }
    long points() { return account==null?0L:account.points; }
    long total() { return account==null?0L:account.total; }
    boolean eligible(Node node) {
        if(level(node.branch)!=node.rank-1) return false;
        if(node==Node.THEFT) return gridUnlocked();
        return node!=Node.WIRELESS || level(Branch.POWER)==3 && level(Branch.FLUID)==3 && level(Branch.SPEED)==3;
    }
    Node next() {
        for(Node n:Node.PATH) if(eligible(n)) return n;
        return null;
    }
    boolean gridUnlocked() { return level(Branch.GRID)>0; }
    boolean doubles(OpticalPlan p) {
        return level(Branch.THEFT)>0 && p.isCircuit();
    }
    boolean low() { return insufficient; }
    static int score(CircuitComponent product) {
        switch(product) {
            case CrystalMainframe: return 1;
            case WetwareMainframe: return 2;
            case BiowareMainframe: return 3;
            case OpticalMainframe: return 4;
            case PlanckCircuit: return 6;
            default: return 0;
        }
    }
    void earn(OpticalPlan plan,int batch) {
        if(batch<=0 || account==null) return;
        long reward=(long)batch*score(plan.product);
        if(reward==0) return;
        account.total+=Math.min(Long.MAX_VALUE-account.total,reward);
        account.points+=Math.min(Long.MAX_VALUE-account.points,reward);
        store.func_76185_a();
    }
    public boolean wireless(UUID owner) {
        return belongsTo(owner) && gridUnlocked()
            && !wirelessOwner.isEmpty() && owner.toString().equals(wirelessOwner);
    }
    String toggle(UUID owner) {
        if(!belongsTo(owner)) return "仅主机放置者可操作";
        if(!gridUnlocked()) return "无线供电未解锁";
        wirelessOwner=wireless(owner)?"":owner.toString();
        insufficient=false;
        return wirelessOwner.isEmpty()?"已切回能源仓":"已连接放置者的 GT 无线电网";
    }
    /** Debit before crediting the host's native EU buffer. No second local draw. */
    public long draw(UUID owner,long limit) {
        if(limit<=0) return 0;
        long amount=WirelessNetworkManager.getUserEU(owner).min(java.math.BigInteger.valueOf(limit)).longValue();
        if(amount<=0 || !WirelessNetworkManager.addEUToGlobalEnergyMap(owner,-amount)) {
            insufficient=true;
            return 0;
        }
        insufficient=false;
        return amount;
    }
    String purchase(EntityPlayer player,Branch b,int expected) {
        int level=level(b);
        if(level!=expected || level>=b.parts.length) return "升级进度已更新";
        if(!belongsTo(player.func_110124_au())) return "仅主机放置者可升级";
        Node next=null;
        for(Node n:Node.PATH) if(n.branch==b && eligible(n)) next=n;
        if(next==null) return b==Branch.THEFT?"请先解锁无线供电":"请先完成三条支线";
        Price price=next.price;
        if(account.points<price.cost) return "科研点不足，还差 "+(price.cost-account.points)+" 点";
        String error=ResearchPayment.collect(player,price.materials());
        if(error!=null) return error;
        account.points-=price.cost;
        account.levels[b.ordinal()]++;
        store.func_76185_a();
        player.field_71071_by.func_70296_d();
        return b==Branch.GRID?"无线供电已解锁":next.title+" 已升级";
    }
    public void save(NBTTagCompound tag) {
        NBTTagCompound data=new NBTTagCompound();
        data.func_74778_a("GridOwner",wirelessOwner);
        tag.func_74782_a(KEY,data);
    }
    public void load(NBTTagCompound tag) {
        NBTTagCompound data=tag.func_74775_l(KEY);
        wirelessOwner=data.func_74779_i("GridOwner");
    }
}
