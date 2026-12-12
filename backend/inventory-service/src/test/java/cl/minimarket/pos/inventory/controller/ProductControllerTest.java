package cl.minimarket.pos.inventory.controller;

import cl.minimarket.pos.inventory.dto.CreateProductRequest;
import cl.minimarket.pos.inventory.dto.PosProductResponse;
import cl.minimarket.pos.inventory.exception.GlobalExceptionHandler;
import cl.minimarket.pos.inventory.exception.ProductNotFoundException;
import cl.minimarket.pos.inventory.model.UnitType;
import cl.minimarket.pos.inventory.service.ProductService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ProductControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private ProductService productService;

    @InjectMocks
    private ProductController productController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(productController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private PosProductResponse sampleProduct() {
        return new PosProductResponse(
                1L, "BEB-COLA-350", null, "Bebida Cola Lata 350ml",
                UnitType.UNIT, "7801610001011", "Unidad 350ml",
                new BigDecimal("1.000"), new BigDecimal("1000.00"),
                new BigDecimal("1000.00"), new BigDecimal("120.000")
        );
    }

    @Test
    void findAll_returns200() throws Exception {
        when(productService.findAll()).thenReturn(List.of(sampleProduct()));

        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].sku").value("BEB-COLA-350"));
    }

    @Test
    void createProduct_returns201() throws Exception {
        CreateProductRequest request = new CreateProductRequest(
                1L, "BEB-COLA-350", null, "Bebida Cola Lata 350ml", "Lata",
                UnitType.UNIT, new BigDecimal("650.00"), new BigDecimal("1000.00"),
                new BigDecimal("120.000"), new BigDecimal("24.000"), List.of()
        );
        when(productService.createProduct(any(CreateProductRequest.class))).thenReturn(sampleProduct());

        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.productId").value(1));
    }

    @Test
    void findById_returns404WhenMissing() throws Exception {
        when(productService.findById(999L)).thenThrow(new ProductNotFoundException("Producto no encontrado"));

        mockMvc.perform(get("/api/products/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void scanByCode_returns200() throws Exception {
        when(productService.scanByCode("7801610001011")).thenReturn(sampleProduct());

        mockMvc.perform(get("/api/products/scan/7801610001011"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finalPrice").value(1000.00));
    }

    @Test
    void deleteProduct_returns204() throws Exception {
        doNothing().when(productService).deleteProduct(1L);

        mockMvc.perform(delete("/api/products/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void restoreStock_returns200() throws Exception {
        when(productService.restoreStock(any())).thenReturn(List.of(sampleProduct()));

        String body = """
                {"items":[{"productId":1,"quantity":2,"conversionFactor":6}]}
                """;
        mockMvc.perform(post("/api/products/stock/restore")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].productId").value(1));
    }
}
