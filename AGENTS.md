# Aurelium / 樱粉星愿开发维护指南

最后核验：2026-12-06，Asia/Shanghai。长期主源码：`D:/ChatGPT/Projects/Aurelium-NeoForge-1.21.1/`。

2026-12-06 拆分后入口：[当前拆分交接](docs/HANDOFF_2026-12-06_SAKURA_SPLIT.md)。
新增12个樱花方块已迁至 `../Sakura-Technology-NeoForge-1.21.1/`（Sakura Technology，
显示 Sakura Tech，ID `ae2st`），本项目不再注册它们。OI端口仍保留，贴图恢复为
已发布 `v0.8.31-beta`；连接/断连/造化杖修复保留。旧功能交接仅为历史参考。

同日后续：[Test 包适配交接](docs/HANDOFF_2026-12-06_TESTPACK_COMPAT.md)。
只修改 Aurelium；编译依赖按 `D:/PCL2/.minecraft/versions/Test/mods/` 核验并更新。
用户明确要求不强制 NeoForge 版本，元数据范围保持 `[0,)`，不能将验证包的加载器版本变成最低要求。

## 1. 接手顺序与工程边界

1. 先读工作区总指南 `D:/ChatGPT/AGENTS.md`，再读本文件、[README.md](README.md) 和 [会话规则](docs/SESSION_RULES.md)。
2. 阅读 [全局交接](docs/HANDOFF_2026-10-09.md) 的最新日期补充，再按第 8 节阅读本次功能对应的完整交接。旧记录中的路径、版本、构建产物、工作树状态不是当前事实。
3. 修改前检查 `git status --short`、`git log -5 --oneline --decorate`、`gradle.properties` 及目标源码。工作树有大量有意保留的修改和未跟踪文件，不得还原、覆盖或清理。
4. 只在本工程继续开发；不因新会话、功能迭代另复制完整工程，不迁入 `Source/`。2026-12-06 为兼容旧会话 cwd 暂留 `D:/ChatGPT/Aurelium-NeoForge-1.21.1/` junction，指向本主工程，不是第二份源码。
5. 固定规则维护在本文件；实际进度、验证结果、用户决定和下一步沿用 `docs/HANDOFF_*.md`。不要把整段聊天或长日志复制到本文件。

这是 Minecraft 1.21.1 的现有 NeoForge 工程，不是当前正在进行的跨版本移植。没有确认的发布、兼容或移植目标必须标为待确认，不从目录名或旧聊天推断。

## 2. 项目身份与关联工程

| 项目 | 已核实信息与边界 |
| --- | --- |
| 本模组 | Aurelium / 樱粉星愿，`mod_id=aurelium`，包名及 group 为 `com.muuxa.aurelium`；Gradle 工程名 `aurelium`，产物名 `Aurelium`。元数据 `displayName` 为 `Aurelium`，不要仅为中文别名改标识。 |
| 用途 | 樱粉主题 AE2 扩展：BigInteger 万物宝匣、无限元件、无限磁盘、样板剪切/复制工具和 OI 端口。 |
| Sakura Technology / Sakura Tech | `D:/ChatGPT/Projects/Sakura-Technology-NeoForge-1.21.1/`，独立 AE2 扩展，ID `ae2st`；包含迁出的12个樱花方块及新的樱华IO端口，不依赖 Aurelium。细节读该项目 AGENTS、README、PROJECT-MEMORY。旧 OI 端口仍在本项目，新旧端口允许共存。 |
| Aurelium Additions | `D:/ChatGPT/Projects/Aurelium-Additions-NeoForge-1.21.1/`，独立附属模组，ID `aurelium_additions`；元数据要求 Aurelium 0.8.27+、AE2 19.2.17+。提供万象炉、蜜蜂产物/离心、蜜脾块等预制样板工具，代码继承本项目 `PatternToolItem`，不是本项目内置配方模块。改公开 API 时须考虑它。 |
| II Technology / II 科技 | `D:/ChatGPT/Projects/IITechnology-NeoForge-1.21.1/`，已从 Aurelium 拆出的独立 `iitechnology` 模组；2i 材料、无限元件和 CPU 不应加回本项目。历史拆分不等于旧 `aurelium:` 物品会自动迁移。 |
| Pattern Upload / 样板上传面板 | `D:/ChatGPT/Projects/PatternUpload-NeoForge-1.21.1/`，独立 AE2 附属项目，README 说明源于 DataEnergistics。不是本项目源码或必需依赖，其 LDLib2 依赖不应因此引入 Aurelium。 |
| 无用之物移植 | `D:/ChatGPT/Projects/Useless-1.20.1/` 是独立移植工程；本项目针对 1.21.1 无用之物的兼容不能用该移植工程替代验证。 |

