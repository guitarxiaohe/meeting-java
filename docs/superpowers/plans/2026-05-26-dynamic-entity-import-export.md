# 动态实体导入导出实现计划

> **给执行型代理：** 必须使用 `superpowers:subagent-driven-development`（推荐）或 `superpowers:executing-plans` 按任务逐项执行本计划。步骤使用复选框 `- [ ]` 语法跟踪。

**目标：** 以后端兼容前端现有流程为准，完成基于 `entityKey` 的动态实体通用导入导出，支持可配置子表 sheet，为 `create / update / upsert` 加上当前账号归属校验，并让字典字段与下拉实体字段都能生成可下载、可选择的模板选项。

**架构：** 新增 `entity_relation_config` 作为主子表关系元数据，并扩展 `field_config` 支持下拉实体字段的 `select_label_field` / `select_value_field`；重构动态 Excel 导入导出逻辑，使其复用动态实体已有的元数据解析、选项解析和归属校验能力；同时保留新路由 `/system/dynamic/excel/...` 和旧路由 `/system/dynamicExcel/...`，但二者统一指向同一套实现。整个改造只落在现有 `xiaohe-admin` 与 `xiaohe-system` 模块内，不额外引入新子系统。

**技术栈：** Spring Boot 2.7、MyBatis XML、Apache POI、Fastjson、Java 8、Maven

---

### 任务 1：补齐关系配置元数据与最小测试基建

**文件：**
- 新建：`sql/20260526_dynamic_entity_relation_config.sql`
- 修改：`sql/field_config_init.sql`
- 新建：`xiaohe-system/src/main/java/com/xiaohe/system/domain/EntityRelationConfig.java`
- 新建：`xiaohe-system/src/main/java/com/xiaohe/system/mapper/EntityRelationConfigMapper.java`
- 新建：`xiaohe-system/src/main/resources/mapper/system/EntityRelationConfigMapper.xml`
- 修改：`xiaohe-system/src/main/java/com/xiaohe/system/domain/FieldConfig.java`
- 修改：`xiaohe-system/src/main/resources/mapper/system/FieldConfigMapper.xml`
- 修改：`xiaohe-system/pom.xml`
- 新建：`xiaohe-system/src/test/java/com/xiaohe/system/service/impl/DynamicExcelServiceMetadataTest.java`

- [ ] **步骤 1：先写失败测试**

```java
package com.xiaohe.system.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import com.xiaohe.common.exception.ServiceException;
import com.xiaohe.system.domain.EntityRelationConfig;
import com.xiaohe.system.domain.FieldConfig;
import org.junit.jupiter.api.Test;

class DynamicExcelServiceMetadataTest
{
    @Test
    void shouldPreferConfiguredSheetName() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        EntityRelationConfig relation = new EntityRelationConfig();
        relation.setChildEntityKey("dictData");
        relation.setSheetName("字典子表");
        Method method = DynamicExcelService.class.getDeclaredMethod("resolveSheetName", EntityRelationConfig.class);
        method.setAccessible(true);
        assertEquals("字典子表", method.invoke(service, relation));
    }

    @Test
    void shouldRejectInvalidRelationConfig() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        EntityRelationConfig relation = new EntityRelationConfig();
        relation.setParentEntityKey("dict");
        relation.setChildEntityKey("dictData");
        relation.setParentFieldKey("dictType");
        relation.setChildFieldKey("");
        Method method = DynamicExcelService.class.getDeclaredMethod("validateRelationConfig", List.class);
        method.setAccessible(true);
        assertThrows(ServiceException.class, () -> method.invoke(service, Arrays.asList(relation)));
    }

    @Test
    void shouldRequireSelectLabelAndValueFieldForSelectEntity() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        FieldConfig fieldConfig = new FieldConfig();
        fieldConfig.setFieldKey("deptId");
        fieldConfig.setSelectEntityKey("dept");
        fieldConfig.setSelectLabelField("deptName");
        fieldConfig.setSelectValueField("");
        Method method = DynamicExcelService.class.getDeclaredMethod("validateOptionFieldConfig", FieldConfig.class);
        method.setAccessible(true);
        assertThrows(ServiceException.class, () -> method.invoke(service, fieldConfig));
    }
}
```

