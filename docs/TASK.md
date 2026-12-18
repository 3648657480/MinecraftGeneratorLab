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
      LICENSE、VERSION、CHANGELOG、docs/，不含 temp/）；zip SHA-256 与条目见 REL.12。
- [x] REL.09 本机装机与冒烟：旧 1.1.0-beta.1 mod 备份为 `.jar.before-1.1.0` 并移出 `mods/`，安装
      `farlands-g1-mod-1.1.0.jar`；用安装件启动专服，pre118／post118／mc263／cwg 四模式各把 (3,−2)
      生成为 FULL，日志含 `[FarLands-G1] 1.1.0`，98,304 格与已验收参照 0 差异，flush 后正常停服。
- [ ] REL.10 文档提交、tag：提交「发布 1.1.0」并打 tag `v1.1.0`。
- [ ] REL.11 同步 main：main 合并 `integration/2026-12-10`，树与发布记录一致。
- [ ] REL.12 GitHub release（非 pre-release，附 zip）＋ 推送集成分支、main、tag；`STATUS` 记录链接与 zip 哈希。