关联工程仅记录关系，不在本项目任务中自动修改、构建或发布它们。

## 3. 工具链与依赖

以下以 `gradle.properties`、`build.gradle`、`settings.gradle`、Wrapper 配置及 `src/main/templates/META-INF/neoforge.mods.toml` 为依据，核验于 2026-12-06。

| 项目 | 实际配置 |
| --- | --- |
| 当前源码版本 | `0.8.31-beta2`（2026-12-06 用户指定）；唯一版本来源为 `gradle.properties:mod_version`。没有用户要求不得升级或去掉 beta。 |
| Minecraft | 1.21.1；模组元数据限定 `[1.21.1]`。 |
| 加载器 | NeoForge，构建目标 `21.1.248`；元数据的 NeoForge 范围实际是 `[0,)`，不能误写为强制要求 21.1.248+。`javafml` 的 loaderVersion 为 `[2,)`。 |
| Java | JDK 21 toolchain，编译 UTF-8。2026-12-06 已安装 Microsoft 21.0.13.1+2，机器级 JAVA_HOME / PATH 首项指向 `C:/Program Files/Microsoft/jdk-21.0.13.103-hotspot`。已有终端可能仍继承旧环境，运行 Gradle 前继续显式选择新版 JDK 21。 |
| Gradle | Wrapper 9.8.0；ModDevGradle 2.0.147；Foojay resolver 1.0.0。优先使用项目 Wrapper，不依赖全局 Gradle。 |
| 必需模组 | AE2 `ae2` 19.2.17+，元数据要求 AFTER；玩家/开发运行时还需满足 AE2 自身依赖，例如 GuideME。 |
| 可选模组 | 元数据声明 KubeJS、NeoEcoAE、Data Energistics、AE2LT、无用之物；其他样板容器/样板类型主要经 AE2 接口或反射兼容，不构成全部必装。 |

`build.gradle` 使用 `flatDir { dirs 'libs' }`，五个本地 `compileOnly` 编译依赖为：

- `libs/appliedenergistics2-19.2.20.jar`
- `libs/kubejs-neoforge-2101.7.2-build.381.jar`
- `libs/neoecoae-21.3.0.jar`
- `libs/data_energistics-1.21.1-3.4.1.jar`
- `libs/ae2lt-2.1.4-beta3.jar`

上述五项来自 Test 包真实 JAR，旧版 JAR 保留但不在当前编译 classpath。
Test 包最初为 NeoForge 21.1.265，用户已升级至21.1.268，且已只读核对 Test.json；
工程保留可用的21.1.248编译基线，不等于必须用这一版运行，也不宣称所有 NeoForge 版本均已测试。
ECO 21.3.0 的精确计数类型迁至 `grid.crafting.*`；DE 3.4.1 迁至
`integration.ae.ae2.grid.*`，并新增 `extractExact` / `insertExact` 抽象方法。
桥接仍精确读取宝匣总数；新传输方法经原 AE2 wrapper 的 long 路径返回实际部分传输量，
请求先截取到 `Long.MAX_VALUE`，不溢出、不绕过过滤、不冒称支持单次任意精度写入。
缺少当前接口时插件安全跳过桥接；旧 ECO/DE 精确计数接口未做双版本同时支持，
不能把样板工具保留旧版 setter 支持理解成旧版精确计数桥也已验证。

