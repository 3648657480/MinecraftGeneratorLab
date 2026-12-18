# 1.1.0 正式发布（REL.06–12）

起点 `d9f9171`，分支 `integration/2026-12-10`，工作树 `C:\Project-G1.1-merge`。
本机游戏目录 `D:\Minecraft\.minecraft\versions\26.3-A FarLands`，发布前已装 1.1.0-beta.1（`e4e1c6fe…`）。

- [x] REL.06 版本与文档：`VERSION` → `1.1.0`；`AGENTS.md` 版本行、`INSTALL.md`、`README(.zh-CN).md`、
      `USAGE(.en).md`、`PRECISION-SAMPLING.md` 去掉 1.1.0-beta.1 预发布措辞；`CHANGELOG.md` 新增
      1.1.0 段（含 CWGX 验证结论与更新后的已知限制）。
- [x] REL.07 构建：JDK 25 离线 `:patcher-cli:build :mod:build frameCoordinateCheck` → `BUILD SUCCESSFUL`；
      mod `farlands-g1-mod-1.1.0.jar` `92298267…`，patcher-cli `patcher-cli-1.1.0.jar` `3dc43244…`；
      `fabric.mod.json` version=`1.1.0`。
- [x] REL.08 打包：`build/release/FarLands-G1-1.1.0.zip`（patcher-cli、mod、INSTALL、README×2、
      LICENSE、VERSION、CHANGELOG、docs/，不含 temp/；27 个条目）SHA-256
      `61b3ca213553d9f896f5c47092799436db9a6aa81d1d26523f9c1995f6d0e015`（1,720,948 字节）。
- [x] REL.09 本机装机与冒烟：旧 1.1.0-beta.1 mod 备份为 `.jar.before-1.1.0` 并移出 `mods/`，安装
      `farlands-g1-mod-1.1.0.jar`；用安装件启动专服，pre118／post118／mc263／cwg 四模式各把 (3,−2)
      生成为 FULL，日志含 `[FarLands-G1] 1.1.0`，98,304 格与已验收参照 0 差异，flush 后正常停服。
- [x] REL.10 文档提交、tag：提交 `4e12363`「发布 1.1.0：版本、文档与构建包装备」，打 tag `v1.1.0`。
- [x] REL.11 同步 main：`main` 合并提交 `c4edd6a`，树与 `4e12363` 一致（本发布记录提交后再同步）。
- [x] REL.12 GitHub release（非 pre-release，Latest，附 zip）：
      https://github.com/3648657480/Minecraft_Farlands_Testkit_v1.1/releases/tag/v1.1.0 ；
      附件 digest 与本地 zip SHA-256 `61b3ca21…` 一致；集成分支、`main`、tag 已推送。
