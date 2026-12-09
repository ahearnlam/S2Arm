# 王国之泪（0100F2C0115B6000 / 1.4.3）Android 宽画布：界面层仍按 1600×896 排版的验证材料

对应 issue：https://github.com/jhaizhou-ops/S2Arm/issues/2889

> 说明：以下全部测试均在本人的 fork 调试构建上进行（基于 0.7.3 `59753d38d`），只开启 `debug.s2a.*` 实验属性、通过宿主侧钩子模拟 PR #2878 的“构建器层宽画布”效果；**不代表任何发布版行为**。游戏文件来自 `K:\S2Arm Library\Android\0100F2C0115B6000`（官方 App 导出的同一份 pkg/product）。

## 1. 环境

- 设备：Xiaomi 17 Pro Max，2608×1200（19.5:9），Android 17，Adreno 840
- App：`org.s2arm.android.w2`（fork 调试构建，versionName 0.1.0-dev，可调试）
- 游戏：TotK `0100F2C0115B6000`，main 构建号 `277178b7dba1b6d4`
- 实验属性（全部经 `adb shell setprop debug.s2a.*`，进程启动时读取）：
  `wideq16=1`（SetWidth/SetSize2D 的 1920→2346）、`wq_crop=1`、`wq_vp=1`、`wq_sc=1`、`wq_copy=1`、`wq_vidskip=1`、`wq_vidbox=1`、`widen=1`（包内能力清单开）

## 2. 复现步骤

1. 安装上述 fork 调试构建（与 `fix/p5r-widen-test` 分支同源）；
2. `adb shell setprop` 打开第 1 节属性；
3. 启动 App → 进入王国之泪 → 进到局内（有 HUD 的画面）；
4. 观察右侧锚定元件（小地图、时钟、能力图标）位置。

## 3. 观察结果（基线）

- 世界层：交换链被放大到 2346×1080，present 全屏 2608×1200（日志 01）。
- 界面层：按 1600×896 画布在左上 1:1 排版；右侧锚定元件停在约 **68% 屏宽**（截图为手机整屏 ×0.9 缩放，换算回画布为 ~1600/2346）。
- 苹果端同款有第三层宽屏（`graphics/widen/tables/verified.tsv` 的 `totk143 apple` 行），界面保持原尺寸；安卓端没有对应实现。

## 4. 实验矩阵（全部为宿主侧属性实验）

| # | 方案（属性） | 作用范围 | 结果 |
|---|---|---|---|
| A | `wq_ui=1` | 精确 1600×896 视口、目标为窗口（≥2340）时铺满 2346×1080 | 命中 8 次，**画面不变** |
| B | `wq_ui2=1` | 所有画到窗口的视口横向 ×2346/1920（1600→1955） | **HUD 位置正确**，但整屏疯狂闪烁、错乱 |
| C | `wq_ui3=1` | 1600 宽视口按画布铺满（1600→2346 ×1.466、896→1080） | 不闪，**位置错**（拉伸过头） |
| D1 | `wq_uwmin=1 wq_uwmax=1919` | 视口：所有非 1920 的窗口视口横向 ×k | 位置错 + 闪 |
| D2 | `wq_swmin=1 wq_swmax=1919` | 剪裁：所有非 1920 的窗口剪裁横向 ×k | **位置正确**，右下小地图局部闪 |
| D2b | `wq_swmin=64 wq_swmax=1919` | 剪裁：≥64 宽 | 位置正确，闪烁范围更大 |
| D4 | uw/sw 均为 64..1919 | 视口+剪裁 | 位置正确，**闪烁最严重** |
| D5 | `wq_swmin=swmax=400` | 只 400 宽剪裁 | 位置错 + 闪 |
| D6 | `wq_swmin=swmax=1600` | 只 1600 宽剪裁 | 位置错 + 闪 |
| D7 | `wq_swmin=400 wq_swmax=1600` | 400..1600 剪裁 | 位置错，小地图消失 |
| D8 | `wq_uwmin=uwmax=1600` + `wq_swmin=swmax=1600` | 只 1600 视口+剪裁、横向 ×1.2219（=B 对 1600 通道的比例） | 位置错 + 闪 |
| U | `wq_uib=1` | 界面贴图 1600×896 改建为 2346×1080（SetWidth/SetHeight/SetSize2D） | **启动即崩溃**（游戏内部描述符仍 1600×896） |
| P | `poke0..5` | 运行时改 10 个 `f32 1600.0` + rodata 分辨率表 0x2d51360 的 1600→2346 | 写入成功（mprotect 可写），**界面视口仍 1600×896** |