这些依赖不嵌入成品，也不会因 `compileOnly` 自动成为开发运行依赖；其中 AE2 仍是玩家端/服务端的必需前置。`libs/mekanism-1.21.1-10.7.19.85.jar` 虽存在，但当前未在构建文件声明，不能据此新增必需依赖。Mixin/ASM 由 NeoForge/ModDevGradle 提供，不要为补依赖另加无法解析的 Mixin 坐标。

`D:/ChatGPT/Temporary/modtest/` 当前保存 AE2 19.2.18、AdvancedAE 1.6.12、AE2CS 1.2.1、AE2LT 2.1.3、wildcard_pattern 0.1.2 参考 JAR。它们是兼容调查输入，不是自动生效的编译/运行依赖；不能把存在 JAR 当作组合实测通过。

## 4. 目录与代码入口

下表 Java 路径均相对于 `src/main/java/com/muuxa/aurelium/`。

| 范围 | 先查阅的入口及职责 |
| --- | --- |
| 初始化/配置/注册 | `Aurelium.java`、`AureliumConfig.java`；`registry/AureliumItems.java`、`AureliumIOPorts.java`、`AureliumTabs.java`。负责事件、SERVER 配置、单元 handler、能力和网络消息注册。 |
| 宝匣及持久化 | `storage/StarVaultItem.java`、`VaultInventory.java`、`VaultWorldData.java`、`VaultPersistence.java`、`VaultBytes.java`、`KeyCodec.java`；嵌套/预设另看 `api/AureliumVaultTree.java`、`AureliumPacks.java`。 |
| 无限元件/磁盘 | `storage/InfiniteCellItem.java`、`InfiniteCellInventory.java`、`InfiniteDiskItem.java`、`InfiniteDiskInventory.java`、`InfiniteDiskWorldData.java` 及对应 handler；种类注册看 `api/AureliumInfinite.java`。不要把无限源元件与 BigInteger 有限计数的磁盘实现混为一谈。 |
| 样板工具 | `pattern/PatternToolItem.java` 为交互与阶段状态机；`PatternContainerAccess.java` 为容器适配、扫描、批量写入和回滚；`PatternOutputs.java` 为主产物身份及解码缓存；`PatternTypes.java` 为特殊样板识别；`PatternToolData.java` 为负载；`PatternToolWorker.java`、`PatternToolGuard.java` 为任务和中断保护。 |
| 外部 API/脚本/导出 | `api/AureliumPatternTools.java`、`AureliumCellAPI.java`、`AureliumInfiniteCellAPI.java`、`AureliumExport.java`；`kubejs/AureliumKubeJSPlugin.java` 和 builders；`export/AureliumCommands.java`、`VaultExporter.java`。示例在 `examples/kubejs/startup_scripts/`、`server_scripts/`。 |
| OI 端口 | `storage/BlockAdvanceIOPort.java`、`TileAdvanceIOPort.java`，以及 `registry/AureliumIOPorts.java`。AE2LT 连接看 `compat/ae2lt/` 的 Hooks、HostShim、插件和 mixin；不要只改传输循环。 |
| 客户端 | `client/AureliumClient.java`、工具提示/动态元件模型及 `client/mixin/`。总成 UI 与 CTM 已迁至 Sakura Tech，客户端类不得从专用服务端入口无条件加载。 |
| 可选联动 | `compat/neoecoae/` 为 exact BigInteger 桥；`compat/dataenergistics/` 为精确读取桥，不能宣称 DE 写入也已改成任意精度；`compat/useless/` 处理造化杖拆卸及旋转。 |
| 网络预览 | `network/VaultPreviewRequest.java`、`VaultPreviewPage.java`、`DiskSummaryRequest.java`、`DiskSummaryPage.java`；宝匣/磁盘数量由服务端返回，不把完整存储负载塞进客户端物品 NBT。 |

