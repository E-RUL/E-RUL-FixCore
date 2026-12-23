package com.erul.fixcore.nac;

import com.erul.fixcore.nac.OpticalPlan.Route;
import com.erul.fixcore.nac.NacUpgrades.Branch;
import com.erul.fixcore.nac.NacUpgrades.Node;
import com.gtnewhorizons.modularui.api.drawable.ItemDrawable;
import gregtech.common.tileentities.machines.multi.nanochip.util.CircuitComponent;
import net.minecraft.item.ItemStack;
import com.erul.fixcore.nac.OpticalPlan.Station;
import com.gtnewhorizons.modularui.api.drawable.IDrawable;
import com.gtnewhorizons.modularui.api.drawable.shapes.Rectangle;

import com.gtnewhorizons.modularui.api.screen.ModularWindow;
import com.gtnewhorizons.modularui.api.screen.UIBuildContext;
import com.gtnewhorizons.modularui.api.widget.Widget;
import com.gtnewhorizons.modularui.api.widget.Interactable;
import com.gtnewhorizons.modularui.common.widget.SyncedWidget;
import net.minecraft.network.PacketBuffer;
import com.gtnewhorizons.modularui.common.widget.ButtonWidget;
import com.gtnewhorizons.modularui.common.widget.FakeSyncWidget;

import java.util.ArrayList;
import com.gtnewhorizons.modularui.api.math.Size;
import com.gtnewhorizons.modularui.common.widget.SliderWidget;
import com.gtnewhorizons.modularui.common.widget.textfield.TextFieldWidget;
import gregtech.common.tileentities.machines.multi.nanochip.util.CircuitCalibration;
import java.util.function.Supplier;
import net.minecraft.entity.player.EntityPlayer;

/** All navigation is per viewer. Only server callbacks inspect GT or modify the machine. */
final class DispatchPanel {
    private static final int LINE=0xffd9c9a9, PANEL=0xfff6f5ef, BUTTON=0xfff1f2f2,
        GOLD=0x805916, INK=0x171d26, MUTED=0x525e6c;
    private static final int HOST=12, HISTORY=13, GUIDE=14, TERMINAL=15;
    private final HostConsole host;
    private final Object viewId=new Object();
    private static final int HOME=0, ROUTES=1, MODULES=2, DETAIL=3, NEEDS=4, FLUID=5, LOG=6, LOCATE=7, TREE=8, SCORES=9, BATCH=10, CHECK=11;
    private Node selected=Node.POWER_I;
    private int completed;
    private final ItemStack[][] needs=new ItemStack[Node.PATH.length][];
    private final ItemStack[][] icons=new ItemStack[Node.PATH.length][];
    private long[] available;
    private int checkedAt;
    private String feedback="";
    private NacUpgrades viewed;
    private final ModularWindow.Builder b;
    private final int width,height;
    private final ArrayList<Field> fields=new ArrayList<>();
    static final class Field {
        final int page,x,y,w,h,color;
        final boolean center;
        String value="";
        Supplier<String> local;
        Field(int page,int x,int y,int w,int h,int c,boolean center) {
            this.page=page; this.x=x; this.y=y; this.w=w; this.h=h;
            this.color=c; this.center=center;
        }
    }
    private final DispatchTile tile;
    private final EntityPlayer player;
    private int page,building,percent,signals;
    private static final int WARN=1<<24;
    private static final Rectangle HIGHLIGHT=new Rectangle().setColor(0x32daab50);
    private String location="";
    private Station current=Station.MATRIX;

