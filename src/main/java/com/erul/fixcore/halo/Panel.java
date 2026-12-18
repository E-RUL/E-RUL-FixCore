package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.*;
import static com.erul.fixcore.halo.Settings.Value.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Face coordinates are shared by the renderer and the ray hit test. */
final class Panel {
    static final int WIDTH=232, HEIGHT=264, DISTANCE=378;
    static final String[] NAMES={"采掘","时间加速","移动","机械防护","感知辅助","采收","战斗","NEI 配方","常用","建造"};
    static final int COMMON=8;
    static final int ANGLE=360/NAMES.length;
    static final Ability[][] GROUPS={
        {SINGLE,CHAIN,SILK,FORTUNE,FAST,GUARD},{TIME},{FLY,HOVER,BRAKE,OMNI,SPEED,JUMP},
        {FIELD,SPACE,HAZMAT,AIR,FIRE,FALL},{INVENTORY,GOGGLES,NIGHT,WARP,MILK,STEALTH},
        {COLLECT,STORE,HARVEST,STICKS,SMALL,BEDROCK},{PROTECT,AOE,HEAD,CAPTURE,KILL,KNOCKBACK},
        {CIRCUIT,CATALYST,FLUID,CUTTER},{},{BUILD,SUPPLY,SHEARS,HOE}
    };
    enum Page { MAIN, DETAIL, MORE, NUMBER, PINS, HISTORY, CONFIRM }
    enum Kind { TOGGLE, CHOICE, SLIDE, MORE, BACK, PIN, PLACE, STEP_VALUE, CONFIRM_VALUE,
        HISTORY, REFRESH, NEXT, PREVIOUS, REMOVE, CLEAR, CONFIRM_CLEAR, RATES, TEXT, NOTE, EDIT, TOOLS,
        TOOL_PIN, BINDING, HELD_OPTION }
    static final class Cell {
        final Kind kind;
        final int x,y,w,h,id;
        final String text;
        final Ability ability;
        final Settings.Value key;
        Cell(Kind kind,int x,int y,int w,int h,String text,Ability ability,Settings.Value key,int id) {
            this.kind=kind; this.x=x; this.y=y; this.w=w; this.h=h;
            this.text=text; this.ability=ability; this.key=key; this.id=id;
        }
        boolean hit(double px,double py) {
            return kind!=Kind.TEXT && kind!=Kind.NOTE && kind!=Kind.EDIT &&
                px>=x && py>=y && px<x+w && py<y+h;
        }
    }

    static final class History {
        int page, pages=1, total;
        final List<int[]> coords=new ArrayList<>();
        final List<String> lines=new ArrayList<>();

        void parse(String data) {
            String[] entries=data.split(";");
            String[] meta=entries[0].split(",");
            if (meta.length!=3) return;
            page=Integer.parseInt(meta[0]);
            pages=Integer.parseInt(meta[1]);
            total=Integer.parseInt(meta[2]);
            coords.clear();
            lines.clear();
            for (int i=1;i<entries.length && i<=8;i++) {
                String[] f=entries[i].split(",",-1);
                if (f.length!=9) continue;
                int[] pos=new int[4];
                for (int j=0;j<4;j++) pos[j]=Integer.parseInt(f[j]);
                String name=new String(Base64.getDecoder().decode(f[7]),StandardCharsets.UTF_8);
                if (name.isEmpty()) name="未加载";
                coords.add(pos);
                lines.add(name+" ×"+f[4]+("1".equals(f[8])?" GT":" 普通")+("1".equals(f[5])?" 动态":" 无休眠")
                    +"\n维度 "+f[0]+"   "+f[1]+", "+f[2]+", "+f[3]);
            }
        }
    }

    String title,summary;
    final List<Cell> cells=new ArrayList<>();

    static int wrap(int i) { return Math.floorMod(i,NAMES.length); }
    static int front(float yaw) { return wrap(Math.round(yaw/ANGLE)); }