资源与工程辅助目录：

- `src/main/resources/assets/aurelium/`：`lang/zh_cn.json`、`en_us.json`，以及 `blockstates/`、`models/block/`、`models/item/`、`textures/`。界面文案必须可翻译，中英文键及占位符保持一致。
- `src/main/resources/assets/ae2/screens/io_port.json` 及 `screens/common/` 下的界面资源是有意放在 AE2 命名空间的覆盖，不要全局重命名为 `aurelium:`。
- `src/main/resources/data/aurelium/recipe/`：1.21.1 使用单数目录；当前仅有宝匣、无限磁盘、剪切工具、复制工具、OI 端口五张配方。
- `data/aurelium/loot_table/blocks/`、`data/aurelium/advancement/root.json` 位于 `src/main/resources/` 下；樱花 CTM 标签及新增方块的镐标签已迁出，不在本项目继续维护。
- `src/main/templates/META-INF/neoforge.mods.toml` 是元数据模板；`generateModMetadata` 只将模板展开到 `build/generated/sources/modMetadata/`，不是配方/标签数据生成。
- `src/main/resources/aurelium.*.mixins.json` 和模板中的 `requiredMods` 共同控制兼容加载；`kubejs.plugins.txt` 是可选脚本桥入口。缺失可选模组/API 时必须安全跳过。
- `src/regression/java/` 为独立 Java 回归源码，不打入成品；`src/test/` 当前为空，历史 `test NO-SOURCE` 不代表没有回归测试。
- `docs/` 保存本地会话规则、交接、平台日志、资源生成/校验脚本和参考图，已被 `.gitignore` 排除；项目根 `AGENTS.md` 不在该忽略规则内。不要因此擅自把整个 `docs/` 加入 Git。
- `.ae2lt_decompile/`、`docs/tmp/`、`docs/inspection_gtl_satellite_mk4_2026-11-09/` 是既有调查/参考材料，不是正式源码。后者研究的是 MC 1.20.1 / Forge 的 GTL/GTCEu，材质包并未集成到本模组，不能照搬其 API 或许可。
- `third_party/ae2/` 是随包分发的许可与素材来源说明；`build/` 是可再生成输出，`run/` 是开发运行目录，不等于用户实际游戏安装目录。

## 5. 必须保留的行为

### 5.1 标识、数据与外部 API