- [ ] **步骤 2：运行测试，确认当前失败**

运行：`./mvnw -pl xiaohe-system -Dtest=DynamicExcelServiceMetadataTest test`

预期：FAIL，因为 `EntityRelationConfig` 和对应 helper 方法还不存在。

- [ ] **步骤 3：补充测试依赖与关系配置元数据模型**

```xml
<!-- xiaohe-system/pom.xml -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-test</artifactId>
    <scope>test</scope>
</dependency>
```

```java
package com.xiaohe.system.domain;

import java.io.Serializable;
import lombok.Data;

@Data
public class EntityRelationConfig implements Serializable
{
    private static final long serialVersionUID = 1L;
    private Long id;
    private String parentEntityKey;
    private String childEntityKey;
    private String parentFieldKey;
    private String childFieldKey;
    private String sheetName;
    private Integer sort;
    private Integer isEnabled;
    private Long createdBy;
    private Long createdTime;
    private Long updatedBy;
    private Long updatedTime;
}
```

```java
// xiaohe-system/src/main/java/com/xiaohe/system/domain/FieldConfig.java
private String selectValueField;

private String selectLabelField;
```

```java
package com.xiaohe.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.xiaohe.system.domain.EntityRelationConfig;

public interface EntityRelationConfigMapper
{
    List<EntityRelationConfig> selectEnabledRelationsByParentEntityKey(@Param("parentEntityKey") String parentEntityKey);
}
```

```xml
<mapper namespace="com.xiaohe.system.mapper.EntityRelationConfigMapper">
    <resultMap id="EntityRelationConfigResult" type="EntityRelationConfig">
        <id property="id" column="id"/>
        <result property="parentEntityKey" column="parent_entity_key"/>
        <result property="childEntityKey" column="child_entity_key"/>
        <result property="parentFieldKey" column="parent_field_key"/>
        <result property="childFieldKey" column="child_field_key"/>
        <result property="sheetName" column="sheet_name"/>
        <result property="sort" column="sort"/>
        <result property="isEnabled" column="is_enabled"/>
        <result property="createdBy" column="created_by"/>
        <result property="createdTime" column="created_time"/>
        <result property="updatedBy" column="updated_by"/>
        <result property="updatedTime" column="updated_time"/>
    </resultMap>

    <select id="selectEnabledRelationsByParentEntityKey" resultMap="EntityRelationConfigResult">
        select id, parent_entity_key, child_entity_key, parent_field_key, child_field_key, sheet_name,
               sort, is_enabled, created_by, created_time, updated_by, updated_time
        from entity_relation_config
        where parent_entity_key = #{parentEntityKey}
          and is_enabled = 1
        order by sort asc, id asc
    </select>
</mapper>
```

