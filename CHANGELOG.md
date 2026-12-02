# Changelog

## 2.9.5 — 2026-12-02

- 普通装配线的配方覆盖与自定义配方同步到巨型装配线和大肥鱼装配的加工池及 NEI 页面。工作站沿用加工与研究一起保存的入口。
- 全能原初装配矩阵重建 NEI 页面时保留已有配方来源。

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

- Give the GT recipe editor a dedicated container screen with native NEI bookmarks, item search and item list. Edit item and fluid slots directly using samples from NEI or the player's inventory.
- Add empty custom machine recipes, edit and delete them, and apply their saved definitions when a local world starts. Preserve existing recipe override files.

## 2.9.0 — 2026-12-01

- Restore the inherited AE2 method entry points expected by Apeiron on AE2 Infinity Cell 1.0.7. This prevents the Mixin failure that stops NEI item filtering in GTNH 2.9.2-B.
- Add the E-RUL workstation on B. Use `/erul` for the BQ and GT menus. The existing `/erulbq` command still opens BQ directly.
- Browse and edit ordinary deterministic GT machine recipes in local single-player. Save item and fluid inputs and outputs, duration, and EU/t per instance. Restart the client to apply or restore recipes.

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
