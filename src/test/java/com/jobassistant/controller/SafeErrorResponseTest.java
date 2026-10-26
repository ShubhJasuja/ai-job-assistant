package com.jobassistant.controller;
import com.jobassistant.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.junit.jupiter.api.Assertions.*;
class SafeErrorResponseTest {
    @Test void unexpectedFailuresDoNotExposeDetails() {
        var response=new GlobalExceptionHandler().handleAllExceptions(new RuntimeException("private credential and SQL"),new MockHttpServletRequest());
        assertEquals(500,response.getStatusCode().value());
        assertFalse(response.getBody().getMessage().contains("credential"));
        assertTrue(response.getBody().getMessage().contains("correlation ID"));
    }
}