```sql
CREATE TABLE IF NOT EXISTS `entity_relation_config` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `parent_entity_key` varchar(100) NOT NULL,
  `child_entity_key` varchar(100) NOT NULL,
  `parent_field_key` varchar(100) NOT NULL,
  `child_field_key` varchar(100) NOT NULL,
  `sheet_name` varchar(100) DEFAULT NULL,
  `sort` int(11) DEFAULT 0,
  `is_enabled` tinyint(1) DEFAULT 1,
  `created_by` bigint(20) DEFAULT NULL,
  `created_time` bigint(20) DEFAULT NULL,
  `updated_by` bigint(20) DEFAULT NULL,
  `updated_time` bigint(20) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_parent_child_field` (`parent_entity_key`,`child_entity_key`,`child_field_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

```sql
ALTER TABLE `field_config`
    ADD COLUMN `select_value_field` varchar(100) DEFAULT NULL COMMENT '下拉实体真实值字段',
    ADD COLUMN `select_label_field` varchar(100) DEFAULT NULL COMMENT '下拉实体展示字段';
```

- [ ] **步骤 4：再次运行测试，确认还会因为缺少服务方法而失败**

运行：`./mvnw -pl xiaohe-system -Dtest=DynamicExcelServiceMetadataTest test`

预期：FAIL，因为 `DynamicExcelService` 仍然缺少 `resolveSheetName` 和 `validateRelationConfig`。

- [ ] **步骤 5：提交**

```bash
git add sql/20260526_dynamic_entity_relation_config.sql \
  sql/field_config_init.sql \
  xiaohe-system/pom.xml \
  xiaohe-system/src/main/java/com/xiaohe/system/domain/EntityRelationConfig.java \
  xiaohe-system/src/main/java/com/xiaohe/system/domain/FieldConfig.java \
  xiaohe-system/src/main/java/com/xiaohe/system/mapper/EntityRelationConfigMapper.java \
  xiaohe-system/src/main/resources/mapper/system/FieldConfigMapper.xml \
  xiaohe-system/src/main/resources/mapper/system/EntityRelationConfigMapper.xml \
  xiaohe-system/src/test/java/com/xiaohe/system/service/impl/DynamicExcelServiceMetadataTest.java
git commit -m "feat(dynamic-excel): add relation config metadata"
```

### 任务 2：把动态实体服务里的元数据和归属校验能力提炼出来

**文件：**
- 修改：`xiaohe-system/src/main/java/com/xiaohe/system/service/IDynamicEntityDataService.java`
- 修改：`xiaohe-system/src/main/java/com/xiaohe/system/service/impl/DynamicEntityDataServiceImpl.java`
- 新建：`xiaohe-system/src/test/java/com/xiaohe/system/service/impl/DynamicEntityOwnershipTest.java`

- [ ] **步骤 1：先写失败测试**

```java
package com.xiaohe.system.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DynamicEntityOwnershipTest
{
    @Test
    void shouldDetectOwnedRecordColumn() throws Exception
    {
        DynamicEntityDataServiceImpl service = new DynamicEntityDataServiceImpl();
        Method method = DynamicEntityDataServiceImpl.class.getDeclaredMethod("resolveOwnershipColumn", Set.class);
        method.setAccessible(true);
        Set<String> columns = new LinkedHashSet<>(Arrays.asList("id", "created_by", "created_time"));
        assertEquals("created_by", method.invoke(service, columns));
    }

    @Test
    void shouldRejectUpdateWhenOwnershipColumnMissing() throws Exception
    {
        DynamicEntityDataServiceImpl service = new DynamicEntityDataServiceImpl();
        Method method = DynamicEntityDataServiceImpl.class.getDeclaredMethod("canUseOwnershipGuard", Set.class);
        method.setAccessible(true);
        Set<String> columns = new LinkedHashSet<>(Arrays.asList("id", "user_name"));
        assertFalse((Boolean) method.invoke(service, columns));
    }
}
```

- [ ] **步骤 2：运行测试，确认当前失败**

运行：`./mvnw -pl xiaohe-system -Dtest=DynamicEntityOwnershipTest test`

预期：FAIL，因为这些 helper 方法还不存在。

- [ ] **步骤 3：扩展服务接口，暴露导入导出需要的公共能力**

```java
public interface IDynamicEntityDataService
{
    String resolveTableName(String entityKey);

    String resolvePrimaryKeyColumn(String entityKey);

    List<FieldConfig> resolveFieldConfigs(String entityKey);

    Set<String> resolveColumnNames(String entityKey);

    String resolveOwnershipColumn(String entityKey);

    boolean verifyRowOwnership(String entityKey, Long id, Long userId);
}
```

```java
public String resolveOwnershipColumn(String entityKey)
{
    EntityConfig ec = requireEntityConfig(entityKey);
    return resolveOwnershipColumn(getCachedColumnNames(ec.getTableName()));
}

public boolean verifyRowOwnership(String entityKey, Long id, Long userId)
{
    EntityConfig ec = requireEntityConfig(entityKey);
    String tableName = ec.getTableName();
    String pkColumn = requirePrimaryKeyColumn(tableName);
    String ownershipColumn = resolveOwnershipColumn(getCachedColumnNames(tableName));
    if (StringUtils.isEmpty(ownershipColumn))
    {
        return false;
    }
    Map<String, Object> row = dynamicEntityMapper.selectEntityRowById(tableName, pkColumn, id,
            "`" + pkColumn + "`, `" + ownershipColumn + "`");
    return row != null && userId != null && userId.equals(toLong(row.get(ownershipColumn)));
}
```

- [ ] **步骤 4：补上内部 helper 方法**

```java
private static final List<String> OWNERSHIP_COLUMNS = Arrays.asList("created_by", "createdBy", "create_by");

private String resolveOwnershipColumn(Set<String> columns)
{
    for (String candidate : OWNERSHIP_COLUMNS)
    {
        if (columns.contains(candidate))
        {
            return candidate;
        }
    }
    return null;
}

private boolean canUseOwnershipGuard(Set<String> columns)
{
    return StringUtils.isNotEmpty(resolveOwnershipColumn(columns));
}
```

- [ ] **步骤 5：运行测试和编译验证**

运行：`./mvnw -pl xiaohe-system -Dtest=DynamicEntityOwnershipTest,DynamicExcelServiceMetadataTest test`

预期：PASS，至少 ownership helper 和 metadata 测试可以编译运行。

- [ ] **步骤 6：提交**

```bash
git add xiaohe-system/src/main/java/com/xiaohe/system/service/IDynamicEntityDataService.java \
  xiaohe-system/src/main/java/com/xiaohe/system/service/impl/DynamicEntityDataServiceImpl.java \
  xiaohe-system/src/test/java/com/xiaohe/system/service/impl/DynamicEntityOwnershipTest.java
git commit -m "refactor(dynamic-entity): expose metadata and ownership helpers"
```

### 任务 3：按前端协议统一动态 Excel 控制器与服务入口

**文件：**
- 修改：`xiaohe-admin/src/main/java/com/xiaohe/web/controller/system/DynamicExcelController.java`
- 修改：`xiaohe-system/src/main/java/com/xiaohe/system/service/impl/DynamicExcelService.java`
- 修改：`xiaohe-system/src/main/java/com/xiaohe/system/mapper/DynamicEntityMapper.java`
- 修改：`xiaohe-system/src/main/resources/mapper/system/DynamicEntityMapper.xml`
- 修改：`xiaohe-system/src/test/java/com/xiaohe/system/service/impl/DynamicExcelServiceMetadataTest.java`

- [ ] **步骤 1：先写失败测试**

```java
@Test
void shouldMatchMappedHeaderBeforeFallback() throws Exception
{
    DynamicExcelService service = new DynamicExcelService();
    Method method = DynamicExcelService.class.getDeclaredMethod("resolveMappedFieldKey",
            String.class, java.util.Map.class, java.util.Map.class);
    method.setAccessible(true);
    Map<String, String> mapping = new LinkedHashMap<>();
    mapping.put("用户名", "user_name");
    Map<String, String> fallback = new LinkedHashMap<>();
    fallback.put("userName", "user_name");
    assertEquals("user_name", method.invoke(service, "用户名", mapping, fallback));
}

@Test
void shouldBuildOptionSheetForSelectEntityField() throws Exception
{
    DynamicExcelService service = new DynamicExcelService();
    FieldConfig fieldConfig = new FieldConfig();
    fieldConfig.setFieldKey("deptId");
    fieldConfig.setFieldName("所属部门");
    fieldConfig.setSelectEntityKey("dept");
    fieldConfig.setSelectLabelField("deptName");
    fieldConfig.setSelectValueField("deptId");
    Method method = DynamicExcelService.class.getDeclaredMethod("buildOptionSheetKey", FieldConfig.class);
    method.setAccessible(true);
    assertEquals("option_deptId", method.invoke(service, fieldConfig));
}
```

- [ ] **步骤 2：运行测试，确认当前失败**

运行：`./mvnw -pl xiaohe-system -Dtest=DynamicExcelServiceMetadataTest test`

预期：FAIL，因为列映射 helper 和新控制器协议还没落地。

- [ ] **步骤 3：把控制器路由对齐到前端现有协议，并保留旧路由兼容**

```java
@RestController
public class DynamicExcelController extends BaseController
{
    @GetMapping({"/system/dynamic/excel/export/{entityKey}", "/system/dynamicExcel/export/{entityKey}"})
    public void export(@PathVariable String entityKey,
            @RequestParam(required = false) String children,
            HttpServletResponse response) throws Exception
    {
        dynamicExcelService.exportEntityToExcel(entityKey, children, response);
    }

    @GetMapping({"/system/dynamic/excel/template/{entityKey}", "/system/dynamicExcel/template/{entityKey}"})
    public void downloadTemplate(@PathVariable String entityKey,
            @RequestParam(required = false) String children,
            HttpServletResponse response) throws Exception
    {
        dynamicExcelService.exportTemplate(entityKey, children, response);
    }

    @PostMapping({"/system/dynamic/excel/import/{entityKey}", "/system/dynamicExcel/import/{entityKey}"})
    public AjaxResult importData(@PathVariable String entityKey,
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "create") String mode,
            @RequestParam(required = false) String mappings,
            @RequestParam(required = false) String children) throws Exception
    {
        return AjaxResult.success(dynamicExcelService.importFromExcel(entityKey, file, mode, mappings, children,
                getUserId(), getUsername()));
    }
}
```

- [ ] **步骤 4：重构服务签名，补齐子表 sheet 编排入口**

```java
public void exportEntityToExcel(String entityKey, String children, HttpServletResponse response) throws IOException
public void exportTemplate(String entityKey, String children, HttpServletResponse response) throws IOException
public Map<String, Object> importFromExcel(String entityKey, MultipartFile file, String mode,
        String mappingsJson, String childrenJson, Long operatorUserId, String operatorUserName) throws IOException
