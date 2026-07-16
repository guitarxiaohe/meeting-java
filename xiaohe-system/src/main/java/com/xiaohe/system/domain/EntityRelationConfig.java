package com.xiaohe.system.domain;

import java.io.Serializable;
import lombok.Data;

/**
 * 动态实体主子表关系配置
 */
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
