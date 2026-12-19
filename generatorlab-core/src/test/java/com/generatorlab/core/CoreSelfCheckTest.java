package com.generatorlab.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.generatorlab.api.GeneratorLabApi;
import org.junit.jupiter.api.Test;

class CoreSelfCheckTest {
    @Test
    void apiVersionIsOne() {
        assertTrue(GeneratorLabApi.VERSION == 1);
        System.out.println("PASS generatorlab-core-v1 api=" + GeneratorLabApi.VERSION);
    }
}
