package com.xiaohe.system.service;

import java.util.Set;
import java.util.List;
import java.util.Map;
import com.xiaohe.system.domain.FieldConfig;

/**
 * Generic business-table list/delete using entity_config + field_config.
 *
 * @author xiaohe
 */
public interface IDynamicEntityDataService
{
    boolean isAllowedOrderColumn(String entityKey, String columnUnderScore);

    String resolveTableName(String entityKey);

    String resolvePrimaryKeyColumn(String entityKey);

    List<FieldConfig> resolveFieldConfigs(String entityKey);

    Set<String> resolveColumnNames(String entityKey);

    String resolveOwnershipColumn(String entityKey);

    boolean verifyRowOwnership(String entityKey, Long id, Long userId);

    List<Map<String, Object>> selectEntityRowList(String entityKey);

    List<Map<String, Object>> selectEntityRowList(String entityKey, Integer pageNum, Integer pageSize, String orderBy,
            Boolean reasonable);

    Map<String, Object> selectEntityRowById(String entityKey, Long id);

    int deleteEntityRowsByIds(String entityKey, Long[] ids);

    Map<String, Object> insertEntityRow(String entityKey, Map<String, Object> data, String operatorUserName, Long operatorUserId);

    Long insertEntityRowAndReturnId(String entityKey, Map<String, Object> data, String operatorUserName, Long operatorUserId);

    Map<String, Object> updateEntityRow(String entityKey, Long id, Map<String, Object> data, String operatorUserName,
            Long operatorUserId);

    int updateEntityRowWithoutSelect(String entityKey, Long id, Map<String, Object> data, String operatorUserName,
            Long operatorUserId);

    // 清除元数据缓存（field_config/entity_config 变更后调用）
    void evictMetadataCache(String entityKey);
}
