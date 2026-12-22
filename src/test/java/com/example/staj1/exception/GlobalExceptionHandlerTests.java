package com.example.staj1.exception;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalExceptionHandlerTests {
    static final String SECRET = "could not execute statement [users_email_key]";

    @RestController
    static class FailingController {
        @GetMapping("/fail/{kind}") String fail(@PathVariable String kind) {
            throw switch (kind) {
                case "ours" -> new InvalidRequestException("Geçersiz sayfa.");
                case "library" -> new IllegalArgumentException(SECRET);
                case "constraint" -> new DataIntegrityViolationException(SECRET);
                default -> new IllegalStateException(SECRET);
            };
        }
        @GetMapping("/number/{id}") String number(@PathVariable Integer id) { return "ok"; }
        @PostMapping(value = "/json", consumes = MediaType.APPLICATION_JSON_VALUE) String json() { return "ok"; }
    }

    MockMvc mvc = MockMvcBuilders.standaloneSetup(new FailingController())
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    void assertGeneric(String path, int status, String message) throws Exception {
        String body = mvc.perform(get(path)).andExpect(status().is(status))
                .andExpect(jsonPath("$.message").value(message))
                .andReturn().getResponse().getContentAsString();
        assertFalse(body.contains("users_email_key"));
    }

    @Test void ownMessageIsShown() throws Exception { assertGeneric("/fail/ours", 400, "Geçersiz sayfa."); }

    @Test void technicalDetailsAreHidden() throws Exception {
        assertGeneric("/fail/library", 400, "Geçersiz istek.");
        assertGeneric("/fail/constraint", 409, "Bu bilgiler mevcut kayıtlarla çakışıyor. Kontrol edip tekrar deneyin.");
        assertGeneric("/fail/other", 500, "Beklenmeyen bir hata oluştu. Lütfen daha sonra tekrar deneyin.");
        assertGeneric("/number/abc", 400, "Geçersiz istek.");
    }

    @Test void springErrorsKeepTheirStatusAndHeaders() throws Exception {
        mvc.perform(delete("/json")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"))
                .andExpect(jsonPath("$.message").value("Bu işlem desteklenmiyor."));
        mvc.perform(post("/json").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value("Geçersiz istek."));
    }
}