```

```java
private String resolveSheetName(EntityRelationConfig relation)
{
    return StringUtils.isNotEmpty(relation.getSheetName()) ? relation.getSheetName() : relation.getChildEntityKey();
}

private void validateRelationConfig(List<EntityRelationConfig> relations)
{
    for (EntityRelationConfig relation : relations)
    {
        if (relation == null || StringUtils.isEmpty(relation.getParentFieldKey())
                || StringUtils.isEmpty(relation.getChildFieldKey()))
        {
            throw new ServiceException("Invalid entity relation config");
        }
    }
}

private void validateOptionFieldConfig(FieldConfig fieldConfig)
{
    if (StringUtils.isEmpty(fieldConfig.getSelectEntityKey()))
    {
        return;
    }
    if (StringUtils.isEmpty(fieldConfig.getSelectLabelField())
            || StringUtils.isEmpty(fieldConfig.getSelectValueField()))
    {
        throw new ServiceException("select_entity_key 已配置时，必须同时配置 select_label_field 和 select_value_field");
    }
}
```

- [ ] **步骤 5：让导入优先消费 `mappings`，再回退表头自动匹配**

```java
private String resolveMappedFieldKey(String header, Map<String, String> mappedHeaders,
        Map<String, String> headerToFieldKey)
{
    String target = mappedHeaders.get(header);
    if (StringUtils.isNotEmpty(target))
    {
        return target;
    }
    return headerToFieldKey.get(header);
}
```

```java
private Map<String, String> parseMappings(String mappingsJson)
{
    Map<String, String> result = new LinkedHashMap<>();
    JSONArray array = JSON.parseArray(mappingsJson);
    for (int i = 0; i < array.size(); i++)
    {
        JSONObject item = array.getJSONObject(i);
        String sourceColumn = item.getString("sourceColumn");
        String targetField = item.getString("targetField");
        if (StringUtils.isNotEmpty(sourceColumn) && StringUtils.isNotEmpty(targetField))
        {
            result.put(sourceColumn, targetField);
        }
    }
    return result;
}
```

- [ ] **步骤 6：补充模板选项 sheet 与 Excel 下拉辅助方法**

```java
private String buildOptionSheetKey(FieldConfig fieldConfig)
{
    return "option_" + fieldConfig.getFieldKey();
}

