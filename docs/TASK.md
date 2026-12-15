# 1.1.0-beta.1 装机与冒烟（R.01–04）

起点 `fa768fd`，分支 `integration/2026-12-10`，工作树 `C:\Project-G1.1-merge`。
本机游戏目录 `D:\Minecraft\.minecraft\versions\26.3-A FarLands`。
种子 1729，默认主世界，新世界，视距/模拟距离 4，样本绝对区块 (3,−2)，结构与并行生成设置沿用
验收参照 harness（`generate-structures=true`，`-Dfarlands.worldgen.parallel=false`）。

- [x] R.01 核验产物与游戏目录现状：发布件哈希与 `docs/STATUS.md` 记录一致；当前 mod 为
      1.0.3（`2de3810a…`，含解锁改动），版本 jar 为 wide + continuity fork（`116cad8d…`）。
- [x] R.02 装机：旧 mod 复制备份为 `farlands-g1-mod-1.0.3.jar.before-1.1.0-beta.1`，旧
      1.0.3 jar 移出 `mods/`，安装 `farlands-g1-mod-1.1.0-beta.1.jar`（`e4e1c6fe…`）；
      `mods/` 中活动 `.jar` 只有该件。证据 `build/release-install/install.json`。
- [x] R.03 冒烟：用安装后的 jar 启动专服，pre118 / post118 / mc263 / cwg 四模式各把 (3,−2)
      生成为 FULL；日志含 `[FarLands-G1] 1.1.0-beta.1`、`world-noise-v1`、`testgen-grid-v4`；
      各 98,304 格状态与已验收参照 `build/exact-terrain/baseline/worlds/<mode>-near/states.txt`
      0 差异（SHA-256 依次 `becbfc9d…`、`6b781e1a…`、`6b781e1a…`、`b3a7e052…`）；flush 后
      正常停服。证据 `build/release-install/smoke.json` 与各 `smoke/worlds/<mode>-near/console.log`。
- [x] R.04 台账：`docs/STATUS.md` 记录装机与冒烟证据并提交。
