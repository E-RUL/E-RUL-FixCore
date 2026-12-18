# E-RUL FixCore

E-RUL FixCore 为 **GTNH2.9.2流程毁灭**提供模组兼容修复和中文工作站。游戏版本为 Minecraft 1.7.10，模组 ID 为 `erulfixcore`。

当前核心版本见 [version.txt](version.txt)，各版改动见 [更新记录](CHANGELOG.md)。详细操作见 [综合工作站使用说明](BQ工作台使用说明.md)。

## 工作站

在本地单人世界输入 `/erul` 打开综合工作站，输入 `/erulbq` 直达 Better Questing 任务编辑器。

- **GT 机器配方**支持 NEI 和背包取样，按原料、产物分别筛选，编辑已有配方及新建或删除自定义配方。普通 GT 配方支持不消耗的输入、物品消耗概率，以及物品和流体产出概率。已设置的机器条件显示在 NEI 自定义配方标记旁。
- **工作台合成配方**支持有序及无序合成、矿物词典材料、产物数量、按材料或产物搜索、冲突检查与恢复。保存后可在 NEI 查看，重载后应用到工作台。
- **普通装配线**的加工参数和研究数据一起保存。更新会同步到全能原初装配矩阵，以及巨型装配线和大肥鱼装配中符合各自规则的配方。原初装配矩阵重建 NEI 页面时保留已有配方的模组来源。
- **奥术注魔**支持编辑中心物品、外围材料、源质、风险、研究和产物。适配的 GTNL 工业注魔设备可使用已保存的配方。
- **BQ 任务工作台**支持编辑任务文字、奖励、完成条件和前置关系，也可使用原生章节网格。提交编辑沿用 Better Questing 的服务端权限。

保存后可在 NEI 查看配方预览。在单人世界执行 `/erulapplyrecipes` 将改动应用到机器，或在下次进入世界时加载。

如需将生物实验室和 GTNL 大型生物实验室的配方产出统一设为 100%，在实例的 `config/` 下创建 `erul-biolab-guaranteed-outputs.flag`，再进入单人世界。该选项保留输入、产量、耗时和已有配方覆盖。

## 安装

退出游戏后，把 `E-RUL-FixCore-<版本>-B.jar` 放入流程毁灭实例的 `mods/`。更新时先把旧核心 jar 移到 `mods/` 外，再放入新版。每个实例只保留一个活动的 FixCore jar。

也可用 [安装脚本](tools/install.ps1)。运行时显式传入 `-Instance`，避免落到旧实例的默认路径。脚本从本仓库的 `dist/` 取 jar 并移除实例中的旧核心 jar，使用前请先备份旧 jar。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\install.ps1 -Instance "C:\GTNH\GTNH-2.9.2-B"
```

## 离线构建

准备 Python 3、JDK 21 或更新版本、GTNH 2.9.2 实例及启动器的 `libraries/`。将对应版本的 `minecraft-srg.jar` 和 `forge-srg.jar` 放进编译接口目录，再从仓库根目录运行。

```powershell
python tools/build-offline.py --instance "C:\GTNH\GTNH-2.9.2-B" --libraries "C:\GTNH\libraries" --compile-support "C:\GTNH\compile-srg" --compile-mod "C:\GTNH\compile-srg\qz_miner-5.5.1.jar"
```

JDK 未加到 PATH 时，用 `--javac` 指定编译器。jar 和 SHA-256 校验文件默认输出到 `dist/`，可用 `--output` 改路径。SRG 接口和 `--compile-mod` 指定的 Qz Miner 只参与编译。

## 兼容修复

| 模块 | 用途 |
| --- | --- |
| `gtnl-apecore` | 处理 Apeiron 调用旧版 GTNotLeisure 配方概率接口时的类缺失 |
| `gt-tooltip-api` | 为按旧 GT 接口编译的附属提供多方块提示兼容入口 |
| `pump-queue-parallel` | 兼容 GT 太空泵队列写入 Apeiron 的大整数并行参数 |
| `apeiron-infinity-cell` | 恢复 Apeiron 在 AE2 Infinity Cell 上需要的方法入口，修复 NEI 物品筛选时的注入失败 |
| `bq-workbench` | 提供中文任务及机器配方工作站 |
| `tenkei-soft-mixin` | 启动时处理 TenkeiTech 与 Apeiron 的和谐之眼重定向冲突，保留原始 TenkeiTech jar |

启动日志列出各模块的检测结果。`ACTIVE` 表示模块适用，`SKIP` 表示跳过，`MANUAL` 表示需要应用对应的环境补丁。

### 环境补丁

部分修复在 FML 加载模组之前生效，或需要定点修改第三方 jar。使用适用版本的整合包所附脚本，在游戏关闭后应用。

- 历史环境脚本 [apply-env-patches.ps1](tools/apply-env-patches.ps1) 处理 log4j 和 MessTech 元数据，内置路径对应旧版工作区。
- [GTNR 与 CutCorners 兼容补丁](tools/patch-gtnr-dup.ps1) 用于相关 B 实例的重复 Mixin 注入点。
- 历史 [TenkeiTech 配置补丁](tools/patch-mixin-soft.ps1) 与 [AE2 定点补丁](tools/patch-tenkei-ae2.ps1) 对应不同的 Apeiron 注入冲突。AE2 定点补丁用类文件 SHA-256 核对目标版本。

环境补丁的回滚使用对应脚本保存的原件或版本备份。单独更新核心 jar 只会更新 jar 内的修复。

## 源码结构

- [src/main/java](src/main/java) 包含工作站、兼容模块和 Mixin 实现。
- [src/main/resources](src/main/resources) 包含 Mixin 配置、模组元数据及清单。
- [patches](patches) 包含环境补丁素材，[tools](tools) 包含离线构建、安装、环境补丁及验证工具。
- [version.txt](version.txt) 是构建版本来源。兼容模块集中注册在 [FixRegistry.java](src/main/java/com/erul/fixcore/FixRegistry.java)。

此仓库提供 FixCore 源码、文档与工具。整合包分发和世界任务数据由对应实例或整合包维护。

## 许可

E-RUL 有权授权的原创代码采用 [PolyForm Noncommercial 1.0.0](LICENSE)。适用范围及第三方内容见 [NOTICE.md](NOTICE.md)。