private void writeOptionSheet(SXSSFWorkbook workbook, FieldConfig fieldConfig, List<Map<String, Object>> options)
{
    Sheet sheet = workbook.createSheet(buildOptionSheetKey(fieldConfig));
    Row header = sheet.createRow(0);
    header.createCell(0).setCellValue("value");
    header.createCell(1).setCellValue("label");
    for (int i = 0; i < options.size(); i++)
    {
        Row row = sheet.createRow(i + 1);
        row.createCell(0).setCellValue(String.valueOf(options.get(i).get("value")));
        row.createCell(1).setCellValue(String.valueOf(options.get(i).get("label")));
    }
}
```

- [ ] **步骤 7：如有必要，补充 mapper 对自定义列查询的支持**

```java
LinkedHashMap<String, Object> selectEntityRowById(@Param("tableName") String tableName,
        @Param("pkColumn") String pkColumn, @Param("id") Long id,
        @Param("columns") String columns);
```

如果现有 `selectEntityRowById` 已经能传自定义 `columns` 完成主键列、归属列和下拉实体 value/label 列读取，就不新增新 mapper 方法，只在 XML 中按需修正列名转义。

- [ ] **步骤 8：运行聚焦验证**

运行：`./mvnw -pl xiaohe-system -Dtest=DynamicExcelServiceMetadataTest,DynamicEntityOwnershipTest test`

运行：`./mvnw -pl xiaohe-admin -am -DskipTests compile`

预期：测试 PASS，`xiaohe-admin` 模块编译 PASS，且模板选项 helper 能通过测试。

- [ ] **步骤 9：提交**

```bash
git add xiaohe-admin/src/main/java/com/xiaohe/web/controller/system/DynamicExcelController.java \
  xiaohe-system/src/main/java/com/xiaohe/system/service/impl/DynamicExcelService.java \
  xiaohe-system/src/main/java/com/xiaohe/system/mapper/DynamicEntityMapper.java \
  xiaohe-system/src/main/resources/mapper/system/DynamicEntityMapper.xml \
  xiaohe-system/src/test/java/com/xiaohe/system/service/impl/DynamicExcelServiceMetadataTest.java
