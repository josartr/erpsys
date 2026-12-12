package cl.minimarket.pos.sales.controller;

import cl.minimarket.pos.sales.dto.CreateSaleRequest;
import cl.minimarket.pos.sales.dto.SaleResponse;
import cl.minimarket.pos.sales.exception.GlobalExceptionHandler;
import cl.minimarket.pos.sales.exception.ResourceNotFoundException;
import cl.minimarket.pos.sales.model.PaymentMethod;
import cl.minimarket.pos.sales.security.JwtUserPrincipal;
import cl.minimarket.pos.sales.service.SaleService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class SaleControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private SaleService saleService;

    @InjectMocks
    private SaleController saleController;

    @BeforeEach
    void setUp() {
        JwtUserPrincipal principal = new JwtUserPrincipal(2L, "cajero1@minimarket.cl", "CASHIER", "tok");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of(new SimpleGrantedAuthority("ROLE_CASHIER")))
        );
        mockMvc = MockMvcBuilders.standaloneSetup(saleController)
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createSale_returns201() throws Exception {
        SaleResponse resp = new SaleResponse(
                10L, 1L, 2L, "VTA-20261212-ABC123",
                new BigDecimal("4537.82"), new BigDecimal("862.18"), new BigDecimal("5400.00"),
                PaymentMethod.CASH, 39, 1L, "SII-MOCK-39-1", "ACCEPTED", OffsetDateTime.now(), List.of()
        );
        when(saleService.createSale(any(), any())).thenReturn(resp);

        CreateSaleRequest req = new CreateSaleRequest(
                1L, PaymentMethod.CASH, 39, null, null,
                List.of(new CreateSaleRequest.ItemRequest(1L, "7801610001066", "Cola Pack 6", "UNIT", BigDecimal.ONE, new BigDecimal("6"), new BigDecimal("5400.00"), BigDecimal.ZERO))
        );

        mockMvc.perform(post("/api/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.siiFolio").value(1))
                .andExpect(jsonPath("$.siiStatus").value("ACCEPTED"));
    }

    @Test
    void findById_returns404WhenMissing() throws Exception {
        when(saleService.findById(999L)).thenThrow(new ResourceNotFoundException("Venta no encontrada"));

        mockMvc.perform(get("/api/sales/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void cancelSale_returns200WithCreditNoteFolio() throws Exception {
        SaleResponse cancelled = new SaleResponse(
                10L, 1L, 2L, "VTA-20261212-ABC123",
                new BigDecimal("4537.82"), new BigDecimal("862.18"), new BigDecimal("5400.00"),
                PaymentMethod.CASH, 39, 1L, "SII-MOCK-39-1", "ACCEPTED",
                cl.minimarket.pos.sales.model.SaleStatus.CANCELLED,
                OffsetDateTime.now(), 1L, "Error de digitación",
                5L, "SII-MOCK-61-5", "ACCEPTED",
                OffsetDateTime.now(), List.of()
        );
        when(saleService.cancelSale(org.mockito.ArgumentMatchers.eq(10L), any(), any())).thenReturn(cancelled);

        mockMvc.perform(post("/api/sales/10/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Error de digitación\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.creditNoteFolio").value(5));
    }
}
