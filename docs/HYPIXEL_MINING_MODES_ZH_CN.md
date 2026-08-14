# InfNetwork BlockRegen：Hypixel 风格矿区使用教程

本分支基于 BlockRegen 3.33.1，给有 `Min`/`Max` 边界的区域增加了两种恢复模式：

| 模式 | 效果 | 适合场景 |
| --- | --- | --- |
| `FIXED` | 方块先变成 `replace-block`，倒计时结束后在原坐标恢复 | 矮人矿山式固定矿点 |
| `RANDOM` | 原坐标保留 `replace-block`，倒计时结束后在同一区域的随机合格方块上恢复 | 普通矿区随机补矿 |

`RANDOM` 还可以开启可连续开采的枯竭链：`矿石 → 石头 → 圆石 → 基岩 → 石头`。矿石随机补给与基岩恢复分别计时，互不覆盖。

旧版 `Regions.yml` 没有 `Respawn-Mode` 时会自动使用 `FIXED`；`Depletion-Chain.Enabled` 默认为 `false`，升级不会改变现有矿区行为。

## 一、安装或升级

1. 完整停止服务器，不要在运行中替换 JAR。
2. 备份以下内容：
   - `plugins/BlockRegen-*.jar`
   - `plugins/BlockRegen/`
3. 删除旧 BlockRegen JAR，只保留一个新版 JAR，避免插件重复加载。
4. 把构建产物放进 `plugins/`，然后启动服务器。
5. 确认控制台没有配置解析错误，并执行 `/br regions` 检查区域。

从源码构建：

```shell
mvn clean package
```

构建产物位于 `blockregen-plugin/target/BlockRegen-<版本>.jar`。项目要求 Java 8 或更高版本；服务器本身仍应使用其对应 Paper 版本要求的 Java。

## 二、创建一个有边界的矿区

先确认 `plugins/BlockRegen/Settings.yml` 中启用了区域：

```yaml
Use-Regions: true
```

如果安装了 WorldEdit：

1. 用 WorldEdit 选区工具选择矿区两个角。
2. 执行 `/br region set normal_mine`。

如果没有安装 WorldEdit：

1. 执行 `/br tools`。
2. 使用 BlockRegen 木斧左键选择第一点、右键选择第二点。
3. 执行 `/br region set normal_mine`。

`RANDOM` 只能用于这种有 `Min`/`Max` 的有限区域。使用 `/br region world ...` 创建的全世界区域会继续原位恢复。

## 三、方案一：普通矿区随机补矿

### 1. 配置可开采矿石

编辑 `plugins/BlockRegen/Blocklist.yml`：

```yaml
Blocks:
  normal_coal:
    target-material: COAL_ORE
    replace-block: STONE
    regen-delay: 5
    natural-break: true
    drop-naturally: false

  normal_iron:
    target-material: IRON_ORE
    replace-block: STONE
    regen-delay: 7
    natural-break: true
    drop-naturally: false
```

这里没有写 `regenerate-into`，因此煤矿仍恢复成煤矿，铁矿仍恢复成铁矿。`drop-naturally: false` 会优先把掉落物放进玩家背包。

### 2. 把区域改成 RANDOM

编辑 `plugins/BlockRegen/Regions.yml` 中刚创建的区域：

```yaml
Regions:
  normal_mine:
    Min: 'world;-120;60;-120'
    Max: 'world;-100;75;-100'
    All: false
    Presets:
      - normal_coal
      - normal_iron
    Priority: 10
    Disable-Other-Break: true
    Respawn-Mode: RANDOM
    Random-Respawn:
      Eligible-Blocks:
        - STONE
      Attempts: 256
      Allow-Origin: false
    Depletion-Chain:
      Enabled: true
      Base-Block: STONE
      Worn-Block: COBBLESTONE
      Exhausted-Block: BEDROCK
      Reset-Delay: 5
```

执行：

```text
/br reload
/br regions
```

现在同一个格子可以连续开采：

1. 挖掉煤矿后，原位置变成石头，同时建立一笔“待补回煤矿”。
2. 继续挖石头，它会变成圆石；继续挖圆石，它会变成基岩。
3. 基岩经过 `Reset-Delay` 后回到石头。
4. 煤矿自己的 `regen-delay` 到期后，会在区域内另一块合格石头上随机补回；如果暂时没有石头，插件每秒重试，不会覆盖圆石或基岩。

铁矿同理。一次矿石开采只会补回一个资源，不会凭空增加矿石总量，所以需要先在矿区内放置初始矿石。石头和圆石阶段保留原版掉落行为。

### RANDOM 参数说明

- `Eligible-Blocks`：允许被新矿石覆盖的“底材”，不是要生成的矿石列表。建议明确填写，避免覆盖建筑方块。
- 不填写 `Eligible-Blocks`：使用当前预设实际选中的 `replace-block` 作为底材。若 `replace-block` 未配置，它默认为空气，因此随机矿区强烈建议明确配置这两项。
- `Attempts`：每次恢复最多尝试的随机坐标数量，范围 `1-10000`，默认 `128`。矿区很大或合格底材很稀少时可提高到 `256` 或 `512`，不要无意义地设为 `10000`。
- `Allow-Origin: false`：正常随机搜索时不选择刚挖的位置。枯竭链关闭时，搜索失败会安全回退到原位置；枯竭链开启时会保留待补矿进程并每秒重试，防止覆盖圆石或基岩。
- 随机搜索不会为了找矿点强制加载远处区块，也不会覆盖另一个正在恢复的方块或更高优先级区域。
- `regen-delay` 建议至少为 `1` 秒；设为 `0` 时方块会立即恢复，通常看不到随机补矿过程。

### 枯竭链参数说明

