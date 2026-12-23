package io.github.prottayray.guardian.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GuardianServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(GuardianServerApplication.class, args);
    }
}
