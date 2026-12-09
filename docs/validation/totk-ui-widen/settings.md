# 实验属性与命令

所有属性在游戏进程启动时读取（`:game` 进程），改动后需完全退出游戏再进一次。

## 基线（满屏，界面不跟随）

```bash
for p in debug.s2a.debug_env debug.s2a.wideq16 debug.s2a.wq_crop debug.s2a.wq_copy \
         debug.s2a.wq_vp debug.s2a.wq_sc debug.s2a.wq_vidskip debug.s2a.wq_vidbox \
         debug.s2a.widen; do adb shell setprop $p 1; done
# A/B/C/D 全部关闭
adb shell setprop debug.s2a.wq_ui 0
adb shell setprop debug.s2a.wq_ui2 0
adb shell setprop debug.s2a.wq_ui3 0
adb shell setprop debug.s2a.wq_uwmin '""'
adb shell setprop debug.s2a.wq_uwmax '""'
adb shell setprop debug.s2a.wq_swmin '""'
adb shell setprop debug.s2a.wq_swmax '""'
adb shell setprop debug.s2a.wq_pg '""'
adb shell setprop debug.s2a.wq_uib 0
```

## 方案 A（1600×896 精确、画到窗口时铺满）

```bash
adb shell setprop debug.s2a.wq_ui 1     # 其余关闭
```

## 方案 B（所有窗口视口横向 ×2346/1920）

```bash
adb shell setprop debug.s2a.wq_ui2 1    # 其余关闭
```

## 方案 C（1600 宽视口按画布铺满）

```bash
adb shell setprop debug.s2a.wq_ui3 1    # 其余关闭
```

## 方案 D（按视口/剪裁宽度区间或程序号，横向 ×k）

```bash
# D1 视口 1..1919
adb shell setprop debug.s2a.wq_uwmin 1
adb shell setprop debug.s2a.wq_uwmax 1919
# D2 剪裁 1..1919
adb shell setprop debug.s2a.wq_swmin 1
adb shell setprop debug.s2a.wq_swmax 1919
# D2b 剪裁 >=64
adb shell setprop debug.s2a.wq_swmin 64
adb shell setprop debug.s2a.wq_swmax 1919
# D4 视口+剪裁 64..1919（两者都设）
# D5 只 400 宽剪裁；D6 只 1600；D7 400..1600
# D8 视口与剪裁都只 1600
adb shell setprop debug.s2a.wq_uwmin 1600
adb shell setprop debug.s2a.wq_uwmax 1600
adb shell setprop debug.s2a.wq_swmin 1600
adb shell setprop debug.s2a.wq_swmax 1600
# 程序号限定（最后绑定的程序序号，十进制）
adb shell setprop debug.s2a.wq_pg <serial>
```

## 方案 U（界面贴图 1600×896 → 2346×1080）

```bash
adb shell setprop debug.s2a.wq_uib 1    # 启动即崩溃，实验后必须清回 0
```

## poke（按主程序偏移写 u32/f32）

```bash
# 格式 "0xOFFSET=0xHEX" 或 "0xOFFSET=f32:VALUE"，逗号分隔，可分散到 poke0..poke15
adb shell setprop debug.s2a.poke0 "0x3359364=f32:2346,0x335afb4=f32:2346"
...
adb shell setprop debug.s2a.poke5 "0x2d51360=0x92A"
```

## 探针

```bash
adb shell setprop debug.s2a.wq_log 1    # 视口/剪裁/画笔/调用链日志
adb shell setprop debug.s2a.dims 1      # 贴图/窗口尺寸设定点（1600/896 与 1920×1080 免配额）
```

> 探针会读客体栈/内存，调试包里已改为 `/proc/self/mem` 安全读（v9 起）。早期 v7 因直接读未映射栈导致启动闪退，已修复。