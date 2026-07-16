# 动态实体通用导入导出统一设计

- 日期：2026-05-26
- 范围：`xiaohe-admin`、`xiaohe-system`、数据库元数据表
- 目标：以前端现有导入导出流程为准，将后端动态实体导入导出统一到 `entityKey` 驱动链路，支持按业务配置的多子表导入导出

## 1. 背景

当前项目的动态实体 CRUD 已经基本统一到：

- `entity_config`：`entityKey -> tableName`
- `field_config`：字段元数据、字段类型、筛选、排序、可见性
- `FieldConfigController + DynamicEntityDataServiceImpl`：动态列表、详情、增删改

但导入导出仍然存在单独实现，且与前端现有协议不一致：

- 前端调用 `/system/dynamic/excel/...`
- 后端当前实现是 `/system/dynamicExcel/...`
- 前端导入会提交 `mappings`
- 后端当前未消费 `mappings`
- 前端 `children` 传递 `entityKey + relationField`
- 后端当前 `children` 仍要求物理表名和物理列名
- `dict` 和下拉实体字段在模板中还没有统一的可选项下载与 Excel 下拉能力

这会导致动态 CRUD 和动态导入导出形成两套元数据规则，前后端流程无法真正统一。

## 2. 目标

本次设计目标如下：

1. 保持前端现有导入导出协议不变，以前端为主完成后端兼容
2. 所有动态实体导入导出都通过 `entityKey` 驱动
3. 导入导出字段规则与动态 CRUD 使用同一套元数据
4. 支持按业务配置的主表 + 多子表模板、导出、导入
5. 导入 `create / update / upsert` 的权限和归属判定以当前登录账号为主
6. 保留旧接口一段时间做兼容，避免已有调用中断
7. 为 `dict` 和下拉实体字段生成可下载、可选择的模板选项

## 3. 非目标

本次不包含以下内容：

1. 不重做前端导入弹窗交互
2. 不改造普通静态 CRUD Controller 的导入导出
3. 不把主子表关系硬塞进 `field_config`
4. 不引入复杂工作流、审批流或异步任务队列

## 4. 总体方案

### 4.1 对外协议统一

正式支持以下接口：

- `GET /system/dynamic/excel/export/{entityKey}`
- `GET /system/dynamic/excel/template/{entityKey}`
- `POST /system/dynamic/excel/import/{entityKey}`

兼容保留以下旧接口：

- `GET /system/dynamicExcel/export/{entityKey}`
- `GET /system/dynamicExcel/template/{entityKey}`
- `POST /system/dynamicExcel/import/{entityKey}`

兼容策略：

- 旧接口保留路由
- 旧接口内部直接转发到新服务实现
- 后端不再维护两套导入导出逻辑

### 4.2 元数据职责统一

- `entity_config`：实体本身元数据
- `field_config`：字段元数据
- `entity_relation_config`：主子表关系元数据

原则：

- 表级关系放在实体关系表中
- 字段显示与字段写入规则仍由 `field_config` 负责
- 物理表名、主键列、可写字段、导出字段均由后端根据元数据解析
- `dict` 和下拉实体字段的选项来源、展示字段、取值字段也由元数据驱动

### 4.3 枚举型字段统一策略

本次将以下两类字段统一视为“枚举型可选项字段”：

1. `field_type = dict`
2. `select_entity_key` 非空的下拉实体字段

两者在模板行为上保持一致：

- 自动生成选项 sheet
- 主表/子表 sheet 中对应列提供 Excel 下拉选择
- 导入时允许用户填“真实值”或“展示值”

两者差异：

- `dict` 的选项来源固定为字典数据
- 下拉实体字段的选项来源为另一动态实体，且 `label/value` 字段必须配置，不能假定固定列名

## 5. 数据库设计

### 5.1 新增表：`entity_relation_config`

建议字段：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | bigint | 主键 |
| `parent_entity_key` | varchar | 主实体 `entityKey` |
| `child_entity_key` | varchar | 子实体 `entityKey` |
| `parent_field_key` | varchar | 主表关联字段 |
| `child_field_key` | varchar | 子表关联字段 |
| `sheet_name` | varchar | Excel sheet 名，可空 |
| `sort` | int | 子表顺序 |
| `is_enabled` | tinyint | 是否启用 |
| `created_by` | bigint | 创建人 |
| `created_time` | bigint | 创建时间 |
| `updated_by` | bigint | 更新人 |
| `updated_time` | bigint | 更新时间 |

