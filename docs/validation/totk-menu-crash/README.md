# 王国之泪开菜单 SIGSEGV（#2890）验证材料

对应 issue：https://github.com/jhaizhou-ops/S2Arm/issues/2890

崩溃现场（`org.s2arm.android.w2` fork 调试构建，TotK 1.4.3 `277178b7dba1b6d4`）：
- `SIGSEGV / SEGV_MAPERR`，fault `0xa0`，`x0=0`、`x21=0`，线程 `nx-128`；
- 两次不同装载基址归一化到 **`main+0x1c2f20`**；
- 反汇编该地址：`ldrb w23, [x21, #0xa0]`（x21=0 → 读 0xa0）——函数起点 `main+0x1c2590`（纹理缓存/描述符绑定一族，与界面贴图创建处同一函数）；
- 前一条：`str x21, [x20, #0xc8]`。

## 文件
- `logs/host-crash-stream.log`：崩溃那局从起局到 `:game` 进程消失的连续宿主日志（logpull 套接字流式落盘，结束时正好是进程死亡）。4.79 MB。
- `logs/host-earlier-run.log`：较早一局整局宿主日志（341 KB）。
- `logs/host-second-run.log`：第二局宿主日志（203 KB，含 `nvk present` 与 Size2D 试验读数）。
- `logs/logcat-crash-excerpt.txt`：从 `logcat -b crash` 摘出的两份 tombstone 关键行（完整两次见 issue 正文）。
- `disasm/main-1c2f20.txt`：设备上 `main.patched.bin`（同构建）在 `main+0x1c2f20` 附近的 ARM64 反汇编窗口（含函数起点）。

## 复现
1. 安装 fork 调试构建（`org.s2arm.android.w2`），游戏包来自官方 App 导出的同一份 pkg/product；
2. 进局内（有 HUD 的画面）→ 打开暂停菜单；
3. 数秒内 `:game` SIGSEGV（3/3）。

官方 0.7.4（`org.s2arm.android`）同机同包打开暂停菜单不崩溃 —— 问题只在 fork 构建上。