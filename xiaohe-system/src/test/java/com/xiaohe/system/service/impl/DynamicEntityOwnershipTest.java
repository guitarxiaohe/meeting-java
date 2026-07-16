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