git commit -m "feat(dynamic-excel): align routes and mapping flow"
```

### 任务 4：实现多子表导入导出与当前账号归属限制

**文件：**
- 修改：`xiaohe-system/src/main/java/com/xiaohe/system/service/impl/DynamicExcelService.java`
- 修改：`xiaohe-system/src/main/java/com/xiaohe/system/service/impl/DynamicEntityDataServiceImpl.java`
- 修改：`xiaohe-system/src/main/java/com/xiaohe/system/service/IDynamicEntityDataService.java`
- 修改：`xiaohe-system/src/test/java/com/xiaohe/system/service/impl/DynamicExcelServiceMetadataTest.java`
- 修改：`xiaohe-system/src/test/java/com/xiaohe/system/service/impl/DynamicEntityOwnershipTest.java`

- [ ] **步骤 1：先写失败测试**

```java
@Test
void updateShouldFailWhenOwnershipCheckFails() throws Exception
{
    DynamicExcelService service = new DynamicExcelService();
    Method method = DynamicExcelService.class.getDeclaredMethod("assertImportModeAllowed",
            String.class, Long.class, Long.class, boolean.class);
    method.setAccessible(true);
    assertThrows(ServiceException.class, () -> method.invoke(service, "update", 1L, 200L, false));
}

@Test
void shouldResolveDisplayLabelBackToValue() throws Exception
{
    DynamicExcelService service = new DynamicExcelService();
    Method method = DynamicExcelService.class.getDeclaredMethod("resolveOptionValue",
            String.class, java.util.Map.class, java.util.Map.class);
    method.setAccessible(true);
    Map<String, String> valueMap = new LinkedHashMap<>();
    valueMap.put("100", "100");
    Map<String, String> labelMap = new LinkedHashMap<>();
    labelMap.put("研发部", "100");
    assertEquals("100", method.invoke(service, "研发部", valueMap, labelMap));
}
```

- [ ] **步骤 2：运行测试，确认当前失败**

运行：`./mvnw -pl xiaohe-system -Dtest=DynamicExcelServiceMetadataTest,DynamicEntityOwnershipTest test`

预期：FAIL，因为模式校验逻辑还没实现。

- [ ] **步骤 3：围绕当前账号落地导入模式限制**

```java
private void assertImportModeAllowed(String mode, Long rowId, Long operatorUserId, boolean owned)
{
    if ("update".equals(mode) || "upsert".equals(mode))
    {
        if (rowId == null)
        {
            throw new ServiceException("Missing primary key value");
        }
        if (!owned)
        {
            throw new ServiceException("Record does not belong to current user");
        }
    }
}
```

```java
boolean owned = dynamicEntityDataService.verifyRowOwnership(entityKey, rowId, operatorUserId);
assertImportModeAllowed(finalMode, rowId, operatorUserId, owned);
```

- [ ] **步骤 4：实现字典与下拉实体模板选项**

```java
private String resolveOptionValue(String raw, Map<String, String> valueMap, Map<String, String> labelMap)
{
    if (valueMap.containsKey(raw))
    {
        return valueMap.get(raw);
    }
    if (labelMap.containsKey(raw))
    {
        return labelMap.get(raw);
    }
    return raw;
}
```

```java
private Map<String, List<Map<String, Object>>> preloadFieldOptions(String entityKey, List<FieldConfig> fieldConfigs)
{
    Map<String, List<Map<String, Object>>> optionMap = new LinkedHashMap<>();
    for (FieldConfig fieldConfig : fieldConfigs)
    {
        if ("dict".equalsIgnoreCase(fieldConfig.getFieldType()))
        {
            optionMap.put(fieldConfig.getFieldKey(), loadDictOptions(fieldConfig.getDictCode()));
        }
        else if (StringUtils.isNotEmpty(fieldConfig.getSelectEntityKey()))
        {
            validateOptionFieldConfig(fieldConfig);
            optionMap.put(fieldConfig.getFieldKey(), loadEntityOptions(fieldConfig));
        }
    }
    return optionMap;
}
```

- [ ] **步骤 5：实现子表模板和导出**

```java
List<EntityRelationConfig> relations = entityRelationConfigMapper.selectEnabledRelationsByParentEntityKey(entityKey);
validateRelationConfig(relations);
writeMainSheet(workbook, entityKey, fieldConfigs, rows);
for (EntityRelationConfig relation : relations)
{
    writeChildSheet(workbook, relation, parentRowsByRelationKey);
}
```

```java
private void writeChildSheet(SXSSFWorkbook workbook, EntityRelationConfig relation,
        Map<Object, List<LinkedHashMap<String, Object>>> childRowsByParentKey)
{
    String sheetName = resolveSheetName(relation);
    Sheet sheet = workbook.createSheet(sheetName);
    // 按子实体 field_config 复用主表表头与数据行写法
}
```

- [ ] **步骤 6：实现子表导入与父子关联回填**

```java
private void importChildSheet(String parentEntityKey, EntityRelationConfig relation, Sheet sheet,
        Map<String, Object> parentContext, Map<String, String> mappedHeaders,
        Long operatorUserId, String operatorUserName, List<String> errors)
{
    String childEntityKey = relation.getChildEntityKey();
    String childFieldKey = relation.getChildFieldKey();
    Object parentValue = parentContext.get(relation.getParentFieldKey());
    // 逐行解析子表，注入 childFieldKey=parentValue，再复用同一套 mode 处理
}
```

- [ ] **步骤 7：运行完整验证**

运行：`./mvnw -pl xiaohe-system -Dtest=DynamicExcelServiceMetadataTest,DynamicEntityOwnershipTest test`

运行：`./mvnw -pl xiaohe-admin -am -DskipTests compile`

预期：两条命令均 PASS，且展示值反查真实值测试通过。

- [ ] **步骤 8：提交**

```bash
git add xiaohe-system/src/main/java/com/xiaohe/system/service/impl/DynamicExcelService.java \
  xiaohe-system/src/main/java/com/xiaohe/system/service/impl/DynamicEntityDataServiceImpl.java \
  xiaohe-system/src/main/java/com/xiaohe/system/service/IDynamicEntityDataService.java \
  xiaohe-system/src/test/java/com/xiaohe/system/service/impl/DynamicExcelServiceMetadataTest.java \
  xiaohe-system/src/test/java/com/xiaohe/system/service/impl/DynamicEntityOwnershipTest.java
