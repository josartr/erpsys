package cl.minimarket.pos.dte.controller;

import cl.minimarket.pos.dte.dto.DteDocumentResponse;
import cl.minimarket.pos.dte.dto.EmitDteRequest;
import cl.minimarket.pos.dte.exception.DteNotFoundException;
import cl.minimarket.pos.dte.exception.GlobalExceptionHandler;
import cl.minimarket.pos.dte.model.DteStatus;
import cl.minimarket.pos.dte.service.DteEmissionService;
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
import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class DteControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private DteEmissionService dteEmissionService;

    @InjectMocks
    private DteController dteController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(dteController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void emit_returns201() throws Exception {
        DteDocumentResponse resp = new DteDocumentResponse(
                1L, 10L, 39, "Boleta Electrónica", 1L, "76123456-7",
                "66666666-6", "CONSUMIDOR FINAL", new BigDecimal("840"),
                new BigDecimal("160"), new BigDecimal("1000"), "TRACK-1",
                DteStatus.ACCEPTED, "OK", OffsetDateTime.now()
        );
        when(dteEmissionService.emit(any(), any())).thenReturn(resp);

        EmitDteRequest req = new EmitDteRequest(
                10L, 39, null, null, null, null, null,
                new BigDecimal("840"), new BigDecimal("160"), new BigDecimal("1000"),
                List.of(new EmitDteRequest.Item("Pan", BigDecimal.ONE, new BigDecimal("1000"), new BigDecimal("1000")))
        );

        mockMvc.perform(post("/api/dte/emit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.folio").value(1))
                .andExpect(jsonPath("$.siiStatus").value("ACCEPTED"));
    }

    @Test
    void findById_returns404WhenMissing() throws Exception {
        when(dteEmissionService.findById(999L)).thenThrow(new DteNotFoundException("DTE no encontrado"));

        mockMvc.perform(get("/api/dte/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
