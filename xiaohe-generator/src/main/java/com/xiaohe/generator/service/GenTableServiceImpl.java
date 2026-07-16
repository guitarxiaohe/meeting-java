package com.xiaohe.generator.service;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.apache.velocity.Template;
import org.apache.velocity.VelocityContext;
import org.apache.velocity.app.Velocity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.xiaohe.common.constant.Constants;
import com.xiaohe.common.constant.GenConstants;
import com.xiaohe.common.core.text.CharsetKit;
import com.xiaohe.common.exception.ServiceException;
import com.xiaohe.common.utils.SecurityUtils;
import com.xiaohe.common.utils.StringUtils;
import com.xiaohe.generator.domain.GenTable;
import com.xiaohe.generator.domain.GenTableColumn;
import com.xiaohe.generator.mapper.GenTableColumnMapper;
import com.xiaohe.generator.mapper.GenTableMapper;
import com.xiaohe.generator.util.GenUtils;
import com.xiaohe.generator.util.VelocityInitializer;
import com.xiaohe.generator.util.VelocityUtils;
import com.xiaohe.system.domain.EntityConfig;
import com.xiaohe.system.domain.FieldConfig;
import com.xiaohe.system.mapper.EntityConfigMapper;
import com.xiaohe.system.mapper.FieldConfigMapper;
import com.xiaohe.system.service.IDynamicEntityDataService;

/**
 * 业务 服务层实现
 * 
 * @author xiaohe
 */
@Service
public class GenTableServiceImpl implements IGenTableService
{
    private static final Logger log = LoggerFactory.getLogger(GenTableServiceImpl.class);

    @Autowired
    private GenTableMapper genTableMapper;

    @Autowired
    private GenTableColumnMapper genTableColumnMapper;

    @Autowired
    private FieldConfigMapper fieldConfigMapper;

    @Autowired
    private EntityConfigMapper entityConfigMapper;

    @Autowired
    private IDynamicEntityDataService dynamicEntityDataService;

    /**
     * 查询业务信息
     * 
     * @param id 业务ID
     * @return 业务信息
     */
    @Override
    public GenTable selectGenTableById(Long id)
    {
        GenTable genTable = genTableMapper.selectGenTableById(id);
        setTableFromOptions(genTable);
        return genTable;
    }

    /**
     * 查询业务列表
     * 
     * @param genTable 业务信息
     * @return 业务集合
     */
    @Override
    public List<GenTable> selectGenTableList(GenTable genTable)
    {
        return genTableMapper.selectGenTableList(genTable);
    }

    /**
     * 查询据库列表
     * 
     * @param genTable 业务信息
     * @return 数据库表集合
     */
    @Override
    public List<GenTable> selectDbTableList(GenTable genTable)
    {
        return genTableMapper.selectDbTableList(genTable);
    }

    /**
     * 查询据库列表
     * 
     * @param tableNames 表名称组
     * @return 数据库表集合
     */
    @Override
    public List<GenTable> selectDbTableListByNames(String[] tableNames)
    {
        return genTableMapper.selectDbTableListByNames(tableNames);
    }

    /**
     * 查询所有表信息
     * 
     * @return 表信息集合
     */
    @Override
    public List<GenTable> selectGenTableAll()
    {
        return genTableMapper.selectGenTableAll();
    }

    /**
     * 修改业务
     * 
     * @param genTable 业务信息
     * @return 结果
     */
    @Override
    @Transactional
    public void updateGenTable(GenTable genTable)
    {
        String options = JSON.toJSONString(genTable.getParams());
        genTable.setOptions(options);
        int row = genTableMapper.updateGenTable(genTable);
        if (row > 0)
        {
            for (GenTableColumn cenTableColumn : genTable.getColumns())
            {
                genTableColumnMapper.updateGenTableColumn(cenTableColumn);
            }
            syncFieldConfigRows(genTable);
        }
    }