- 不擅自改 mod ID、包名、内容包 ID、资源路径、已有物品/方块注册名、方块实体/菜单类型或序列化字段。名称修正不等于注册名迁移。
- 核心注册名均在 `aurelium:` 命名空间：`star_vault`、`infinite_cell`、`infinite_concrete`、`infinite_disk`、`pattern_cut_tool`、`pattern_copy_tool`、`advance_io_port`。端口显示名固定为 `OI端口 / OI Port`，不是 `IO端口`。
- 樱花模块、总成、约束外壳/玻璃已迁至 `ae2st:`；本项目不保留它们的旧注册或别名。旧测试存档暂无自动重映射，不修改存档来掩盖缺失 ID。
- 宝匣与磁盘的数量在服务端 `<world>/data/Aurelium/vault_cells_<uuid>.nbt`、`disk_cells_<uuid>.nbt`；物品以 `aurelium_uuid` 关联，另有 `aurelium_pack`、`aurelium_nest` 等预设/嵌套信息。保持 BigInteger 和完整 AEKey 编解码，不能降为 long、双精度或丢失组件。
- 磁盘不是无限源：容量及计数无上限不等于取出不扣除。无限元件才是已登记键可无限取出、送入销毁的源。宝匣默认嵌套上限为 5，剪切单次默认上限为 10000，配置入口是 `AureliumConfig` 的 SERVER 配置。
- 保留脏数据定期保存和正常停服 flush；不能根据类头旧注释误改回逐物品同步落盘。只带 UUID 的物品并不包含完整跨存档数据，迁移/恢复需要同时核对世界数据。
- 保留旧版列表与 gzip 样板负载的读取兼容，以及 `aurelium_patterns*`、`aurelium_pattern_replace`、临时 `aurelium_pattern_job` 的语义；不能把处理中工具当普通模板复制。
- Base64 仅用于工具导入/导出，不是正常剪切/粘贴的数据路径。导入统一经 `PatternToolData.payloadTag`：解码前最多2,000,000字符（另容纳64字符首尾空白），压缩数据1,500,000字节、解压流32 MiB、NBT计账128 MiB及原生512层上限。gzip必须读至EOF校验尾部，非compound样板列表、损坏或超限数据拒绝；不得把拒绝当空工具覆盖原数据。Java/KubeJS显式提供非法负载时应抛出注册错误，KeyCodec应拒绝整条token。回归入口 `PatternPayloadRegression`；不将此导入预算套到宝匣/磁盘世界数据文件。
- `AureliumPatternTools` 必须支持外部 Java/NeoForge 模组注册工具名称、样板内容、替换模式；不能退回只支持 KubeJS。涉及改动时检查 Additions 对 `PatternToolItem` 等公开类型的直接使用。
- 无限元件悬停预览每行 10 个、最多 10 行，只有超过 100 个条目时显示 Shift + 滚轮翻页提示。无限数量显示定制只作用于本模组相关内容，不改 EAE 无限水/圆石或 AE2 创造 ME 元件原有数值与显示，不能全局将大数替换成 ∞。

### 5.2 样板工具正确性与性能

- 保留 AE2 合成/处理/切石机/锻造台、高级 AE 高级、闪电科技过载、无用之物万象、水晶科技谐振、通配符样板的搬运支持。AE2 系样板优先走官方 decoder；万象、带负载的过载及通配符有针对性回退，不能放宽成任意物品都可粘贴。
- 容器以 AE2 PatternContainer/库存契约优先，反射为补充；兼容方块/线缆部件、EAE/EAEPlus 矩阵、无用之物 Compact F9 样板页、ECO 21.2.0+ 通讯接口和 DE 三位一体。ECO setter 需按准确参数签名选择，写入后读回验证，批量结束合并刷新目录。
- DE 三位一体的现有适配入口是公开的 `patternInventory()`、`terminalPartitions()`、`getPatternCatalog().mountedCores()`，合并多核心为同一槽位视图；不要因其他 DE 版本或参考移植工程存在就换成未经核实的内部库存。
- 默认扫描目标暴露的全部样板槽，按主产物的完整 AEKey 判重，包含组件/NBT、不包含数量；相同物品 ID 但不同组件不是重复。操作内共享内存快照/缓存，不能只读当前 GUI 页或反复为同一条目解压/解码。
- ECO 必须保留主产物判重，不能以关闭判重掩盖失败。通配符样板展开为多个产物，没有单一主产物，现有实现不强行给它伪造判重键。
- ECO 通讯接口同时识别旧 `setPatternStack(int, ItemStack)` 与21.3.0的 `PatternSlotRef` 参数；
  后者快照引用到真实总线槽位，各总线使用公开 `beginPatternBatch` / `endPatternBatch`，
  结束后合并刷新接口。不能按同参数数量猜 setter，不能用只读预览行代替真实槽位。
