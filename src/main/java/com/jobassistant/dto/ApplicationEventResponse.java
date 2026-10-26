package com.jobassistant.dto;

import com.jobassistant.entity.ApplicationEvent;
import com.jobassistant.enums.ApplicationStatus;
import java.time.LocalDateTime;

/** Audit responses expose event data without traversing lazy entity relationships. */
public record ApplicationEventResponse(Long id, ApplicationStatus fromStatus,
                                       ApplicationStatus toStatus, String notes, LocalDateTime createdAt) {
    public static ApplicationEventResponse from(ApplicationEvent event) {
        return new ApplicationEventResponse(event.getId(), event.getFromStatus(), event.getToStatus(),
                event.getNotes(), event.getCreatedAt());
    }
}
