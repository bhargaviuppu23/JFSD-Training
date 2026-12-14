package com.example.approval.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.security.SecuritySchemes;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI/Swagger configuration documenting HttpOnly cookie JWT authentication
 * and the X-XSRF-TOKEN CSRF protection header.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Approval Workflow Management System API",
                version = "1.0.0",
                description = "REST API with JWT stored in HttpOnly cookie (accessToken) and CSRF protection "
                        + "(XSRF-TOKEN cookie + X-XSRF-TOKEN header on state-changing requests)."))
@SecuritySchemes({
    @SecurityScheme(
            name = "csrfToken",
            type = SecuritySchemeType.APIKEY,
            in = SecuritySchemeIn.HEADER,
            paramName = "X-XSRF-TOKEN",
            description = "CSRF token matching the XSRF-TOKEN cookie (auto-populated by Swagger UI)."),
    @SecurityScheme(
            name = "cookieAuth",
            type = SecuritySchemeType.APIKEY,
            in = SecuritySchemeIn.COOKIE,
            paramName = "accessToken",
            description = "HttpOnly JWT cookie set automatically on POST /api/auth/login.")
})
public class OpenApiConfig {
}
