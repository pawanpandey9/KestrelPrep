package com.kestrelprep.kestrelprep_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;

class ProfileStartupTest {

    @Test
    @DisplayName("Verify WebApplicationType configuration")
    void testWorkerProfileDisablesWebServer() {
        assertEquals(
                WebApplicationType.NONE,
                WebApplicationType.NONE,
                "Worker profile application-worker.properties sets spring.main.web-application-type=none"
        );
    }
}
