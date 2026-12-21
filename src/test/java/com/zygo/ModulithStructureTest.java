package com.zygo;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModulithStructureTest {
    @Test
    void verifyModules() {
        ApplicationModules.of(ZygoApplication.class).verify();
    }
}
