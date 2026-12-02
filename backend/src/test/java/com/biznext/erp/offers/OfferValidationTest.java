package com.biznext.erp.offers;

import com.biznext.erp.ApiException;
import com.biznext.erp.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = OfferController.class)
@Import(GlobalExceptionHandler.class)
class OfferValidationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OfferService offerService;

    @Test
    void offerController_shouldRejectInvalidDtoAndAcceptValidDto() throws Exception {
        mockMvc.perform(post("/api/offers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "name": "   ",
                                  "offerType": "festival",
                                  "discountType": "percentage",
                                  "discountValue": -10.0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.discountValue").exists());

        OfferEntity saved = new OfferEntity();
        saved.setId(1L);
        saved.setBusinessId(1L);
        saved.setName("Diwali Sale");
        saved.setOfferType("festival");
        saved.setDiscountType("percentage");
        when(offerService.create(any())).thenReturn(saved);

        mockMvc.perform(post("/api/offers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 1,
                                  "name": "Diwali Sale",
                                  "offerType": "festival",
                                  "discountType": "percentage",
                                  "discountValue": 15.0
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Diwali Sale"));

        when(offerService.update(any(), any(), any()))
                .thenThrow(new ApiException("Access denied: offer does not belong to this business.", HttpStatus.FORBIDDEN));

        mockMvc.perform(put("/api/offers/5?businessId=2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "businessId": 2,
                                  "name": "Hack",
                                  "offerType": "festival",
                                  "discountType": "percentage",
                                  "discountValue": 10.0
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void offerService_shouldEnforceDateRangePercentageAndTargetOwnership() {
        OfferRepository repo = mock(OfferRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        OfferService service = new OfferService(repo, jdbc);

        LocalDateTime now = LocalDateTime.now();
        OfferRequest badDates = new OfferRequest(
                1L, "Sale", "festival", "percentage", 10.0,
                null, null, "all", null, null, null,
                now.plusDays(5), now.plusDays(1), true, null, null);
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.create(badDates)).getStatus());

        OfferRequest over100 = new OfferRequest(
                1L, "Sale", "festival", "percentage", 120.0,
                null, null, "all", null, null, null,
                null, null, true, null, null);
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> service.create(over100)).getStatus());

        when(jdbc.queryForList("SELECT id, business_id FROM products WHERE id = ?", 99L))
                .thenReturn(List.of(Map.of("id", 99L, "business_id", 2L)));
        OfferRequest crossTarget = new OfferRequest(
                1L, "Product Deal", "product_discount", "fixed", 10.0,
                null, null, "product", 99L, null, null,
                null, null, true, null, null);
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.create(crossTarget)).getStatus());

        OfferEntity existing = new OfferEntity();
        existing.setId(5L);
        existing.setBusinessId(1L);
        when(repo.findById(5L)).thenReturn(Optional.of(existing));
        OfferRequest validUpdate = new OfferRequest(
                2L, "Updated", "festival", "percentage", 10.0,
                null, null, "all", null, null, null,
                null, null, true, null, null);
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> service.update(5L, 2L, validUpdate)).getStatus());
    }
}