约束建议：

- 唯一索引：`(parent_entity_key, child_entity_key, child_field_key)`
- `parent_entity_key`、`child_entity_key` 必须存在于 `entity_config`
- `parent_field_key` 必须存在于父实体对应物理表
- `child_field_key` 必须存在于子实体对应物理表

### 5.2 为什么不放到 `field_config`

原因：

1. `field_config` 是字段级配置，不适合承载实体间关系
2. 一个子表关系往往涉及父实体、子实体、父字段、子字段四元关系
3. 导入导出模板、批量导出、多 sheet 生成都更适合按实体关系读取

### 5.3 扩展 `field_config`：下拉实体 label/value 元数据

为支持“下拉实体字段和字典一样可作为模板选项字段”，需要扩展 `field_config`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `select_value_field` | varchar | 下拉实体选项真实值字段 |
| `select_label_field` | varchar | 下拉实体选项展示文本字段 |

适用规则：

- 当 `select_entity_key` 非空时，可配置 `select_value_field` 和 `select_label_field`
- 两者都必须是 `select_entity_key` 对应实体物理表中存在的字段
- 若未配置，则该字段不能生成“可选项模板”，并在模板下载时直接报错，避免生成不可用模板

原因：

- 下拉实体字段不同于字典字段，它的 `label/value` 不固定
- 仅靠 `select_entity_key` 无法推断模板该显示哪一列、回填哪一列
- 必须显式配置，才能保证导入模板、导入解析、导出展示一致

## 6. 接口协议

### 6.1 导出

`GET /system/dynamic/excel/export/{entityKey}`

请求参数：

- `children`：可选。前端可继续传递关系上下文，但后端以数据库关系配置为主；若传入则仅用于关系过滤或排序补充，不允许传物理表名

行为：

- 导出主表 sheet
- 如果当前实体配置了子表关系，则一并导出子表 sheet
- 多个子表时按 `entity_relation_config.sort` 顺序输出
- 对于 `dict` 和下拉实体字段，可选择同时导出真实值列与展示值列，避免再次导入时信息丢失

### 6.2 模板下载

`GET /system/dynamic/excel/template/{entityKey}`

行为：

- 生成主表模板 sheet
- 若有子表关系，同时生成子表模板 sheet
- 模板包含主键列、审计列、业务字段列
- 为 `dict` 和下拉实体字段生成选项 sheet，并在数据 sheet 中配置 Excel 下拉校验

### 6.3 导入

`POST /system/dynamic/excel/import/{entityKey}`

表单字段：

- `file`：Excel 文件
- `mode`：`create` / `update` / `upsert`
- `mappings`：前端列映射，格式为数组
- `children`：可选，前端子表上下文

`mappings` 结构按前端现有协议：

```json
[
  {
    "targetField": "userName",
    "sourceColumn": "用户名",
    "duplicateCheck": false
  }
]
```

后端规则：

- 后端必须消费 `mappings`
- 若未传 `mappings`，允许回退到表头自动匹配
- 自动匹配优先级：
  1. `fieldName`
  2. `fieldKey`
  3. `camelCase(fieldKey)`
- 对于字典和下拉实体字段，若用户填的是展示值，后端需尝试解析为真实值后再入库

## 7. 导入导出行为规则

### 7.1 模板规则

- 主表生成 1 个 sheet
- 每个启用的子表关系生成 1 个子 sheet
- 每个 `dict` 字段生成对应选项 sheet
- 每个配置完整的下拉实体字段生成对应选项 sheet
- 列顺序：
  1. 主键列
  2. 业务字段，按 `field_config.sort`
  3. 审计字段
- 表头名优先取 `field_name`
- 没有 `field_name` 时回退 `field_key`

补充规则：

- 选项 sheet 可隐藏，但必须真实存在于 workbook 中
- 数据 sheet 中对应列使用 Excel data validation 绑定选项范围
- 字典 sheet 至少包含 `value`、`label`
- 下拉实体 sheet 至少包含 `value`、`label`，其来源由 `select_value_field`、`select_label_field` 决定

