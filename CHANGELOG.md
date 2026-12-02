# 更新记录

## 2.9.5 — 2026-12-02

- 普通装配线入口可通过「全能原初装配矩阵」「巨型装配线」和「大肥鱼装配」搜索。加工和研究数据仍由「一起保存」提交。
- 重启后将符合各自转换规则的覆盖和自定义配方同步到 TST 巨型装配线及 123Technology 大肥鱼装配的加工池和 NEI。原初装配矩阵重建页面时保留已有配方来源。
- 新增 `tools/build-offline.py`，使用本地 GTNH 2.9.2 依赖与 Minecraft、Forge SRG 接口构建 A、B 分支，并输出 SHA-256。
- GTNH 2.9.2-B 隔离回归覆盖重启读取、原生研究、两套无数据棒配方池查找、矩阵来源和退出恢复。完整多方块出货待实机复测。

## 2.9.4 — 2026-12-02

- 物品设置可将输入标记为不消耗。普通 GT 配方可单独设置物品消耗和产出概率，支持百分数小数点后两位。
- 机器配方页的「冲突检查」查找当前配方池中会接受同一组供料的配方，并纳入待生效的覆盖、自定义配方和当前草稿。

## 2.9.3 — 2026-12-01

- 装配线已有配方和自定义配方使用同一份加工与研究草稿。两部分校验通过后一起保存及生效。
- 支持 GT 扫描仪和 TecTech 研究站。配方产物、原生研究逻辑和 NEI 研究页同步更新。

## 2.9.2 — 2026-12-01

- GT 配方编辑器分别按原料和产物筛选，支持物品、流体名称及注册名。
- 可修改已有普通装配线配方。普通装配线与全能原初装配矩阵共用一个编辑入口，保存后更新实际配方池、数据棒查找和两边的 NEI 展示。

## 2.9.1 — 2026-12-01

- GT 配方编辑器接入 NEI 的物品搜索、物品栏和收藏夹，可从 NEI 或背包取样填写物品与流体槽。
- 支持新建、编辑、删除自定义普通机器配方，重启并进入单人世界后应用。已有配方覆盖文件可继续读取。

## 2.9.0 — 2026-12-01

- 为 AE2 Infinity Cell 1.0.7 恢复 Apeiron 需要的继承方法入口，修复 GTNH 2.9.2-B 上导致 NEI 物品筛选中断的 Mixin 注入失败。
- B 版新增 `/erul` 综合工作站，内含 BQ 任务和 GT 配方入口。`/erulbq` 可直达 BQ。
- 单人世界可编辑常规 GT 配方的物品和流体输入、产出、耗时和 EU/t。按实例保存，重启后应用或恢复。

## 2.8.1 — 2026-11-21

- BQ 文本框支持多行回车和长按退格或删除，调整多行光标宽度。

## 2.8.0

- BQ 物品选择统一接入 NEI 搜索。增加「选择图标」入口，支持普通物品条件与可选物品条件双向转换。

## 2.7.0–2.7.2

- BQ 工作台增加章节分类、原生网格、新建章节、拖动和前置连线。修复物品选择器的 Search 输入。
- 明确保存过的任务名称和简介优先于旧译文。

## 2.6.0–2.6.1

- B 版新增中文 BQ 任务工作台。支持编辑任务基本信息、条件、奖励和前置关系。
- 改进文本输入与译文切换，支持按 BQ 编码 ID 搜索和复制。

## 2.5.0 — 2026-11-20

- 修复 GT 太空泵队列与 Apeiron 大整数并行参数的同步类型冲突。

## 2.4.0 — 2026-11-12

### Added (B branch)

- `tenkei-ae2-redirect` (ENV): Fix the ME crafting controller server-tick crash caused by the equal-priority TenkeiTech/Apeiron redirect collision in `CraftingCPUCluster.executeCrafting`.
- Crash evidence: `TenkeiTech.CraftingCPUClusterMixin.tenkeitech$pushPatternBatch` has an explicit `require=1`, so the existing `defaultRequire=0` patch cannot soften this injector. Apeiron owns the same `ICraftingMedium.pushPattern` invocation at priority 1000. The rejected Tenkei redirect then fails its explicit 0/1 check, preventing `CraftingCPUCluster` transformation. NeoEcoAE's `CraftingGridCache.onUpdateTick` hook only triggers loading of that class; it is not the faulty injector.
- Fix: ASM-patch only that redirect's `require` from 1 to 0. Apeiron remains the single owner of the conflicted call site; the affected Tenkei super-crafting batch redirect is skipped, while the separate output-scaling redirect and other mixins remain present. This intentionally does not remove NeoEcoAE or Apeiron.
- `tools/patch-tenkei-ae2.ps1` validates the source class hash, preserves the existing `.orig-backup` and a separate pre-patch rollback copy, patches one class entry, and verifies the output hash. Package installer applies the same payload.
- Offline verification: real Mixin transformer comparison reproduced the original `InjectionError (0/1)` and transformed the patched target successfully (`apeironCalls=1`, `tenkeiPushCalls=0`, `tenkeiScaleCalls=1`). This is a single-target transformation test, not a full game test.
- Version 2.3.0 → 2.4.0.

## 2.3.0 — 2026-11-11

### Added module (B branch)

- `tenkei-soft-mixin` (ENV): TenkeiTech × Apeiron `@Redirect` collision at `MTEEyeOfHarmony.processRecipe`.
  Both redirect `MTEHatchInputBus -> ItemStack[]` at priority 1000; Mixin skips TenkeiTech, but its `defaultRequire: 1` made the skip critical and took down tectech and dependents.
  `tools/patch-mixin-soft.ps1` changes `mixins.tenkeitech.json` `defaultRequire` to 0. The skipped redirect was already not running, so this EOH fix does not change runtime behavior; the other four handlers in that mixin continue to work.

### Engineering

- `tools/patch-mixin-soft.ps1` generalized with `-JarPattern`, `-ConfigName`, and `-Id`.
- `verify.ps1` checks B-branch environment fixes.
- Version 2.2.0 → 2.3.0.

## 2.2.0 — 2026-11-11

- One source tree builds A/B jars. `FixModule.branches()` determines module membership; the install script rejects stale branch jars.
- `gtnr-dup-mixin` is B-only.

## 2.1.0 — 2026-11-11

- Added B-only `gtnr-dup-mixin`: GT-Never-Reset duplicate constant mixins yield to CutCorners, as explicitly decided by the user.
- Added stub sources/classes and idempotent patch script with `.orig-backup` and SHA state.

## 2.0.0 — 2026-11-11

- Unified the prior fissioncompat jar, MessTech metadata fix, and log4j ThrowableProxy fix into one versioned project.
- Added `gtnl-apecore` and `gt-tooltip-api` JAR fixes, the `FixModule` registry, and offline A/B build/install tools.
