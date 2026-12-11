# AISwap

[English](README.md)

| Minecraft Java 版 | 加载器 | 加载器最低版本 | Fabric API | Java |
| --- | --- | --- | --- | --- |
| 26.1.2 | NeoForge | 26.1.2.130 | — | 25 |
| 26.3 | NeoForge | 26.3.0.118 | — | 25 |
| 26.3 | Fabric | 0.19.3 | 0.166.2+26.3 | 25 |

请安装与你的 Minecraft 版本及加载器对应的 AISwap JAR。Fabric 版还需安装 Fabric API。

创造模式的「工具与实用物品」中可找到 **AI 选择器**，也可以用 `/give @s aiswap:ai_selector` 获取。手持选择器右键实体即可打开菜单。

准星对准 24 格内的实体，输入 `/aiswap` 打开 AI 菜单。输入 `/aiswap nearby` 可按距离、编号和坐标选中个体。单人世界房主和有游戏管理员权限的服务器玩家可使用。

NeoForge 26.1.2 和 Fabric 26.3 版也支持控制台／RCON 通过 UUID 操作命令所在维度中已加载的实体；玩家命令仍受距离与视线检查。手动指定三叉戟 AI 时，需要同维度内存活且可返回的目标。管理员可用 `/aiswap selftest <实体UUID>` 同步运行最多 60 次借用 AI 并报告位移；此命令不执行实际实体转换测试。

菜单按注册名排序并分页。生物和非生物实体均可作宿主，玩家和多部件实体的子部件除外。掉落物、展示实体等难以直接点选的对象可从附近列表选择。AI 来源包含当前版本支持的生物，以及四种可移植的非生物导航行为：潜影贝导弹追踪附近活体、末影之眼向要塞导航、经验球靠近玩家、三叉戟模拟忠诚回航（向原主人返回，没有主人时向设置 AI 的玩家返回）。这些导航行为控制移动；宿主自身的拾取、碰撞、引信和消失规则继续生效。悬停按钮可查看来源 ID。选择后可以直接观察行为，再次打开同一个体的菜单即可切换或恢复原生 AI。选择宿主自己的物种也会恢复原生 AI。命令按钮和手动输入共用同一条路径，例如 `/aiswap apply <目标UUID> minecraft:bat`。具有 NoAI 标记的个体需要先启用 AI。

当 AI 来源是生物时，服务端用所选物种的实例运行原生 AI。宿主跟随它移动、转向和选择目标。近战出手会触发宿主能播放的攻击动画，例如装上僵尸 AI 的铁傀儡会在挥击时抬起双臂。攻击只结算一次。投射物和直接伤害会关联到可见宿主。

客户端按宿主模型展示来源的动作，包括持弓蓄力、使用物品、潜行、休息和部分物种的专属姿态。展示用的手持物独立于宿主的实际装备。守卫者蓄力时，光束从宿主连到攻击目标。缺少对应肢体的宿主会用粒子或声音表现部分动作，模组自定义动画需要相应模型支持。

默认使用动作映射。例如，装上马 AI 的绵羊会在进食时低头咀嚼，装上恶魂 AI 的山羊会在蓄力时低头。运行 `/aiswap rule animationRedirect true` 可优先使用自动骨骼映射。客户端根据模型部件的层级和名称匹配骨骼，当前动作找不到兼容骨骼时继续使用动作映射。运行 `/aiswap rule animationRedirect false` 可返回默认模式，`/aiswap rule` 可查询设置。设置随世界保存并适用于所有维度。

运行 `/aiswap rule muteAiAmbientSounds true` 可关闭 AI 来源平时随机发出的环境叫声。宿主的声音和 AI 动作音效（例如苦力怕的引信声）照常播放。默认 `false`，可省略参数查询。设置即时生效并随世界保存。

运行 `/aiswap rule showAiNames true` 可在实体头顶显示借用的 AI 名称，设为 `false` 可隐藏。AI 运行中止的聊天提醒默认关闭，可用 `/aiswap rule showAiInterruptMessages true` 重新开启。两个选项都随世界保存。

