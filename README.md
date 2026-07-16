# springbootdom

基于 Spring Boot + Vue 的企业级快速开发平台，核心亮点是**实体配置驱动开发**——新建一张数据库表，配置两行元数据即可获得完整 CRUD 前后端，无需写一行 Java 业务代码。

---

## 实体快速开发

### 核心理念

传统 CRUD 开发需要：Controller → Service → Mapper → XML → Vue 页面 → API 调用。重复劳动多。

本系统的方案：**配置两张元数据表，框架自动接管所有 CRUD**。

```
建表 → 插入 entity_config + field_config → 前端自动生成表格/表单/筛选/导出
```

### 架构

```
entity_config（实体注册）   →  表名、实体名、排序
field_config （字段配置）   →  字段类型、是否搜索、宽度、字典关联、下拉实体

DynamicEntityDataServiceImpl →  通用 CRUD（白名单校验、SQL 注入防护）
FieldConfigController       →  统一 API 网关（/system/fieldConfig/...）

前端
registry.ts                 →  import.meta.glob 自动发现模块
MultiviewShell              →  元数据驱动表格视图（筛选/排序/分页/导出）
GenericEntityForm           →  零代码表单（根据 field_type 渲染控件）
```

### 三步接入

**Step 1 — 建表**

```sql
CREATE TABLE my_module (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    status      VARCHAR(32) DEFAULT '0',
    sort        INT DEFAULT 0,
    remark      VARCHAR(500),
    created_by  VARCHAR(64),
    created_time DATETIME,
    updated_by  VARCHAR(64),
    updated_time DATETIME
);
```

**Step 2 — 注册实体和字段**

```sql
-- 注册实体
INSERT INTO entity_config (entity_key, entity_name, table_name, sort)
VALUES ('myModule', '我的模块', 'my_module', 10);

-- 配置字段
INSERT INTO field_config (entity_key, field_key, field_name, field_type, sort, is_fuzzy_search, is_visible) VALUES
('myModule', 'name',         '名称',     'input',    1, 1, 1),
('myModule', 'status',       '状态',     'dict',     2, 0, 1),
('myModule', 'sort',         '排序',     'number',   3, 0, 1),
('myModule', 'remark',       '备注',     'textarea', 4, 0, 1),
('myModule', 'created_time', '创建时间', 'datetime', 5, 0, 1),
('myModule', 'updated_time', '修改时间', 'datetime', 6, 0, 1),
('myModule', 'created_by',   '创建人',   'by',       7, 0, 1),
('myModule', 'updated_by',   '修改人',   'by',       8, 0, 1);
```

**Step 3 — 前端模块文件（最少 3 行）**

```typescript
// xiaoheDOM/src/features/entities/myModule/module.ts
import { createEntityModule } from '@/features/entities/_shared/create-entity-module';
export default createEntityModule({ entityKey: 'myModule' });
```

完成。访问 `/multiview/myModule` 即可看到带筛选、排序、分页、增删改查的完整管理页面。

### field_type 支持的类型

| field_type | 渲染控件 | 说明 |
|---|---|---|
| `input` | `<el-input>` | 文本输入，支持模糊搜索 |
| `number` | `<el-input-number>` | 数字输入 |
| `textarea` | `<el-textarea>` | 多行文本 |
| `date` | `<el-date-picker type="date">` | 日期选择 |
| `datetime` | `<el-date-picker type="datetime">` | 日期时间选择 |
| `select` | `<AsyncSelect>` | 下拉选择，配合 `select_entity_key` 或 `dict_code` |
| `dict` | 字典标签渲染 | 配合 `dict_code` 关联字典表 |
| `switch` | `<el-switch>` | 开关 |
| `file` | 文件上传 | 配合 `field_role='fileInfo'` |
| `by` | 用户头像+姓名 | 配合 `field_role='createUser'/'updateUser'` |

### 安全机制

- **列名白名单**：写入前将所有列名与 `field_config.field_key` 交叉验证，未知列拒绝
- **表名白名单**：表名只能来自 `entity_config.table_name`，不接受外部输入
- **SQL 注入防护**：所有动态 SQL 通过 `Pattern.compile("^[a-zA-Z0-9_]+$")` 校验
- **审计字段自动管理**：`created_by`/`created_time`/`updated_by`/`updated_time` 由后端自动填充

### field_config 字段说明

| 字段 | 说明 |
|---|---|
| `entity_key` | 所属实体标识 |
| `field_key` | 字段标识，**必须与物理列名一致** |
| `field_name` | 前端表头显示名称 |
| `field_type` | 渲染类型（见上表） |
| `field_role` | 语义角色：`createUser`/`updateUser`/`fileInfo` |
| `dict_code` | 关联字典编码（`sys_dict_type.dict_type`） |
| `select_entity_key` | 下拉关联的目标实体 |
| `select_value_field` | 下拉 value 字段 |
| `select_label_field` | 下拉 label 字段 |
| `is_fuzzy_search` | 是否支持模糊搜索（1=是） |
| `is_visible` | 是否在列表中显示（0=隐藏） |
| `width` | 列宽（px） |
| `sort` | 列排序 |

---

## 项目模块

```
sprintboot/
├── xiaohe-admin/        # 后台管理接口
├── xiaohe-system/       # 系统核心（实体引擎、权限、字典）
├── xiaohe-chat/         # AI 客服（意图分析、规则引擎、知识库）
├── xiaohe-cms/          # 内容管理（博客、会议管理、文件）
├── xiaohe-common/       # 公共模块
├── xiaohe-framework/    # 框架层（Security、WebSocket、Token）
├── xiaohe-generator/    # 代码生成器
├── xiaohe-quartz/       # 定时任务
├── xiaohe-worker/       # Python 工作进程（RAG、语音转写）
├── xiaoheDOM/           # Vue 3 前端
├── wx/                  # 微信小程序
└── sql/                 # 数据库脚本
```

## 技术栈

| 层级 | 技术 |
|---|---|
| 后端框架 | Spring Boot 2.x、Spring Security、MyBatis |
| 认证 | JWT + Redis（支持单点登录互踢） |
| 数据库 | MySQL 5.7+、Druid 连接池 |
| 缓存 | Redis |
| 前端 | Vue 3 + TypeScript + Element Plus |
| 移动端 | uniapp（小程序 + H5） |
| 实时通信 | WebSocket（会议语音转写 + AI 客服） |
| AI 能力 | 意图分析、知识库 RAG、会议总结 |

## 系统需求

- JDK >= 1.8
- MySQL >= 5.7
- Maven >= 3.0
- Node >= 16
- Redis >= 5.0
