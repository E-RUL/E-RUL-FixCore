package com.erul.fixcore.halo;

import static com.erul.fixcore.halo.Ability.*;

import java.util.Arrays;
import net.minecraft.entity.player.EntityPlayer;

final class Settings {
    enum Value {
        RADIUS("连锁半径",1,128,16,"格"),
        COOLDOWN("挖掘冷却",0,20,0,"刻"),
        LIMIT("最大方块数",1,Integer.MAX_VALUE,256,"块"),
        FLIGHT("飞行速度",1,100,10,"倍"),
        VERTICAL("飞行上下移动速度",1,100,10,"倍"),
        WALK("移动速度",1,100,10,"倍"),
        ENGINE("引擎",0,1,1,""),
        RATE("倍率",0,Integer.MAX_VALUE,32,""),
        DURATION("持续模式",0,2,1,""),
        CORE("建筑核心",0,2,0,""),
        HEIGHT("跳跃高度",0,2,1,""),
        AREA("攻击范围",0,3,1,""),
        PANEL("面板",0,9,0,""), // Retain the old slot for saved settings and wire ordinals.
        VIEW_DISTANCE("面板距离",35,150,65,"%"),
        ALWAYS_BOOT("每次长加载",0,1,0,""),
        DAMAGE("基础伤害",1,Integer.MAX_VALUE,20,"点"),
        REACH("触及范围",0,32,0,"格"),
        DIG_SPEED("挖掘速度",1,2048,8,""),
        DIG_LEVEL("挖掘等级",0,32,3,"级");

        static final Value[] ALL = values();
        final String label, unit;
        final int min, max, initial;

        Value(String label, int min, int max, int initial, String unit) {
            this.label = label;
            this.min = min;
            this.max = max;
            this.initial = initial;
            this.unit = unit;
        }

        boolean decimal() { return "倍".equals(unit); }

        String format(int value) {
            return decimal() ? value / 10 + "." + value % 10 : Integer.toString(value);
        }

        String display(int value) {
            if (this==REACH && value==0) return "默认";
            return unit.isEmpty() ? format(value) : format(value)+" "+unit;
        }

        int clamp(long value) {
            return (int) Math.max(min, Math.min(max, value));
        }

        int rail(int current) {
            if (this==DAMAGE) return clamp(Math.max(100L, 2L * Integer.highestOneBit(current)));
            if (this==DIG_SPEED) return clamp(Math.max(64L, 2L * Integer.highestOneBit(current)));
            if (this != LIMIT) return max;
            return clamp(Math.max(1024L, 2L * Integer.highestOneBit(current)));
        }
    }

    final int[] values = new int[Value.ALL.length];
    final Ability[] pins = { SINGLE, BUILD, WRENCH, TIME, FLY, COLLECT };
    int[] rates = {0,2,4,16,32,64,128,256,512,1024};
    long enabled;
    long heldOptions;
    long allowed = (1L << Ability.ALL.length) - 1;
    boolean aeBound, aeBindingArmed;
    int revision;

    Settings() {
        for (Value v : Value.ALL) values[v.ordinal()] = v.initial;
    }

    boolean on(Ability a) { return (enabled & a.bit()) != 0; }
    boolean allowsHeld(Ability a) { return (heldOptions & a.bit()) != 0; }

    boolean usable(Ability a, boolean holding) {
        return on(a) && (a==Ability.TELEPORT || !holding || allowsHeld(a));
    }

    boolean usable(Ability a, EntityPlayer player) {
        // Consult the actual inventory even inside a virtual empty-hand callback.
        return usable(a, player.field_71071_by.func_70448_g()!=null);
    }

    void setHeld(Ability a, boolean allow) {
        if (!a.hasHeldOption() || !permits(a)) return;
        if (allow) heldOptions |= a.bit();
        else heldOptions &= ~a.bit();
        revision++;
    }
    boolean permits(Ability a) {
        return (allowed & a.bit()) != 0 && (a != HOVER || (allowed & FLY.bit()) != 0);
    }
    int get(Value key) { return values[key.ordinal()]; }

    Ability gtTool() {
        long tools = enabled & GT_MASK;
        return tools == 0 ? null : Ability.ALL[Long.numberOfTrailingZeros(tools)];
    }

    Ability toolChoice() {
        Ability active = gtTool();
        if (active != null) return active;
        for (Ability pin : pins) if (pin.isGtTool()) return pin;
        return WRENCH;
    }

    boolean aeEnabled() { return on(STORE) || on(SUPPLY); }

    boolean wantsBinding(boolean shift, boolean ctrl) {
        return aeBindingArmed && aeEnabled() && shift && !ctrl;
    }

    void set(Ability a, boolean value) {
        if (value && permits(a)) {
            enabled = (enabled & ~a.conflicts()) | a.bit();
            if (a == HOVER) enabled |= FLY.bit();
            if ((a.bit() & RIGHT_CLICK) != 0) aeBindingArmed = false;
            if (a.isGtTool()) {
                for (int i=0;i<pins.length;i++) {
                    if (pins[i].isGtTool()) { pins[i]=a; break; }
                }
            }
        } else {
            enabled &= ~a.bit();
            if (a == FLY) enabled &= ~HOVER.bit();
            if (!aeEnabled()) aeBindingArmed = false;
        }
        revision++;
    }

    void set(Value key, int value) {
        if (key == Value.RATE && Arrays.binarySearch(rates, value) < 0) value = 0;
        values[key.ordinal()] = key.clamp(value);
        revision++;
    }

    // Older profiles could pin each tool independently. Keep all unrelated slots in place.
    void restorePins(String[] saved) {
        Ability[] defaults = pins.clone();
        Arrays.fill(pins, null);
        long occupied = 0;
        for (int i=0; i<pins.length; i++) {
            for (Ability ability : Ability.ALL) {
                if (!ability.name().equals(saved[i]) || (occupied & ability.bit()) != 0) continue;
                pins[i] = ability.isGtTool() && gtTool()!=null ? gtTool() : ability;
                occupied |= ability.isGtTool() ? GT_MASK : ability.bit();
                break;
            }
        }
        for (int i=0; i<pins.length; i++) {
            if (pins[i]!=null) continue;
            for (Ability fallback : defaults) {
                if ((occupied & fallback.bit()) != 0) continue;
                pins[i] = fallback;
                occupied |= fallback.isGtTool() ? GT_MASK : fallback.bit();
                break;
            }
        }
    }

    void pin(int slot, Ability ability) {
        if (slot < 0 || slot >= pins.length) return;
        if (ability.isGtTool() && gtTool()!=null) ability=gtTool();
        for (int i = 0; i < pins.length; i++) {
            if (pins[i] == ability || (ability.isGtTool() && pins[i].isGtTool())) {
                pins[i] = pins[slot];
                break;
            }
        }
        pins[slot] = ability;
    }
}
