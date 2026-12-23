package com.erul.fixcore.nac;

import com.gtnewhorizon.structurelib.alignment.constructable.ISurvivalConstructable;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import com.gtnewhorizons.modularui.api.screen.*;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.network.Packet;
import net.minecraft.util.AxisAlignedBB;
import com.erul.fixcore.nac.OpticalPlan.Station;
import com.erul.fixcore.nac.OpticalPlan.Route;
import gregtech.common.tileentities.machines.multi.nanochip.util.CircuitComponent;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.common.tileentities.machines.multi.nanochip.*;
import java.util.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.nbt.NBTTagCompound;
import gregtech.common.tileentities.machines.IDualInputInventoryWithPattern;
import net.minecraftforge.common.util.ForgeDirection;

public final class DispatchTile extends TileEntity implements ISurvivalConstructable, ITileWithModularUI {
    public static List<OpticalPlan> plans = Collections.emptyList();
    private static final Map<String,OpticalPlan> jobs=new HashMap<>();
    public static void loadPlans() {
        plans=OpticalPlan.read();
        jobs.clear();
        for(OpticalPlan plan:plans) {
            jobs.put(plan.key(),plan);
            if(plan.legacy!=null) jobs.put(plan.legacy.key(),plan.legacy);
        }
        org.apache.logging.log4j.LogManager.getLogger("erulfixcore").info("NAC dispatch patterns: {}",plans.size());
    }
    private String status="等待主机连接";
    private boolean selected;
    Route line=Route.OPTICAL;
    Station[] required=Station.values();
    final Map<CircuitComponent,Integer> sent=new EnumMap<>(CircuitComponent.class);
    void choose(EntityPlayer p,Route choice) {
        if(field_145850_b.field_72995_K || !accessible(p) || enabled() || !job.isEmpty()) return;
        MTENanochipAssemblyComplex host=findHost();
        if(!owner(p,host) || choice.stations().length==0) return;
        selected=true; line=choice; lastBatch=null;
        scan(host); updateDisplay(); func_70296_d();
        logEvent("选择"+choice.label+"电路生产线");
    }
    private int roomVersion=3;

    void acceptRoom() {
        if(roomVersion!=3) { roomVersion=3; func_70296_d(); }
    }
    private String pausedOwner="";
    private boolean draining;
    boolean draining() { return draining; }
    private final Map<Station,String> stations=new EnumMap<>(Station.class);
    private String supply="", connection="", progress="", powerIssue="";
    private boolean blocked;
    private boolean ready;
    private UUID detectedOwner;
    private MTENanochipAssemblyComplex linked;
    NacUpgrades upgrades;
    boolean attached(MTENanochipAssemblyComplex host) {
        return ready && linked==host && !func_145837_r() && host.isValid() && host.mMachine
            && field_145850_b!=null && !field_145850_b.field_72995_K
            && field_145850_b.func_72899_e(field_145851_c,field_145848_d,field_145849_e)
            && field_145850_b.func_147438_o(field_145851_c,field_145848_d,field_145849_e)==this;
    }
    boolean wireless() { return upgrades!=null && upgrades.wireless(detectedOwner); }
    OpticalPlan currentPlan() { return jobs.get(job); }
    boolean manages(MTENanochipAssemblyModuleBase<?> module) {
        OpticalPlan plan=jobs.get(job);
        if(plan==null || !enabled() || !identity(linked).equals(binding)) return false;
        for(Station station:plan.stations()) {
            if(module.getRecipeMap()!=station.map) continue;
            ModuleStatus info=modules.get(station);
            if(info==null || !info.connected) continue;
            TileEntity tile=(TileEntity)module.getBaseMetaTileEntity();
            if(info.x==tile.field_145851_c && info.y==tile.field_145848_d && info.z==tile.field_145849_e) return true;
        }
        return false;
    }
    String upgrade(EntityPlayer player,NacUpgrades.Branch branch,int expected,NacUpgrades viewed) {
        if(field_145850_b.field_72995_K || !accessible(player)) return "距离过远";
        MTENanochipAssemblyComplex host=findHost();
        if(!owner(player,host) || viewed==null || viewed!=NacUpgrades.active(host) || !attached(host))
            return "主机未就绪或无权限";
        // An in-flight batch may be stalled by an empty wireless account.
        // Switching the supply only affects future draws from the same EU buffer.
        if(branch!=null && !job.isEmpty()) return "加工中，升级锁定";
        String result=branch==null?viewed.toggle(player.func_110124_au()):viewed.purchase(player,branch,expected);
        OpticalLine.dirty(host);
        logEvent(result);
        return result;
    }
    private int visualFront;
    static final int ACTIVE=1<<29, FAULT=1<<30, DRAINING=1<<31;
    int display,percent;
    boolean busReady;
    String busStatus="§7等待主机";
    final Map<Station,ModuleStatus> modules=new EnumMap<>(Station.class);
    private final Deque<String> history=new ArrayDeque<>();
    private String lastEvent="";
    private void logEvent(String event) {
        if(event.isEmpty() || lastEvent.equals(event)) return;
        lastEvent=event;
        if(history.size()>=8) history.removeLast();
        long seconds=field_145850_b.func_82737_E()/20;
        history.addFirst(String.format("%02d:%02d  %s",seconds/60%60,seconds%60,event));
    }
    String event(int i) { return i<history.size()?new ArrayList<>(history).get(i):""; }
    int connected() { int n=0; for(ModuleStatus m:modules.values()) if(m.connected) n++; return n; }
    boolean enabled() { return !binding.isEmpty(); }
    boolean hasLine() { return selected; }
    boolean online() { return ready; }
    void refresh(EntityPlayer player) {
        if(!field_145850_b.field_72995_K && accessible(player)) {
            scan(findHost()); updateDisplay();
            logEvent("重新检测  "+connected()+" / "+required.length);
        }
    }