    /**
     * 删除业务对象
     * 
     * @param tableIds 需要删除的数据ID
     * @return 结果
     */
    @Override
    @Transactional
    public void deleteGenTableByIds(Long[] tableIds)
    {
        genTableMapper.deleteGenTableByIds(tableIds);
        genTableColumnMapper.deleteGenTableColumnByIds(tableIds);
    }

    /**
     * 导入表结构
     * 
     * @param tableList 导入表列表
     */
    @Override
    @Transactional
    public void importGenTable(List<GenTable> tableList)
    {
        String operName = SecurityUtils.getUsername();
        try
        {
            // 加载 field_config 知识库：field_key → 已有最佳配置
            Map<String, FieldConfig> fieldConfigKnowledge = buildFieldConfigKnowledge();

            for (GenTable table : tableList)
            {
                String tableName = table.getTableName();
                GenUtils.initTable(table, operName);
                int row = genTableMapper.insertGenTable(table);
                if (row > 0)
                {
                    // 保存列信息
                    List<GenTableColumn> genTableColumns = genTableColumnMapper.selectDbTableColumnsByName(tableName);
                    for (GenTableColumn column : genTableColumns)
                    {
                        GenUtils.initColumnField(column, table, fieldConfigKnowledge);
                        genTableColumnMapper.insertGenTableColumn(column);
                    }
                }
            }
        }
        catch (Exception e)
        {
            throw new ServiceException("导入失败：" + e.getMessage());
        }
    }

    /**
     * 加载 field_config 知识库，用于代码生成器推断字段配置
     */
    private Map<String, FieldConfig> buildFieldConfigKnowledge()
    {
        Map<String, FieldConfig> knowledge = new LinkedHashMap<>();
        try
        {
            List<FieldConfig> configs = fieldConfigMapper.selectFieldConfigKnowledgeBase();
            for (FieldConfig fc : configs)
            {
                if (StringUtils.isNotEmpty(fc.getFieldKey()))
                {
                    knowledge.putIfAbsent(fc.getFieldKey(), fc);
                }
            }
        }
        catch (Exception e)
        {
            log.warn("加载 field_config 知识库失败，将使用列名推断: {}", e.getMessage());
        }
        return knowledge;
    }

    /**
     * 代码生成器保存后，同步更新动态实体字段配置知识库。
     */
    private void syncFieldConfigRows(GenTable genTable)
    {
        if (genTable == null || StringUtils.isEmpty(genTable.getTableName()))
        {
            return;
        }

        Long userId = SecurityUtils.getUserId();
        long now = System.currentTimeMillis();
        EntityConfig entityConfig = ensureEntityConfig(genTable, userId, now);
        String entityKey = entityConfig.getEntityKey().trim();

        for (GenTableColumn column : genTable.getColumns())
        {
            if (column == null || StringUtils.isEmpty(column.getColumnName()))
            {
                continue;
            }

            String fieldKey = column.getColumnName().trim();
            FieldConfig existing = fieldConfigMapper.selectFieldConfigByEntityKeyAndFieldKey(entityKey, fieldKey);
            FieldConfig next = buildFieldConfigFromGenColumn(entityKey, column, existing, userId, now);

            if (existing == null)
            {
                fieldConfigMapper.insertFieldConfig(next);
            }
            else
            {
                next.setId(existing.getId());
                fieldConfigMapper.updateFieldConfig(next);
            }
        }

        dynamicEntityDataService.evictMetadataCache(entityKey);
    }

