package edu.zjut.edushare.usage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication(scanBasePackages = "edu.zjut.edushare")
@EnableFeignClients
public class UsageApplication {
    public static void main(String[] args) {
        SpringApplication.run(UsageApplication.class, args);
    }
}
