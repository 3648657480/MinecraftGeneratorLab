# Terrain v2 — 最小自定义地形方向

状态：进行中，未发布。

## 决定

- Terrain Pack v1（方块级 Java TerrainGenerator、Terrain 包协议、世界快照/绑定、
  Terrain commands、④ 世界 / ⑤ 地形 两页）整体废弃，不再基于旧实现做补丁式修复。
- 新版把“自定义地形”定义为 **GeneratorLab 噪声/密度生成器生成主世界**：
  沿用已经成熟的 Tune / Template / Author 与 H1/Runtime 生成器安装链路。
  不新建方块级地形协议。
- 编辑器只保留可见的 ①调参 / ②模板 / ③编写 三页。
  `④ 世界`、`⑤ 地形` 标签与页面已从编辑器 DOM/入口删除（底层 API 仍待清理）。
- H1 创建世界的 Noise 列表只保留：
  - 5 种内置噪声
  - 已安装的 `lab:<id>@<bundleHash>` 生成器
  不再列 Terrain pack，也不再注册 `/generatorlab terrain`。
- 独立 Runtime 的 Noise 页仍只列已安装 GeneratorLab 生成器。

## 当前已落地（工作树）

- 编辑器物理删除 ④/⑤ 标签、`world-panel` / `terrain-panel` DOM、terrain-page 脚本入口；
  对应 WORLD/TERRAIN smoke 段落已移除；Tune/Template/Author smoke 仍通过。
- H1 FarLands 页不再枚举 Terrain pack，也不再将旧 `terrain=` 字段写入新世界草稿。
- H1 Noise 选择列表移除 Terrain pack 项。
- H1 不再注册旧的 `/generatorlab terrain` 命令。
- 节点图从端口拖拽接线修复保留，Electron smoke 已验证。

## 发布状态

- Beta 6 及旧 Beta 1–5 已全部从 NAS 和 GitHub 下架；`index.json` apps 为空，
  GitHub 已无旧 Terrain release。
- 没有新的 v2 包、版本号或上传；等功能测试与旧代码清理完成后再决定发布。
