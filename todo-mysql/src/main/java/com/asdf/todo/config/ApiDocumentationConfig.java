package com.asdf.todo.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Api 문서화를 위한 Swagger 설정
@Configuration
public class ApiDocumentationConfig {
    @Bean
    public OpenAPI apiDocumentation() {
        return new OpenAPI()
                .info(
                        new Info()
                                .title("TODO List API")
                                .version("2.0")
                                .description("Spring Boot3를 이용한 TODO List API 문서"));
    }
}
