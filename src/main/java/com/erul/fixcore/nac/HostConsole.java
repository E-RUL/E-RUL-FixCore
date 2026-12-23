package com.erul.fixcore.nac;

import gregtech.api.util.ExoticEnergyInputHelper;
import gregtech.common.tileentities.machines.multi.nanochip.MTENanochipAssemblyComplex;
import gregtech.common.tileentities.machines.multi.nanochip.MTENanochipAssemblyModuleBase;
import gregtech.common.tileentities.machines.multi.nanochip.util.CircuitCalibration;
import gregtech.common.tileentities.machines.multi.nanochip.util.ModuleTypes;
import java.util.Locale;
import net.minecraft.entity.player.EntityPlayer;

/** Per viewer. Never redirect a stale command to a replacement controller. */
final class HostConsole {
    private final DispatchTile tile;
    private final EntityPlayer player;
    private MTENanochipAssemblyComplex viewed;
    String status="", input="", reply="";
    HostConsole(DispatchTile tile,EntityPlayer player) { this.tile=tile; this.player=player; }

    void open() {
        viewed=tile.controlledHost(player);
        status=input=reply="";
    }
    boolean valid() { return viewed!=null && tile.controlledHost(player)==viewed; }
    String state() {
        if(!valid()) return "主机不可用，请检查距离和机主";
        return (viewed.mMachine?"已成型":"未成型")+"    "+viewed.getModules().size()+" 台模块    "+
            (tile.wireless()?"无线电网":"能源仓");
    }
    boolean powered() { return valid() && viewed.isAllowedToWork(); }
    boolean modules() { return valid() && viewed.getAllModuleToggle(); }
    void power(boolean all) {
        if(!valid()) return;
        boolean turnOn=!(all?modules():powered());
        if(!turnOn && tile.busy()) { status="请先暂停分配，等待本批完成"; return; }
        if(all) viewed.toggleAllModules(turnOn);
        else if(turnOn) viewed.enableWorking();
        else viewed.disableWorking();
        OpticalLine.dirty(viewed);
        status=(all?"全部模块":"主机")+(turnOn?"已启用":"已关闭");
    }
    void structure() {
        if(!valid()) return;
        if(tile.busy()) { status="请先暂停分配，等待本批完成"; return; }
        for(MTENanochipAssemblyModuleBase<?> m:viewed.getModules()) m.onStructureChange();
        viewed.onStructureChange();
        status="已请求重新检查结构";
    }
    int portion() { return valid()?viewed.getMatrixPowerPortion():0; }
    boolean locked() {
        if(!valid() || tile.busy()) return true;
        for(MTENanochipAssemblyModuleBase<?> m:viewed.getModules())
            if(m.getModuleType()!=ModuleTypes.Splitter && m.mMaxProgresstime>0) return true;
        return false;
    }
    void portion(float value) {
        if(!Float.isFinite(value) || value<0 || value>100 || !valid()) return;
        int target=Math.round(value);
        if(target==portion()) return;
        if(locked()) { status="加工中，功率暂不可调"; return; }
        viewed.setMatrixPowerPortion(target);
        if(portion()==target) { OpticalLine.dirty(viewed); status="功率分配已更新"; }
        else status="请检查能源仓和模块连接";
    }
    String perUnit(boolean matrix) {
        if(!valid()) return "—";
        int count=0;
        for(MTENanochipAssemblyModuleBase<?> m:viewed.getModules())
            if(m.getModuleType()!=ModuleTypes.Splitter && (m.getModuleType()==ModuleTypes.AssemblyMatrix)==matrix) count++;
        if(count==0) return "—";
        long eu=ExoticEnergyInputHelper.getTotalEuMulti(viewed.getExoticAndNormalEnergyHatchList());
        long assigned=(long)(portion()/100f*eu);
        long value=(matrix?assigned:eu-assigned)/count;
        return (value<1000000000?String.format(Locale.ROOT,"%,d",value):String.format(Locale.ROOT,"%.3g",(double)value))+" EU/t";
    }
    int progress() { return valid()?viewed.getCurrentBlockSize():0; }
    String calibration() { return progress()+" / "+MTENanochipAssemblyComplex.BATCH_SIZE; }
    String total(CircuitCalibration type) {
        return valid()?String.format(Locale.ROOT,"%,d 个",viewed.getTotalCircuit(type)):"—";
    }
    void send() {
        if(!valid()) return;
        switch(input.trim().toLowerCase(Locale.ROOT)) {
            case "clear": reply=""; break;
            case "info": reply=state()+"\n"+tile.route()+"    "+tile.process(); break;
            case "nac": reply="组装矩阵 "+portion()+"%   其他模块 "+(100-portion())+"%\n纳米校准   "+calibration(); break;
            case "gregos": reply="GregOS    NAC\n主机"+(powered()?"在线":"已关闭")+"    分配"+(tile.enabled()?"已启用":"已暂停"); break;
            case "joke": reply="为什么电路不爱走直线？\n因为它喜欢回路。"; break;
            case "contributors": reply="GT New Horizons · GregTech\n智能分配模块    厄-瑞寰宇联结重工复合体"; break;
            default: reply="info   nac   gregos   joke   contributors   clear";
        }
        input="";
    }
}
