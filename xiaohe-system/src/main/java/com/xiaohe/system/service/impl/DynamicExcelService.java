package com.xiaohe.system.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Name;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.util.IOUtils;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.xiaohe.common.exception.ServiceException;
import com.xiaohe.common.utils.StringUtils;
import com.xiaohe.system.domain.DynamicEntityColumnValue;
import com.xiaohe.system.domain.EntityConfig;
import com.xiaohe.system.domain.EntityRelationConfig;
import com.xiaohe.system.domain.FieldConfig;
import com.xiaohe.system.mapper.DynamicEntityMapper;
import com.xiaohe.system.mapper.EntityConfigMapper;
import com.xiaohe.system.mapper.EntityRelationConfigMapper;
import com.xiaohe.system.mapper.FieldConfigMapper;
import com.xiaohe.system.service.IDynamicEntityDataService;
import com.xiaohe.system.service.ISysDictTypeService;
import com.xiaohe.common.core.domain.entity.SysDictData;

/**
 * 动态实体 Excel 导入导出服务。
 *
 * @author xiaohe
 */
@Service
public class DynamicExcelService
{
    private static final Logger log = LoggerFactory.getLogger(DynamicExcelService.class);
    private static final int EXCEL_INLINE_DROPDOWN_MAX_LENGTH = 255;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private EntityConfigMapper entityConfigMapper;

    @Autowired
    private FieldConfigMapper fieldConfigMapper;

    @Autowired
    private DynamicEntityMapper dynamicEntityMapper;

    @Autowired
    private EntityRelationConfigMapper entityRelationConfigMapper;

    @Autowired
    private IDynamicEntityDataService dynamicEntityDataService;

    @Autowired
    private ISysDictTypeService dictTypeService;

    /**
     * 导出实体数据到 Excel 并通过 HTTP 响应下载。
     */
    public void exportEntityToExcel(String entityKey, String children, HttpServletResponse response) throws IOException
    {
        EntityConfig ec = requireEntityConfig(entityKey);
        List<FieldConfig> fieldConfigs = fieldConfigMapper.selectFieldConfigByEntityKey(entityKey);
        if (fieldConfigs.isEmpty())
        {
            throw new ServiceException("No field_config found for entity_key: " + entityKey);
        }
        List<EntityRelationConfig> relations = resolveRelations(entityKey, children);
        List<Map<String, Object>> parentRows = dynamicEntityDataService.selectEntityRowList(entityKey);
        SXSSFWorkbook workbook = new SXSSFWorkbook(500);
        try
        {
            writeEntitySheet(workbook, entityKey, ec.getEntityName() != null ? ec.getEntityName() : entityKey,
                    fieldConfigs, parentRows, preloadFieldOptions(entityKey, fieldConfigs), false);
            writeChildSheets(workbook, relations, parentRows, false);
            writeWorkbookToResponse(workbook, ec.getEntityName() != null ? ec.getEntityName() : entityKey, response);
        }
        finally
        {
            IOUtils.closeQuietly(workbook);
        }
    }

    /**
     * 导出 Excel 导入模板（仅表头 + 一行示例数据）。
     */
    public void exportTemplate(String entityKey, String children, HttpServletResponse response) throws IOException
    {
        EntityConfig ec = requireEntityConfig(entityKey);
        List<FieldConfig> fieldConfigs = fieldConfigMapper.selectFieldConfigByEntityKey(entityKey);
        if (fieldConfigs.isEmpty())
        {
            throw new ServiceException("No field_config found for entity_key: " + entityKey);
        }
        List<EntityRelationConfig> relations = resolveRelations(entityKey, children);
        SXSSFWorkbook workbook = new SXSSFWorkbook(500);
        try
        {
            writeEntitySheet(workbook, entityKey, ec.getEntityName() != null ? ec.getEntityName() : entityKey,
                    fieldConfigs, new ArrayList<>(), preloadFieldOptions(entityKey, fieldConfigs), true);
            writeChildSheets(workbook, relations, new ArrayList<Map<String, Object>>(), true);
            writeWorkbookToResponse(workbook, (ec.getEntityName() != null ? ec.getEntityName() : entityKey) + "_template",
                    response);
        }
        finally
        {
            IOUtils.closeQuietly(workbook);
        }
    }

