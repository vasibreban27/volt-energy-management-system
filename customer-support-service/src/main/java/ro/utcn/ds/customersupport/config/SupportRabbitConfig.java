package ro.utcn.ds.customersupport.config;

import org.springframework.amqp.core.DirectExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("messaging")
public class SupportRabbitConfig {
    @Bean
    DirectExchange supportExchange() {
        return new DirectExchange("support.events", true, false);
    }
}