### 7.2 导出规则

- 主表数据按当前 `entityKey` 查询
- 导出字段来自该实体 `field_config`
- 子表按关系配置查询
- 若主表导出多行，则子表导出所有命中的关联记录
- 每个 sheet 使用自己的字段配置生成表头和单元格格式

对于枚举型字段：

- `dict` 字段默认导出真实值
- 如需要更好的可读性，可增加展示值列或在单元格中输出展示值
- 下拉实体字段默认导出 `value`
- 若配置了 `select_label_field`，建议同步导出展示值列，列名可采用 `{字段名}Label`

### 7.3 导入总流程

1. 解析 Excel workbook
2. 解析主表 sheet
3. 校验 `mappings` 与字段配置
4. 预加载字典和下拉实体选项映射
5. 导入主表
6. 建立主表主键或关联键映射
7. 导入各子表 sheet，并自动回填父子关系
8. 汇总成功、失败、错误详情

### 7.4 多子表规则

- 是否启用多子表由业务决定
- 只要关系表中存在启用记录，就必须支持
- 同一主实体可配置多个子实体
- 子表 sheet 名优先取 `sheet_name`，为空则取 `child_entity_key`

### 7.5 审计字段规则

导入新增时：

- 自动写入当前登录账号到创建人/更新人相关字段
- 自动写入创建时间/更新时间

导入更新时：

- 自动刷新更新人/更新时间
- 不允许通过 Excel 覆盖审计归属字段

### 7.5A 字典与下拉实体字段规则

#### 字典字段

- 通过 `dict_code` 查询选项
- 模板中生成字典选项 sheet
- 导入时允许填写：
  - 字典值 `dictValue`
  - 字典标签 `dictLabel`
- 若标签匹配到多个值，按失败处理，不允许猜测

#### 下拉实体字段

- 通过 `select_entity_key` 确定选项实体
- 通过 `select_value_field` 取真实值
- 通过 `select_label_field` 取展示值
- 模板中生成实体选项 sheet
- 导入时允许填写：
  - 真实值字段内容
  - 展示字段内容
- 若展示字段对应多个真实值，按失败处理，不允许猜测
- 若 `select_entity_key` 已配置但 `select_value_field` 或 `select_label_field` 缺失，模板下载和导入都应失败并提示配置不完整

### 7.6 账号归属规则

导入 `update` 和 `upsert` 必须基于当前账号做归属校验。

归属字段判定顺序：

1. `created_by`
2. `createdBy`
3. `create_by`

实际实现时：

- 只对物理表真实存在的字段生效
- 优先按 `Long` 型用户 id 判断
- 若表不存在任何可识别的归属字段，则默认不允许 `update` / `upsert` 导入

### 7.7 `create` / `update` / `upsert`

#### `create`

- 仅新增
- 若 Excel 中包含主键列，仅作读取，不按主键更新已有数据
- 审计归属统一写当前登录账号

#### `update`

- 仅更新
- 必须提供主键
- 必须先命中记录
- 必须通过当前账号归属校验
- 校验未通过则该行失败

#### `upsert`

- 有主键且记录存在：按 `update` 规则更新
- 有主键但记录不存在：按 `create` 规则新增
- 无主键：按 `create` 规则新增
- 记录存在但不属于当前账号：失败，不允许覆盖

## 8. 子表导入规则

### 8.1 关系来源

子表关系以 `entity_relation_config` 为准。

前端传递的 `children` 只作为上下文补充，不作为物理表和物理列来源。

### 8.2 关联回填

子表导入时：

- 根据关系配置拿到 `parent_field_key` 和 `child_field_key`
- 从主表导入结果中获取父字段值
- 自动回填到子表对应字段

若父子表 sheet 之间需要按 Excel 行建立映射，则采用以下规则：

1. 优先按主键列或关系字段显式匹配
2. 若模板约定为一主记录对应一批子记录，则按父键值聚合
3. 不允许依赖物理表名或前端自由传表结构

## 9. 后端实现设计

### 9.1 控制器

新增或调整控制器：