    private EntityConfig ensureEntityConfig(GenTable genTable, Long userId, long now)
    {
        String tableName = genTable.getTableName().trim();
        EntityConfig entityConfig = entityConfigMapper.selectEntityConfigByTableName(tableName);
        if (entityConfig != null && StringUtils.isNotEmpty(entityConfig.getEntityKey()))
        {
            return entityConfig;
        }

        String entityKey = StringUtils.toCamelCase(tableName);
        EntityConfig existingKeyConfig = entityConfigMapper.selectEntityConfigByEntityKey(entityKey);
        if (existingKeyConfig != null && !tableName.equals(existingKeyConfig.getTableName()))
        {
            throw new ServiceException("实体 key " + entityKey + " 已绑定表 " + existingKeyConfig.getTableName());
        }
        if (existingKeyConfig != null)
        {
            return existingKeyConfig;
        }

        EntityConfig next = new EntityConfig();
        next.setEntityKey(entityKey);
        next.setEntityName(resolveEntityName(genTable));
        next.setTableName(tableName);
        next.setDescription(StringUtils.trimToNull(genTable.getTableComment()));
        next.setSort(0);
        next.setIsVisible(1);
        next.setCreatedBy(userId);
        next.setCreatedTime(now);
        next.setUpdatedBy(userId);
        next.setUpdatedTime(now);
        entityConfigMapper.insertEntityConfig(next);
        log.info("代码生成配置保存时自动创建 entity_config: {} -> {}", entityKey, tableName);
        return next;
    }

    private String resolveEntityName(GenTable genTable)
    {
        if (StringUtils.isNotEmpty(genTable.getFunctionName()))
        {
            return genTable.getFunctionName().trim();
        }
        if (StringUtils.isNotEmpty(genTable.getTableComment()))
        {
            return genTable.getTableComment().trim();
        }
        return genTable.getTableName().trim();
    }

    // 将代码生成列配置映射到 field_config 字段体系。
    private FieldConfig buildFieldConfigFromGenColumn(String entityKey, GenTableColumn column, FieldConfig existing, Long userId, long now)
    {
        FieldConfig fieldConfig = new FieldConfig();
        fieldConfig.setEntityKey(entityKey);
        fieldConfig.setFieldKey(column.getColumnName());
        fieldConfig.setFieldName(resolveFieldName(column, existing));
        fieldConfig.setFieldType(normalizeFieldType(column.getHtmlType(), existing));
        fieldConfig.setFieldRole(normalizeFieldRole(column, existing));
        fieldConfig.setDictCode(resolveDictCode(column, fieldConfig.getFieldType(), existing));
        fieldConfig.setSelectEntityKey(resolveSelectEntityKey(column, fieldConfig.getFieldType(), existing));
        fieldConfig.setSort(column.getSort() != null ? column.getSort() : (existing != null ? existing.getSort() : 0));
        fieldConfig.setIsFuzzySearch("1".equals(StringUtils.trimToEmpty(column.getIsQuery())) ? 1 : 0);
        fieldConfig.setIsVisible(resolveDefaultVisible(column, existing));

        if (existing == null)
        {
            fieldConfig.setCreatedBy(userId);
            fieldConfig.setCreatedTime(now);
        }
        fieldConfig.setUpdatedBy(userId);
        fieldConfig.setUpdatedTime(now);
        return fieldConfig;
    }

    private Integer resolveDefaultVisible(GenTableColumn column, FieldConfig existing)
    {
        if (existing != null && existing.getIsVisible() != null)
        {
            return existing.getIsVisible();
        }
        return column.isPk() ? 0 : 1;
    }

    // 解析字段名称，优先保留数据库列注释。
    private String resolveFieldName(GenTableColumn column, FieldConfig existing)
    {
        if (StringUtils.isNotEmpty(column.getColumnComment()))
        {
            return column.getColumnComment().trim();
        }
        if (existing != null && StringUtils.isNotEmpty(existing.getFieldName()))
        {
            return existing.getFieldName().trim();
        }
        return StringUtils.defaultString(column.getColumnName()).trim();
    }

    // 规范化字段类型，统一到 field_config / 前端常量允许值。
    private String normalizeFieldType(String htmlType, FieldConfig existing)
    {
        String rawType = StringUtils.trimToEmpty(htmlType).toLowerCase();
        if (StringUtils.isEmpty(rawType) && existing != null)
        {
            rawType = StringUtils.trimToEmpty(existing.getFieldType()).toLowerCase();
        }

        if ("text".equals(rawType))
        {
            return "input";
        }
        if ("upload".equals(rawType) || "image".equals(rawType) || "avatar".equals(rawType))
        {
            return "file";
        }
        if ("editor".equals(rawType))
        {
            return "textarea";
        }
        if ("radio".equals(rawType) || "checkbox".equals(rawType))
        {
            return "select";
        }
        if (StringUtils.isEmpty(rawType))
        {
            return "input";
        }
        return rawType;
    }

