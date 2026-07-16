package com.xiaohe.system.mapper;

import static org.junit.jupiter.api.Assertions.assertTrue;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

class FieldConfigMetadataTest
{
    @Test
    void fieldConfigMapperShouldMapWidthColumn() throws Exception
    {
        String mapperXml = read("src/main/resources/mapper/system/FieldConfigMapper.xml");

        assertTrue(mapperXml.contains("property=\"width\""),
                "FieldConfigMapper.xml should map width column for front-end field metadata");
        assertTrue(mapperXml.contains("column=\"width\""),
                "FieldConfigMapper.xml should read width column from field_config");
    }

    @Test
    void fieldConfigInitSqlShouldDefineWidthWithDefault200() throws Exception
    {
        String initSql = read("../sql/field_config_init.sql");

        assertTrue(initSql.contains("`width` int DEFAULT '200'"),
                "field_config_init.sql should define width with default 200");
    }

    @Test
    void fieldConfigSeedShouldIncludeSelectMappingMetadata() throws Exception
    {
        String seedSql = read("../sql/20260604_field_config_fieldconfig_seed.sql");

        assertTrue(seedSql.contains("'fieldConfig', 'select_value_field'"),
                "field_config seed should include select_value_field metadata");
        assertTrue(seedSql.contains("'fieldConfig', 'select_label_field'"),
                "field_config seed should include select_label_field metadata");
        assertTrue(seedSql.contains("'fieldConfig', 'subtitle'"),
                "field_config seed should include subtitle metadata");
    }

    private String read(String relativePath) throws Exception
    {
        Path baseDir = Paths.get("").toAbsolutePath();
        return new String(Files.readAllBytes(baseDir.resolve(relativePath)), StandardCharsets.UTF_8);
    }
}
