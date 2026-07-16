package com.xiaohe.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.xiaohe.system.domain.EntityRelationConfig;

public interface EntityRelationConfigMapper
{
    List<EntityRelationConfig> selectEnabledRelationsByParentEntityKey(@Param("parentEntityKey") String parentEntityKey);
}
