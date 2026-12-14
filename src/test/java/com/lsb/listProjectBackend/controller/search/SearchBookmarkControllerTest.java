package com.lsb.listProjectBackend.controller.search;

import com.lsb.listProjectBackend.config.GlobalDefaultExceptionHandler;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.search.SearchBookmarkItemTO;
import com.lsb.listProjectBackend.domain.search.SearchBookmarkItemValueTO;
import com.lsb.listProjectBackend.domain.search.SearchBookmarkOrderTO;
import com.lsb.listProjectBackend.service.search.SearchBookmarkService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SearchBookmarkControllerTest {
    private final SearchBookmarkService service = mock(SearchBookmarkService.class);

    @Test
    void acceptsCompleteOrderAndReturnsOrderedItems() throws Exception {
        var request = new SearchBookmarkOrderTO("b1", List.of("second", "first"));
        when(service.updateItemOrder(request)).thenReturn(List.of(
                new SearchBookmarkItemTO("b1", "second", 1, null, null),
                new SearchBookmarkItemTO("b1", "first", 2, null, null)));
        var mvc = MockMvcBuilders.standaloneSetup(new SearchBookmarkController(service)).build();
        mvc.perform(put("/api/search-bookmark/item/order").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"b1","values":["second","first"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].value").value("second"))
                .andExpect(jsonPath("$[0].seq").value(1))
                .andExpect(jsonPath("$[1].seq").value(2));
        verify(service).updateItemOrder(request);
    }

    @Test
    void updatesItemValue() throws Exception {
        var request = new SearchBookmarkItemValueTO("b1", "old", "new");
        when(service.updateItemValue(request)).thenReturn(new SearchBookmarkItemTO("b1", "new", 2, null, null));
        var mvc = MockMvcBuilders.standaloneSetup(new SearchBookmarkController(service)).build();
        mvc.perform(put("/api/search-bookmark/item/value").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"b1","oldValue":"old","newValue":"new"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("new"))
                .andExpect(jsonPath("$.seq").value(2));
        verify(service).updateItemValue(request);
    }

    @Test
    void returnsConflictWhenNewValueAlreadyExists() throws Exception {
        when(service.updateItemValue(any())).thenThrow(new LsbException(ErrorCode.SEARCH_BOOKMARK_VALUE_DUPLICATED,
                Map.of("id", "b1", "value", "taken")));
        var mvc = MockMvcBuilders.standaloneSetup(new SearchBookmarkController(service))
                .setControllerAdvice(new GlobalDefaultExceptionHandler()).build();
        mvc.perform(put("/api/search-bookmark/item/value").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"b1","oldValue":"old","newValue":"taken"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEARCH_BOOKMARK_VALUE_DUPLICATED"))
                .andExpect(jsonPath("$.args.value").value("taken"));
    }

    @Test
    void returnsBadRequestWhenOrderValidationFails() throws Exception {
        when(service.updateItemOrder(any())).thenThrow(new LsbException("Invalid order"));
        var mvc = MockMvcBuilders.standaloneSetup(new SearchBookmarkController(service))
                .setControllerAdvice(new GlobalDefaultExceptionHandler()).build();
        mvc.perform(put("/api/search-bookmark/item/order").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"b1","values":["first","first"]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Invalid order"))
                .andExpect(jsonPath("$.code").value("GENERIC"))
                .andExpect(jsonPath("$.args.detail").value("Invalid order"));
    }

    @Test
    void returnsInvalidArgumentForIllegalArgumentException() throws Exception {
        when(service.updateItemOrder(any())).thenThrow(new IllegalArgumentException("Path not found: $.a"));
        var mvc = MockMvcBuilders.standaloneSetup(new SearchBookmarkController(service))
                .setControllerAdvice(new GlobalDefaultExceptionHandler()).build();
        mvc.perform(put("/api/search-bookmark/item/order").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"b1","values":["first"]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_ARGUMENT"))
                .andExpect(jsonPath("$.detail").value("參數錯誤: Path not found: $.a"))
                .andExpect(jsonPath("$.args.detail").value("Path not found: $.a"));
    }
}