结论：宿主侧“能移动 HUD”的组合都会破坏时序通道导致闪烁；单尺寸又移不动；改贴图实体因描述符不一致而崩溃；常量不是画布来源。

## 5. 技术定位（设备上 `main.patched.bin` 反汇编）

- 界面贴图（1600×896）创建序列：`main+0x1c33c4 .. 0x1c33f0`
  - 宽：`ldrh w1,[x20,#0x40]` → 调用 `main+0x1c33d8` 处的 SetWidth 桩（返回地址 0x1c33dc）
  - 高：`ldrh w1,[x20,#0x42]` → 调用 `main+0x1c33f0` 处的 SetHeight 桩（返回地址 0x1c33f4）
  - 描述符字段：u16 宽 @ `+0x40`、u16 高 @ `+0x42`、u16 @ `+0x44`、u16 @ `+0x46`、u8 @ `+0x48/+0x49`、u16 @ `+0x4a`、u8 @ `+0x60..+0x63`
- 视口 1600×896 设定点：返回地址 `main+0x1c37e0`
- 窗口纹理创建：`main+0x1047788 / 0x1047880`，调用链 `main+0xd7e504 … 0x10b4ed0`
- 纹理创建的上层调用链（W=1600）：`main+0x93f8c → 0xfdcc8 → 0xf318c → 0xf0258 → 0x682d3c → 0x67e4c8 → 0x98544 → 0x973ec → 0x6ecbd0 → 0x3e5e90`
- 静态扫描（原始 NSO 与设备 patched 模块均做了）：
  - 无 `MOVZ #1600`；`MOVZ #896` 仅 2 处，均为 malloc 大小（0x380 字节），非屏高
  - rodata `0x2d51360 = {1600,900},{1920,1080}`（分辨率表样式）；`f32 1600.0` 9 处、`f32 896.0` 12 处，相互不相邻
  - 1600×896 = 4×4 个 400×224 小格（1600=400<<2、896=224<<2），推测界面渲染器按块组织画布

## 6. 已排除

1. 宿主侧视口/剪裁放大（单尺寸/多尺寸）。
2. 只放大界面贴图实体（崩溃）。
3. 10 个 `f32 1600.0` 常量 + rodata 分辨率表项（ poke 成功但无效果）。
4. 包索引里没有 resolution/render 类配置文件（`index.tsv` 检索为空）。

## 7. 仍未知 / 建议

- 1600×896 的写入源头（描述符由谁、在何时填充）尚未定位；它是运行时计算/拷贝，不在上述常量中。
- 若维护方计划安卓第三层宽屏：可复用 `graphics/widen` 的界面层识别与改写核心，但需补安卓 NVN/Vulkan 直连的胶水与核心构建；当前安卓 `.so` 内不含“宽屏核心”字符串。
- 若走第二层宽屏点：TotK 目前只有苹果端第三层的验证记录（`verified.tsv` 行），仓库中 TotK 相机点标注“开场不执行”、未启用；需要扫描器产出候选并做闭环验证。

## 8. 材料清单

- `logs/01-baseline-set2d-fullscreen.log`：基线（满屏、界面不跟随）。
- `logs/02-modeB-all-window-viewports.log`：方案 B（位置对、闪烁）。
- `logs/03-modeD2-scissor-only.log`：方案 D2（位置对、小地图闪）。
- `logs/04-callsite-chains.log`：`dims` + 视口调用链（第 5 节证据来源）。
- `logs/05-poke-constants.log`：poke 实验。
- `excerpts/key-lines.md`：关键日志摘录。
- `screenshots/d2-hud-at-right-edge.png`：D2 时 HUD 位置（小地图贴右缘）；`screenshots/menu-state-400only.png`：另一姿态对比。
- `analysis/nsodec.js`：NSO（LZ4 分段）解包；`analysis/scan1.js`、`analysis/absref.js`、`analysis/xref.js`：常量/指令扫描；`analysis/dis_totk.py`：基于 capstone 的 ARM64 反汇编窗口器（`python dis_totk.py <偏移> [前] [后]`）。
- `settings.md`：各实验的完整属性命令；`pokes.txt`：poke 列表。

## 9. 免责声明

以上实验会改变调试包行为，仅用于定位问题；正式包不包含这些属性逻辑。HUD 位置读数来自 2608×1200 屏幕截图（图片为 0.9 缩放），换算到 2346 宽画布约为 1600/2346 ≈ 68%。