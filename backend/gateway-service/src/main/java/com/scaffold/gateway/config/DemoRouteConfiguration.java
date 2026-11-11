package com.scaffold.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
@ConditionalOnProperty(name = "scaffold.example.enabled", havingValue = "true")
class DemoRouteConfiguration {
    @Bean
    RouteLocator demoRoutes(RouteLocatorBuilder builder,
                            @Value("${scaffold.example.uri:http://127.0.0.1:8002}") String uri) {
        return builder.routes()
                .route("demo-service", route -> route.path("/api/demo/**").uri(uri))
                .build();
    }
}
