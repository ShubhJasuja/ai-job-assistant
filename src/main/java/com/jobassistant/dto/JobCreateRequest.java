package com.jobassistant.dto;

import com.jobassistant.enums.RemoteStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * Request for manually adding a job via the API.
 */
@Data
public class JobCreateRequest {

    @NotBlank(message = "Title is required")
    @Size(max=512)
    private String title;

    @NotBlank(message = "Company is required")
    @Size(max=255)
    private String company;

    @Size(max=4000) private String location;

    private RemoteStatus remoteStatus;

    @Size(max=50) private String employmentType;

    @Size(max=200000) private String description;

    @Size(max=1024) private String applicationUrl;

    @Size(max=255) private String sourceJobId;

    private LocalDate postedDate;

    private LocalDate deadline;

    @Size(max=100) private List<@Size(max=255) String> skills;
}
