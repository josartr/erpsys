package cl.minimarket.pos.bff.controller;

import cl.minimarket.pos.bff.dto.InventorySummaryResponse;
import cl.minimarket.pos.bff.dto.ProductDto;
import cl.minimarket.pos.bff.exception.GlobalExceptionHandler;
import cl.minimarket.pos.bff.security.JwtUserPrincipal;
import cl.minimarket.pos.bff.service.BffService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class BffControllerTest {

    private MockMvc mockMvc;

    @Mock
    private BffService bffService;

    @InjectMocks
    private BffController bffController;

    @BeforeEach
    void setUp() {
        JwtUserPrincipal principal = new JwtUserPrincipal(1L, "admin@minimarket.cl", "ADMIN", "tok");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );
        mockMvc = MockMvcBuilders.standaloneSetup(bffController)
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void getInventorySummary_returns200() throws Exception {
        InventorySummaryResponse summary = new InventorySummaryResponse(
                1L, 5, 4, 1, new BigDecimal("100.000"), new BigDecimal("150000.00")
        );
        when(bffService.getInventorySummary(any())).thenReturn(summary);

        mockMvc.perform(get("/api/bff/inventory-summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAvailableProducts").value(5))
                .andExpect(jsonPath("$.estimatedInventoryValue").value(150000.00));
    }

    @Test
    void getAvailableProducts_returns200() throws Exception {
        ProductDto product = new ProductDto(
                1L, "BEB-COLA-350", null, "Bebida Cola 350ml", "UNIT",
                "7801610001011", "Unidad", BigDecimal.ONE,
                new BigDecimal("1000.00"), new BigDecimal("1000.00"), new BigDecimal("120.000")
        );
        when(bffService.getAvailableProducts(any())).thenReturn(List.of(product));

        mockMvc.perform(get("/api/bff/products/available"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sku").value("BEB-COLA-350"));
    }
}