- 替换模式会把目标旧样板收回工具，不静默删除；默认模式跳过重复，拒绝、失效和装不下的条目保留。仅成功且读回一致的写入才能消耗剪切工具内容或占用批内判重键。
- 无用之物多方块万象合金炉样板总成只准万象样板；单方块万象炉另有处理/万象规则。限制必须按具体容器施加，不能让普通 ECO 或 Sakura Tech 樱花总成误用该过滤器。
- 世界、容器、AE2 回调及物品状态修改留在服务端主线程；可异步的是隔离快照的解析、序列化、gzip 等纯计算，结果回主线程应用。不要因“尽量瞬间完成”的要求异步写世界或共享可变库存。
- 保留同 tick 连续推进、时间预算分片、任务内缓存、批量通知和准确进度；当前 worker 配置为至少处理 128 槽后参考 6ms 预算，不是固定每 tick 128 槽或硬实时上限。不能从 0.8.23 日志抄回旧的 64 槽/3ms 参数。
- 每玩家一个任务；工具移动/丢弃、登出、容器拆除、异常时仍需释放批量标记并回滚/退还，不能为提速删掉守恒检查或重新提交已分片解析的任务。

### 5.3 OI 端口与资源

- 保留 AE2 EMPTY/FILL 语义、双向传输与断连保护。AE2LT 频率重试由独立服务端方块 ticker 驱动，不依赖 AE2 睡眠中的工作 ticker，也不双重 tick。
- 断开最后一条真实/虚拟连接后立即停传并同步外观，不靠缓冲电量慢慢耗尽；仍有有线连接时不误停。拆除先释放频率连接，再正常移除/掉落，保留造化杖 Shift 拆卸掉落。
- 禁止旋转的定制只针对无用之物造化垂青之杖扳手模式，不全局禁用 AE2 扳手或改变存档朝向。已检查的 AE2 IO 端口本身支持 full orientation，不能将“AE2 源码不允许旋转”写成事实。
- 用户于2026-12-06确认：本项目 OI 端口8张贴图恢复已发布 `v0.8.31-beta` 的原文件；新的 AE2 原版结构重配色贴图只用于 Sakura Tech 的 `ae2st:sakura_io_port`（樱华IO端口）。不要把本地参考生成器的新图再次安装到旧端口。
- 同日后续要求：OI带字体的面放置后朝玩家。旧图的字面实际名为 `advance_io_port_top[_off]`，两套模型将其映射到north/front；保留PNG及AE2 full orientation，不靠反转facing补偿。验证与样板提速进度见Test包交接末节。
- 与 Sakura Tech 共装时，造化杖 destroy 拦截使用可组合 `WrapOperation`，各自只处理自己的方块类，不能回退成争抢同一调用的两个 Redirect。

### 5.4 已拆分的樱花内容

上述12方块、供料逻辑、UI、CTM、资源与两组回归已完整迁至 Sakura Tech。
固定规格保存在新项目 `AGENTS.md`，现行状态保存在其 `PROJECT-MEMORY.md`。
原 `docs/HANDOFF_2026-11-05_*`、`2026-11-06_*`、`2026-11-07_*` 和材质参考继续保留为历史，
旧脚本仍指向旧命名空间，不应再在本项目执行其安装/生成/校验流程。

## 6. 构建、检查与开发运行

所有命令从项目主目录执行。首次使用需要 Wrapper/插件/NeoForge/Minecraft 依赖可下载或已有缓存，并具备上述本地 `libs/`。不要把离线可导入源码理解为首次完全离线就能构建。

本机已确认存在的 JDK 21 可这样选择，不改系统环境：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

