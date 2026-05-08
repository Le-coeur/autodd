package com.example.autodd;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.example.autodd.mapper")
public class AutoddApplication {

    public static void main(String[] args) {
        SpringApplication.run(AutoddApplication.class, args);
    }

}
