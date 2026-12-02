package br.com.balaio.api_gateway;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class DocumentacaoConfiguration implements WebMvcConfigurer {
    private static final String RAIZ_SWAGGER_UI = "classpath:/META-INF/resources/webjars/swagger-ui/";

    private final String versaoSwaggerUi;

    DocumentacaoConfiguration(@Value("${swagger-ui.version:5.32.14}") String versaoSwaggerUi) {
        this.versaoSwaggerUi = versaoSwaggerUi;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/docs/assets/**")
                .addResourceLocations(RAIZ_SWAGGER_UI + versaoSwaggerUi + "/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/docs").setViewName("forward:/docs/index.html");
        registry.addViewController("/docs/").setViewName("forward:/docs/index.html");
    }
}
