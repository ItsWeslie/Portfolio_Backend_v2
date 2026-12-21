package com.weslie.portfolio;

import com.weslie.portfolio.config.TestContainerConfig;
import com.weslie.portfolio.repository.AdminRepo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestContainerConfig.class)
class PortfolioApplicationTests {

    @Test
    void startupWithoutBootstrapCredentialsCreatesNoAdmin(@Autowired AdminRepo admins) {
        assertEquals(0, admins.count());
    }
}
