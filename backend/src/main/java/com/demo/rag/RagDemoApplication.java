package com.demo.rag;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class RagDemoApplication {

    public static void main(String[] args) {
        // Evita el error de PostgreSQL con el alias legacy de Windows "America/Buenos_Aires"
        TimeZone.setDefault(TimeZone.getTimeZone("America/Argentina/Buenos_Aires"));
        SpringApplication.run(RagDemoApplication.class, args);
    }
}