- `Enabled`：只有同时使用 `Respawn-Mode: RANDOM` 时才会生效。
- `Base-Block`：矿石挖完后的基础底材，同时也是基岩最终恢复的方块；对应示例中的石头。
- `Worn-Block`：挖掉基础底材后出现的第二阶段；对应圆石。
- `Exhausted-Block`：挖掉第二阶段后出现的不可开采阶段；建议使用基岩。
- `Reset-Delay`：枯竭方块恢复为 `Base-Block` 的秒数，范围 `1-86400`，默认 `5`。
- 三种材料必须互不相同。材料名无效或重复时，控制台会警告并使用安全默认值或停用枯竭链。
- 枯竭链会优先处理区域内的基础底材与第二阶段，即使 `Disable-Other-Break: true` 也可以继续开采；区域权限、方块权限和领地保护仍然生效。

## 四、方案二：矮人矿山式固定矿点

编辑 `Blocklist.yml`，把占位方块设为基岩：

```yaml
Blocks:
  dwarven_coal:
    target-material: COAL_ORE
    replace-block: BEDROCK
    regen-delay: 5
    natural-break: true
    drop-naturally: false

  dwarven_iron:
    target-material: IRON_ORE
    replace-block: BEDROCK
    regen-delay: 8
    natural-break: true
    drop-naturally: false
```

对应区域使用 `FIXED`：

```yaml
Regions:
  dwarven_mine:
    Min: 'world;-80;60;-80'
    Max: 'world;-60;75;-60'
    All: false
    Presets:
      - dwarven_coal
      - dwarven_iron
    Priority: 10
    Disable-Other-Break: true
    Respawn-Mode: FIXED
```

玩家挖掉矿石后，原位置立即显示基岩；倒计时结束后，同一种矿石在同一个坐标恢复。这就是固定矿点模式。`FIXED` 下不需要配置 `Random-Respawn`。

## 五、固定矿点使用随机矿石池（可选）

BlockRegen 原有的 `regenerate-into` 权重可以和 `FIXED` 配合：

```yaml
Blocks:
  dwarven_pool:
    target-material: COAL_ORE;IRON_ORE;STONE
    replace-block: BEDROCK
    regenerate-into: COAL_ORE:20;IRON_ORE:10;STONE
    regen-delay: 5
    natural-break: true
    drop-naturally: false
```

这里未写概率的 `STONE` 自动获得剩余的 `70%`。每个固定矿点恢复时会得到 `20%` 煤矿、`10%` 铁矿、`70%` 石头。

## 六、验证清单

### RANDOM

1. `/br regions` 显示 `Respawn mode: RANDOM`，并显示候选底材和尝试次数。
2. 开启枯竭链时还显示 `STONE -> COBBLESTONE -> BEDROCK` 和恢复秒数。
3. 挖掉矿石后原位置变成石头；继续挖后依次变成圆石、基岩。
4. 基岩在 `Reset-Delay` 后变回石头。
5. 矿石倒计时结束后，同一区域另一块合格石头变成矿石。
6. 矿石总数在完成一次恢复后保持不变。

### FIXED

1. `/br regions` 显示 `Respawn mode: FIXED`。
2. 挖掉矿石后原位置变成基岩。
3. 倒计时结束后矿石在原坐标恢复。

最后还应测试：背包已满、服务器在倒计时中正常重启、WorldGuard 保护、创造模式绕过以及两个重叠区域的优先级。

## 七、常见问题

### RANDOM 总是回到原位置，或矿石迟迟没有补回

通常是随机搜索没有找到候选格：

- `Eligible-Blocks` 与矿区实际底材不一致；
- 合格方块太少，适当提高 `Attempts`；
- 候选所在区块没有加载；
- 候选坐标属于更高优先级的重叠区域；
- 区域只有一个格，且 `Allow-Origin` 为 `false`。

枯竭链开启时不会回退覆盖原位置，而会继续等待；如果矿区所有格子都是圆石或基岩，需等待至少一格恢复成石头。

可使用 `/br check` 后点击方块，确认 BlockRegen 识别到的准确材质名称。

### 石头不能继续挖成圆石

检查 `/br regions` 是否显示 `Depletion chain`。还要确认区域同时配置了 `Respawn-Mode: RANDOM` 和 `Depletion-Chain.Enabled: true`，并且玩家具有 `blockregen.block.STONE`、`blockregen.block.COBBLESTONE` 以及区域权限。

### 配置后完全不能挖

检查：

- `Use-Regions: true`；
- 区域的 `Presets` 名称与 `Blocklist.yml` 键名完全一致；
- 玩家拥有 `blockregen.region.<区域名>`、`blockregen.preset.<预设名>` 与相应方块权限；
- WorldGuard、Residence、Towny 或 GriefPrevention 没有拒绝本次破坏；
- 玩家是否处于启用了 `Bypass-In-Creative` 的创造模式。

### 哪些修改可以 `/br reload`

`Blocklist.yml` 以及本分支新增的 `Respawn-Mode`、`Random-Respawn`、`Depletion-Chain` 可以通过 `/br reload` 应用。手工修改区域的 `Min`、`Max` 或 `Presets` 后建议完整重启；预设增删也可以优先使用 `/br region add/remove` 命令。

## 八、回滚

1. 停止服务器。
2. 恢复备份的旧 JAR 和 `plugins/BlockRegen/`。
3. 确认 `plugins/` 中只剩一个 BlockRegen JAR。
4. 启动并验证矿区。

本功能没有改变 `Data.json` 的格式；待恢复的基岩计时单独保存在 `plugins/BlockRegen/DepletionData.json`。回滚旧版前应恢复整个配置目录备份，避免遗留新版状态文件。
