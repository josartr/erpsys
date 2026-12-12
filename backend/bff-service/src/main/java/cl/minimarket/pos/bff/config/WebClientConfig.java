package cl.minimarket.pos.bff.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Bean("userAuthWebClient")
    public WebClient userAuthWebClient(@Value("${services.user-auth.url}") String baseUrl) {
        return WebClient.builder().baseUrl(baseUrl).build();
    }

    @Bean("inventoryWebClient")
    public WebClient inventoryWebClient(@Value("${services.inventory.url}") String baseUrl) {
        return WebClient.builder().baseUrl(baseUrl).build();
    }

    @Bean("salesWebClient")
    public WebClient salesWebClient(@Value("${services.sales.url}") String baseUrl) {
        return WebClient.builder().baseUrl(baseUrl).build();
    }

    @Bean("dteSiiWebClient")
    public WebClient dteSiiWebClient(@Value("${services.dte-sii.url}") String baseUrl) {
        return WebClient.builder().baseUrl(baseUrl).build();
    }
}