    /**
     * 从 Excel 导入数据。
     *
     * @param entityKey 实体标识
     * @param file      上传的 Excel 文件
     * @param mode      导入模式：create / update / upsert
     * @param children  子表卸除 JSON，格式：[{"tableName":"child_table","childKey":"parent_id","parentValue":123}]
     * @return 导入结果
     */
    public Map<String, Object> importFromExcel(String entityKey, MultipartFile file, String mode, String mappingsJson,
            String children, Long operatorUserId, String operatorUserName)
            throws IOException
    {
        EntityConfig ec = requireEntityConfig(entityKey);
        String tableName = ec.getTableName();
        List<EntityRelationConfig> relations = resolveRelations(entityKey, children);

        // 1. 子表卸除：先删除子表关联数据
        if (StringUtils.isNotEmpty(children))
        {
            applyChildrenDeletion(children, relations);
        }

        // 2. 获取字段配置
        List<FieldConfig> fieldConfigs = fieldConfigMapper.selectFieldConfigByEntityKey(entityKey);
        if (fieldConfigs.isEmpty())
        {
            throw new ServiceException("No field_config found for entity_key: " + entityKey);
        }
        Map<String, List<Map<String, Object>>> optionMap = preloadFieldOptions(entityKey, fieldConfigs);
        String pkColumn = requirePrimaryKeyColumn(tableName);
        Map<String, FieldConfig> fieldConfigByKey = buildFieldConfigByKeyMap(fieldConfigs);
        Map<String, String> headerToFieldKey = buildHeaderToFieldKeyMap(fieldConfigs);
        Map<String, String> mappedHeaders = parseMappings(mappingsJson);
        headerToFieldKey.put(pkColumn, pkColumn);
        headerToFieldKey.put(StringUtils.toCamelCase(pkColumn), pkColumn);

        // 3. 解析 Excel
        int success = 0;
        int fail = 0;
        List<String> errors = new ArrayList<>();
        String finalMode = (mode == null || mode.trim().isEmpty()) ? "create" : mode.trim().toLowerCase();

        try (InputStream is = file.getInputStream())
        {
            Workbook wb = WorkbookFactory.create(is);
            Sheet sheet = wb.getSheetAt(0);
            if (sheet == null || sheet.getLastRowNum() < 1)
            {
                throw new ServiceException("Empty Excel file");
            }
            ImportSheetResult parentResult = importSheet(entityKey, sheet, finalMode, mappedHeaders,
                    headerToFieldKey, fieldConfigByKey, optionMap, operatorUserId, operatorUserName, errors, null,
                    null);
            success += parentResult.getSuccess();
            fail += parentResult.getFail();
            ImportSheetResult childResult = importChildSheets(wb, relations, finalMode, mappedHeaders,
                    parentResult.getRows(), operatorUserId, operatorUserName, errors);
            success += childResult.getSuccess();
            fail += childResult.getFail();
            wb.close();
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", success);
        result.put("fail", fail);
        result.put("errors", errors);
        return result;
    }

    // ======================== 子表卸除 ========================

    /**
     * 解析 children JSON 参数，对每个子表执行 DELETE WHERE childKey = parentValue。
     * children 格式：[{"tableName":"child_table","childKey":"parent_id","parentValue":123}]
     */
    private void applyChildrenDeletion(String childrenJson, List<EntityRelationConfig> relations)
    {
        JSONArray childrenArray;
        try
        {
            childrenArray = JSON.parseArray(childrenJson);
        }
        catch (Exception e)
        {
            throw new ServiceException("Invalid children JSON: " + e.getMessage());
        }
        if (childrenArray == null || childrenArray.isEmpty())
        {
            return;
        }
        for (int i = 0; i < childrenArray.size(); i++)
        {
            JSONObject child = childrenArray.getJSONObject(i);
            if (child == null)
            {
                continue;
            }
            Object parentValue = child.get("parentValue");
            if (parentValue == null)
            {
                continue;
            }
            String childEntityKey = child.getString("entityKey");
            String tableName = child.getString("tableName");
            String childKey = child.getString("childKey");
            JSONObject relationField = child.getJSONObject("relationField");
            if (StringUtils.isEmpty(childKey) && relationField != null)
            {
                childKey = relationField.getString("childKey");
            }
            if (StringUtils.isEmpty(tableName))
            {
                EntityRelationConfig relation = findRelation(relations, childEntityKey, childKey);
                if (relation != null)
                {
                    tableName = dynamicEntityDataService.resolveTableName(relation.getChildEntityKey());
                }
            }

            if (StringUtils.isEmpty(tableName) || StringUtils.isEmpty(childKey) || parentValue == null)
            {
                throw new ServiceException(
                        "children entry missing tableName/childKey/parentValue at index " + i);
            }
            if (!isSafeIdentifier(tableName) || !isSafeIdentifier(childKey))
            {
                throw new ServiceException(
                        "Invalid table name or column in children at index " + i);
            }
            int deleted = dynamicEntityMapper.deleteRowsByColumn(tableName, childKey, parentValue);
            log.info("Children deletion: DELETE FROM {} WHERE {} = {}, deleted {} rows",
                    tableName, childKey, parentValue, deleted);
        }
    }

    // ======================== Excel 写入 ========================

    private void writeWorkbookToResponse(SXSSFWorkbook wb, String sheetName, HttpServletResponse response) throws IOException
    {
        String filename = URLEncoder.encode(sheetName, "UTF-8").replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition",
                "attachment;filename=" + filename + ".xlsx");
        wb.write(response.getOutputStream());
        response.getOutputStream().flush();
    }

    private void writeEntitySheet(SXSSFWorkbook workbook, String entityKey, String sheetName,
            List<FieldConfig> fieldConfigs, List<Map<String, Object>> rows, Map<String, List<Map<String, Object>>> optionMap,
            boolean templateMode)
    {
        Sheet sheet = workbook.createSheet(sheetName);
        CellStyle headerStyle = createHeaderStyle(workbook);
        CellStyle dataStyle = createDataStyle(workbook);
        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < fieldConfigs.size(); i++)
        {
            FieldConfig fc = fieldConfigs.get(i);
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(resolveHeaderLabel(fc));
            cell.setCellStyle(headerStyle);
            sheet.setColumnWidth(i, 18 * 256);
            List<Map<String, Object>> options = optionMap.get(fc.getFieldKey());
            if (options != null && !options.isEmpty())
            {
                applySheetValidation(workbook, sheet, i, fc, options);
            }
        }

