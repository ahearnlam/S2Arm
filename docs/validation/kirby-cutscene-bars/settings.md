# 抓帧配方（fork 调试包 .w2）

1. 起局前清残留并开触发：
   ```
   adb shell setprop debug.s2a.nvk_capture_frame 0
   adb shell setprop debug.s2a.nvk_capture_count 0
   adb shell setprop debug.s2a.nvk_capture_trigger 1
   ```
2. 进游戏、到带黑条的过场，在会话缓存目录放触发文件（内容可换抓法）：
   ```
   adb shell "run-as org.s2arm.android.w2 sh -c 'cd files/user/0/saves/01004D300C5AE000/ryujinx-android/direct-cache/nvn-vk && echo log=4000 count=1 max=0 fs=0 > cap-trigger'"
   ```
   - `log=N`：每帧头 N 笔逐笔打到 logcat（`nvk draw: 第 <笔> 笔：…目标 #<序号> <宽>x<高> … 视口 …`）。
   - `trace=1`：整帧通道/逐笔记到 `rec_in_<帧>.tsv`（同一目录）。
3. 拉 trace：
   ```
   adb exec-out run-as org.s2arm.android.w2 cat files/user/0/saves/01004D300C5AE000/ryujinx-android/direct-cache/nvn-vk/rec_in_<帧>.tsv
   ```

本材料里：`rec_in_4261.tsv` 是 trace；`draw-excerpt.txt` 是第 8011 帧 log 的目标统计与界面遍样例。