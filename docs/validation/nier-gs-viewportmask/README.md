# 《尼尔 机械纪元》开场场景缺失：几何阶段 ViewportMask 诊断整管线拒绝（修前 / 修后）

## 环境
- 设备：小米 17 Pro Max（2509FPN0BC），Android 17，Adreno 840，2608×1200
- 包：官方 0.7.4（org.s2arm.android）/ fork CI 调试包（org.s2arm.android.w2，本修复）
- 游戏：NieR:Automata The End of YoRHa Edition `0100B8E016F76000` v1.0.3

## 现象（修前，官方 0.7.4）
开场太空场景只有星点、彗星和 HUD；海面、机库、电梯井等环境与飞行器全部不画。

## 日志（修前）
```
12-10 02:05:42.071  22835 22973 I S2Arm   : [s2a] direct compile rejected (TRANSLATION_DIAGNOSTIC): Attribute offset 0x3A0 (ViewportMask) is not supported by the host for stage Geometry. (stage gs)
12-10 02:05:42.056  22835 22973 I S2Arm   : nvk shader: 程序累计：出包预编（库已打开）命中 1601 / 没有 370 / 坏 187 / 不可用 5（删 64 位能力声明 0）、离线库 0、跨局缓存 0、现场编 349、失败 370
12-10 02:05:42.071  22835 22973 I S2Arm   : nvk shader: texture_pool_compile_reject reason=TRANSLATION_DIAGNOSTIC count=371
```
370 条失败的管线全部是同一条诊断；被拒管线的绘制整笔跳过，场景因此大面积缺失。

## 根因
1. 该游戏大量几何着色器写 NVN 属性 `a[0x3A0]`（ViewportMask）。
2. 设备侧 profile `caps.supportsViewportMask=false`（`DirectProfileCompose.cs` 固定 false；Adreno 无对应扩展），翻译器 `compat/tree/.../Instructions/AttributeMap.cs` 读回 0、丢掉写入，并输出上面那条诊断。
3. `DirectGpuAccessor.Log()` 的「单视口无害诊断」白名单只覆盖 ViewportIndex（顶点/曲面阶段）与 a[0x5C]，ViewportMask@Geometry 进了 `Diagnostics`，`DirectShaderCompiler` 见非空 `Diagnostics` 即抛 `TRANSLATION_DIAGNOSTIC`，整条管线被拒。

## 修复
`DirectGpuAccessor.Log()` 增加一条精确匹配：几何阶段写 a[0x3A0] 视口掩码的白名单，计 `ViewportMaskDropped` 并记一条查询。

依据：
- 直连回放只建 1 个视口（`backend_vulkan.c` viewportCount = 1）；单视口下掩码只用于选视口，落在唯一视口上等价于不写。
- Ryujinx 在无视图口数组扩展的宿主（AMD / Intel）上走同一处理：翻译器读回 0、丢掉写入。
- 同函数已有先例：ViewportIndex（顶点/曲面）与 a[0x5C]，注释分别记录 12-02、12-06 两次整屏黑事故。

## 修后
```
12-10 02:34:05.802  7119 7448 I S2Arm   : nvk shader: 程序累计：出包预编（库已打开）命中 781 / 没有 178 / 坏 50 / 不可用 0 … 现场编 319、失败 0
[grep] direct compile rejected → 0 行
```
- 开场海面、机库战斗、电梯井三个场景正常上屏（截图见 screenshots/）。
- 同局帧率（目标 30，场景相关）：16.8–27.7 fps；`logcat -b crash` 无记录。

## 复现步骤
1. 装官方 0.7.4，导入该游戏，进入开场 → 观察只有星点/HUD，logcat 见 370 条 `ViewportMask … stage Geometry` 拒绝。
2. 装本修复构建（fork CI `.w2`），同一存档/同一场景 → 场景正常，拒绝 0 条。

## 已知遗留
- 修后仍有少量模型表面闪烁（正常贴图 ↔ 黑影），另行排查，属另一类现象，与本白名单无直接对应证据。
- 单视口语义下，若游戏用掩码=0 做剔除，会变为"多画"而不是"少画"；本次 3 个场景未观察到该差异。