`/aiswap rule minimumAttackDamage <0–2048>` 设置借用 AI 读取的攻击伤害属性下限，默认 `1`。宿主缺少该属性时按 `0` 计算，设为 `0` 可让借用 AI 读到 `0`。省略数值可查询。设置即时生效并随世界保存。

运行 `/aiswap rule projectileSteeringOnly true` 后，火球、凋灵之首、风弹等投射物会随 AI 逐步转向，速度大小、碰撞和反弹仍由投射物自身处理。AI 没有提供移动方向时，投射物沿当前方向继续飞。默认 `false`，此时 AI 可覆盖投射物速度。可用 `/aiswap rule projectileSteeringOnly` 查询，设置即时生效并随世界保存。

`/aiswap rule projectileAiSeconds <秒数>` 设置投掷物（含末影之眼）的 AI 时限，`/aiswap rule droppedItemAiSeconds <秒数>` 设置掉落物的 AI 时限。两项默认均为 5 秒，设为 `0` 可关闭对应时限，省略秒数可查询。手动和自动分配的 AI 都受时限约束，从借用 AI 起按每秒 20 游戏刻计时，更换 AI 来源和重新加载区块不会重置计时。到期后实体恢复原版行为，重洗不会再次给它分配 AI，仍可手动重新分配。

`/aiswap rule skipSpawnedObjectAI <true|false>` 独立控制新实体的自动分配，默认开启。开启时，投掷物或掉落物用借来的 AI 产生新的投掷物或掉落物，新实体跳过自动分配，防止反复增殖。关闭时，之后生成的实体按随机模式及其规则参与分配。两项 AI 时限均设为 `0` 时也可使用此开关。

| 命令 | 随机替换规则 |
| --- | --- |
| `/aiswap rule randomMode off` | 关闭随机替换并恢复自动分配过的实体。默认关闭。 |
| `/aiswap rule randomMode swap` | 将 AI 来源类型随机配对，每对互换 AI。来源类型为奇数时，落单类型使用原生 AI。 |
| `/aiswap rule randomMode shuffle` | 每种实体从全部 AI 来源中等概率抽取，可以抽到自身或与其他类型抽到同一个来源。 |
| `/aiswap rule reroll` | 按当前模式重新抽取 AI。随机替换关闭时，直接开启重洗模式。 |
| `/aiswap rule rerollDays <天数>` | 随机模式启用时，每隔指定游戏日数自动执行一次重洗。设为 `0` 可关闭，默认关闭。 |
| `/aiswap rule includeNoAI <true\|false>` | 让没有可用原生 AI 的实体也参与抽取。两个随机模式都从全部 AI 来源中等概率为这些实体抽取。默认关闭。 |
| `/aiswap rule splitItems <true\|false>` | 按物品 ID 为掉落物抽取，例如圆石和泥土各抽一次。需要开启 `includeNoAI`，默认关闭。 |
| `/aiswap rule perEntity <true\|false>` | 每个实体按 UUID 独立抽取，两种模式都用等概率抽签。默认关闭。 |

随机分配由世界种子和重洗次数决定，存档重载后会沿用同一轮结果。规则变更和重洗会更新已加载实体，之后生成或载入的实体也会使用当前结果。手动选择 AI 优先于自动分配。在随机模式下手动恢复原生 AI 后，该实体会保留手动选择。玩家、多部件实体的子部件和带 `NoAI` 标记的生物不参与。

定时重洗按主世界昼夜时钟计时，一个游戏日为 24,000 刻。睡觉和向前调时间会推进计时，时钟暂停时计时也暂停。启用定时重洗、启用随机模式、修改间隔或手动重洗会重新计时。计时进度随世界保存。

`/aiswap rule randomAggroChance <0–100>` 设置随机仇恨的百分比，例如 `/aiswap rule randomAggroChance 25`。每个能运行生物 AI 的实体按 UUID 独立抽取，重新加载后结果相同。抽中的实体会在空闲时选取 16 格内最近的可见可攻击目标，包括可攻击的玩家和其他生物。盟友和主人会被跳过。是否攻击以及采用哪种攻击方式由实体当前的 AI 决定。

