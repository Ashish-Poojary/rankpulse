package com.demo.ranktracker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:context-loads-test",
        "tracker.check-on-startup=false",
        "tracker.check-cron=-",
        "search.api-key=test-key"
})
class RanktrackerApplicationTests {

    @Test
    void contextLoads() {
    }
}