    static float worldRadius(int distancePercent) {
        // Botania's crafting halo places its segments at 3 * 0.8 blocks.
        return 2.4f*distancePercent/50f;
    }

    // Apparent spacing changes with the distance slider, independent of the camera.
    static int radiusInPixels(int distancePercent) {
        return DISTANCE+2*(distancePercent-VIEW_DISTANCE.min);
    }

    Cell aim(double x,double y) {
        for (Cell c:cells) if (c.hit(x,y)) return c;
        return null;
    }

    private void button(Kind kind,int x,int y,int w,int h,String label,int id) {
        cells.add(new Cell(kind,x,y,w,h,label,null,null,id));
    }

    private void text(int y,String label) { button(Kind.TEXT,16,y,200,12,label,0); }
    private void note(int y,String label) { button(Kind.NOTE,16,y,200,40,label,0); }
    private void toggle(Ability a,int x,int y,int w,int h) {
        cells.add(new Cell(Kind.TOGGLE,x,y,w,h,a.label,a,null,0));
    }
    private void heldOption(Ability a,int x,int y,int w,int h) {
        cells.add(new Cell(Kind.HELD_OPTION,x,y,w,h,"非空手可用",a,null,0));
    }
    private void grid(Ability[] group) {
        for (int i=0;i<group.length;i++) {
            int x=16+i%2*102, y=41+i/2*31;
            if (group[i].isGtTool()) {
                cells.add(new Cell(Kind.TOOL_PIN,x,y,98,27,"GT 工具",group[i],null,0));
            } else toggle(group[i],x,y,98,27);
        }
    }
    private void binding(Settings cfg,int y) {
        String label=cfg.aeBound ? "ME 已绑定 · 重新绑定" : "ME 未绑定 · 点击绑定";
        if (cfg.aeBindingArmed) label="等待绑定 · 点击取消";
        button(Kind.BINDING,16,y,200,21,label,0);
    }
    private void slider(Settings.Value key,int y) {
        cells.add(new Cell(Kind.SLIDE,16,y,200,30,key.label,null,key,0));
    }
    private void choice(Settings.Value key,int id,int x,int y,int w,int h,String text) {
        cells.add(new Cell(Kind.CHOICE,x,y,w,h,text,null,key,id));
    }
    private void choices(Settings.Value key,int y,String... values) {
        int stride=204/values.length;
        for (int i=0;i<values.length;i++) choice(key,i,16+i*stride,y,stride-4,22,values[i]);
    }

    void main(int index,Settings cfg,int ratePage) {
        cells.clear();
        title=NAMES[index];
        Ability[] group=index==COMMON ? cfg.pins : GROUPS[index];
        int count=0;
        for (Ability a:group) if (cfg.on(a)) count++;
        summary="已开 "+count+" / "+group.length;
        if (index==1) {
            timing(cfg,ratePage,false);
            return;
        }
        grid(group);
        if (index==0) {
            summary="";
            toggle(MINING,119,12,97,22);
        } else if (index==2 || index==3) {
            summary="";
            button(Kind.MORE,167,14,49,19,"更多  >",0);
        }
        switch (index) {
            case 0:slider(RADIUS,144); slider(COOLDOWN,178); slider(LIMIT,212); break;
            case 2:slider(FLIGHT,144); slider(VERTICAL,178); slider(WALK,212); break;
            case 3:note(152,"宇航防护和防化可单独开启。更多选项中有养蜂防护和 Vis 减免。"); break;
            case 4:note(152,"全息库存跟随准星指向的容器。左键展开对应功能。"); break;
            case 5:
                binding(cfg,143);
                note(172,cfg.on(GUARD)?"防误挖已开启，自动收菜暂停。":"取材与存入共用 ME 网络。存不下的物品退回背包。");
                break;
            case 6:
                text(143,"攻击范围");
                choices(AREA,158,"1×1","3×3","5×5","7×7");
                slider(DAMAGE,187);
                note(222,"伤害覆盖同时控制基础伤害和攻击范围。");
                break;
            case 7:note(129,"在 NEI 写入样板时生效。过滤切割流体后，机器仍需正常供液。"); break;
            case COMMON:
                slider(VIEW_DISTANCE,144);
                text(184,ALWAYS_BOOT.label);
                choice(ALWAYS_BOOT,0,122,178,45,21,"关");
                choice(ALWAYS_BOOT,1,171,178,45,21,"开");
                note(209,"Shift＋滚轮调节面板远近。左键展开功能可调整常用位置。");
                break;
            case 9:
                Ability tool=cfg.gtTool();
                summary=tool==null?"GT 工具已关":tool.label+"已开";
                button(Kind.TOOLS,16,103,200,27,"GT 工具   ·   "+(tool==null?"选择工具":tool.label)+"   >",0);
                text(138,"建筑核心");
                choices(CORE,151,"建造核心","天使核心","破坏核心");
                text(178,new String[]{cfg.allowsHeld(BUILD)?"副手拿建材，主手可持物。":"主手空，副手拿建材。","使用副手选材，可对空放置。","破坏核心无掉落。"}[cfg.get(CORE)]);
                slider(REACH,190);
                binding(cfg,222);
                break;
            default:break;
        }
    }