    // Only send the controller orientations and module origins, never inventories or a block list.
    private static final int[] NO_LAYOUT=new int[0];
    private int[] goldLayout=NO_LAYOUT;
    private int[] layout() {
        if(!ready || !enabled() || linked==null || !linked.mMachine || !identity(linked).equals(binding))return NO_LAYOUT;
        List<MTENanochipAssemblyModuleBase<?>> list=linked.getModules();
        int[] data=new int[2+5*list.size()];
        data[0]=linked.getExtendedFacing().getIndex();data[1]=roomVersion;
        int i=2;
        for(MTENanochipAssemblyModuleBase<?> m:list) {
            if(!m.isValid() || !m.mMachine || !m.isConnected() || m.getBaseMulti()!=linked)continue;
            IGregTechTileEntity base=m.getBaseMetaTileEntity();
            data[i++]=base.getMetaTileID(); data[i++]=m.getExtendedFacing().getIndex();
            data[i++]=base.getXCoord();data[i++]=base.getYCoord();data[i++]=base.getZCoord();
        }
        return i==data.length?data:Arrays.copyOf(data,i);
    }
    private void updateDisplay() {
        int flags=visualFront | (draining?DRAINING:0);
        if(ready) {
            if(!job.isEmpty()) flags|=ACTIVE;
            if(enabled() && (!busReady || connected()!=required.length || !supply.isEmpty() || blocked)) flags|=FAULT;
            flags|=8;
            if(!binding.isEmpty()) flags|=16;
            for(int i=0;i<required.length;i++) {
                Station step=required[i];
                String state=stations.get(step);
                if(state==null) continue;
                if(state.startsWith("§b")) flags|=1<<(17+i);
                if(state.startsWith("§a") || state.startsWith("§b")) flags|=1<<(5+i);
            }
            // The spare state (working without ready) marks an unused display row.
            for(int i=required.length;i<12;i++) flags|=1<<(17+i);
        }
        int[] shape=layout();
        if(display!=flags || !Arrays.equals(shape,goldLayout)) {
            goldLayout=shape;
            display=flags;
            field_145850_b.func_147471_g(field_145851_c,field_145848_d,field_145849_e);
        }
    }
    @Override public Packet func_145844_m() {
        NBTTagCompound tag=new NBTTagCompound();
        tag.func_74768_a("Display",display);
        if(goldLayout.length!=0)tag.func_74783_a("NacLayout",goldLayout);
        return new S35PacketUpdateTileEntity(field_145851_c,field_145848_d,field_145849_e,0,tag);
    }
    public void onDataPacket(NetworkManager net,S35PacketUpdateTileEntity packet) {
        display=packet.func_148857_g().func_74762_e("Display");
        NacGoldArea.sync(this,packet.func_148857_g().func_74759_k("NacLayout"));
    }
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.func_72330_a(field_145851_c-10,field_145848_d-1,field_145849_e-10,
            field_145851_c+11,field_145848_d+7,field_145849_e+11);
    }

    ForgeDirection locate() {
        for(ForgeDirection front:ForgeDirection.VALID_DIRECTIONS) {
            if(front.offsetY!=0) continue;
            int x=field_145851_c-2*front.offsetX, y=field_145848_d+3, z=field_145849_e-2*front.offsetZ;
            if(!field_145850_b.func_72899_e(x,y,z)) continue;
            TileEntity t=field_145850_b.func_147438_o(x,y,z);
            if(!(t instanceof IGregTechTileEntity)) continue;
            IGregTechTileEntity gt=(IGregTechTileEntity)t;
            if(gt.getFrontFacing()!=front || !(gt.getMetaTileEntity() instanceof MTENanochipAssemblyComplex)) continue;
            return front;
        }
        return null;
    }

    private MTENanochipAssemblyComplex controller(ForgeDirection front) {
        IGregTechTileEntity gt=(IGregTechTileEntity)field_145850_b.func_147438_o(
            field_145851_c-2*front.offsetX,field_145848_d+3,field_145849_e-2*front.offsetZ);
        return (MTENanochipAssemblyComplex)gt.getMetaTileEntity();
    }

    // Keep structure repair available even before the room has formed.
    MTENanochipAssemblyComplex controlledHost(EntityPlayer p) {
        if(field_145850_b.field_72995_K || !accessible(p)) return null;
        ForgeDirection front=locate();
        MTENanochipAssemblyComplex host=front==null?null:controller(front);
        return host!=null && host.isValid() && owner(p,host)
            && host.getBaseMetaTileEntity().func_70300_a(p)?host:null;
    }

    MTENanochipAssemblyComplex findHost() {
        visualFront=0;
        ForgeDirection front=locate();
        if(front==null) { status="未找到 NAC 主机"; return null; }
        // Only infer a face for old or automatically placed blocks without placement metadata.
        if(!field_145850_b.field_72995_K && func_145832_p()<2)
            field_145850_b.func_72921_c(field_145851_c,field_145848_d,field_145849_e,front.ordinal(),2);
        String issue=DispatchRoom.validate(this,front,roomVersion);
        if(issue!=null) {
            status=issue; return null;
        }
        if(roomVersion==3) visualFront=front.ordinal();
        MTENanochipAssemblyComplex host=controller(front);
        if(!host.mMachine || !host.isValid()) { status="等待 NAC 成型"; return null; }
        return host;
    }

    @Override public void construct(ItemStack stack,boolean hints) {
        DispatchRoom.build(this,stack,hints,0,null);
    }
    @Override public int survivalConstruct(ItemStack stack,int budget,ISurvivalBuildEnvironment env) {
        return DispatchRoom.build(this,stack,false,budget,env);
    }
    @Override public String[] getStructureDescription(ItemStack stack) {
        return DispatchRoom.description();
    }
    @Override public ModularWindow createWindow(UIBuildContext context) {
        return DispatchPanel.create(this,context);
    }
    private String binding="", job="", message="等待订单";
    private int ticks;
    int batch=1;
    // Snapshot at acceptance. Existing jobs and old saves keep their original yield.
    boolean doubleYield;
    // Local display history only. Older saves can resume a batch without a report.
    BatchReport lastBatch;
    long waitingStock;
    OpticalPlan waitingPlan;
    boolean busy() { return !job.isEmpty(); }
    String problem() {
        if(!ready) return status;
        if(enabled() && blocked) return message;
        if(!busReady) return busStatus;
        if(!supply.isEmpty()) return supply;
        return "";
    }
    private String identity(MTENanochipAssemblyComplex host) {
        IGregTechTileEntity gt=host.getBaseMetaTileEntity();
        return gt.getOwnerUuid()+"/"+gt.getFrontFacing().name();
    }
    @Override public void func_145839_a(NBTTagCompound tag) {
        super.func_145839_a(tag);
        lastBatch=null; waitingPlan=null;
        binding=tag.func_74779_i("Binding"); job=tag.func_74779_i("Job");
        batch=tag.func_74764_b("Batch")?tag.func_74762_e("Batch"):1;
        doubleYield=!job.isEmpty() && tag.func_74767_n("DoubleYield");
        roomVersion=tag.func_74764_b("RoomVersion")?tag.func_74762_e("RoomVersion"):
            tag.func_74767_n("RoomV2")?2:1;
        selected=tag.func_74767_n("Optical") || !binding.isEmpty() || !job.isEmpty();
        try { line=Route.valueOf(tag.func_74779_i("Route")); }
        catch(IllegalArgumentException ignored) { line=Route.OPTICAL; }
        sent.clear();
        NBTTagCompound counts=tag.func_74775_l("Sent");
        if(!job.isEmpty()) for(CircuitComponent c:CircuitComponent.values()) {
            int count=counts.func_74762_e(c.name());
            if(count>0) sent.put(c,count);
        }
        pausedOwner=tag.func_74779_i("PausedOwner");
        draining=tag.func_74767_n("Drain") && !binding.isEmpty();
        // Before 2.9.76 pausing severed the binding even in the middle of a job.
        if(binding.isEmpty() && !job.isEmpty() && !pausedOwner.isEmpty()) {
            binding=pausedOwner;
            draining=true;
        }
    }
    @Override public void func_145841_b(NBTTagCompound tag) {
        super.func_145841_b(tag);
        tag.func_74778_a("Binding",binding); tag.func_74778_a("Job",job);
        tag.func_74768_a("Batch",batch);
        tag.func_74757_a("DoubleYield",doubleYield);
        tag.func_74768_a("RoomVersion",roomVersion);
        tag.func_74757_a("RoomV2",roomVersion>=2);
        tag.func_74757_a("Optical",selected);
        tag.func_74778_a("PausedOwner",pausedOwner);
        tag.func_74757_a("Drain",draining);
        tag.func_74778_a("Route",line.name());
        NBTTagCompound counts=new NBTTagCompound();
        sent.forEach((component,count)->counts.func_74768_a(component.name(),count));
        tag.func_74782_a("Sent",counts);
    }
    @Override public void func_145845_h() {
        if(field_145850_b.field_72995_K) return;
        // Keep full room scans at 1 Hz. Between them, service only the bound
        // order, rebuilding its port references and checking the original host.
        boolean full=++ticks%20==0;
        if(!full && (ticks%4!=0 || job.isEmpty() || !enabled() || !attached(linked))) return;
        try {
            MTENanochipAssemblyComplex host=full?findHost():linked;
            DispatchInput bus=full?scan(host):null;
            blocked=false;
            if(job.isEmpty()) waitingPlan=null;
            if(binding.isEmpty()) return;
            if(host==null || !identity(host).equals(binding)) { blocked=true; message="等待原主机"; return; }
            if(!job.isEmpty()) {
                OpticalPlan p=jobs.get(job);
                if(p!=null) {
                    OpticalLine line=new OpticalLine(host,p);
                    if(line.advance(p,this)) {
                        if(upgrades!=null) { upgrades.earn(p,batch); OpticalLine.dirty(host); }
                        job=""; batch=1; doubleYield=false; sent.clear(); func_70296_d(); message="成品已送出";
                        if(draining) finishPause();
                    }
                    else if(!powerIssue.isEmpty()) { blocked=true; message=powerIssue; }
                    else message="正在加工"+productName(p);
                    return;
                }
                blocked=true; message="当前配方已变更"; return;
            }
            if(draining) { checkPause(host); return; }
            if(!busReady) { blocked=true; message=busStatus; return; }
            if(wireless() && upgrades.low()) { blocked=true; message="GT 无线电网余额不足"; return; }
            message=supply.isEmpty()?"等待 AE 送入材料":supply;
            Iterator<? extends IDualInputInventoryWithPattern> slots=bus.slots();
            while(slots.hasNext()) {
                IDualInputInventoryWithPattern slot=slots.next();
                if(!bus.pending(slot)) continue;
                DispatchOrder order=bus.identify(slot,upgrades);
                if(order==null) { if(!blocked) message="样板与材料不符"; blocked=true; continue; }
                if(order.plan.route!=this.line) { if(!blocked) message="所需线路  "+order.plan.route.label+"线"; blocked=true; continue; }
                try {
                    OpticalLine candidate=new OpticalLine(host,order.plan);
                    for(Station s:candidate.machines.keySet()) {
                        ModuleStatus info=modules.get(s);
                        OpticalLine.require(info!=null && info.connected,s.label+"未连接");
                        OpticalLine.require(info.issue.isEmpty(),info.issue);
                    }
                    boolean bonus=upgrades!=null && upgrades.doubles(order.plan);
                    lastBatch=candidate.start(order,bonus);
                    doubleYield=bonus;
                    batch=lastBatch.count;
                    waitingPlan=null;
                    if(upgrades!=null) upgrades.resetRequest();
                } catch(OpticalLine.Waiting wait) {
                    // No debit on preflight failure. A later order can replenish
                    // the residue this order is waiting for.
                    if(!blocked) {
                        waitingPlan=order.plan;
                        waitingStock=order.available;
                        message=wait.getMessage();
                    }
                    blocked=true;
                    continue;
                }
                sent.clear(); job=order.plan.key(); func_70296_d();
                bus.finish(slot);
                blocked=false; message="已分配 "+java.lang.String.format(java.util.Locale.ROOT,"%,d",batch)+" 份"; return;
            }
        } catch (OpticalLine.Waiting e) { blocked=true; message=e.getMessage(); }
        catch(ReflectiveOperationException | RuntimeException | LinkageError e) {
            boolean report=!message.equals("分配异常") || ticks%200==0;
            if(enabled()) draining=true;
            blocked=true; func_70296_d(); message="分配异常";
            if(report) org.apache.logging.log4j.LogManager.getLogger("erulfixcore").error("NAC dispatch error",e);
        } finally {
            updateDisplay();
            if(enabled()) logEvent(draining?"暂停中，"+message:message);
        }
    }

    private DispatchInput scan(MTENanochipAssemblyComplex host) {
        stations.clear();
        modules.clear();
        required=line.stations();
        percent=0; busReady=false;
        ready=host!=null;
        linked=host;
        upgrades=NacUpgrades.of(host);
        detectedOwner=ready?host.getBaseMetaTileEntity().getOwnerUuid():null;
        if(upgrades!=null) upgrades.attach(this,detectedOwner);
        connection=ready?(roomVersion<3?"§e已连接（旧版）":"§a已连接"):"§e"+status;
        supply="";
        powerIssue="";
        progress="";
        if(!ready) { busStatus="§7等待主机"; return null; }
        TileEntity below=field_145850_b.func_147438_o(field_145851_c,field_145848_d-1,field_145849_e);
        DispatchInput bus=DispatchInput.inspect(host,below);
        busReady=bus.hatch!=null;
        busStatus=bus.status;
        for(Station step:required) {
            List<MTENanochipAssemblyModuleBase<?>> found=new ArrayList<>();
            for(MTENanochipAssemblyModuleBase<?> m:host.getModules())
                if(m.getRecipeMap()==step.map) found.add(m);
            int count=found.size(),index=step.index(line,count);
            MTENanochipAssemblyModuleBase<?> machine=count>index?found.get(index):null;
            String state="§c缺失";
            if(count>(step.map==Station.FOIL.map || step.map==Station.BOARD.map?2:1)) state="§c重复";
            else if(machine!=null && machine.isValid()) {
                boolean linked=machine.mMachine && machine.isConnected() && machine.getBaseMulti()==host;
                ModuleStatus info=new ModuleStatus(line,step,machine,linked);
                modules.put(step,info);
                if(!linked) state="§c断开";
                else if(!machine.isAllowedToWork()) state="§e停机";
                else if(machine.mMaxProgresstime>0) {
                    int pc=(int)Math.max(0,Math.min(100,100L*machine.mProgresstime/machine.mMaxProgresstime));
                    state="§b"+pc+"%";
                    if(progress.isEmpty()) { progress=step.label; percent=pc; }
                } else if(info.requiredPower>0 && !job.isEmpty()) {
                    state="§e功率不足";
                    if(powerIssue.isEmpty()) powerIssue=wireless()?step.label+"等待无线电量":step.label+"需要 "+info.requiredPower+" EU/t";
                } else if(!info.issue.isEmpty()) state="§e缺液";
                else if(info.in.startsWith("§c") || info.out.startsWith("§c")) state="§e仓口";
                else state="§a就绪";
                if(!info.issue.isEmpty() && supply.isEmpty()) supply=info.issue;
            }
            stations.put(step,state);
        }
        return bus;
    }

    boolean accessible(EntityPlayer p) {
        return !func_145837_r() && p.field_70170_p==field_145850_b
            && p.func_70092_e(field_145851_c+.5,field_145848_d+.5,field_145849_e+.5)<=64
            && field_145850_b.func_147438_o(field_145851_c,field_145848_d,field_145849_e)==this;
    }
    private boolean owner(EntityPlayer p,MTENanochipAssemblyComplex host) {
        return host!=null && p.func_110124_au().equals(host.getBaseMetaTileEntity().getOwnerUuid());
    }
    private void finishPause() {
        pausedOwner=binding;
        binding="";
        draining=false;
        blocked=false;
        waitingPlan=null;
        message="已暂停";
        logEvent(message);
        func_70296_d();
    }
    private void checkPause(MTENanochipAssemblyComplex host) {
        // Also cover the old save format's gap between handoff and conversion.
        try {
            if(host!=null && identity(host).equals(binding) && !OpticalLine.empty(OpticalLine.port(host,"vacuumConveyors",true))) {
                message="等待主机输出";
                return;
            }
        } catch(OpticalLine.Waiting | ReflectiveOperationException e) {
            message="等待原主机真空口";
            return;
        }
        finishPause();
    }
    void control(EntityPlayer p,boolean select) {
        if(field_145850_b.field_72995_K || !accessible(p)) return;
        if(select) { choose(p,Route.OPTICAL); return; }
        if(!binding.isEmpty()) {
            if(draining || !binding.startsWith(p.func_110124_au()+"/")) return;
            draining=true;
            message="已停止接单";
            logEvent("暂停接单");
            if(job.isEmpty()) checkPause(findHost());
        } else {
            MTENanochipAssemblyComplex host=findHost();
            scan(host);
            if(!owner(p,host) || !binding.isEmpty()) return;
            {
                if(!selected || plans.isEmpty()) return;
                if(!job.isEmpty() && !pausedOwner.isEmpty() && !identity(host).equals(pausedOwner)) return;
                binding=identity(host);
                message="检查订单中";
                logEvent("启用分配");
            }
        }
        updateDisplay();
        func_70296_d();
    }
    String link() { return connection; }
    String indicator(Station s) { return stations.getOrDefault(s,"§7未连接"); }
    boolean warning() {
        return !ready || (wireless() && upgrades.low()) || !supply.isEmpty() || (enabled() && (blocked || !busReady));
    }
    String summary(EntityPlayer p) {
        String text=notice(p);
        if(!draining && ready && enabled() && !warning() && !progress.isEmpty()) return "当前工序  "+progress;
        if(text.length()>21) return "§e"+text.substring(0,18)+"…";
        return (warning()?"§6":"")+text;
    }
    String route() { return selected?line.label+"电路生产线":"选择生产线路"; }
    static String productName(OpticalPlan p) {
        switch(p.product) {
            case RawManifoldBud: return "原始流形芽";
            case PicoCircuit: return "皮米电路";
            case QuantumCircuit: return "量子电路";
            case PlanckCircuit: return "普朗克尺度电路";
            case LostQuantumCircuitRack: return "失稳量子主机组架";
            case MacrocosmicStrands: return "宏观宇宙线束";
            case PulsatingWhiteDwarfMatterStrands: return "脉动的微观宇宙线束";
            default: return p.route.label+new String[]{"处理器","集群","超级计算机","主机"}[p.route.products.indexOf(p.product)];
        }
    }
    String process() {
        if(job.isEmpty() && enabled() && blocked) return message.length()<=16?"§e"+message:"§e分配受阻";
        if(job.isEmpty()) return "空闲";
        OpticalPlan p=jobs.get(job);
        if(p!=null) return productName(p)+" × "+((long)batch*p.outputs.get(p.product)*(doubleYield?2:1));
        return "§e当前样板已变更";
    }
    String notice(EntityPlayer p) {
        if(draining) return "暂停中，"+(!ready?status:wireless() && upgrades.low()?"无线电网余额不足":message);
        if(!ready) return status;
        if(wireless() && upgrades.low()) return "无线电量不足";
        if(!binding.isEmpty() && !job.isEmpty()) return message;
        if(!enabled() && !supply.isEmpty()) return "§e"+supply;
        if(!binding.isEmpty()) return message;
        if(!p.func_110124_au().equals(detectedOwner)) return "仅主机放置者可操作";
        if(!job.isEmpty() && !pausedOwner.isEmpty() && !pausedOwner.startsWith(p.func_110124_au()+"/")) return "等待原主机";
        if(!job.isEmpty()) return "等待机主恢复";
        if(message.equals("已暂停")) return "已暂停";
        if(selected && plans.isEmpty()) return "未加载样板";
        return selected?"未启用":"未选择生产线路";
    }
}
