# 安卓直连路径没有接宽屏第三层（显卡侧放宽）：强制开门后仍 16:9 信箱

## 环境

- 设备：小米 17 Pro Max（2509FPN0BC），Android 17，Adreno 840，2608×1200（19.5:9）
- 包：fork CI 调试包 `.w2`（run 48486653544，基线 origin/main `f30725ce`），调试钥重签
- 游戏：Ori and the Will of the Wisps `01008DD013200000` v1.2.1（启动器 0.7.3 出的包，包内 `widen 0`）

## 复现（调试包 + 意图注入环境变量）

```bash
adb shell setprop debug.s2a.debug_env 1
adb shell am force-stop org.s2arm.android.w2
adb shell am start -n org.s2arm.android.w2/org.s2arm.android.MainActivity \
  --es s2arm.title_id 01008DD013200000 \
  --esa s2arm.debug_env "S2A_WIDEN_VERIFIED=1"
```

另跑过 `S2A_NVN_WIDEN_TRACE=1,S2A_WIDEN_DIAG=1` 与 `S2A_DOCKED=1` 两组，结果一致。

## 证据

1. 门确实开了（`logs/gate.txt`）：
   ```
   [s2a] 宽屏：放开（来源：S2A_WIDEN_VERIFIED=1 覆盖），屏幕宽 2346
   [s2a] 宽屏：放开（来源：S2A_WIDEN_VERIFIED=1 覆盖），宽屏改写 1
   ```
2. 上屏路径完全没变（`logs/present.txt`，三组都一样）：
   ```
   nvk present: 第 N 帧已交给呈现：源 #3（格式 0x25，GPU 写过）1920x1080 裁剪 0,0 1280x720 → 屏 2608x1200 的 237,0 2133x1200
   ```
   游戏仍只画 1280×720，按 16:9 居中，左右各 237 px 黑边。
3. 宽屏核心从未被调用：`S2Arm widen core: …` 这一行在四局会话日志里都是 0 条（`logs/widen_core_count.txt`）。
4. 代码定位（`logs/callsites.txt`）：`s2a_widen_init` 只在苹果那几条路径被调用（Metal 直连 `widen_glue.inc`、GL、Metal 上的 Vulkan），`android/` 与 `graphics/nvn/replay/` 下没有任何调用点；安卓也已没有通用模式（`MainActivity.java:1092`）。

## 影响

- 安卓直连下，第三层「显卡侧放宽」对任何游戏都不可达；`graphics/widen/tables/verified.tsv` 目前也只有 apple 行，
  所以没有社区宽屏补丁的安卓包一律 `widen 0`，在 19.5:9 屏上永远 16:9 信箱。
- 第一层（服务层报屏幕宽）已生效（报 2346），但游戏不读它时无用；第二层（游戏内改写点）需要出包时把候选点烙进模块。

## 本款可用的第二层候选（已扫，未重出包）

`graphics/widen/scan/wide_scan.py` 扫本包 exefs：100 个候选（movz 36、movzh 23、aspdiv 21、i2h 17、aspf 2、asp 1）。
按用户要求本轮没有重出包，因此第二层未验证。

## 与已有 issue 的关系

与 #2889 / #2890（王国之泪安卓宽画布）是同一个缺口：安卓直连缺「显卡侧宽画布」。
