package com.erul.fixcore.halo;

/** Names are persistent keys. Labels are local to this pack. */
public enum Ability {
    SINGLE("右键单拆", "single_break", "右键只拆一格，副手有方块时原位补放。箱子和机器先打开，潜行右键强制单拆。长按只触发一次。"),
    CHAIN("增强连锁", "chain_mining", "左键挖掘时从近到远搜索，间隔的同类方块也会连锁。最大数量含起点。单拆独立。"),
    SILK("精准采集", "silk_touch", "挖掘时尝试保留方块本身。和时运互斥。"),
    FORTUNE("时运", "对适用的掉落应用时运，开启时关闭精准采集。"),
    FAST("高速挖掘", "额外提高挖速。开启挖掘覆盖时按覆盖速度和等级挖掘。"),
    GUARD("防误挖", "保护点击的方块，同时暂停自动收菜和破坏核心。"),
    TIME("时间加速", "潜行右键施加加速，Ctrl＋潜行右键取消自己的目标。调整参数后重新施加。"),
    FLY("飞行", "flight", "双击跳跃切换飞行。开启悬浮时持续飞行，关闭飞行会同时关闭悬浮。"),
    HOVER("悬浮模式", "levitation", "自动开启飞行，落地和双击跳跃时保持飞行。松开升降键悬停，关闭悬浮后恢复普通飞行。"),
    BRAKE("惯性消除", "inertia_cancel", "飞行时松开方向键立即停止水平移动。"),
    OMNI("全向移动", "允许向任意方向移动时保持疾跑。"),
    SPEED("移动调速", "使用地面移动倍率。1.0 倍为原速。"),
    JUMP("跳跃增幅", "提高普通起跳的高度。"),
    STEP("踏步辅助", "向前移动可直接迈上一格。"),
    SWIM("游泳加速", "提高水中移动速度。"),
    TELEPORT("传送", "瞄准落点，按传送键。仅允许可站立的安全落点。"),
    FIELD("力场", "protection", "免疫常规伤害。"),
    SPACE("宇航防护", "启用 GT 太空防护与星系氧气检查。"),
    HAZMAT("防化", "启用 GT 危害防护。宇航防护独立控制。"),
    AIR("水下呼吸", "在水下保持呼吸。"),
    FIRE("防火", "熄灭身上火焰，免疫火焰伤害。"),
    FALL("防摔", "抵御跌落伤害。"),
    BEE("养蜂防护", "向林业提供完整养蜂防护。"),
    VIS("Vis 减免", "降低施法的 Vis 消耗。"),
    INVENTORY("全息库存", "holo_inventory", "显示准星指向的容器内容。"),
    GOGGLES("神秘视觉", "启用神秘时代的护目镜视野。"),
    NIGHT("夜视", "在黑暗处提供夜视。"),
    WARP("扭曲抑制", "停止新增扭曲事件。"),
    MILK("牛奶注射", "自动清除负面药水效果。"),
    STEALTH("高级隐身", "普通敌对生物无法对你发起攻击。"),
    COLLECT("物品收集", "collect", "将自己挖出的方块掉落收入背包，不自动拾取生物或他人掉落。"),
    STORE("AE 优先存入", "挖掘与自动收菜的产物优先存入绑定的 ME 网络。余量进背包，装不下时留在原地。"),
    HARVEST("全自动收菜", "自动收取成熟作物。开启 AE 优先存入后直接存入 ME，防误挖开启时暂停。"),
    STICKS("支持作物架", "自动收菜时兼容作物架。"),
    SMALL("连锁贫瘠矿", "连锁 GT 矿石时同时搜索范围内的大矿石和小矿石。"),
    BEDROCK("强挖基岩", "对准基岩，按强挖键。防误挖开启时停用。"),
    PROTECT("玩家保护", "protection", "阻止受伤和死亡，维持满生命并清除负面效果。"),
    AOE("伤害覆盖", "覆盖空手和持物近战的基础伤害与攻击范围。1×1 只打当前目标。"),
    HEAD("斩首", "击败特定生物时额外掉落对应头颅。"),
    CAPTURE("生物捕捉", "击败生物时额外掉落对应刷怪蛋。"),
    KILL("强制击杀", "近战直接触发生物死亡。开启伤害覆盖后按所选范围生效。玩家、队友和己方宠物除外。"),
    KNOCKBACK("抗击退", "抵消受击产生的击退。"),
    CIRCUIT("保留编程电路", "NEI 写入样板时保留配方所需的编程电路。"),
    CATALYST("记录催化剂", "为超级样板总成记录零数量催化剂需求。"),
    FLUID("凝聚态替换", "为凝聚态装配调试机写入等量原材料流体。"),
    CUTTER("过滤切割流体", "样板忽略切割流体，机器仍需正常供液。"),
    BUILD("建筑手杖", "builder", "副手放建材。右键建造，潜行右键强制执行。破坏核心无掉落。"),
    SUPPLY("AE 取材", "从已绑定的 ME 网络补充建材，优先消耗背包中的材料。"),
    WRENCH("GT 扳手", "gt_wrench", "按九宫格调整朝向。普通右键和 Shift＋右键分别执行机器对应的扳手操作。"),
    WIRE("剪线钳", "wire_cutter", "按九宫格选择线缆连接面。按住 Shift 可使用目标支持的另一种剪线操作。"),
    SHEARS("剪刀", "对可剪切目标执行剪切。"),
    HOE("锄头", "对适用地面执行耕作。"),
    SCREWDRIVER("螺丝刀", "右键调整机器或覆盖板设置。按住 Shift 可使用目标支持的另一种调整方式。"),
    CROWBAR("撬棍", "Shift＋右键拆下选中面的 GT 覆盖板。"),
    SOLDERING("电烙铁", "右键焊接或切换强红石输出。全息电烙铁自带电量，免焊料。"),
    MINING("挖掘覆盖", "覆盖空手与持物左键，适用全部工具类型。等级不足时停止挖掘。关闭后沿用 CC 设置。");

    static final Ability[] ALL = values();
    static final Ability[] GT_TOOLS = { WRENCH, WIRE, SCREWDRIVER, CROWBAR, SOLDERING };
    static final long GT_MASK = mask(GT_TOOLS);
    static final long RIGHT_CLICK = GT_MASK | mask(SINGLE, BUILD, TIME);
    static final long HELD_OPTIONS = RIGHT_CLICK | mask(CHAIN, SILK, FORTUNE, FAST, GUARD,
        TELEPORT, HARVEST, BEDROCK, SHEARS, HOE);
    public final String label;
    public final String icon;
    public final String detail;

    Ability(String label, String detail) {
        this(label, null, detail);
    }

    Ability(String label, String icon, String detail) {
        this.label = label;
        this.icon = icon;
        this.detail = detail;
    }

    public long bit() {
        return 1L << ordinal();
    }

    boolean isGtTool() { return (bit() & GT_MASK) != 0; }
    boolean hasHeldOption() { return (bit() & HELD_OPTIONS) != 0; }

    public static long mask(Ability... set) {
        long result = 0;
        for (Ability ability : set) result |= ability.bit();
        return result;
    }

    long conflicts() {
        if ((bit() & RIGHT_CLICK) != 0) return RIGHT_CLICK;
        if (this == SILK || this == FORTUNE) return mask(SILK, FORTUNE);
        return 0;
    }
}