    private void timing(Settings cfg,int page,boolean fromPins) {
        title=TIME.label;
        summary=!cfg.on(TIME)?"未开启":cfg.get(RATE)==0?"倍率关闭":"待施加";
        choice(ENGINE,0,16,40,53,22,"普通模式");
        choice(ENGINE,1,72,40,49,22,"GT 模式");
        toggle(TIME,124,40,92,22);
        text(67,"加速倍率");
        if (cfg.rates.length>10) button(Kind.RATES,146,64,70,16,"翻页 "+(page+1)+"/"+((cfg.rates.length+9)/10),0);
        for (int i=0;i<10 && i+page*10<cfg.rates.length;i++) {
            int rate=cfg.rates[i+page*10];
            choice(RATE,rate,16+i%5*41,82+i/5*23,37,20,rate==0?"关闭":"×"+rate);
        }
        text(130,"持续模式");
        heldOption(TIME,119,126,97,17);
        choice(DURATION,0,16,145,200,20,"普通（30 秒，不降频）");
        choice(DURATION,1,16,168,200,20,"永久（动态降频）");
        choice(DURATION,2,16,191,200,20,"永久（无休眠降频）");
        if (fromPins) button(Kind.BACK,16,219,49,22,"< 返回",0);
        int start=fromPins?69:16;
        button(Kind.HISTORY,start,219,151-start,22,fromPins?"放置历史  >":"放置历史（永久目标）  >",0);
        button(Kind.PIN,155,219,61,22,"调整常用",0);
    }