随机仇恨适用于原生和借用的生物 AI，独立于随机替换模式。概率默认 `0`，设回 `0` 会解除此规则指定的目标，省略概率可查询。设置随世界保存。

| 命令 | 作用 |
| --- | --- |
| `/aiswap rule entityBlacklist add minecraft:creeper` | 让苦力怕跳过自动替换。苦力怕的 AI 仍可分给其他实体。 |
| `/aiswap rule aiBlacklist add minecraft:creeper` | 从自动分配中排除苦力怕 AI。苦力怕本身仍可获得其他 AI。 |
| `/aiswap rule override set minecraft:cow minecraft:zombie` | 让牛固定使用僵尸 AI，优先于按类型、按物品和逐实体抽取。 |
| `/aiswap rule override set *mob minecraft:zombie` | 让所有可接管的生物（包括模组生物）使用僵尸 AI。 |
| `/aiswap rule override set * minecraft:zombie` | 让所有可接管的实体使用僵尸 AI，包括掉落物和投射物。 |

在 `/aiswap rule` 后用 `entityBlacklist remove <实体ID>`、`aiBlacklist remove <AI来源ID>` 或 `override remove <实体ID、*mob 或 *>` 移除规则。三个子命令都支持 `list`。改动会更新已加载的实体，规则随世界保存。覆盖优先级从高到低为实体 ID、`*mob`、`*`。黑名单优先于覆盖规则。覆盖规则可为没有原生 AI 的类型固定一个 AI，无需开启 `includeNoAI`。有可用原生 AI 的类型也可用自身作来源来保留原生 AI。关闭随机模式会停用这些自动规则。

对换模式会在其余可同时作为宿主和来源的类型间重新配对。仍能作宿主但其 AI 已被禁用的类型会从允许的 AI 池中抽取。某条覆盖规则的 AI 来源被禁用时，会尝试优先级更低的覆盖规则，再用随机分配。解除限制后覆盖规则重新生效。

AI 来源随宿主存档，区块重新加载后会重新创建运行中的 AI。遇到运行异常时，服务端日志记录异常并恢复该个体的原生 AI。

## 构建

使用 JDK 25，在仓库根目录执行以下命令。

```bash
(cd versions/26.1.2 && ./gradlew build)
(cd versions/26.3 && ./gradlew build)
(cd versions/26.3-Fabric && ./gradlew build)
```

在 Windows 命令提示符或 PowerShell 中，可进入对应版本目录后执行 `.\gradlew.bat build`。每个工程会在自己的 `build/libs/` 下生成 `aiswap-<加载器>-<Minecraft 版本>-<Mod 版本>.jar`，Fabric 版产物为 `aiswap-fabric-26.3-1.3.2.jar`。开发时也可在版本目录内执行 `./gradlew runClient` 或 `./gradlew runServer`。

`versions/` 下的每个工程各自维护 Gradle Wrapper、加载器配置、版本源码和 Mixin。三个工程共同编译 `common/src/main/java` 中的随机分配逻辑，并打包 `common/src/main/resources` 中的语言文件。注册表 ID、按种子抽取及存档读写由版本工程负责。GitHub Actions 会为每个版本与加载器组合单独构建并上传 JAR。

Fabric 26.3 版已同步上游 26.3 的区块更新期间延迟清理、隐藏 AI 来源实体的传送限制与区块诊断。诊断默认开启，可添加 JVM 参数 `-Daiswap.chunkDiagnostics=false` 关闭。

安装 Lithium 或 C2ME 时，Fabric 版会跳过依赖原版区块方法内部结构的诊断 Mixin，避免与这些模组改写的代码冲突。AI 延迟清理、传送限制和分配诊断继续生效。设置 `-Daiswap.chunkDiagnostics=false` 也会在加载阶段跳过这些内部诊断 Mixin。

## 许可证

AISwap 源代码采用 [Mozilla Public License 2.0](LICENSE)（`MPL-2.0`）。NeoForged MDK 模板文件的 MIT 许可证见 [TEMPLATE_LICENSE.txt](TEMPLATE_LICENSE.txt)。