        if (rows != null && !rows.isEmpty())
        {
            for (int r = 0; r < rows.size(); r++)
            {
                Row dataRow = sheet.createRow(r + 1);
                Map<String, Object> rowData = rows.get(r);
                for (int c = 0; c < fieldConfigs.size(); c++)
                {
                    FieldConfig fc = fieldConfigs.get(c);
                    Cell cell = dataRow.createCell(c);
                    Object value = getRowValue(rowData, fc.getFieldKey());
                    setCellFormattedValue(cell, value, fc.getFieldType());
                    cell.setCellStyle(dataStyle);
                }
            }
        }
        else if (templateMode)
        {
            sheet.createRow(1);
        }
    }

    private void writeChildSheets(SXSSFWorkbook workbook, List<EntityRelationConfig> relations, List<Map<String, Object>> parentRows,
            boolean templateMode)
    {
        if (relations == null || relations.isEmpty())
        {
            return;
        }
        for (EntityRelationConfig relation : relations)
        {
            String childEntityKey = relation.getChildEntityKey();
            List<FieldConfig> childFieldConfigs = dynamicEntityDataService.resolveFieldConfigs(childEntityKey);
            Map<String, List<Map<String, Object>>> optionMap = preloadFieldOptions(childEntityKey, childFieldConfigs);
            List<Map<String, Object>> childRows = templateMode ? new ArrayList<Map<String, Object>>()
                    : loadChildRows(relation, parentRows, childFieldConfigs);
            writeEntitySheet(workbook, childEntityKey, resolveSheetName(relation), childFieldConfigs, childRows, optionMap,
                    templateMode);
        }
    }

    private List<Map<String, Object>> loadChildRows(EntityRelationConfig relation, List<Map<String, Object>> parentRows,
            List<FieldConfig> childFieldConfigs)
    {
        if (parentRows == null || parentRows.isEmpty())
        {
            return new ArrayList<>();
        }
        LinkedHashSet<Object> parentValues = new LinkedHashSet<>();
        for (Map<String, Object> row : parentRows)
        {
            Object value = getRowValue(row, relation.getParentFieldKey());
            if (value != null)
            {
                parentValues.add(value);
            }
        }
        if (parentValues.isEmpty())
        {
            return new ArrayList<>();
        }
        String childTableName = dynamicEntityDataService.resolveTableName(relation.getChildEntityKey());
        String childPkColumn = dynamicEntityDataService.resolvePrimaryKeyColumn(relation.getChildEntityKey());
        String exportColumns = buildExportColumnList(childTableName, childPkColumn, childFieldConfigs);
        List<LinkedHashMap<String, Object>> childRows = dynamicEntityMapper.selectEntityRowsByColumnValues(childTableName,
                relation.getChildFieldKey(), new ArrayList<>(parentValues), exportColumns);
        List<Map<String, Object>> normalized = new ArrayList<>();
        for (Map<String, Object> row : childRows)
        {
            normalized.add(convertToCamelCaseRow(row));
        }
        return normalized;
    }

    private void applySheetValidation(SXSSFWorkbook workbook, Sheet sheet, int columnIndex, FieldConfig fieldConfig,
            List<Map<String, Object>> options)
    {
        if (options == null || options.isEmpty())
        {
            return;
        }
        String[] labels = buildValidationLabels(options);
        String rangeName = sanitizeRangeName(buildOptionSheetKey(fieldConfig));
        DataValidationHelper helper = sheet.getDataValidationHelper();
        DataValidationConstraint constraint;
        if (shouldUseInlineOptions(labels))
        {
            constraint = helper.createExplicitListConstraint(labels);
        }
        else
        {
            writeOptionSheet(workbook, fieldConfig, options);
            Name namedRange = workbook.getName(rangeName);
            if (namedRange == null)
            {
                namedRange = workbook.createName();
                namedRange.setNameName(rangeName);
                String optionSheetName = buildOptionSheetKey(fieldConfig);
                namedRange.setRefersToFormula("'" + optionSheetName + "'!$B$2:$B$" + (options.size() + 1));
            }
            constraint = helper.createFormulaListConstraint(rangeName);
        }
        CellRangeAddressList addressList = new CellRangeAddressList(1, 5000, columnIndex, columnIndex);
        DataValidation validation = helper.createValidation(constraint, addressList);
        validation.setSuppressDropDownArrow(false);
        validation.setShowErrorBox(true);
        validation.createPromptBox("请选择下拉项", "此单元格支持下拉选择，WPS 中可选中后按 Alt+↓ 打开候选项");
        validation.setShowPromptBox(true);
        sheet.addValidationData(validation);
    }

    private String sanitizeRangeName(String raw)
    {
        if (StringUtils.isEmpty(raw))
        {
            return "option_range";
        }
        String normalized = raw.replaceAll("[^a-zA-Z0-9_]", "_");
        if (!Character.isLetter(normalized.charAt(0)) && normalized.charAt(0) != '_')
        {
            normalized = "opt_" + normalized;
        }
        return normalized;
    }

    private void writeExcelToResponse(HttpServletResponse response, String sheetName,
            List<FieldConfig> fieldConfigs, List<LinkedHashMap<String, Object>> rows) throws IOException
    {
        SXSSFWorkbook wb = new SXSSFWorkbook(500);
        try
        {
            Sheet sheet = wb.createSheet(sheetName);
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle dataStyle = createDataStyle(wb);

            // 写表头
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < fieldConfigs.size(); i++)
            {
                FieldConfig fc = fieldConfigs.get(i);
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(StringUtils.isNotEmpty(fc.getFieldName()) ? fc.getFieldName()
                        : StringUtils.toCamelCase(fc.getFieldKey()));
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, 18 * 256);
            }

            // 写数据行
            if (rows != null && !rows.isEmpty())
            {
                for (int r = 0; r < rows.size(); r++)
                {
                    Row dataRow = sheet.createRow(r + 1);
                    Map<String, Object> rowData = rows.get(r);
                    for (int c = 0; c < fieldConfigs.size(); c++)
                    {
                        FieldConfig fc = fieldConfigs.get(c);
                        Cell cell = dataRow.createCell(c);
                        Object value = rowData.get(StringUtils.toCamelCase(fc.getFieldKey()));
                        if (value == null)
                        {
                            value = rowData.get(fc.getFieldKey());
                        }
                        setCellFormattedValue(cell, value, fc.getFieldType());
                        cell.setCellStyle(dataStyle);
                    }
                }
            }

            // 响应头
            String filename = URLEncoder.encode(sheetName, "UTF-8").replace("+", "%20");
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setCharacterEncoding("UTF-8");
            response.setHeader("Content-Disposition",
                    "attachment;filename=" + filename + ".xlsx");
            wb.write(response.getOutputStream());
            response.getOutputStream().flush();
        }
        finally
        {
            IOUtils.closeQuietly(wb);
        }
    }

    private String resolveHeaderLabel(FieldConfig fc)
    {
        if (fc == null)
        {
            return "";
        }
        if (StringUtils.isNotEmpty(fc.getFieldName()))
        {
            return fc.getFieldName();
        }
        return StringUtils.toCamelCase(fc.getFieldKey());
    }

    private Object getRowValue(Map<String, Object> rowData, String fieldKey)
    {
        if (rowData == null || StringUtils.isEmpty(fieldKey))
        {
            return null;
        }
        if (rowData.containsKey(fieldKey))
        {
            return rowData.get(fieldKey);
        }
        String camelKey = StringUtils.toCamelCase(fieldKey);
        return rowData.get(camelKey);
    }

    private Map<String, Object> convertToCamelCaseRow(Map<String, Object> row)
    {
        Map<String, Object> result = new LinkedHashMap<>();
        if (row == null || row.isEmpty())
        {
            return result;
        }
        for (Map.Entry<String, Object> entry : row.entrySet())
        {
            result.put(StringUtils.toCamelCase(entry.getKey()), entry.getValue());
        }
        return result;
    }

    private String buildExportColumnList(String tableName, String pkColumn, List<FieldConfig> fieldConfigs)
    {
        Set<String> actualColumns = new LinkedHashSet<>(dynamicEntityMapper.selectColumnNames(tableName));
        LinkedHashSet<String> readableColumns = new LinkedHashSet<>();
        if (actualColumns.contains(pkColumn))
        {
            readableColumns.add(pkColumn);
        }
        for (FieldConfig fieldConfig : fieldConfigs)
        {
            if (fieldConfig != null && StringUtils.isNotEmpty(fieldConfig.getFieldKey())
                    && actualColumns.contains(fieldConfig.getFieldKey()))
            {
                readableColumns.add(fieldConfig.getFieldKey());
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String column : readableColumns)
        {
            if (sb.length() > 0)
            {
                sb.append(", ");
            }
            sb.append("`").append(column).append("`");
        }
        return sb.toString();
    }

    private void setCellFormattedValue(Cell cell, Object value, String fieldType)
    {
        if (value == null)
        {
            cell.setCellValue("");
            return;
        }
        String type = (fieldType == null) ? "input" : fieldType.trim().toLowerCase();
        switch (type)
        {
            case "date":
                cell.setCellValue(formatDate(value));
                break;
            case "datetime":
                cell.setCellValue(formatDatetime(value));
                break;
            case "switch":
                cell.setCellValue(
                        (value instanceof Number && ((Number) value).intValue() == 1) ? "是" : "否");
                break;
            default:
                cell.setCellValue(String.valueOf(value));
                break;
        }
    }

    private String formatDate(Object value)
    {
        if (value instanceof Number)
        {
            long ms = ((Number) value).longValue();
            return LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault()).format(DATE_FMT);
        }
        return String.valueOf(value);
    }

    private String formatDatetime(Object value)
    {
        if (value instanceof Number)
        {
            long ms = ((Number) value).longValue();
            return LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
                    .format(DATETIME_FMT);
        }
        return String.valueOf(value);
    }

    // ======================== Excel 读取 ========================

    private String getCellStringValue(Cell cell)
    {
        if (cell == null)
        {
            return "";
        }
        Object val = getCellValue(cell.getRow(), cell.getColumnIndex());
        return val == null ? "" : val.toString().trim();
    }

    private Object getCellValue(Row row, int column)
    {
        if (row == null)
        {
            return null;
        }
        Cell cell = row.getCell(column);
        if (cell == null)
        {
            return null;
        }
        try
        {
            if (cell.getCellType() == CellType.NUMERIC || cell.getCellType() == CellType.FORMULA)
            {
                double val = cell.getNumericCellValue();
                if (DateUtil.isCellDateFormatted(cell))
                {
                    return DateUtil.getJavaDate(val);
                }
                if (val % 1 != 0)
                {
                    return val;
                }
                return (long) val;
            }
            else if (cell.getCellType() == CellType.STRING)
            {
                return cell.getStringCellValue();
            }
            else if (cell.getCellType() == CellType.BOOLEAN)
            {
                return cell.getBooleanCellValue();
            }
        }
        catch (Exception ignored)
        {
            return null;
        }
        return null;
    }

    private boolean isRowEmpty(Row row)
    {
        if (row == null)
        {
            return true;
        }
        for (int i = row.getFirstCellNum(); i < row.getLastCellNum(); i++)
        {
            Cell cell = row.getCell(i);
            if (cell != null && cell.getCellType() != CellType.BLANK)
            {
                String s = getCellStringValue(cell);
                if (StringUtils.isNotEmpty(s))
                {
                    return false;
                }
            }
        }
        return true;
    }

    // ======================== 类型转换 ========================

    private Object convertValueByFieldType(Object rawValue, String fieldType)
    {
        if (rawValue == null)
        {
            return null;
        }
        if (rawValue instanceof Date)
        {
            return ((Date) rawValue).getTime();
        }
        String str = rawValue.toString().trim();
        if (str.isEmpty())
        {
            return null;
        }
        String type = (fieldType == null) ? "input" : fieldType.trim().toLowerCase();

        switch (type)
        {
            case "number":
                try
                {
                    if (str.contains("."))
                    {
                        return Double.valueOf(str);
                    }
                    return Long.valueOf(str);
                }
                catch (NumberFormatException ignored)
                {
                    return str;
                }
            case "switch":
                if ("true".equalsIgnoreCase(str) || "1".equals(str) || "是".equals(str)
                        || "yes".equalsIgnoreCase(str))
                {
                    return 1;
                }
                return 0;
            case "date":
            case "datetime":
                return parseDateToMillis(str);
            default:
                return str;
        }
    }

    private Long parseDateToMillis(String str)
    {
        try
        {
            if (str.contains(":"))
            {
                LocalDateTime ldt = LocalDateTime.parse(str, DATETIME_FMT);
                return ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            }
            LocalDate ld = LocalDate.parse(str, DATE_FMT);
            return ld.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        catch (Exception ignored)
        {
        }
        try
        {
            return Long.parseLong(str);
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    // ======================== 字段映射 ========================

    /**
     * 构建 field_key → FieldConfig 的快速查找映射。
     */
    private Map<String, FieldConfig> buildFieldConfigByKeyMap(List<FieldConfig> fieldConfigs)
    {
        Map<String, FieldConfig> map = new LinkedHashMap<>();
        for (FieldConfig fc : fieldConfigs)
        {
            if (StringUtils.isNotEmpty(fc.getFieldKey()))
            {
                map.put(fc.getFieldKey(), fc);
            }
        }
        return map;
    }

    /**
     * 构建 Excel 表头到 field_key 的匹配映射，支持蛇形、驼峰、字段名称三种匹配方式。
     */
    private Map<String, String> buildHeaderToFieldKeyMap(List<FieldConfig> fieldConfigs)
    {
        Map<String, String> map = new HashMap<>();
        for (FieldConfig fc : fieldConfigs)
        {
            if (StringUtils.isEmpty(fc.getFieldKey()))
            {
                continue;
            }
            map.put(fc.getFieldKey(), fc.getFieldKey());
            map.put(StringUtils.toCamelCase(fc.getFieldKey()), fc.getFieldKey());
            map.put(normalizeHeaderKey(fc.getFieldKey()), fc.getFieldKey());
            map.put(normalizeHeaderKey(StringUtils.toCamelCase(fc.getFieldKey())), fc.getFieldKey());
            if (StringUtils.isNotEmpty(fc.getFieldName()))
            {
                map.put(fc.getFieldName(), fc.getFieldKey());
                map.put(normalizeHeaderKey(fc.getFieldName()), fc.getFieldKey());
            }
        }
        return map;
    }

    private String resolveMappedFieldKey(String header, Map<String, String> mappedHeaders,
            Map<String, String> headerToFieldKey)
    {
        String targetField = mappedHeaders.get(header);
        if (StringUtils.isNotEmpty(targetField))
        {
            String normalizedTargetField = headerToFieldKey.get(targetField);
            if (StringUtils.isNotEmpty(normalizedTargetField))
            {
                return normalizedTargetField;
            }
            normalizedTargetField = headerToFieldKey.get(normalizeHeaderKey(targetField));
            if (StringUtils.isNotEmpty(normalizedTargetField))
            {
                return normalizedTargetField;
            }
            return targetField;
        }
        String fieldKey = headerToFieldKey.get(header);
        if (StringUtils.isNotEmpty(fieldKey))
        {
            return fieldKey;
        }
        return headerToFieldKey.get(normalizeHeaderKey(header));
    }

    private String normalizeHeaderKey(String header)
    {
        if (header == null)
        {
            return null;
        }
        return header.trim().replace("：", "").replace(":", "").replace("-", "").replace(",", "").replace("，", "")
                .replace(" ", "");
    }

    private Map<String, String> parseMappings(String mappingsJson)
    {
        if (StringUtils.isEmpty(mappingsJson))
        {
            return Collections.emptyMap();
        }
        Map<String, String> result = new LinkedHashMap<>();
        JSONArray array = JSON.parseArray(mappingsJson);
        if (array == null)
        {
            return result;
        }
        for (int i = 0; i < array.size(); i++)
        {
            JSONObject item = array.getJSONObject(i);
            if (item == null)
            {
                continue;
            }
            String sourceColumn = item.getString("sourceColumn");
            String targetField = item.getString("targetField");
            if (StringUtils.isNotEmpty(sourceColumn) && StringUtils.isNotEmpty(targetField))
            {
                result.put(sourceColumn, targetField);
            }
        }
        return result;
    }

    private String buildOptionSheetKey(FieldConfig fieldConfig)
    {
        return "option_" + fieldConfig.getFieldKey();
    }

    private void writeOptionSheet(SXSSFWorkbook workbook, FieldConfig fieldConfig, List<Map<String, Object>> options)
    {
        String optionSheetName = buildOptionSheetKey(fieldConfig);
        Sheet sheet = workbook.getSheet(optionSheetName);
        if (sheet != null)
        {
            return;
        }
        sheet = workbook.createSheet(optionSheetName);
        Row header = sheet.createRow(0);
        header.createCell(0).setCellValue("value");
        header.createCell(1).setCellValue("label");
        if (options == null)
        {
            return;
        }
        for (int i = 0; i < options.size(); i++)
        {
            Row row = sheet.createRow(i + 1);
            Map<String, Object> option = options.get(i);
            row.createCell(0).setCellValue(String.valueOf(option.get("value")));
            row.createCell(1).setCellValue(String.valueOf(option.get("label")));
        }
        workbook.setSheetHidden(workbook.getSheetIndex(sheet), true);
    }

    private String[] buildValidationLabels(List<Map<String, Object>> options)
    {
        List<String> labels = new ArrayList<>();
        if (options == null || options.isEmpty())
        {
            return new String[0];
        }
        for (Map<String, Object> option : options)
        {
            if (option == null)
            {
                continue;
            }
            Object label = option.get("label");
            Object value = option.get("value");
            String text = label == null ? null : String.valueOf(label).trim();
            if (StringUtils.isEmpty(text) && value != null)
            {
                text = String.valueOf(value).trim();
            }
            if (StringUtils.isNotEmpty(text))
            {
                labels.add(text);
            }
        }
        return labels.toArray(new String[0]);
    }

    private boolean shouldUseInlineOptions(String[] labels)
    {
        if (labels == null || labels.length == 0)
        {
            return false;
        }
        int totalLength = 0;
        for (String label : labels)
        {
            if (StringUtils.isEmpty(label))
            {
                continue;
            }
            totalLength += label.length();
        }
        totalLength += Math.max(labels.length - 1, 0);
        return totalLength <= EXCEL_INLINE_DROPDOWN_MAX_LENGTH;
    }

    private Object resolveRawValue(FieldConfig fieldConfig, Object rawValue,
            Map<String, List<Map<String, Object>>> optionMap)
    {
        if (fieldConfig == null || rawValue == null)
        {
            return rawValue;
        }
        String rawText = String.valueOf(rawValue).trim();
        if (StringUtils.isEmpty(rawText))
        {
            return rawValue;
        }
        List<Map<String, Object>> options = optionMap.get(fieldConfig.getFieldKey());
        if (options == null || options.isEmpty())
        {
            return rawValue;
        }
        Map<String, String> valueMap = new LinkedHashMap<>();
        Map<String, String> labelMap = new LinkedHashMap<>();
        for (Map<String, Object> option : options)
        {
            String value = String.valueOf(option.get("value"));
            String label = String.valueOf(option.get("label"));
            valueMap.put(value, value);
            if (StringUtils.isNotEmpty(label))
            {
                labelMap.put(label, value);
            }
        }
        return resolveOptionValue(rawText, valueMap, labelMap);
    }

    private String resolveOptionValue(String raw, Map<String, String> valueMap, Map<String, String> labelMap)
    {
        if (StringUtils.isEmpty(raw))
        {
            return raw;
        }
        if (valueMap != null && valueMap.containsKey(raw))
        {
            return valueMap.get(raw);
        }
        if (labelMap != null && labelMap.containsKey(raw))
        {
            return labelMap.get(raw);
        }
        return raw;
    }

    private Map<String, List<Map<String, Object>>> preloadFieldOptions(String entityKey, List<FieldConfig> fieldConfigs)
    {
        Map<String, List<Map<String, Object>>> optionMap = new LinkedHashMap<>();
        if (fieldConfigs == null || fieldConfigs.isEmpty())
        {
            return optionMap;
        }
        for (FieldConfig fieldConfig : fieldConfigs)
        {
            if (fieldConfig == null || StringUtils.isEmpty(fieldConfig.getFieldKey()))
            {
                continue;
            }
            if ("switch".equalsIgnoreCase(fieldConfig.getFieldType()))
            {
                optionMap.put(fieldConfig.getFieldKey(), buildSwitchOptions());
            }
            else if ("dict".equalsIgnoreCase(fieldConfig.getFieldType()) && StringUtils.isNotEmpty(fieldConfig.getDictCode()))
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

    private List<Map<String, Object>> loadDictOptions(String dictCode)
    {
        List<SysDictData> dictDataList = dictTypeService.selectDictDataByType(dictCode);
        List<Map<String, Object>> options = new ArrayList<>();
        if (dictDataList == null)
        {
            return options;
        }
        for (SysDictData dictData : dictDataList)
        {
            Map<String, Object> option = new LinkedHashMap<>();
            option.put("value", dictData.getDictValue());
            option.put("label", dictData.getDictLabel());
            options.add(option);
        }
        return options;
    }

    private List<Map<String, Object>> buildSwitchOptions()
    {
        List<Map<String, Object>> options = new ArrayList<>();
        Map<String, Object> yesOption = new LinkedHashMap<>();
        yesOption.put("value", "1");
        yesOption.put("label", "是");
        options.add(yesOption);

        Map<String, Object> noOption = new LinkedHashMap<>();
        noOption.put("value", "0");
        noOption.put("label", "否");
        options.add(noOption);
        return options;
    }

    private List<Map<String, Object>> loadEntityOptions(FieldConfig fieldConfig)
    {
        String selectEntityKey = fieldConfig.getSelectEntityKey();
        String tableName = dynamicEntityDataService.resolveTableName(selectEntityKey);
        validateEntityOptionColumns(fieldConfig, selectEntityKey);
        String columns = "`" + fieldConfig.getSelectValueField() + "`, `" + fieldConfig.getSelectLabelField() + "`";
        List<LinkedHashMap<String, Object>> rows = dynamicEntityMapper.selectEntityRowList(tableName, new ArrayList<>(), columns);
        List<Map<String, Object>> options = new ArrayList<>();
        for (Map<String, Object> row : rows)
        {
            Map<String, Object> option = new LinkedHashMap<>();
            option.put("value", row.get(fieldConfig.getSelectValueField()));
            option.put("label", row.get(fieldConfig.getSelectLabelField()));
            options.add(option);
        }
        return options;
    }

    private List<EntityRelationConfig> resolveRelations(String entityKey, String children)
    {
        List<EntityRelationConfig> relations = entityRelationConfigMapper.selectEnabledRelationsByParentEntityKey(entityKey);
        if (relations == null || relations.isEmpty())
        {
            relations = parseChildrenRelations(entityKey, children);
        }
        else
        {
            relations = applyChildrenContext(relations, children);
        }
        validateRelationConfig(relations);
        return relations;
    }

    private void validateEntityOptionColumns(FieldConfig fieldConfig, String selectEntityKey)
    {
        Set<String> columns = dynamicEntityDataService.resolveColumnNames(selectEntityKey);
        if (!columns.contains(fieldConfig.getSelectValueField()) || !columns.contains(fieldConfig.getSelectLabelField()))
        {
            throw new ServiceException("下拉实体字段配置不完整，select_label_field 或 select_value_field 不存在于目标实体中");
        }
    }

    private List<EntityRelationConfig> parseChildrenRelations(String entityKey, String childrenJson)
    {
        JSONArray childrenArray = JSON.parseArray(childrenJson);
        if (childrenArray == null || childrenArray.isEmpty())
        {
            return new ArrayList<>();
        }
        List<EntityRelationConfig> relations = new ArrayList<>();
        for (int i = 0; i < childrenArray.size(); i++)
        {
            JSONObject child = childrenArray.getJSONObject(i);
            if (child == null || StringUtils.isEmpty(child.getString("entityKey")))
            {
                continue;
            }
            JSONObject relationField = child.getJSONObject("relationField");
            if (relationField == null)
            {
                continue;
            }
            EntityRelationConfig relation = new EntityRelationConfig();
            relation.setParentEntityKey(entityKey);
            relation.setChildEntityKey(child.getString("entityKey"));
            relation.setSheetName(child.getString("sheetName"));
            relation.setParentFieldKey(relationField.getString("parentKey"));
            relation.setChildFieldKey(relationField.getString("childKey"));
            relation.setSort(i);
            relation.setIsEnabled(1);
            relations.add(relation);
        }
        return relations;
    }

    private EntityRelationConfig findRelationByChildKey(List<EntityRelationConfig> relations, String childKey)
    {
        if (relations == null || relations.isEmpty() || StringUtils.isEmpty(childKey))
        {
            return null;
        }
        for (EntityRelationConfig relation : relations)
        {
            if (relation != null && childKey.equals(relation.getChildFieldKey()))
            {
                return relation;
            }
        }
        return null;
    }

    private EntityRelationConfig findRelation(List<EntityRelationConfig> relations, String childEntityKey, String childKey)
    {
        if (relations == null || relations.isEmpty())
        {
            return null;
        }
        for (EntityRelationConfig relation : relations)
        {
            if (relation == null)
            {
                continue;
            }
            boolean entityMatches = StringUtils.isEmpty(childEntityKey)
                    || childEntityKey.equals(relation.getChildEntityKey());
            boolean fieldMatches = StringUtils.isEmpty(childKey)
                    || childKey.equals(relation.getChildFieldKey());
            if (entityMatches && fieldMatches)
            {
                return relation;
            }
        }
        return findRelationByChildKey(relations, childKey);
    }

    private List<EntityRelationConfig> applyChildrenContext(List<EntityRelationConfig> relations, String childrenJson)
    {
        if (relations == null || relations.isEmpty() || StringUtils.isEmpty(childrenJson))
        {
            return relations == null ? new ArrayList<EntityRelationConfig>() : new ArrayList<>(relations);
        }
        JSONArray childrenArray = JSON.parseArray(childrenJson);
        if (childrenArray == null || childrenArray.isEmpty())
        {
            return new ArrayList<>(relations);
        }
        List<EntityRelationConfig> filtered = new ArrayList<>();
        for (int i = 0; i < childrenArray.size(); i++)
        {
            JSONObject child = childrenArray.getJSONObject(i);
            if (child == null)
            {
                continue;
            }
            String childEntityKey = child.getString("entityKey");
            JSONObject relationField = child.getJSONObject("relationField");
            String childFieldKey = relationField == null ? child.getString("childKey") : relationField.getString("childKey");
            EntityRelationConfig matched = findRelation(relations, childEntityKey, childFieldKey);
            if (matched == null)
            {
                continue;
            }
            EntityRelationConfig copied = copyRelation(matched);
            if (StringUtils.isNotEmpty(child.getString("sheetName")))
            {
                copied.setSheetName(child.getString("sheetName"));
            }
            copied.setSort(i);
            filtered.add(copied);
        }
        if (!filtered.isEmpty())
        {
            return filtered;
        }
        return new ArrayList<>(relations);
    }

    private EntityRelationConfig copyRelation(EntityRelationConfig source)
    {
        EntityRelationConfig target = new EntityRelationConfig();
        if (source == null)
        {
            return target;
        }
        target.setId(source.getId());
        target.setParentEntityKey(source.getParentEntityKey());
        target.setChildEntityKey(source.getChildEntityKey());
        target.setParentFieldKey(source.getParentFieldKey());
        target.setChildFieldKey(source.getChildFieldKey());
        target.setSheetName(source.getSheetName());
        target.setSort(source.getSort());
        target.setIsEnabled(source.getIsEnabled());
        target.setCreatedBy(source.getCreatedBy());
        target.setCreatedTime(source.getCreatedTime());
        target.setUpdatedBy(source.getUpdatedBy());
        target.setUpdatedTime(source.getUpdatedTime());
        return target;
    }

    private ImportSheetResult importSheet(String entityKey, Sheet sheet, String mode, Map<String, String> mappedHeaders,
            Map<String, String> headerToFieldKey, Map<String, FieldConfig> fieldConfigByKey,
            Map<String, List<Map<String, Object>>> optionMap, Long operatorUserId, String operatorUserName,
            List<String> errors, EntityRelationConfig relation, List<Map<String, Object>> importedParents)
    {
        ImportSheetResult result = new ImportSheetResult();
        if (sheet == null)
        {
            return result;
        }
        Row headerRow = sheet.getRow(0);
        if (headerRow == null)
        {
            throw new ServiceException("Missing header row");
        }
        Map<Integer, String> colToFieldKey = new HashMap<>();
        Map<Integer, String> colToType = new HashMap<>();
        for (int i = 0; i < headerRow.getPhysicalNumberOfCells(); i++)
        {
            String header = getCellStringValue(headerRow.getCell(i));
            if (StringUtils.isEmpty(header))
            {
                continue;
            }
            String fieldKey = resolveMappedFieldKey(header, mappedHeaders, headerToFieldKey);
            if (StringUtils.isEmpty(fieldKey))
            {
                continue;
            }
            colToFieldKey.put(i, fieldKey);
            FieldConfig fieldConfig = fieldConfigByKey.get(fieldKey);
            if (fieldConfig != null)
            {
                colToType.put(i, fieldConfig.getFieldType());
            }
        }
        if (colToFieldKey.isEmpty())
        {
            throw new ServiceException("No matching columns found in Excel header");
        }
        String pkColumn = dynamicEntityDataService.resolvePrimaryKeyColumn(entityKey);
        for (int rowIdx = 1; rowIdx <= sheet.getLastRowNum(); rowIdx++)
        {
            Row row = sheet.getRow(rowIdx);
            if (row == null || isRowEmpty(row))
            {
                continue;
            }
            try
            {
                Map<String, Object> rowData = new LinkedHashMap<>();
                for (Map.Entry<Integer, String> entry : colToFieldKey.entrySet())
                {
                    Object rawValue = getCellValue(row, entry.getKey());
                    if (rawValue == null || StringUtils.isEmpty(String.valueOf(rawValue).trim()))
                    {
                        continue;
                    }
                    String fieldKey = entry.getValue();
                    rawValue = resolveRawValue(fieldConfigByKey.get(fieldKey), rawValue, optionMap);
                    rowData.put(fieldKey, convertValueByFieldType(rawValue, colToType.get(entry.getKey())));
                }
                if (rowData.isEmpty())
                {
                    continue;
                }
                rowData = prepareChildRowData(relation, importedParents, rowData);
                Map<String, Object> saved = saveImportedRow(entityKey, mode, pkColumn, rowData, operatorUserId,
                        operatorUserName, relation == null && importedParents != null);
                result.addSuccess(saved);
            }
            catch (Exception e)
            {
                result.incrementFail();
                errors.add("Sheet " + sheet.getSheetName() + " Row " + (rowIdx + 1) + ": " + e.getMessage());
                log.warn("Import sheet {} row {} failed: {}", sheet.getSheetName(), rowIdx + 1, e.getMessage());
            }
        }
        return result;
    }

    private Map<String, Object> saveImportedRow(String entityKey, String mode, String pkColumn, Map<String, Object> rowData,
            Long operatorUserId, String operatorUserName, boolean keepSavedRow)
    {
        String finalMode = StringUtils.isEmpty(mode) ? "create" : mode.trim().toLowerCase();
        Object pkValue = rowData.remove(pkColumn);
        if ("create".equals(finalMode))
        {
            Long savedId = dynamicEntityDataService.insertEntityRowAndReturnId(entityKey, rowData, operatorUserName,
                    operatorUserId);
            return buildImportedRowSnapshot(pkColumn, rowData, savedId, keepSavedRow);
        }
        if ("update".equals(finalMode))
        {
            Long id = pkValue == null ? null : toLong(pkValue);
            assertImportModeAllowed(finalMode, id, operatorUserId, dynamicEntityDataService.verifyRowOwnership(entityKey, id, operatorUserId));
            dynamicEntityDataService.updateEntityRowWithoutSelect(entityKey, id, rowData, operatorUserName, operatorUserId);
            return buildImportedRowSnapshot(pkColumn, rowData, id, keepSavedRow);
        }
        if ("upsert".equals(finalMode))
        {
            Long id = pkValue == null ? null : toLong(pkValue);
            if (id != null && id > 0)
            {
                Map<String, Object> existing = dynamicEntityDataService.selectEntityRowById(entityKey, id);
                if (existing != null && !existing.isEmpty())
                {
                    assertImportModeAllowed(finalMode, id, operatorUserId,
                            dynamicEntityDataService.verifyRowOwnership(entityKey, id, operatorUserId));
                    dynamicEntityDataService.updateEntityRowWithoutSelect(entityKey, id, rowData, operatorUserName,
                            operatorUserId);
                    return buildImportedRowSnapshot(pkColumn, rowData, id, keepSavedRow);
                }
            }
            Long savedId = dynamicEntityDataService.insertEntityRowAndReturnId(entityKey, rowData, operatorUserName,
                    operatorUserId);
            return buildImportedRowSnapshot(pkColumn, rowData, savedId, keepSavedRow);
        }
        throw new ServiceException("Unsupported import mode: " + finalMode);
    }

    private Map<String, Object> buildImportedRowSnapshot(String pkColumn, Map<String, Object> rowData, Long id,
            boolean keepSavedRow)
    {
        if (!keepSavedRow)
        {
            return Collections.emptyMap();
        }
        Map<String, Object> snapshot = new LinkedHashMap<>(rowData);
        if (id != null && StringUtils.isNotEmpty(pkColumn))
        {
            snapshot.put(pkColumn, id);
            snapshot.put(StringUtils.toCamelCase(pkColumn), id);
        }
        return snapshot;
    }

    private ImportSheetResult importChildSheets(Workbook workbook, List<EntityRelationConfig> relations, String mode,
            Map<String, String> mappedHeaders, List<Map<String, Object>> importedParents,
            Long operatorUserId, String operatorUserName, List<String> errors)
    {
        ImportSheetResult aggregate = new ImportSheetResult();
        if (relations == null || relations.isEmpty())
        {
            return aggregate;
        }
        for (EntityRelationConfig relation : relations)
        {
            String sheetName = resolveSheetName(relation);
            Sheet childSheet = workbook.getSheet(sheetName);
            if (childSheet == null)
            {
                continue;
            }
            String childEntityKey = relation.getChildEntityKey();
            List<FieldConfig> childFieldConfigs = dynamicEntityDataService.resolveFieldConfigs(childEntityKey);
            Map<String, FieldConfig> fieldConfigByKey = buildFieldConfigByKeyMap(childFieldConfigs);
            Map<String, String> headerToFieldKey = buildHeaderToFieldKeyMap(childFieldConfigs);
            Map<String, List<Map<String, Object>>> optionMap = preloadFieldOptions(childEntityKey, childFieldConfigs);
            ImportSheetResult childResult = importSheet(childEntityKey, childSheet, mode, mappedHeaders,
                    headerToFieldKey, fieldConfigByKey, optionMap, operatorUserId, operatorUserName, errors, relation,
                    importedParents);
            aggregate.merge(childResult);
        }
        return aggregate;
    }

    private Map<String, Object> prepareChildRowData(EntityRelationConfig relation, List<Map<String, Object>> importedParents,
            Map<String, Object> rowData)
    {
        if (relation == null || rowData == null || rowData.isEmpty())
        {
            return rowData;
        }
        LinkedHashMap<String, Object> prepared = new LinkedHashMap<>(rowData);
        LinkedHashSet<String> parentValues = resolveParentRelationValues(relation, importedParents);
        if (parentValues.isEmpty())
        {
            return prepared;
        }
        String childFieldKey = relation.getChildFieldKey();
        Object childValue = getRowValue(prepared, childFieldKey);
        if (parentValues.size() == 1)
        {
            Object parentRawValue = getRowValue(importedParents.get(0), relation.getParentFieldKey());
            String parentValue = normalizeRelationValue(parentRawValue);
            if (childValue == null)
            {
                prepared.put(childFieldKey, parentRawValue);
                return prepared;
            }
            if (!parentValue.equals(normalizeRelationValue(childValue)))
            {
                throw new ServiceException("子表关联字段 " + childFieldKey + " 与导入主表数据不匹配");
            }
            return prepared;
        }
        if (childValue == null)
        {
            throw new ServiceException("子表关联字段 " + childFieldKey + " 不能为空，必须匹配导入主表数据");
        }
        String normalizedChildValue = normalizeRelationValue(childValue);
        if (!parentValues.contains(normalizedChildValue))
        {
            throw new ServiceException("子表关联字段 " + childFieldKey + " 未匹配到本次导入的主表数据");
        }
        return prepared;
    }

    private LinkedHashSet<String> resolveParentRelationValues(EntityRelationConfig relation, List<Map<String, Object>> importedParents)
    {
        LinkedHashSet<String> parentValues = new LinkedHashSet<>();
        if (relation == null || importedParents == null || importedParents.isEmpty())
        {
            return parentValues;
        }
        for (Map<String, Object> parentRow : importedParents)
        {
            String normalized = normalizeRelationValue(getRowValue(parentRow, relation.getParentFieldKey()));
            if (StringUtils.isNotEmpty(normalized))
            {
                parentValues.add(normalized);
            }
        }
        return parentValues;
    }

    private String normalizeRelationValue(Object value)
    {
        if (value == null)
        {
            return null;
        }
        return String.valueOf(value).trim();
    }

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

    private static class ImportSheetResult
    {
        private final List<Map<String, Object>> rows = new ArrayList<>();
        private int fail;

        void addSuccess(Map<String, Object> row)
        {
            rows.add(row);
        }

        void incrementFail()
        {
            fail++;
        }

        void merge(ImportSheetResult other)
        {
            if (other == null)
            {
                return;
            }
            rows.addAll(other.getRows());
            fail += other.getFail();
        }

        int getSuccess()
        {
            return rows.size();
        }

        int getFail()
        {
            return fail;
        }

        List<Map<String, Object>> getRows()
        {
            return rows;
        }
    }

    // ======================== 数据写入辅助 ========================

    private List<DynamicEntityColumnValue> buildWriteValues(Map<String, Object> data,
            Set<String> actualColumns, String pkColumn)
    {
        List<DynamicEntityColumnValue> values = new ArrayList<>();
        if (data == null || data.isEmpty())
        {
            return values;
        }
        for (Map.Entry<String, Object> entry : data.entrySet())
        {
            String column = entry.getKey();
            if (StringUtils.isEmpty(column) || pkColumn.equals(column))
            {
                continue;
            }
            if (!isSafeIdentifier(column) || !actualColumns.contains(column))
            {
                continue;
            }
            DynamicEntityColumnValue cv = new DynamicEntityColumnValue();
            cv.setColumn(column);
            cv.setValue(entry.getValue());
            values.add(cv);
        }
        return values;
    }

    // ======================== 公共验证方法 ========================

    private String resolveSheetName(EntityRelationConfig relation)
    {
        if (relation == null)
        {
            throw new ServiceException("Entity relation config is null");
        }
        if (StringUtils.isNotEmpty(relation.getSheetName()))
        {
            return relation.getSheetName();
        }
        return relation.getChildEntityKey();
    }

    private void validateRelationConfig(List<EntityRelationConfig> relations)
    {
        if (relations == null)
        {
            return;
        }
        for (EntityRelationConfig relation : relations)
        {
            if (relation == null
                    || StringUtils.isEmpty(relation.getParentEntityKey())
                    || StringUtils.isEmpty(relation.getChildEntityKey())
                    || StringUtils.isEmpty(relation.getParentFieldKey())
                    || StringUtils.isEmpty(relation.getChildFieldKey()))
            {
                throw new ServiceException("Invalid entity relation config");
            }
        }
    }

    private void validateOptionFieldConfig(FieldConfig fieldConfig)
    {
        if (fieldConfig == null)
        {
            throw new ServiceException("Field config is null");
        }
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

    private EntityConfig requireEntityConfig(String entityKey)
    {
        EntityConfig ec = entityConfigMapper.selectEntityConfigByEntityKey(entityKey);
        if (ec == null || StringUtils.isEmpty(ec.getTableName()))
        {
            throw new ServiceException("Unknown entity_key: " + entityKey);
        }
        if (!isSafeIdentifier(ec.getTableName()))
        {
            throw new ServiceException("Invalid table_name in entity_config");
        }
        return ec;
    }

    private String requirePrimaryKeyColumn(String tableName)
    {
        String pkColumn = dynamicEntityMapper.selectPrimaryKeyColumn(tableName);
        if (!isSafeIdentifier(pkColumn))
        {
            throw new ServiceException("Primary key not found for table: " + tableName);
        }
        return pkColumn;
    }

    private static boolean isSafeIdentifier(String s)
    {
        return s != null && s.matches("^[a-zA-Z0-9_]+$");
    }

    private static long toLong(Object value)
    {
        if (value == null)
        {
            return 0L;
        }
        if (value instanceof Number)
        {
            return ((Number) value).longValue();
        }
        try
        {
            return Long.parseLong(value.toString());
        }
        catch (NumberFormatException e)
        {
            return 0L;
        }
    }

    // ======================== 样式 ========================

    private CellStyle createHeaderStyle(SXSSFWorkbook wb)
    {
        CellStyle style = wb.createCellStyle();
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setFillForegroundColor(IndexedColors.GREY_50_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setBorderRight(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        Font font = wb.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        font.setFontHeightInPoints((short) 11);
        style.setFont(font);
        return style;
    }

    private CellStyle createDataStyle(SXSSFWorkbook wb)
    {
        CellStyle style = wb.createCellStyle();
        style.setAlignment(HorizontalAlignment.LEFT);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderRight(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        Font font = wb.createFont();
        font.setFontHeightInPoints((short) 10);
        style.setFont(font);
        return style;
    }
}
