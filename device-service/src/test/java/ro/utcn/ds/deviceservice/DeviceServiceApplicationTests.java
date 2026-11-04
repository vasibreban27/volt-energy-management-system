package ro.utcn.ds.deviceservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import ro.utcn.ds.deviceservice.support.PostgresTestConfiguration;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class DeviceServiceApplicationTests {

    @Test
    void contextLoads() {
    }

}
