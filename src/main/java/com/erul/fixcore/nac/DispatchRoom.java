package com.erul.fixcore.nac;

import com.gtnewhorizon.structurelib.alignment.enumerable.ExtendedFacing;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import gregtech.api.casing.Casings;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofBlock;

/** Depth from the front, then rows from the top. Spaces leave NAC and its hatches untouched. */
final class DispatchRoom {
    private static final Casings FRAME=Casings.NanochipReinforcementCasing,
        GLASS=Casings.NanochipComplexGlass, MESH=Casings.NanochipMeshInterfaceCasing,
        TRIM=Casings.NanochipFirewallProjectionCasing;
    // Each row describes the centre and right half, mirrored about the aisle.
    // Y = 6 to -1, Z = 0 to 9. The holes in the floor reserve every NAC hatch.
    private static final String[][] ROOM={
        bay("        ","FFFFF   ","GGGGF   ","GGGGF   ","GGGGF   ","GGGGF   ","~GGGF   ","    MM  "),
        bay("FFFFFF  ","    FFF ","    GGF ","    GGF ","    GGF ","    GGF ","    MFF ","MMM MMMM"),
        bay("  GGFFGF","      FF","      GG","       G","       G","       G","  FF   F","MMM MMMM"),
        bay("  GGFFGF","       F","       G","       G","       G","       G","       F","MMM MMMM"),
        bay("  FFFFFF","      FF","       F","       F","       F","       F","       F","MMM MMMM"),
        bay("GGGGFFGF","       F","   FF  G","   FF  G","   FF  G","   FF  G","   FF  F","MMM MMMM"),
        bay("GGGGFFGF","      FF","   FF GG","   FF  G","   FF  G","   FF  G","   FF  F","    MM  "),
        bay("FFFFF F ","    FFF ","     GF ","     GF ","     GF ","     GF ","     FF ","MMMMMM  "),
        bay("GGGGFF  ","    FF  ","    FF  ","    FF  ","    FF  ","    FF  ","    FF  ","MMMMM   "),
        bay("FFFFF   ","FFFFF   ","FFFFF   ","FFFFF   ","FFFFF   ","FFFFF   ","FFFFF   ","MMM M   ")
    };

    private static String[] bay(String... rows) {
        for(int i=0;i<rows.length;i++)
            rows[i]=new StringBuilder(rows[i].substring(1)).reverse().append(rows[i]).toString();
        return rows;
    }
    private static final String[][] V2={
        {"FFFFFFF","FGGGGGF","FGGGGGF","FGG~GGF","       "},
        {"F     F","G     G","G     G","F     F"," TMMMT "},
        {"F     F","G     G","G     G","F     F"," MMMMM "},
        {"F     F","F     F","F     F","F     F"," MMTMM "},
        {"F     F","G     G","G     G","F     F"," MMMMM "},
        {"F     F","G     G","G     G","F     F"," TMMMT "},
        {"FFFFFFF","FGGGGGF","FGGGGGF","FFFFFFF","       "}
    };
    private static final IStructureDefinition<DispatchTile> DEFINITION=IStructureDefinition.<DispatchTile>builder()
        .addShape("room",ROOM)
        .addElement('F',ofBlock(FRAME.getBlock(),FRAME.getBlockMeta()))
        .addElement('G',ofBlock(GLASS.getBlock(),GLASS.getBlockMeta()))
        .addElement('M',ofBlock(MESH.getBlock(),MESH.getBlockMeta())).build();

    private static Casings material(char c) {
        switch(c) {
            case 'F': return FRAME;
            case 'G': return GLASS;
            case 'T': return TRIM;
            case 'M': return MESH;
            default: return null;
        }
    }

    static String validate(DispatchTile tile, ForgeDirection front, int previous) {
        String issue=check(tile,front,ROOM,false,false);
        if(issue==null) { tile.acceptRoom(); return null; }
        if(previous==2 && check(tile,front,V2,false,false)==null) return null;
        if(previous==1 && check(tile,front,V2,true,false)==null) return null;
        return issue;
    }

    // Preflight the whole footprint before allowing even creative construction.
    static String check(DispatchTile tile,ForgeDirection front,String[][] shape,boolean legacy,boolean building) {
        World w=tile.func_145831_w();
        int half=shape[0][0].length()/2, bottom=shape[0].length-1;
        for(int d=0;d<shape.length;d++) for(int r=bottom;r>=(legacy?bottom:0);r--) for(int i=-half;i<=half;i++) {
            Casings c=material(shape[d][r].charAt(i+half));
            if(c==null) continue;
            if(legacy) c=i==0 || d==3 ? MESH : GLASS;
            int x=tile.field_145851_c-d*front.offsetX-i*front.offsetZ;
            int y=tile.field_145848_d+bottom-1-r;
            int z=tile.field_145849_e-d*front.offsetZ+i*front.offsetX;
            if(!w.func_72899_e(x,y,z)) return "等待控制室区块加载";
            if(w.func_147439_a(x,y,z)==c.getBlock() && w.func_72805_g(x,y,z)==c.getBlockMeta()) continue;
            if(building && w.func_147437_c(x,y,z)) continue;
            String part=c==MESH?"网格接口机械方块":c==GLASS?"复合体玻璃":"强化机械方块";
            return "("+x+", "+y+", "+z+") 需要"+part;
        }
        return null;
    }

    interface Position { void visit(int x,int y,int z); }
    static void forEachCasing(int version,ForgeDirection front,int x,int y,int z,Position out) {
        String[][] shape=version==3?ROOM:V2;
        int half=shape[0][0].length()/2,bottom=shape[0].length-1;
        for(int d=0;d<shape.length;d++) for(int r=bottom;r>=(version==1?bottom:0);r--)
            for(int i=-half;i<=half;i++) if(material(shape[d][r].charAt(i+half))!=null)
                out.visit(x-d*front.offsetX-i*front.offsetZ,y+bottom-1-r,z-d*front.offsetZ+i*front.offsetX);
    }

    static String[] description() {
        return new String[]{"控制室 15 × 10 × 8（不含 NAC 本体）",
            "纳米芯片强化机械方块 × 282", "纳米芯片复合体玻璃 × 131", "纳米芯片网格接口机械方块 × 102",
            "分配器位置   NAC 正面前 2 格、下 3 格", "分配器下方   ME 样板总成（流体型）",
            "兼容 GT、TT、GTNL、GTNR"};
    }

    static void preview(DispatchTile tile,ItemStack stack,World world,int x,int y,int z) {
        DEFINITION.buildOrHints(tile,stack,"room",world,ExtendedFacing.of(ForgeDirection.SOUTH),x,y,z,7,6,0,false);
    }

    static int build(DispatchTile tile,ItemStack trigger,boolean hints,int budget,ISurvivalBuildEnvironment env) {
        ForgeDirection front=tile.locate();
        if(front==null || (!hints && check(tile,front,ROOM,false,true)!=null)) return 0;
        World w=tile.func_145831_w();
        ExtendedFacing facing=ExtendedFacing.of(front);
        int x=tile.field_145851_c,y=tile.field_145848_d,z=tile.field_145849_e;
        if(env!=null) return DEFINITION.survivalBuild(tile,trigger,"room",w,facing,x,y,z,7,6,0,budget,env,false);
        DEFINITION.buildOrHints(tile,trigger,"room",w,facing,x,y,z,7,6,0,hints);
        return 0;
    }
}
