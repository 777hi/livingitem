package com.qiqi.li.living.perf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** 领域目录回归：内置功能全部登记且不重名，未知功能兜底到 other。 */
class PerfDomainCatalogTest {

    @Test
    void everyRegisteredBuiltinFunctionBelongsToCatalog() {
        var functions = com.qiqi.li.living.api.LivingItemManager.getAllFunctions();
        assertFalse(functions.isEmpty(), "内置功能注册表不能为空");
        for (var function : functions) {
            PerfDomainCatalog.Domain domain = PerfDomainCatalog.domainOf(function.getFunctionId());
            assertNotEquals(PerfDomainCatalog.OTHER_ID, domain.id(),
                "内置功能未登记领域: " + function.getFunctionId());
        }
    }

    @Test
    void catalogHasNoDuplicateFunctionIdsAndEndsWithOther() {
        Set<String> seen = new HashSet<>();
        for (PerfDomainCatalog.Domain domain : PerfDomainCatalog.builtin()) {
            for (String functionId : domain.functionIds()) {
                assertTrue(seen.add(functionId), "功能 ID 重复登记: " + functionId);
            }
        }
        assertEquals(22, PerfDomainCatalog.builtin().size());
        assertEquals(23, PerfDomainCatalog.all().size());
        assertEquals(PerfDomainCatalog.OTHER, PerfDomainCatalog.all().get(22));
    }

    @Test
    void unknownFunctionFallsBackToOther() {
        assertEquals("other", PerfDomainCatalog.domainOf("third_party_machine").id());
        assertEquals("其他 / 未分类", PerfDomainCatalog.domainOf("third_party_machine").label());
        assertEquals("other", PerfDomainCatalog.domainOf(null).id());
        assertEquals("water", PerfDomainCatalog.domainOf("living_bucket").id());
        assertEquals("redstone", PerfDomainCatalog.domainOf("living_copper").id());
        assertEquals("map", PerfDomainCatalog.domainOf("living_ender_pearl").id());
    }
}