| 命令 | 用途及验证状态 |
| --- | --- |
| `.\gradlew.bat compileJava processResources` | 日常编译/资源检查，不打 JAR；2026-12-06 Test包适配后实际通过。 |
| `.\gradlew.bat patternRegression` | 本项目样板工具回归；CTM和总成回归已迁至 Sakura Tech。2026-12-06 拆分后运行通过。 |
| `.\gradlew.bat check` | 依赖 patternRegression；普通 `test` 目前为 NO-SOURCE，不能仅跑 test 代替 check。 |
| `.\gradlew.bat compatibilityRegression "-PcompatModsDir=D:/PCL2/.minecraft/versions/Test/mods"` | 可选的真实 JAR 二进制契约与DE传输边界回归；只读目标目录，不加载游戏，不自动加入普通 check。2026-12-06本次通过。 |
| `.\gradlew.bat build --console=plain` | 仅用户明确要求构建/发布/JAR/上传时运行；历史完整构建通过，产物 `build/libs/Aurelium-<mod_version>.jar`。不默认 clean。 |
| `.\gradlew.bat runClient` / `.\gradlew.bat runServer` | 客户端/无 GUI 服务端 run 配置存在；本次未启动，也没有最新组合的成功游戏启动记录。先配置 AE2 及自身前置的运行时 classpath，不能直接假定 compileOnly 能启动游戏。 |
| `.\gradlew.bat generateModMetadata` | 已配置的元数据展开任务；由资源处理使用。当前没有独立 recipe/tag datagen run 或 `src/generated/`，不要臆造 `runData` 命令。 |

以下三项只读资源校验在2026-12-06拆分前曾通过，现应从 **Sakura Tech 主目录**
运行它的已适配副本，不在本项目运行旧版本。`-B` 避免写字节码缓存：

```powershell
python -B docs/assembly_reference/verify_resources.py
python -B docs/sakura_constraint_casing_reference/verify_resources.py
python -B docs/sakura_constraint_glass_reference/verify_resources.py
```

本机已存在的 Python 为 `C:/Users/admin/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe`，本次用该解释器执行。不要为了核查文档运行资源生成器：部分 `generate_*.py` 本来就会写资源，`--install` / `--apply` 更会安装贴图；先读脚本再用。

本项目回归覆盖样板的520个组件变体、ECO准确setter/拒绝重试/回滚。CTM、总成回归现属于 Sakura Tech；它们都不是完整游戏/Mixin启动测试。预览图不是游戏截图，不能忽略新警告。

2026-12-06 Test包适配后，`compileJava processResources check compatibilityRegression`
（上述 `compatModsDir`，并加 `--offline --console=plain`）实际通过，编译基线21.1.248。
新增ECO引用型setter、两总线520槽批量粘贴/剪切/失败释放回归，以及DE接口完整性和2^100请求测试。
尝试21.1.265编译时Maven网络超时，不能记为该基线构建通过。随后按用户要求运行
`build compatibilityRegression`（相同参数，离线）于2026-12-06通过，已核验新测试JAR；
产物哈希及边界见Test包适配交接，仍没有本轮客户端/专服实测。

## 7. 版本、交付、Git 与许可

- 构建、升级、提交、推送、打标签和创建 Release 按用户明确授权的范围分别执行；本文件不是这些操作的预授权。测试版允许同版本重复构建，不自动升级。
- 只在要求升级时改 `gradle.properties:mod_version`，文件保持 ASCII。沿用既有第三段两位十进制规则及用户指定 beta 标记；具体交付号以当次要求为准，不因每次测试机械加一。
- 2026-12-06 用户最新要求：GitHub 提交标题可写具体更改项，不再强制使用 `Update`。标题应简洁准确。提交时保留现有未提交/未跟踪内容，先核对范围；不自动移动既有 tag、不自动上传历史研究资料或编译依赖。
- 交付 JAR 在 `build/libs/`，不另打源码 ZIP；交付前核对实际版本、大小、SHA256、资源/类是否进入包及回归类是否排除。同名 beta 文件可能已被后续构建替换，不能只凭文件名引用旧哈希。
- 2026-12-06 用户最新要求：以后不再编写或更新 Modrinth 日志，旧文件保留。只维护 `docs/` 的四份日志：GitHub 的 `CHANGELOG_GITHUB_CURRENT.md` / `CHANGELOG_GITHUB.md` 为当前/历史，中英双语中文在前；CurseForge 的 `CHANGELOG_CURSEFORGE_CURRENT.md` / `CHANGELOG_CURSEFORGE.md` 为当前/历史，仅英文。相同 beta 版本继续补当前记录，不反复搬入历史；新版本交付时才归档上一版。本次0.8.31-beta2日志按用户要求只写“适配了新版ECO”“增强了剪切工具”。
- 根 `LICENSE` 只覆盖自有 MIT 代码/原创内容。AE2 派生贴图遵守 `third_party/ae2/ATTRIBUTION.md` 及 LGPL-3.0；`build.gradle:processResources` 将 MIT、AE2 的 LGPL/GPL 文本和署名打入 `META-INF/aurelium/`，不能当冗余资源删除。
- 既有日志、交接和资源维护脚本留在项目 `docs/`；新增临时反编译调查按总指南放 `D:/ChatGPT/Temporary/<project>-<task>-YYYYMMDD/`，日常导出/交付预览放 `D:/ChatGPT/Outputs/<task>/`。不借文档整理清理或移动旧资料、运行目录、存档或游戏 mods。

