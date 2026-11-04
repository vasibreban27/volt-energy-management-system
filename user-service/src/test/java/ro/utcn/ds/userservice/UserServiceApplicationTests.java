package ro.utcn.ds.userservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import ro.utcn.ds.userservice.support.PostgresTestConfiguration;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class UserServiceApplicationTests {

    @Test
    void contextLoads() {
    }

}