    // 规范化字段角色，补齐审计人与文件关联默认值。
    private String normalizeFieldRole(GenTableColumn column, FieldConfig existing)
    {
        String role = StringUtils.trimToEmpty(column.getFieldRole());
        String fieldKey = StringUtils.trimToEmpty(column.getColumnName()).toLowerCase();
        String fieldType = normalizeFieldType(column.getHtmlType(), existing);

        if (StringUtils.isEmpty(role))
        {
            if ("create_by".equals(fieldKey))
            {
                role = "createUser";
            }
            else if ("update_by".equals(fieldKey))
            {
                role = "updateUser";
            }
            else if ("file".equals(fieldType))
            {
                role = "fileInfo";
            }
            else if (existing != null)
            {
                role = StringUtils.trimToEmpty(existing.getFieldRole());
            }
        }

        return role;
    }

    // dict 类型才落 dict_code，避免遗留脏值。
    private String resolveDictCode(GenTableColumn column, String fieldType, FieldConfig existing)
    {
        if (!"dict".equals(fieldType))
        {
            return null;
        }

        String dictCode = StringUtils.trimToEmpty(column.getDictType());
        if (StringUtils.isEmpty(dictCode) && existing != null)
        {
            dictCode = StringUtils.trimToEmpty(existing.getDictCode());
        }
        return StringUtils.isEmpty(dictCode) ? null : dictCode;
    }

    // select/user 类型保留关联实体，user 类型默认指向 user 实体。
    private String resolveSelectEntityKey(GenTableColumn column, String fieldType, FieldConfig existing)
    {
        if (!"select".equals(fieldType) && !"user".equals(fieldType))
        {
            return null;
        }

        String selectEntityKey = StringUtils.trimToEmpty(column.getSelectEntityKey());
        if ("user".equals(fieldType) && StringUtils.isEmpty(selectEntityKey))
        {
            selectEntityKey = "user";
        }
        if (StringUtils.isEmpty(selectEntityKey) && existing != null)
        {
            selectEntityKey = StringUtils.trimToEmpty(existing.getSelectEntityKey());
        }
        return StringUtils.isEmpty(selectEntityKey) ? null : selectEntityKey;
    }

    /**
     * 预览代码
     * 
     * @param tableId 表编号
     * @return 预览数据列表
     */
    @Override
    public Map<String, String> previewCode(Long tableId)
    {
        Map<String, String> dataMap = new LinkedHashMap<>();
        // 查询表信息
        GenTable table = genTableMapper.selectGenTableById(tableId);
        // 设置主子表信息
        setSubTable(table);
        // 设置主键列信息
        setPkColumn(table);
        VelocityInitializer.initVelocity();

        VelocityContext context = VelocityUtils.prepareContext(table);

        // 获取模板列表
        List<String> templates = VelocityUtils.getTemplateList(table.getTplCategory());
        for (String template : templates)
        {
            // 渲染模板
            StringWriter sw = new StringWriter();
            Template tpl = Velocity.getTemplate(template, Constants.UTF8);
            tpl.merge(context, sw);
            dataMap.put(template, sw.toString());
        }
        return dataMap;
    }

    /**
     * 生成代码（下载方式）
     * 
     * @param tableName 表名称
     * @return 数据
     */
    @Override
    public byte[] downloadCode(String tableName)
    {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ZipOutputStream zip = new ZipOutputStream(outputStream);
        generatorCode(tableName, zip);
        IOUtils.closeQuietly(zip);
        return outputStream.toByteArray();
    }

