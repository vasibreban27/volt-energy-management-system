package ro.utcn.ds.loadbalancing;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LoadBalancingApplication {
    public static void main(String[] args) { SpringApplication.run(LoadBalancingApplication.class, args); }
}
