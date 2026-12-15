# 切帧来源采样分析

用法：

```powershell
pwsh -File tools\analyze-switch-correlation.ps1 -Log 'D:\Minecraft\.minecraft\versions\26.3-A FarLands\logs\latest.log'
```

输出：

1. 每个 epoch 的切帧前后积压：`before / after / added / kept / dropped`；
2. 逐 tick 入队增量（按 epoch 汇总，取最大值与总和）；
3. 采样到的入队来源（栈帧）Top-N；
4. 判定：`after >> kept` 且来源集中在追踪更新 → 重入队；来源集中在旧积压 → 集中发送。

脚本只读日志，不修改任何文件。