## 8. 交接导航与待验证边界

| 改动范围 | 阅读入口 |
| --- | --- |
| 2026-12-06 Test 包版本适配 | [适配交接](docs/HANDOFF_2026-12-06_TESTPACK_COMPAT.md)，含版本矩阵、接口变化、验证边界和非Aurelium启动冲突。 |
| 2026-12-06 内容拆分与当前范围 | [拆分交接](docs/HANDOFF_2026-12-06_SAKURA_SPLIT.md)；迁出内容的现行入口为 Sakura Tech 项目 AGENTS 与 PROJECT-MEMORY。 |
| 全局历史/本次文档核验 | [HANDOFF_2026-10-09.md](docs/HANDOFF_2026-10-09.md)，末尾有 2026-12-06 核验补充；开头的 0.8.23 快照已过时。 |
| OI 材质/频率/断连/造化杖 | [HANDOFF_2026-11-03_OI.md](docs/HANDOFF_2026-11-03_OI.md)，各后续小节覆盖前面的旧状态。 |
| 五阶空白模块 | [HANDOFF_2026-11-05_BLANK_MODULES.md](docs/HANDOFF_2026-11-05_BLANK_MODULES.md)；原先仅同阶连接的限制已由后续混合 CTM 取代。 |
| 总成供料、菜单与测试 | [HANDOFF_2026-11-05_PATTERN_ASSEMBLIES.md](docs/HANDOFF_2026-11-05_PATTERN_ASSEMBLIES.md)。 |
| 玻璃 UI、混合 CTM、朝向修正 | [HANDOFF_2026-11-06_ASSEMBLY_GLASS_UI.md](docs/HANDOFF_2026-11-06_ASSEMBLY_GLASS_UI.md)，尤其后半部实际朝向和总成基准边框修正。 |
| 约束外壳与玻璃 | [外壳交接](docs/HANDOFF_2026-11-07_SAKURA_CONSTRAINT_CASING.md)、[玻璃交接](docs/HANDOFF_2026-11-07_SAKURA_CONSTRAINT_GLASS.md)、[简化外壳及最后测试包](docs/HANDOFF_2026-11-07_SAKURA_CONSTRAINT_CASING_SIMPLE.md)。最后一份交付小节取代此前“未构建/旧 JAR”状态。 |
| 动态材质研究 | [GTL/GTCEu 调查](docs/inspection_gtl_satellite_mk4_2026-11-09/README.md) 和其 `texture_kit/README.md`，仅参考，未集成、未赋予新增机器功能。 |

`README.md` 是概要，`docs/ITEM_ICONS.md` 标注的 0.8.25 是历史清单，都不能代替当前注册表。现有构建/资源校验通过不代表用户已在最新整合包验证频率卡、造化杖、全部第三方样板和 CTM；后续按任务安排真实客户端/专用服务端验证并记录版本组合。遇到未确认 API 或版本范围先核对目标 JAR，不保证所有未来版本自动兼容。
