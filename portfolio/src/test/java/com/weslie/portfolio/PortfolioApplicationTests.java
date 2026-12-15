package com.weslie.portfolio;

import com.weslie.portfolio.config.TestContainerConfig;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.junit.jupiter.api.Test;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestContainerConfig.class)
class PortfolioApplicationTests {

    @Test
    void contextLoads() {
    }
}