    /**
     * 生成代码（自定义路径）
     * 
     * @param tableName 表名称
     */
    @Override
    public void generatorCode(String tableName)
    {
        // 查询表信息
        GenTable table = genTableMapper.selectGenTableByName(tableName);
        // 设置主子表信息
        setSubTable(table);
        // 设置主键列信息
        setPkColumn(table);

        VelocityInitializer.initVelocity();

        VelocityContext context = VelocityUtils.prepareContext(table);

        // 获取模板列表
        List<String> templates = VelocityUtils.getTemplateList(table.getTplCategory());
        for (String template : templates)
        {
            if (!StringUtils.containsAny(template, "sql.vm", "api.js.vm", "index.vue.vm", "index-tree.vue.vm"))
            {
                // 渲染模板
                StringWriter sw = new StringWriter();
                Template tpl = Velocity.getTemplate(template, Constants.UTF8);
                tpl.merge(context, sw);
                try
                {
                    String path = getGenPath(table, template);
                    FileUtils.writeStringToFile(new File(path), sw.toString(), CharsetKit.UTF_8);
                }
                catch (IOException e)
                {
                    throw new ServiceException("渲染模板失败，表名：" + table.getTableName());
                }
            }
        }
    }

    /**
     * 同步数据库
     * 
     * @param tableName 表名称
     */
    @Override
    @Transactional
    public void synchDb(String tableName)
    {
        GenTable table = genTableMapper.selectGenTableByName(tableName);
        List<GenTableColumn> tableColumns = table.getColumns();
        List<String> tableColumnNames = tableColumns.stream().map(GenTableColumn::getColumnName).collect(Collectors.toList());

        List<GenTableColumn> dbTableColumns = genTableColumnMapper.selectDbTableColumnsByName(tableName);
        if (StringUtils.isEmpty(dbTableColumns))
        {
            throw new ServiceException("同步数据失败，原表结构不存在");
        }
        List<String> dbTableColumnNames = dbTableColumns.stream().map(GenTableColumn::getColumnName).collect(Collectors.toList());

        Map<String, FieldConfig> fieldConfigKnowledge = buildFieldConfigKnowledge();

        dbTableColumns.forEach(column -> {
            if (!tableColumnNames.contains(column.getColumnName()))
            {
                GenUtils.initColumnField(column, table, fieldConfigKnowledge);
                genTableColumnMapper.insertGenTableColumn(column);
            }
        });

        List<GenTableColumn> delColumns = tableColumns.stream().filter(column -> !dbTableColumnNames.contains(column.getColumnName())).collect(Collectors.toList());
        if (StringUtils.isNotEmpty(delColumns))
        {
            genTableColumnMapper.deleteGenTableColumns(delColumns);
        }
    }

    /**
     * 批量生成代码（下载方式）
     * 
     * @param tableNames 表数组
     * @return 数据
     */
    @Override
    public byte[] downloadCode(String[] tableNames)
    {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ZipOutputStream zip = new ZipOutputStream(outputStream);
        for (String tableName : tableNames)
        {
            generatorCode(tableName, zip);
        }
        IOUtils.closeQuietly(zip);
        return outputStream.toByteArray();
    }

    /**
     * 查询表信息并生成代码
     */
    private void generatorCode(String tableName, ZipOutputStream zip)
    {
        // 查询表信息
        GenTable table = genTableMapper.selectGenTableByName(tableName);
        // 设置主子表信息
        setSubTable(table);
        // 设置主键列信息
        setPkColumn(table);

        VelocityInitializer.initVelocity();

        VelocityContext context = VelocityUtils.prepareContext(table);

        // 获取模板列表
        List<String> templates = VelocityUtils.getTemplateList(table.getTplCategory());
        for (String template : templates)
        {
            // 渲染模板
            StringWriter sw = new StringWriter();
            Template tpl = Velocity.getTemplate(template, Constants.UTF8);
            tpl.merge(context, sw);
            try
            {
                // 添加到zip
                zip.putNextEntry(new ZipEntry(VelocityUtils.getFileName(template, table)));
                IOUtils.write(sw.toString(), zip, Constants.UTF8);
                IOUtils.closeQuietly(sw);
				zip.flush();
                zip.closeEntry();
            }
            catch (IOException e)
            {
                log.error("渲染模板失败，表名：" + table.getTableName(), e);
            }
        }
    }