    private DispatchPanel(DispatchTile tile,EntityPlayer p) {
        this.tile=tile; player=p; host=new HostConsole(tile,p);
        width=p.field_70170_p.field_72995_K?PanelCanvas.width():332;
        height=Math.round(width*320f/333);
        b=ModularWindow.builder(width,height);
        for(Node n:Node.PATH) {
            int i=n.ordinal();
            needs[i]=n.price.materials();
            icons[i]=new ItemStack[needs[i].length];
            for(int j=0;j<needs[i].length;j++) {
                icons[i][j]=needs[i][j].func_77946_l();
                icons[i][j].field_77994_a=1;
            }
        }
    }
    static ModularWindow create(DispatchTile tile,UIBuildContext context) {
        EntityPlayer viewer=context.getPlayer();
        context.setValidator(()->tile.accessible(viewer));
        return new DispatchPanel(tile,viewer).build();
    }
    // One transform for the HD artwork and the original interactive controls.
    static final class Bounds {
        int x,y,w,h;
        Bounds(int page,int left,int top,int width,int height) {
            x=Math.round(left*666f/232);y=Math.round(top*640f/252);
            w=Math.round(width*666f/232);h=Math.round(height*640f/252);
            if(top==5) { y=22;h=36;w=page==HOME?104:76;x=642-w; }
            else if(top>=224) { y=572;h=42; }
            else if(page==HOME && top==87) {y=248;h=36;}
            else if(page==HOME && top>=125) {
                y=328+38*((top-125)/16);h=34;
                if(width==104) {x=left==11?24:340;w=302;}
            }
            else if(page==TREE) {
                y+=21;
                if(width==20 && height==20) { x+=(w-h)/2; w=h; }
            }
            else if(top>24)y+=12;
            if(page>=HOST && top==29) {y=94;h=36;}
        }
    }
    private Widget place(Widget w) {
        Bounds r=new Bounds(building,w.getPos().x,w.getPos().y,w.getSize().width,w.getSize().height);
        return w.setPos(Math.round(r.x*width/666f),Math.round(r.y*height/640f))
            .setSize(Math.round(r.w*width/666f),Math.round(r.h*height/640f));
    }
    private void add(Widget w) {
        int screen=building;
        b.widget(place(w).setEnabled(widget->screen==page));
    }
    private void box(int x,int y,int w,int h,int color) {
        fields.add(new Field(building,x,y,w,h,color,false));
    }
    // One two-bit lamp per station, plus the task warning. Synchronized per viewer.
    private int signals() {
        int result=tile.warning()?WARN:0;
        for(int i=0;i<tile.required.length;i++) {
            String state=tile.indicator(tile.required[i]);
            result|=(state.startsWith("§a")?1:state.startsWith("§b")?2:3)<<(2*i);
        }
        return result;
    }
    private void text(int x,int y,int w,int h,int color,boolean center,Supplier<String> label) {
        Field f=new Field(building,x,y,w,h,color,center);
        fields.add(f);
        b.widget(new FakeSyncWidget.StringSyncer(()->page==f.page?label.get():"",v->f.value=v));
    }
    private void label(int x,int y,int w,int color,Supplier<String> value) { text(x,y,w,13,color,false,value); }
    private void button(int x,int y,int w,int h,Supplier<String> label,Runnable run) {
        int screen=building;
        add(new ButtonWidget().setOnClick((click,widget)->{
            if(!widget.isClient() && screen==page && tile.accessible(player)) run.run();
        }).setHoveredBackground(HIGHLIGHT).setBackground(IDrawable.EMPTY).setPos(x,y).setSize(w,h));
        text(x,y,w,h,PanelCanvas.BUTTON,true,label);
    }
    private void section(int y,String name) {
        box(12,y+6,69,1,LINE); box(151,y+6,69,1,LINE);
        text(81,y,70,13,GOLD,true,()->name);
    }
    private void title(int id,Supplier<String> name) {
        building=id;
        label(31,7,115,INK,name);
        if(id==HOME) button(168,5,54,16,()->"科研升级",()->{ select(current()); page=TREE; });
        else button(187,5,35,16,()->"首页",()->page=HOME);
    }
    private void nav(int index,String label,int target) {
        button(10+72*index,224,68,19,()->label,()->page=target);
    }
    private ModuleStatus info() { return tile.modules.get(current); }
    private void row(int n,String key,Supplier<String> value) {
        int y=35+n*21;
        label(14,y,66,MUTED,()->key);
        label(80,y,145,INK,value);
    }
    private void stations(int top) {
        for(int i=0;i<12;i++) {
            final int k=i;
            int x=11+106*(i%2), y=top+16*(i/2);
            int screen=building;
            add(new ButtonWidget().setOnClick((click,w)->{
                if(w.isClient() || screen!=page || !tile.accessible(player)) return;
                if(k<tile.required.length) { current=tile.required[k]; page=DETAIL; }
                else if(screen==HOME && k==tile.required.length) page=MODULES;
            }).setHoveredBackground(HIGHLIGHT).setBackground(IDrawable.EMPTY).setPos(x,y).setSize(104,14));
            text(x,y,104,14,PanelCanvas.STATION,false,()->k<tile.required.length?tile.required[k].label:
                screen==HOME && k==tile.required.length?"模块管理":"");
            text(x+74,y,29,13,MUTED,true,()->{
                if(k>=tile.required.length) return "";
                String state=tile.indicator(tile.required[k]);
                return state.startsWith("§a")?"就绪":state.endsWith("功率不足")?"§e欠压":state;
            });
        }
    }
    private int back;
    private void diagnosis(int x,int y,int w,int h) {
        button(x,y,w,h,()->tile.busy() && tile.lastBatch!=null && tile.lastBatch.limit!=BatchReport.Limit.STOCK?
            "§6生产诊断":"生产诊断",()->{
                back=page;
                page=tile.problem().isEmpty() || (tile.busy() && tank())?BATCH:CHECK;
            });
    }
    private BatchReport report() { return tile.waitingPlan==null?tile.lastBatch:null; }
    private boolean tank() { return report()!=null && report().limit==BatchReport.Limit.TANK; }
    private String batchName() {
        OpticalPlan p=tile.waitingPlan!=null?tile.waitingPlan:tile.busy()?tile.currentPlan():report()==null?null:report().plan;
        if(p==null) return "暂无订单";
        return (tile.waitingPlan!=null?"待加工   ":tile.busy()?"本批   ":"上一批   ")+DispatchTile.productName(p);
    }
    private String diagnosisLocation() {
        if(page==BATCH && tank()) return report().location;
        if(page!=CHECK) return "";
        Station s=fault();
        if(s==null) return "";
        ModuleStatus m=tile.modules.get(s);
        return m==null?"":m.x+","+m.y+","+m.z;
    }
    private Station fault() {
        OpticalPlan p=tile.busy()?tile.currentPlan():tile.waitingPlan;
        java.util.Set<Station> needed=p==null?null:p.stations();
        for(Station s:tile.required) {
            if(needed!=null && !needed.contains(s)) continue;
            if(!tile.problem().isEmpty() && tile.problem().startsWith(s.label)) return s;
            if(tile.indicator(s).startsWith("§c") || tile.indicator(s).startsWith("§e")) return s;
        }
        return null;
    }
    private String faultText() {
        Station s=fault();
        if(s==null) return tile.online()?"模块正常":"等待主机连接";
        if(tile.problem().startsWith(s.label)) return tile.problem();
        ModuleStatus m=tile.modules.get(s);
        if(m!=null) {
            if(!m.issue.isEmpty()) return m.issue;
            if(m.in.startsWith("§c")) return "真空输入口"+m.in;
            if(m.out.startsWith("§c")) return "真空输出口"+m.out;
            if(m.requiredPower>0 && tile.busy()) return "需要 "+number(m.requiredPower)+" EU/t";
        }
        return tile.indicator(s);
    }
    private String electricity(boolean balance) {
        if(!tile.wireless()) return "—";
        if(!tile.upgrades.belongsTo(player.func_110124_au())) return "仅机主可见";
        java.math.BigInteger eu=balance?tile.upgrades.balance():tile.busy()?tile.upgrades.requested():null;
        if(eu==null) return "—";
        return (eu.bitLength()<54?number(eu.longValue()):String.format(java.util.Locale.ROOT,"%.4e",new java.math.BigDecimal(eu)))+" EU";
    }
    private void diagNav(int other) {
        int screen=building;
        add(new ButtonWidget().setOnClick((click,w)->{
            if(w.isClient() && page==screen && !location.isEmpty()) RoomLocator.highlight(location);
        }).setHoveredBackground(HIGHLIGHT)
            .setBackground(IDrawable.EMPTY).setPos(10,224).setSize(68,19));
        text(10,224,68,19,PanelCanvas.BUTTON,true,()->diagnosisLocation().isEmpty()?"§7无法定位":screen==BATCH?"高亮输入仓":"高亮模块");
        nav(1,other==CHECK?"运行检查":"批量明细",other);
        button(154,224,68,19,()->"返回",()->page=back);
    }
    private void diagnostics() {
        title(BATCH,()->"批量明细");
        label(14,30,206,INK,this::batchName);
        for(int i=0;i<2;i++) {
            boolean first=i==0;
            int x=11+107*i;
            box(x,48,103,37,PANEL);
            text(x,50,103,14,MUTED,true,()->first?"接单时可做":"本批加工");
            text(x,65,103,16,GOLD,true,()->{
                if(tile.waitingPlan!=null) return first?number(tile.waitingStock):"0";
                if(report()==null) return !first && tile.busy()?number(tile.batch):"—";
                return number(first?report().available:report().count);
            });
        }
        label(14,91,206,GOLD,()->tile.waitingPlan!=null?"§e等待开工":report()==null?"":
            (report().limit==BatchReport.Limit.STOCK?"§a":"§6")+report().reason());
        label(14,110,207,INK,()->tank()?report().station.label+"   "+report().hatch:
            report()!=null && report().station!=null?report().station.label:"");
        label(14,127,207,MUTED,()->tank()?"坐标   "+report().location.replace(",","   "):"");
        label(14,144,207,INK,()->tank()?"容量   "+number(report().capacity)+" L":"");
        label(14,161,207,INK,()->tank()?"每份   "+fluidName()+"  "+number(report().perUnit)+" L":"");
        box(11,180,210,1,LINE);
        text(14,183,204,35,MUTED,false,()->{
            if(tile.waitingPlan!=null) return tile.problem();
            if(report()==null) return tile.busy()?"未记录接单数量":"等待来料";
            return "分配后剩余    "+number(report().available-report().count)+" 份";
        });
        diagNav(CHECK);
        title(CHECK,()->"运行检查");
        row(0,"样板总成",()->tile.busStatus);
        row(1,"供电方式",()->!tile.online()?"—":!tile.wireless()?"能源仓":tile.upgrades.low()?"§6无线电量不足":"GT 无线电网");
        row(2,"电网余额",()->electricity(true));
        row(3,"上次取电需求",()->electricity(false));
        section(119,"模块检查");
        label(14,136,207,GOLD,()->fault()==null?"已连接   "+tile.connected()+" / "+tile.required.length:fault().label);
        text(14,151,205,30,INK,false,this::faultText);
        box(11,184,210,1,LINE);
        text(14,187,205,32,MUTED,false,()->tile.notice(player));
        diagNav(BATCH);
    }
    private String fluidName() {
        if("spatialfluid".equals(report().fluid)) return "空间流体";
        net.minecraftforge.fluids.FluidStack f=net.minecraftforge.fluids.FluidRegistry.getFluidStack(report().fluid,1);
        String name=f==null?report().fluid:f.getLocalizedName();
        return name.length()>11?name.substring(0,10)+"…":name;
    }
    private ModularWindow build() {
        b.setBackground((x,y,w,h,t)->PanelCanvas.render(fields,page,selected,completed,unlocked,
            signals,percent,calibration,treeOffset,viewId,x,y,width,height));
        b.widget(new FakeSyncWidget.IntegerSyncer(()->page,v->{ page=v; if(v==TREE) showNode(selected); }));
        b.widget(new FakeSyncWidget.IntegerSyncer(()->tile.percent,v->percent=v));
        b.widget(new FakeSyncWidget.IntegerSyncer(this::signals,v->signals=v));
        title(HOME,()->"纳米芯片智能分配模块");
        label(15,30,84,GOLD,()->tile.online()?"主机在线":"未连接");
        text(87,30,52,13,MUTED,true,()->!tile.online()?"":tile.wireless()?"无线电网":"能源仓");
        label(15,43,160,INK,()->tile.busy() && tile.currentPlan()!=null?DispatchTile.productName(tile.currentPlan()):tile.hasLine()?tile.line.label+"电路生产线":tile.process());
        text(130,56,26,13,GOLD,true,()->tile.warning()?"§6异常":tile.percent>0?tile.percent+"%":tile.enabled()?"待机":"暂停");
        label(15,68,203,GOLD,()->tile.busy() && !tile.warning() && !tile.draining()?"本批加工    "+number(tile.batch)+" 份"+(tile.doubleYield?"    产出 ×2":""):tile.summary(player));
        button(11,87,117,17,()->tile.route()+"  ▼",()->page=ROUTES);
        button(132,87,34,17,()->"主机",()->{host.open();page=HOST;});
        button(170,87,51,17,()->"重新检测",()->tile.refresh(player));
        label(12,107,48,INK,()->"模块状态");
        text(116,107,48,13,GOLD,true,()->"已连接    "+tile.connected()+" / "+tile.required.length);
        stations(125);
        button(10,224,50,19,()->tile.draining()?"暂停中…":tile.enabled()?"暂停分配":"启用分配",()->tile.control(player,false));
        diagnosis(64,224,50,19);
        button(118,224,50,19,()->"常供流体",()->page=FLUID);
        button(172,224,50,19,()->"运行记录",()->page=LOG);
        title(ROUTES,()->"生产线路   ▼");
        for(Route r:Route.values()) {
            button(15,33+r.ordinal()*25,202,21,()->(tile.hasLine() && tile.line==r?"§a●  §f":"")+r.label+"电路生产线",
                ()->{tile.choose(player,r); if(tile.line==r && tile.hasLine()) page=HOME;});
        }
        row(6,"当前线路",()->tile.hasLine()?tile.line.label:"未选择");
        row(7,"分配状态",()->tile.draining()?"暂停中":tile.enabled()?"已启用":"已停用");
        nav(2,"返回",HOME);
        title(MODULES,()->"模块管理");
        label(12,31,150,GOLD,()->tile.route());
        diagnosis(164,29,56,17);
        stations(50);
        // The sixth station row ends at y=144. Keep the status clear of its border.
        label(14,150,66,MUTED,()->"样板总成");
        label(80,150,145,INK,()->tile.busStatus);
        text(14,164,204,46,INK,false,()->tile.notice(player));
        button(10,224,68,19,()->"重新检测",()->tile.refresh(player));
        nav(1,"常供流体",FLUID); nav(2,"返回",HOME);
        title(DETAIL,()->current.label+"模块");
        row(0,"连接状态",()->info()!=null && info().connected?"§a已连接":"§c未连接");
        row(1,"结构状态",()->info()==null?"—":info().formed?"§a已成型":"§c未成型");
        row(2,"模块坐标",()->coords());
        row(3,"真空输入口",()->info()==null?"—":info().in);
        row(4,"真空输出口",()->info()==null?"—":info().out);
        row(5,"流体输入仓",()->{
            ModuleStatus module=info();
            if(module==null) return "—";
            if(module.me) return "§aME 输入仓";
            int need=tile.line.tanks(current);
            return need==0?module.inputs+" 个":(module.inputs<need?"§e":"§a")+module.inputs+" / "+need+"  §7全线定量仓";
        });
        row(6,"供液方式",()->info()==null?"—":info().liquid);
        row(7,"工作状态",()->tile.indicator(current));
        label(13,203,207,INK,()->info()==null?"":info().requiredPower>0?"§e需要 "+info().requiredPower+" EU/t":info().issue);
        nav(0,"查看需求",NEEDS); nav(1,"定位模块",LOCATE); nav(2,"返回",MODULES);
        title(NEEDS,()->current.label+"需求");
        row(0,"真空输入口",()->"1 个");
        row(1,"真空输出口",()->"1 个");
        row(2,"仓口颜色",()->"进出同色");
        row(3,"仓口前方",()->"空气");
        row(4,"全线定量仓",()->{
            int n=tile.line.tanks(current);
            return n==0?"—":"ME × 1  或普通仓 × "+n;
        });
        row(5,"常供流体",this::requirements);
        row(6,"附加要求",()->{
            switch(current) {
                case ETCH: return "激光源仓";
                case BOARD: case CLEAN: return "储量 ≥ 50%    废液输出仓";
                case OPTICS: return "两种不同等级";
                case WIRE: return tile.line==Route.SPECIAL?"制线用坍缩残留":"—";
                default: return "—";
            }
        });
        text(15,181,202,32,GOLD,false,()->info()==null?"未连接":info().issue);
        nav(1,"常供流体",FLUID); nav(2,"返回",DETAIL);
        title(LOCATE,()->"定位"+current.label);
        text(10,58,212,26,GOLD,true,this::coords);
        text(10,98,212,48,INK,true,()->{
            ModuleStatus m=info();
            if(m==null) return "未连接";
            int x=m.x-tile.field_145851_c,y=m.y-tile.field_145848_d,z=m.z-tile.field_145849_e;
            return ""+(x<0?"西":"东")+Math.abs(x)+"   "+(z<0?"北":"南")+Math.abs(z)+"   "+(y<0?"下":"上")+Math.abs(y)+" 格";
        });
        b.widget(new FakeSyncWidget.StringSyncer(()->{
            if(page==BATCH || page==CHECK) return diagnosisLocation();
            ModuleStatus m=info();
            return page!=LOCATE || m==null?"":m.x+","+m.y+","+m.z;
        },v->location=v));
        add(new ButtonWidget().setOnClick((click,w)->{
            if(w.isClient() && page==LOCATE) RoomLocator.highlight(location);
        }).setHoveredBackground(HIGHLIGHT)
            .setBackground(IDrawable.EMPTY).setPos(42,162).setSize(148,22));
        text(42,162,148,22,PanelCanvas.BUTTON,true,()->info()==null?"无可定位模块":"高亮显示   15 秒");
        nav(2,"返回",DETAIL);
        title(FLUID,()->"常供流体监控");
        row(0,"全板浸没",()->supply(Station.BOARD,ModuleStatus.mediumName(tile.line,Station.BOARD)));
        row(1,"特殊板浸没",()->supply(Station.CLEAN,"UU 物质"));
        row(2,"超导分离",()->supply(Station.SUPER,"超级冷却液"));
        row(3,"生物协调",()->{
            ModuleStatus m=tile.modules.get(Station.BIO);
            if(m==null || !m.connected) return "§7○ 无菌生物介质";
            return (m.issue.isEmpty()?"§a● ":"§c● ")+"无菌生物介质  "+m.liquid;
        });
        section(119,"光学优化");
        for(int i=0;i<6;i++) {
            final int k=i;
            label(13+105*(i%2),134+16*(i/2),103,INK,()->{
                ModuleStatus m=tile.modules.get(Station.OPTICS);
                return (m==null || !m.connected?"§7○":m.water[k]?"§a●":"§7○")+" §f"+(3+k)+" 级水 "+litres(ModuleStatus.LITRES[k])+" L";
            });
        }
        text(13,183,206,37,INK,false,()->{
            ModuleStatus m=tile.modules.get(Station.OPTICS);
            return m==null?"光学优化未连接":"净化水   "+m.liquid;
        });
        nav(1,"模块管理",MODULES); nav(2,"返回",HOME);
        title(LOG,()->"运行记录");
        text(12,29,208,34,GOLD,false,()->tile.notice(player));
        for(int i=0;i<8;i++) {
            final int k=i;
            text(12,66+19*i,208,19,INK,false,()->tile.event(k));
        }
        nav(1,"模块管理",MODULES); nav(2,"返回",HOME);
        diagnosis(10,224,68,19);
        diagnostics();
        tree();
        hostPages();
        return b.build();
    }
    private void hostHeader(int id) {
        title(id,()->"主机控制");
        String[] names={"主机控制","校准记录","使用说明","终端"};
        for(int k=0;k<names.length;k++) {
            int target=HOST+k;
            button(10+k*54,29,50,16,()->names[target-HOST],()->page=target);

        }
        nav(0,"模块管理",MODULES);
        diagnosis(82,224,68,19);
        nav(2,"返回",HOME);
    }
    private void hostPages() {
        hostHeader(HOST);
        label(13,47,208,GOLD,host::state);
        box(11,62,210,40,PANEL);
        label(15,64,121,INK,()->"主机电源    "+(host.powered()?"已开启":"已关闭"));
        button(149,64,68,16,()->host.powered()?"关闭主机":"开启主机",()->host.power(false));
        label(15,83,121,INK,()->"全部模块    "+(host.modules()?"已启用":"已停用"));
        button(149,83,68,16,()->host.modules()?"全部停用":"全部启用",()->host.power(true));
        label(13,106,134,GOLD,()->host.locked()?"功率分配    暂不可调":"功率分配    可调节");
        button(149,104,68,16,()->"更新结构",host::structure);
        label(14,123,100,INK,()->"组装矩阵  "+host.portion()+"%");
        text(117,123,103,13,INK,true,()->"其他模块  "+(100-host.portion())+"%");
        box(15,141,202,2,LINE);
        add(new SliderWidget().setBounds(0,100).setHandleSize(new Size(6,10))
            .setHandleTexture(new Rectangle().setColor(0xff906522)).setGetter(()->page==HOST?(float)host.portion():0f)
            .setSetter(v->{if(page==HOST && !player.field_70170_p.field_72995_K) host.portion(v);})
            .setBackground(IDrawable.EMPTY).setPos(15,137).setSize(202,10));
        label(14,149,101,MUTED,()->host.perUnit(true));
        text(117,149,103,13,MUTED,true,()->host.perUnit(false));
        label(13,166,101,INK,()->"纳米校准");
        text(117,166,103,13,GOLD,true,host::calibration);
        b.widget(new FakeSyncWidget.IntegerSyncer(()->page==HOST?host.progress():0,v->calibration=v));


        text(13,189,133,30,MUTED,false,()->host.status.isEmpty()?tile.notice(player):host.status);
        button(149,195,68,18,()->tile.draining()?"暂停中…":tile.enabled()?"暂停分配":"启用分配",()->tile.control(player,false));
        hostHeader(HISTORY);
        label(12,50,207,GOLD,()->"纳米校准    "+host.calibration());
        String[] circuits={"基础","晶体","湿件","生物","光学","异星","寰宇","时空","特殊"};
        CircuitCalibration[] types=CircuitCalibration.values();
        for(int k=0;k<circuits.length;k++) {
            int index=k,y=67+17*k;
            if(k%2==0) box(11,y,210,15,PANEL);
            label(15,y,91,INK,()->circuits[index]+"电路");
            label(125,y,92,GOLD,()->host.total(types[index+1]));
        }
        hostHeader(GUIDE);
        String[] help={"暂停分配    本批交付后停止接单","主机电源    单独控制主机","全部模块    同步启停模块","更新结构    重新检查主机与模块",
            "功率分配    停止加工后调节矩阵占比","常供流体    分别接入对应的模块","定量流体    随加工样板送入","纳米校准    每 1,000 个电路结算"};
        for(int i=0;i<help.length;i++) {
            String line=help[i]; label(14,56+20*i,206,INK,()->line);
        }
        hostHeader(TERMINAL);
        label(14,53,202,GOLD,()->"GREGOS    /    NAC");
        label(14,70,202,INK,host::state);
        label(14,87,202,INK,tile::route);
        box(11,106,210,55,PANEL);
        text(15,107,202,52,INK,false,()->host.reply);
        label(13,164,206,MUTED,()->"info   nac   gregos   joke   contributors   clear");
        add(new TextFieldWidget().setMaxLength(48).setGetter(()->host.input)
            .setSetter(v->{if(page==TERMINAL && v.length()<=48) host.input=v;}).setTextColor(INK)
            .setBackground(new Rectangle().setColor(BUTTON)).setPos(13,188).setSize(150,19));
        button(168,188,51,19,()->"发送",host::send);
    }
    private int calibration;
    private int litres(int base) {
        return tile.upgrades==null?base:tile.upgrades.adjust(base,Branch.FLUID);
    }
    private void select(Node node) {
        selected=node; viewed=tile.upgrades; feedback=""; available=null;
    }
    private Node current() {
        if(tile.upgrades==null) return Node.POWER_I;
        Node n=tile.upgrades.next();
        return n==null?Node.WIRELESS:n;
    }
    private boolean bought(Node n) { return tile.upgrades!=null && tile.upgrades.level(n.branch)>=n.rank; }
    private int progressMask() {
        if(page!=TREE) return 0;
        int mask=0;
        for(Node n:Node.PATH) if(bought(n)) mask|=1<<n.ordinal();
        return mask;
    }
    private static String number(long n) { return String.format(java.util.Locale.ROOT,"%,d",n); }
    private boolean eligible(Node n) { return tile.upgrades!=null && tile.upgrades.eligible(n); }
    private int availableMask() {
        if(page!=TREE) return 0;
        int mask=0;
        for(Node n:Node.PATH) if(eligible(n)) mask|=1<<n.ordinal();
        return mask;
    }
    private int unlocked;
    static final int TREE_SCROLL=108;
    private int treeOffset;
    static int nodeX(Node n) { return n==Node.WIRELESS || n==Node.THEFT?164:69+95*n.branch.ordinal(); }
    static int nodeY(Node n) { return n==Node.THEFT?593:n==Node.WIRELESS?485:166+(n.rank-1)*108; }
    private void showNode(Node n) {
        selected=n;
        int y=nodeY(n);
        if(y-34<124+treeOffset) treeOffset=Math.max(0,y-166);
        if(y+45>543+treeOffset) treeOffset=Math.min(TREE_SCROLL,y-485);
    }
    // The viewport alone moves. A click transmits a node ID, never the client scroll offset.
    private final class StarMap extends SyncedWidget implements Interactable {
        private boolean pressed,drag,rail;
        private int startX,startY,initial;
        private int mouseX() {
            return 23+Math.round((getContext().getMousePos().x-getAbsolutePos().x)*283f/getSize().width);
        }
        private int mouseY() {
            return 124+Math.round((getContext().getMousePos().y-getAbsolutePos().y)*419f/getSize().height);
        }
        private void scroll(int value) { treeOffset=Math.max(0,Math.min(TREE_SCROLL,value)); }
        @Override public boolean onMouseScroll(int delta) {
            if(page!=TREE || delta==0) return false;
            scroll(treeOffset-Integer.signum(delta)*36);
            return true;
        }
        @Override public ClickResult onClick(int button,boolean doubleClick) {
            if(button!=0 || page!=TREE) return ClickResult.IGNORE;
            pressed=true; drag=false; startX=mouseX(); startY=mouseY(); initial=treeOffset;
            rail=startX>=289;
            if(rail) { if(startY<137+initial)scroll(0); else if(startY>422+initial)scroll(TREE_SCROLL); initial=treeOffset; }
            return ClickResult.ACCEPT;
        }
        @Override public void onMouseDragged(int button,long elapsed) {
            if(!pressed || button!=0 || page!=TREE) return;
            int dy=mouseY()-startY;
            if(Math.abs(dy)>4 || Math.abs(mouseX()-startX)>4) drag=true;
            if(drag) scroll(initial+(rail?dy:-dy));
        }
        @Override public boolean onClickReleased(int button) {
            if(!pressed || button!=0) return false;
            onMouseDragged(button,0); pressed=false;
            if(page!=TREE || drag || rail || initial!=treeOffset) return true;
            for(Node n:Node.PATH) {
                int dy=startY+treeOffset-nodeY(n);
                if(Math.abs(startX-nodeX(n))<=(n==Node.THEFT?79:37) && dy>=-31 && dy<=45) {
                    syncToServer(1,buf->buf.writeByte(n.ordinal()));
                    Interactable.playButtonClickSound();
                    break;
                }
            }
            return true;
        }
        @Override public void readOnClient(int id,PacketBuffer buf) {}
        @Override public void readOnServer(int id,PacketBuffer buf) {
            if(id!=1 || page!=TREE || !tile.accessible(player) || buf.readableBytes()!=1) return;
            int index=buf.readUnsignedByte();
            if(index<Node.PATH.length) select(Node.PATH[index]);
        }
    }
    private String cost() {
        int cost=selected.price.cost;
        if(bought(selected)) return "标准  "+number(cost)+" 点";
        return (tile.upgrades!=null && tile.upgrades.points()>=cost?"§a":"§6")+"需要  "+number(cost)+" 点";
    }
    private String quantity(int index) {
        ItemStack[] items=needs[selected.ordinal()];
        int count=items[index].field_77994_a;
        if(bought(selected)) return "标准用量  "+number(count);
        int now=player.field_70173_aa;
        if(available==null || now-checkedAt>=20) {
            available=ResearchPayment.preview(player,items);
            checkedAt=now;
        }
        long have=available[index];
        return (have>=count?"§a":"§6")+(have>999999?"999,999+":number(have))+" / "+number(count);
    }
    private void material(int y,int index) {
        box(112,y+2,20,20,0xffd9dde0);
        Supplier<ItemStack> icon=()->icons[selected.ordinal()][index];
        ItemDrawable item=new ItemDrawable(icon);
        com.gtnewhorizons.modularui.common.widget.DrawableWidget slot=item.asWidgetWithTooltip();
        slot.setDrawable((x0,y0,w,h,partial)->PanelCanvas.material(slot,item,partial));
        add(slot.setPos(112,y+2).setSize(20,20));
        // Resolve the item name on the viewer's client, even on an English dedicated server.
        Field f=new Field(TREE,134,y,84,12,INK,false);
        f.local=()->icon.get().func_82833_r();
        fields.add(f);
        label(134,y+11,84,MUTED,()->quantity(index));
    }
    private String hint() {
        if(tile.upgrades==null || tile.upgrades!=viewed) return "主机连接已变化";
        if(!viewed.belongsTo(player.func_110124_au())) return "仅限机主";
        if(!feedback.isEmpty()) return feedback;
        if(bought(selected)) return selected==Node.WIRELESS?(tile.wireless()?"无线供电已接通":"无线供电已关闭"):"";
        if(selected==Node.THEFT && !eligible(selected)) return "前置    无线供电";
        if(!eligible(selected)) return selected==Node.WIRELESS?"三条支线满级后解锁":"前置    "+selected.branch.title+" "+"III".substring(0,selected.rank-1);
        if(tile.busy()) return "本批结束后可升级";
        return "材料来源    背包内所有 AE 物品盘";
    }
    private void action(Node n) {
        // Separate widget IDs keep repeated clicks on one node from buying its successor.
        b.widget(place(new ButtonWidget().setOnClick((click,w)->{
            if(w.isClient() || page!=TREE || selected!=n || !tile.accessible(player)) return;
            if(tile.upgrades==null || viewed!=tile.upgrades) { select(current()); return; }
            if(!eligible(n)) return;
            String result=tile.upgrade(player,n.branch,n.rank-1,viewed);
            if(bought(n) && n!=Node.WIRELESS && n!=Node.THEFT) {
                select(current());
                for(Node candidate:Node.PATH)
                    if(candidate.branch==n.branch && eligible(candidate)) select(candidate);
            }
            feedback=result;
        }).setHoveredBackground(HIGHLIGHT).setBackground(IDrawable.EMPTY)
            .setPos(10,224).setSize(68,19)).setEnabled(w->page==TREE && selected==n));
    }
    private void tree() {
        title(TREE,()->"科研升级");
        b.widget(new FakeSyncWidget.IntegerSyncer(()->selected.ordinal(),v->showNode(Node.PATH[v])));
        b.widget(new FakeSyncWidget.IntegerSyncer(this::progressMask,v->completed=v));
        b.widget(new FakeSyncWidget.IntegerSyncer(this::availableMask,v->unlocked=v));
        b.widget(new StarMap().setPos(Math.round(23*width/666f),Math.round(124*height/640f))
            .setSize(Math.round(283*width/666f),Math.round(419*height/640f))
            .setBackground(IDrawable.EMPTY).setEnabled(w->page==TREE));
        label(9,201,97,GOLD,()->"已解锁    "+Integer.bitCount(progressMask())+" / "+Node.PATH.length);

        label(113,32,106,GOLD,()->tile.upgrades==null?"主机未连接":"科研点  "+number(tile.upgrades.points()));
        box(113,47,105,1,LINE);
        label(113,49,54,INK,()->selected.title);
        text(166,49,51,13,MUTED,true,()->bought(selected)?"§a已解锁":eligible(selected)?"§b可研究":"未解锁");
        label(113,63,106,GOLD,()->selected.branch.effect(selected.rank));
        label(113,76,106,INK,this::cost);
        box(113,91,105,1,LINE);
        label(113,93,106,MUTED,()->bought(selected)?"升级材料":"背包 AE 盘合计 / 需求");
        for(int i=0;i<3;i++) material(107+27*i,i);
        box(113,189,105,1,LINE);
        text(113,191,105,25,MUTED,false,this::hint);
        for(Node n:Node.PATH) action(n);
        text(10,224,68,19,PanelCanvas.BUTTON,true,()->bought(selected)?"已解锁":!eligible(selected)?"未解锁":"确认升级");
        button(82,224,68,19,()->selected==Node.WIRELESS && tile.upgrades!=null && tile.upgrades.gridUnlocked()?
            (tile.wireless()?"切回有线":"接通无线"):"科研点",()->{
            if(selected==Node.WIRELESS && tile.upgrades!=null && tile.upgrades.gridUnlocked()) feedback=tile.upgrade(player,null,0,viewed);
            else page=SCORES;
        });
        nav(2,"返回",HOME);
        title(SCORES,()->"科研点");
        label(14,31,208,GOLD,()->tile.upgrades==null?"主机未连接":"累计  "+number(tile.upgrades.total())+" 点");
        String[] names={"晶体主机","湿件主机","生物主机","光学主机","普朗克尺度电路"};
        CircuitComponent[] products={CircuitComponent.CrystalMainframe,CircuitComponent.WetwareMainframe,
            CircuitComponent.BiowareMainframe,CircuitComponent.OpticalMainframe,CircuitComponent.PlanckCircuit};
        for(int i=0;i<names.length;i++) {
            final int k=i;
            box(11,51+i*24,210,22,PANEL);
            label(16,55+i*24,124,INK,()->names[k]);
            label(158,55+i*24,60,GOLD,()->NacUpgrades.score(products[k])+" 点 / 个");
        }
        row(7,"可用点数",()->tile.upgrades==null?"—":number(tile.upgrades.points()));
        row(8,"共享范围",()->"同一机主");
        nav(2,"返回",TREE);
    }
    private String coords() {
        ModuleStatus m=info();
        return m==null?"—":"X "+m.x+"   Y "+m.y+"   Z "+m.z;
    }
    private String supply(Station s,String name) {
        ModuleStatus m=tile.modules.get(s);
        return (m==null || !m.connected?"§7○ ":m.issue.isEmpty()?"§a● ":"§c● ")+name;
    }
    private String requirements() {
        switch(current) {
            case BOARD: case CLEAN: return ModuleStatus.mediumName(tile.line,current);
            case OPTICS: return "3 至 8 级净化水";
            case SUPER: return "超级冷却液 "+litres(1000)+" L/s";
            case BIO: return info()!=null && info().bioFree?"免耗":"无菌生物介质 ≥ "+tile.line.bioMinimum+" L";
            default: return "—";
        }
    }
}