    void sub(int index,Page page,Settings cfg,Ability selected,Settings.Value key,History history,int ratePage) {
        cells.clear();
        if (page==Page.DETAIL && selected==TIME) {
            timing(cfg,ratePage,true);
            return;
        }
        title=NAMES[index];
        summary="";
        button(Kind.BACK,16,221,63,21,"< 返回",0);
        switch (page) {
            case DETAIL:
                if (selected.isGtTool()) {
                    title="GT 工具";
                    summary=cfg.gtTool()==null?"已关闭":cfg.gtTool().label+"已开";
                    for (int i=0;i<GT_TOOLS.length;i++) {
                        toggle(GT_TOOLS[i],16,40+i*27,106,24);
                        heldOption(GT_TOOLS[i],126,40+i*27,90,24);
                    }
                    note(178,selected.detail);
                    button(Kind.PIN,85,221,131,21,"常用位置 · GT 工具",0);
                    break;
                }
                title=selected.label;
                summary="功能详情";
                toggle(selected,16,43,200,26);
                note(81,selected.detail);
                if (selected.hasHeldOption()) heldOption(selected,16,121,200,23);
                if (selected==STORE || selected==SUPPLY) {
                    binding(cfg,132);
                    note(164,"点击绑定后收环，空手 Shift＋右键 ME 设备或线缆。仅下一次生效。");
                }
                if (selected==FLY) { slider(FLIGHT,137); slider(VERTICAL,174); }
                if (selected==CHAIN) { slider(RADIUS,150); slider(LIMIT,184); }
                if (selected==SPEED) slider(WALK,146);
                if (selected==FAST) slider(COOLDOWN,151);
                if (selected==MINING) {
                    slider(DIG_SPEED,124);
                    slider(DIG_LEVEL,158);
                    text(195,"等级按方块要求判定，右键滑条可输入");
                }
                if (selected==JUMP) choices(Settings.Value.HEIGHT,148,"低","标准","高");
                if (selected==BUILD) choices(CORE,146,"建造","天使","破坏");
                if ((selected.bit() & RIGHT_CLICK)!=0) text(185,"单拆、建造、加速、GT 工具互斥");
                button(Kind.PIN,85,221,131,21,"调整常用位置",0);
                break;
            case MORE:
                summary="更多功能";
                grid(index==2?new Ability[]{STEP,SWIM,TELEPORT}:new Ability[]{BEE,VIS});
                if (index==2) note(133,"传送和强挖基岩可在控制设置中绑定独立按键。");
                break;
            case PINS:
                title="调整常用位置";
                text(49,"将「"+(selected.isGtTool()?"GT 工具":selected.label)+"」放到");
                for (int i=0;i<cfg.pins.length;i++)
                    button(Kind.PLACE,16+i%2*102,72+i/2*33,98,29,cfg.pins[i].isGtTool()?"GT 工具":cfg.pins[i].label,i);
                break;
            case NUMBER:
                title=key.label;
                summary="精确调整";
                text(51,key==REACH?"0 恢复默认，1–32 格调整方块触及":key.decimal()?"0.1–10 倍，每档 0.1 倍":key==LIMIT?"最小 1 块，可输入更大数量":key.min+"–"+key.max+" "+key.unit);
                button(Kind.EDIT,16,76,200,33,"",0);
                int[] changes={-10,-1,1,10};
                for (int i=0;i<4;i++) {
                    int d=changes[i];
                    button(Kind.STEP_VALUE,16+51*i,125,47,22,(d>0?"+":"−")+key.format(Math.abs(d)),d);
                }
                note(163,"输入数字，Enter 确认。退格删除，点击返回取消。");
                button(Kind.CONFIRM_VALUE,85,221,131,21,"确认",0);
                break;
            case HISTORY:
                title="放置历史";
                summary=(history.page+1)+" / "+history.pages+" 页 · "+history.total+" 项";
                if (history.lines.isEmpty()) note(80,"暂无永久加速目标");
                for (int i=0;i<history.lines.size();i++) {
                    button(Kind.TEXT,16,39+i*22,159,21,history.lines.get(i),0);
                    button(Kind.REMOVE,180,39+i*22,36,19,"清理",i);
                }
                cells.remove(0);
                button(Kind.BACK,16,221,35,21,"返回",0);
                button(Kind.REFRESH,54,221,36,21,"刷新",0);
                if (history.page>0) button(Kind.PREVIOUS,93,221,23,21,"<",0);
                if (history.page+1<history.pages) button(Kind.NEXT,119,221,23,21,">",0);
                if (history.total>0) button(Kind.CLEAR,145,221,71,21,"清理全部",0);
                break;
            case CONFIRM:
                title="清理全部";
                note(79,"确认取消自己的全部 "+history.total+" 个永久加速目标？");
                button(Kind.CONFIRM_CLEAR,85,221,131,21,"确认清理",0);
                break;
            default:break;
        }
    }
}
