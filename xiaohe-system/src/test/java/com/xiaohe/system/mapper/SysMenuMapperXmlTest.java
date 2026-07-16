package com.xiaohe.system.mapper;

import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import com.xiaohe.common.core.domain.entity.SysMenu;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

class SysMenuMapperXmlTest
{
    @Test
    void checkMenuNameUniqueShouldQualifyColumnsInSelfJoinQuery() throws Exception
    {
        Map<String, Object> params = new HashMap<>();
        params.put("menuName", "发送消息");
        params.put("parentId", 100L);
        String sql = getSql("com.xiaohe.system.mapper.SysMenuMapper.checkMenuNameUnique", params);

        assertTrue(sql.contains("where m.menu_name=? and m.parent_id = ?"),
                "checkMenuNameUnique should qualify self-join columns to avoid ambiguous SQL: " + sql);
    }

    @Test
    void selectMenuByIdShouldQualifyColumnsInSelfJoinQuery() throws Exception
    {
        Map<String, Object> params = new HashMap<>();
        params.put("menuId", 1L);
        String sql = getSql("com.xiaohe.system.mapper.SysMenuMapper.selectMenuById", params);

        assertTrue(sql.contains("where m.menu_id = ?"),
                "selectMenuById should qualify self-join columns to avoid ambiguous SQL: " + sql);
    }

    private String getSql(String statementId, Object parameterObject) throws Exception
    {
        Configuration configuration = new Configuration();
        configuration.getTypeAliasRegistry().registerAlias("SysMenu", SysMenu.class);
        String resource = "mapper/system/SysMenuMapper.xml";
        try (InputStream inputStream = Resources.getResourceAsStream(resource))
        {
            XMLMapperBuilder mapperBuilder = new XMLMapperBuilder(
                    inputStream, configuration, resource, configuration.getSqlFragments());
            mapperBuilder.parse();
        }

        MappedStatement mappedStatement = configuration.getMappedStatement(statementId);
        BoundSql boundSql = mappedStatement.getBoundSql(parameterObject);
        return boundSql.getSql().replaceAll("\\s+", " ").trim();
    }
}
