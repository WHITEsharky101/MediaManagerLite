package ru.whitesharky.mediamanagerlite.framework;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication()
@EnableAsync
@ComponentScan(basePackages = "ru.whitesharky.mediamanagerlite")
@EnableJpaRepositories(basePackages = "ru.whitesharky.mediamanagerlite.adapter.hibernate")
@EntityScan(basePackages = "ru.whitesharky.mediamanagerlite.domain")
public class MediaManagerApplication {
    public static void main(String[] args) {
        SpringApplication.run(MediaManagerApplication.class, args);
    }
}