    /**
     * 修改保存参数校验
     * 
     * @param genTable 业务信息
     */
    @Override
    public void validateEdit(GenTable genTable)
    {
        if (GenConstants.TPL_TREE.equals(genTable.getTplCategory()))
        {
            String options = JSON.toJSONString(genTable.getParams());
            JSONObject paramsObj = JSONObject.parseObject(options);
            if (StringUtils.isEmpty(paramsObj.getString(GenConstants.TREE_CODE)))
            {
                throw new ServiceException("树编码字段不能为空");
            }
            else if (StringUtils.isEmpty(paramsObj.getString(GenConstants.TREE_PARENT_CODE)))
            {
                throw new ServiceException("树父编码字段不能为空");
            }
            else if (StringUtils.isEmpty(paramsObj.getString(GenConstants.TREE_NAME)))
            {
                throw new ServiceException("树名称字段不能为空");
            }
            else if (GenConstants.TPL_SUB.equals(genTable.getTplCategory()))
            {
                if (StringUtils.isEmpty(genTable.getSubTableName()))
                {
                    throw new ServiceException("关联子表的表名不能为空");
                }
                else if (StringUtils.isEmpty(genTable.getSubTableFkName()))
                {
                    throw new ServiceException("子表关联的外键名不能为空");
                }
            }
        }
    }

    /**
     * 设置主键列信息
     * 
     * @param table 业务表信息
     */
    public void setPkColumn(GenTable table)
    {
        for (GenTableColumn column : table.getColumns())
        {
            if (column.isPk())
            {
                table.setPkColumn(column);
                break;
            }
        }
        if (StringUtils.isNull(table.getPkColumn()))
        {
            table.setPkColumn(table.getColumns().get(0));
        }
        if (GenConstants.TPL_SUB.equals(table.getTplCategory()))
        {
            for (GenTableColumn column : table.getSubTable().getColumns())
            {
                if (column.isPk())
                {
                    table.getSubTable().setPkColumn(column);
                    break;
                }
            }
            if (StringUtils.isNull(table.getSubTable().getPkColumn()))
            {
                table.getSubTable().setPkColumn(table.getSubTable().getColumns().get(0));
            }
        }
    }

    /**
     * 设置主子表信息
     * 
     * @param table 业务表信息
     */
    public void setSubTable(GenTable table)
    {
        String subTableName = table.getSubTableName();
        if (StringUtils.isNotEmpty(subTableName))
        {
            table.setSubTable(genTableMapper.selectGenTableByName(subTableName));
        }
    }

    /**
     * 设置代码生成其他选项值
     * 
     * @param genTable 设置后的生成对象
     */
    public void setTableFromOptions(GenTable genTable)
    {
        JSONObject paramsObj = JSONObject.parseObject(genTable.getOptions());
        if (StringUtils.isNotNull(paramsObj))
        {
            String treeCode = paramsObj.getString(GenConstants.TREE_CODE);
            String treeParentCode = paramsObj.getString(GenConstants.TREE_PARENT_CODE);
            String treeName = paramsObj.getString(GenConstants.TREE_NAME);
            String parentMenuId = paramsObj.getString(GenConstants.PARENT_MENU_ID);
            String parentMenuName = paramsObj.getString(GenConstants.PARENT_MENU_NAME);
            
            genTable.setTreeCode(treeCode);
            genTable.setTreeParentCode(treeParentCode);
            genTable.setTreeName(treeName);
            genTable.setParentMenuId(parentMenuId);
            genTable.setParentMenuName(parentMenuName);
        }
    }

    /**
     * 获取代码生成地址
     * 
     * @param table 业务表信息
     * @param template 模板文件路径
     * @return 生成地址
     */
    public static String getGenPath(GenTable table, String template)
    {
        String genPath = table.getGenPath();
        if (StringUtils.equals(genPath, "/"))
        {
            return System.getProperty("user.dir") + File.separator + "src" + File.separator + VelocityUtils.getFileName(template, table);
        }
        return genPath + File.separator + VelocityUtils.getFileName(template, table);
    }
}
