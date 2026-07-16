package com.xiaohe.system.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        assertThrows(InvocationTargetException.class, () -> method.invoke(service, Arrays.asList(relation)));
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
        InvocationTargetException exception = assertThrows(InvocationTargetException.class,
                () -> method.invoke(service, fieldConfig));
        assertEquals(ServiceException.class, exception.getTargetException().getClass());
    }

    @Test
    void shouldMatchMappedHeaderBeforeFallback() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        Method method = DynamicExcelService.class.getDeclaredMethod("resolveMappedFieldKey",
                String.class, Map.class, Map.class);
        method.setAccessible(true);
        Map<String, String> mapping = new LinkedHashMap<>();
        mapping.put("用户名", "user_name");
        Map<String, String> fallback = new LinkedHashMap<>();
        fallback.put("userName", "user_name");
        assertEquals("user_name", method.invoke(service, "用户名", mapping, fallback));
    }

    @Test
    void shouldNormalizeMappedTargetFieldAliasToConfiguredFieldKey() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        Method method = DynamicExcelService.class.getDeclaredMethod("resolveMappedFieldKey",
                String.class, Map.class, Map.class);
        method.setAccessible(true);
        Map<String, String> mapping = new LinkedHashMap<>();
        mapping.put("字段类型", "fieldType");
        Map<String, String> fallback = new LinkedHashMap<>();
        fallback.put("fieldType", "field_type");
        fallback.put("字段类型", "field_type");
        assertEquals("field_type", method.invoke(service, "字段类型", mapping, fallback));
    }

    @Test
    void shouldAcceptLegacyVisibleHeaderVariant() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        FieldConfig fieldConfig = new FieldConfig();
        fieldConfig.setFieldKey("is_visible");
        fieldConfig.setFieldName("是否显示-0-否,1-是");

        Method buildMethod = DynamicExcelService.class.getDeclaredMethod("buildHeaderToFieldKeyMap", List.class);
        buildMethod.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, String> headerToFieldKey = (Map<String, String>) buildMethod.invoke(service,
                Collections.singletonList(fieldConfig));

        Method resolveMethod = DynamicExcelService.class.getDeclaredMethod("resolveMappedFieldKey",
                String.class, Map.class, Map.class);
        resolveMethod.setAccessible(true);
        assertEquals("is_visible",
                resolveMethod.invoke(service, "是否显示: 0-否,1-是", Collections.emptyMap(), headerToFieldKey));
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

    @Test
    void shouldResolveDisplayLabelBackToValue() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        Method method = DynamicExcelService.class.getDeclaredMethod("resolveOptionValue",
                String.class, Map.class, Map.class);
        method.setAccessible(true);
        Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("100", "100");
        Map<String, String> labelMap = new LinkedHashMap<>();
        labelMap.put("研发部", "100");
        assertEquals("100", method.invoke(service, "研发部", valueMap, labelMap));
    }

    @Test
    void shouldMapSwitchLabelBackToZeroOrOne() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        FieldConfig fieldConfig = new FieldConfig();
        fieldConfig.setFieldKey("isVisible");
        fieldConfig.setFieldType("switch");

        Method preloadMethod = DynamicExcelService.class.getDeclaredMethod("preloadFieldOptions",
                String.class, List.class);
        preloadMethod.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, List<Map<String, Object>>> optionMap = (Map<String, List<Map<String, Object>>>) preloadMethod
                .invoke(service, "fieldConfig", Collections.singletonList(fieldConfig));

        Method resolveMethod = DynamicExcelService.class.getDeclaredMethod("resolveRawValue",
                FieldConfig.class, Object.class, Map.class);
        resolveMethod.setAccessible(true);

        assertEquals("1", resolveMethod.invoke(service, fieldConfig, "是", optionMap));
        assertEquals("0", resolveMethod.invoke(service, fieldConfig, "否", optionMap));
    }

    @Test
    void shouldUseInlineDropdownWhenOptionLabelsAreShort() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        Method method = DynamicExcelService.class.getDeclaredMethod("shouldUseInlineOptions", String[].class);
        method.setAccessible(true);
        String[] labels = new String[] {"正常", "停用", "待审核"};
        assertEquals(true, method.invoke(service, new Object[] {labels}));
    }

    @Test
    void shouldFallbackWhenInlineDropdownExceedsExcelLimit() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        Method method = DynamicExcelService.class.getDeclaredMethod("shouldUseInlineOptions", String[].class);
        method.setAccessible(true);
        String[] labels = new String[] {
                "这是一个非常长的下拉展示标签一号", "这是一个非常长的下拉展示标签二号", "这是一个非常长的下拉展示标签三号",
                "这是一个非常长的下拉展示标签四号", "这是一个非常长的下拉展示标签五号", "这是一个非常长的下拉展示标签六号",
                "这是一个非常长的下拉展示标签七号", "这是一个非常长的下拉展示标签八号", "这是一个非常长的下拉展示标签九号",
                "这是一个非常长的下拉展示标签十号", "这是一个非常长的下拉展示标签十一号", "这是一个非常长的下拉展示标签十二号",
                "这是一个非常长的下拉展示标签十三号", "这是一个非常长的下拉展示标签十四号", "这是一个非常长的下拉展示标签十五号"
        };
        assertEquals(false, method.invoke(service, new Object[] {labels}));
    }

    @Test
    void shouldAutoFillChildRelationWhenSingleParent() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        EntityRelationConfig relation = new EntityRelationConfig();
        relation.setParentFieldKey("id");
        relation.setChildFieldKey("parentId");
        List<Map<String, Object>> parents = new ArrayList<>();
        Map<String, Object> parent = new LinkedHashMap<>();
        parent.put("id", 9L);
        parents.add(parent);
        Map<String, Object> childRow = new LinkedHashMap<>();
        childRow.put("name", "子项A");

        Method method = DynamicExcelService.class.getDeclaredMethod("prepareChildRowData",
                EntityRelationConfig.class, List.class, Map.class);
        method.setAccessible(true);

        @SuppressWarnings("unchecked")
        Map<String, Object> prepared = (Map<String, Object>) method.invoke(service, relation, parents, childRow);
        assertEquals(9L, prepared.get("parentId"));
        assertEquals("子项A", prepared.get("name"));
    }

    @Test
    void shouldRejectChildRelationOutsideImportedParents() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        EntityRelationConfig relation = new EntityRelationConfig();
        relation.setParentFieldKey("id");
        relation.setChildFieldKey("parentId");
        List<Map<String, Object>> parents = new ArrayList<>();
        Map<String, Object> firstParent = new LinkedHashMap<>();
        firstParent.put("id", 11L);
        parents.add(firstParent);
        Map<String, Object> secondParent = new LinkedHashMap<>();
        secondParent.put("id", 12L);
        parents.add(secondParent);
        Map<String, Object> childRow = new LinkedHashMap<>();
        childRow.put("parentId", 99L);

        Method method = DynamicExcelService.class.getDeclaredMethod("prepareChildRowData",
                EntityRelationConfig.class, List.class, Map.class);
        method.setAccessible(true);

        InvocationTargetException exception = assertThrows(InvocationTargetException.class,
                () -> method.invoke(service, relation, parents, childRow));
        assertEquals(ServiceException.class, exception.getTargetException().getClass());
    }

    @Test
    void shouldFilterConfiguredRelationsByChildrenContext() throws Exception
    {
        DynamicExcelService service = new DynamicExcelService();
        EntityRelationConfig first = new EntityRelationConfig();
        first.setChildEntityKey("orderItem");
        first.setChildFieldKey("orderId");
        first.setSheetName("默认明细");
        EntityRelationConfig second = new EntityRelationConfig();
        second.setChildEntityKey("orderLog");
        second.setChildFieldKey("orderId");
        second.setSheetName("日志");
        String childrenJson = "[{\"entityKey\":\"orderItem\",\"sheetName\":\"订单明细\",\"relationField\":{\"childKey\":\"orderId\"}}]";

        Method method = DynamicExcelService.class.getDeclaredMethod("applyChildrenContext", List.class, String.class);
        method.setAccessible(true);

        @SuppressWarnings("unchecked")
        List<EntityRelationConfig> filtered = (List<EntityRelationConfig>) method.invoke(service,
                Arrays.asList(first, second), childrenJson);
        assertEquals(1, filtered.size());
        assertEquals("orderItem", filtered.get(0).getChildEntityKey());
        assertEquals("订单明细", filtered.get(0).getSheetName());
    }
}