git commit -m "feat(dynamic-excel): support child sheets and ownership guards"
```

### 任务 5：最终回归与文档同步

**文件：**
- 仅在实现与设计存在必要偏差时修改：`docs/superpowers/specs/2026-05-26-dynamic-entity-import-export-design.md`
- 修改复选框状态：`docs/superpowers/plans/2026-05-26-dynamic-entity-import-export.md`

- [ ] **步骤 1：运行最终后端验证**

运行：`./mvnw -pl xiaohe-system -Dtest=DynamicExcelServiceMetadataTest,DynamicEntityOwnershipTest test`

运行：`./mvnw -pl xiaohe-admin -am -DskipTests compile`

预期：两条命令均 PASS，且无新增路由或方法签名回归。

- [ ] **步骤 2：按 spec 做一次烟雾核对**

```text
- 新路由 /system/dynamic/excel/... 可用
- 旧路由 /system/dynamicExcel/... 仍可代理到新实现
- 导入优先消费 mappings，再回退表头自动匹配
- 子表 sheet 依赖 entity_relation_config
- update / upsert 会拒绝非当前账号归属的数据
```

- [ ] **步骤 3：只有实现与 spec 存在必要偏差时才补充说明**

```markdown
如果实现过程中发现必须新增限制，在
`docs/superpowers/specs/2026-05-26-dynamic-entity-import-export-design.md`
追加一个简短的“实现说明”小节。
如果没有偏差，则不要改动 spec。
```

- [ ] **步骤 4：最终提交**

```bash
git add docs/superpowers/specs/2026-05-26-dynamic-entity-import-export-design.md \
  docs/superpowers/plans/2026-05-26-dynamic-entity-import-export.md
git commit -m "docs(dynamic-excel): sync implementation notes"
```

## 自检

### Spec 覆盖情况

- 以前端现有协议为主：任务 3
- 新增 `entity_relation_config`：任务 1
- `field_config` 扩展下拉实体 `label/value` 字段：任务 1
- 复用动态实体元数据与归属校验：任务 2
- 字典与下拉实体模板选项：任务 3、任务 4
- 多 sheet 模板、导出、导入：任务 4
- 当前账号归属限制：任务 4
- 最终回归和文档同步：任务 5

### 占位词检查

- 无 `TODO`、`TBD`、`implement later` 等占位项
- 每个任务都包含明确文件、命令、代码片段或核对内容

### 类型与命名一致性

- `EntityRelationConfig` 全程使用 `parentEntityKey`、`childEntityKey`、`parentFieldKey`、`childFieldKey`、`sheetName`
- 下拉实体字段统一使用 `selectLabelField`、`selectValueField`
- 控制器和服务统一使用前端现有的 `mappings`、`children` 参数名