- `DynamicExcelController`
  - 路由调整为 `/system/dynamic/excel`
  - 保留旧兼容路由 `/system/dynamicExcel`

接口权限：

- 导出：`@PreAuthorize("@ss.hasEntityPermi(#entityKey, 'export')")`
- 模板：`@PreAuthorize("@ss.hasEntityPermi(#entityKey, 'import')")`
- 导入：`@PreAuthorize("@ss.hasEntityPermi(#entityKey, 'import')")`

### 9.2 服务拆分

建议拆分职责：

- `DynamicExcelService`
  - 编排导入导出主流程
- `DynamicEntityDataService`
  - 继续负责动态实体读写、字段白名单、审计字段处理
- `EntityRelationConfigService`
  - 负责主子表关系查询和校验
- `DynamicOptionResolver` 或等价 helper
  - 负责字典选项、下拉实体选项、label/value 映射解析

### 9.3 复用现有动态实体能力

必须复用：

- `entity_config` 解析
- `field_config` 可读/可写字段白名单
- 主键解析
- 时间字段规范化
- 审计字段自动填充

新增能力：

- 根据 `field_config` 解析模板下拉选项
- 根据 `dict_code` 解析字典值/标签映射
- 根据 `select_entity_key + select_value_field + select_label_field` 解析实体下拉值/标签映射

避免继续保留“导入导出自己一套写入逻辑，动态 CRUD 自己一套写入逻辑”的分叉状态。

## 10. 错误处理与返回结构

返回保持前端可直接消费：

```json
{
  "success": 10,
  "fail": 2,
  "errors": [
    "Sheet user Row 3: Missing primary key value",
    "Sheet userProfile Row 5: Record does not belong to current user"
  ]
}
```

要求：

- 一行失败不影响其他行继续处理
- 多 sheet 错误必须包含 `sheetName + 行号`
- 非法字段、非法关系、无权限更新、找不到主键都要给出明确错误

## 11. 测试策略

### 11.1 单元/服务测试

覆盖：

1. `mappings` 正确映射列到字段
2. 无 `mappings` 的自动表头匹配
3. 字典字段模板选项生成
4. 下拉实体字段模板选项生成
5. 展示值反查真实值
6. 主子表关系解析
7. 当前账号归属校验
8. `create / update / upsert` 三种模式
9. 多 sheet 错误汇总

### 11.2 集成验证

至少验证：

1. 主表模板下载成功
2. 字典字段模板带下拉选项成功
3. 下拉实体字段模板带下拉选项成功
4. 主表 + 子表模板下载成功
5. 主表导出成功
6. 主表 + 多子表导出成功
7. 仅主表导入成功
8. 含子表导入成功
9. 非当前账号记录更新被拒绝

## 12. 迁移与兼容

迁移顺序建议：

1. 新增 `entity_relation_config`
2. 后端支持新路由 `/system/dynamic/excel/...`
3. 旧路由转发到新实现
4. 补齐关系配置数据
5. 前端继续按现有协议调用，无需改造核心交互

## 13. 风险与约束

1. 没有归属字段的实体不适合开放 `update` / `upsert` 导入
2. 子表导入依赖关系配置完整性，配置缺失时必须失败而不是猜测
3. 主键列、审计列虽然出现在模板中，但审计归属字段不能允许用户任意覆盖
4. 旧动态 Excel 逻辑如果继续保留独立分支，会再次产生规则漂移，必须统一归口
5. 下拉实体字段若未配置 `label/value` 字段，将无法生成可用模板，必须在元数据层拦截
6. 展示值反查真实值时若存在重复命中，必须失败，不能静默选择其中一条

## 14. 最终决策摘要

已确认的决策：

1. 以前端现有协议为主改造后端
2. 导入导出全部通过 `entityKey` 驱动
3. 是否有多子表按业务决定，只要配置了就必须支持
4. 模板包含主键列、审计列、子表 sheet
5. 导入 `create / update / upsert` 的判定和归属校验以当前账号为主
6. 子表关系单独落表，不放入 `field_config`
7. `dict` 和下拉实体字段都要提供可下载、可选择的模板选项
8. 下拉实体字段必须额外配置 `select_label_field` 和 `select_value_field`
