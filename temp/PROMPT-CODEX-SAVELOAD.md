你继续对 `C:\Project-G1.1-moving-origin-int` 拥有完全操作权（构建、提交、覆盖安装，不 push）。

## Bug（实机，重进已保存的世界）

玩家和附近一批生物**整体偏移几十格**，能看到生物从空中掉落。偏移量像是 2–4 个 section（32–64 格）。

## 判断

实体位置在存档/读档边界没有做帧换算，或换算方向错了：

- 保存时若写的是**局部**坐标，而读档时帧还是零帧（origin 未加载/加载顺序不对），就会被当成绝对值；
- 或读档后先按局部应用、之后又被整体平移一次（双重换算）。

## 本轮任务

1. 审计这些路径的坐标语义（`javap` 为准）：
   - 玩家存档：`PlayerDataStorage`/`ServerPlayer` 的 `Pos`/`Rotation` 写入与读取；
   - 实体存档：`EntityStorage`/`EntitySectionStorage` 的 `Pos`（`save`/`load`/`loadEntities`）；
   - 区块内实体：`SerializableChunkData` 的实体列表（你若已在 `FramePositionTags` 处理过，确认实体位置也在其中）；
   - `ServerLevel` 的 origin 加载时机（`farlands-origin.txt` 读取）与实体加载的先后。
2. 统一规则（写进注释）：
   - **持久化一律绝对坐标**；
   - **读档时先建立帧，再把绝对坐标换算成局部**；
   - 之后任何路径不得再次平移。
3. 加断言：读档完成后，玩家与 1 个生物的位置误差 < 1e-6（相对存档时的绝对位置）。
4. 若 origin 文件缺失（老存档），按零帧处理并记录一条 warn。

## 验证

- `.\gradlew.bat :mod:build` 成功；
- 覆盖安装到游戏目录 mods；
- 提交（中文，含根因与验证）；
- 报告里说明：哪一条路径原来写的是局部坐标、修在哪。

## 约束

- 不改包格式；不改切帧事务。
- 近域（零帧）行为必须逐位不变。
