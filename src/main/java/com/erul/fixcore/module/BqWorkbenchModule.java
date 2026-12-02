package com.erul.fixcore.module;
import com.erul.fixcore.FixKind;
import com.erul.fixcore.FixModule;
import com.erul.fixcore.Probe;
public final class BqWorkbenchModule implements FixModule {
 public String id(){return "bq-workbench";}
 public String title(){return "E-RUL 综合工作站";}
 public FixKind kind(){return FixKind.JAR;}
 public String[] branches(){return new String[]{"B"};}
 public String[] requiredMods(){return new String[]{"betterquesting"};}
 public boolean applicable(){return Probe.modLoaded("betterquesting");}
 public String note(){return "客户端命令 /erul；BQ 任务工作台与单人 GT 机器配方编辑；/erulbq 直接打开任务";}
}
