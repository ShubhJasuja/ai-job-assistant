package com.jobassistant.service;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class JobGeographyTest {
    @Test void suppliedCountryWinsOverAmbiguousCitiesAndIndianStatesNormalizeWithoutInventingUnknownLocations(){assertThat(JobLocations.countryOf("PK","Hyderabad")).isEqualTo("PK");assertThat(JobLocations.countryOf(null,"Hyderabad, Pakistan")).isEqualTo("PK");assertThat(JobLocations.countryOf(null,"Basti, Uttar Pradesh")).isEqualTo("IN");assertThat(JobLocations.countryOf("IND","Remote")).isEqualTo("IN");assertThat(JobLocations.countryOf(null,"Indiana, USA")).isEqualTo("US");assertThat(JobLocations.countryOf(null,"Location not supplied")).isNull();}
    @Test void explicitSeniorityAndInternTitlesNormalizeButYearsAreNotInvented(){var job=com.jobassistant.entity.Job.builder().title("Growth Marketing Intern").location("Delhi").employmentType("FullTime").build();JobText.normalizeMetadata(job);assertThat(job.getExperienceLevel()).isEqualTo("ENTRY_LEVEL");assertThat(job.getEmploymentType()).isEqualTo("INTERNSHIP");assertThat(job.getCountryCode()).isEqualTo("IN");assertThat(JobText.experienceLevel("Accounting specialist")).isNull();assertThat(JobText.experienceLevel("Senior operations analyst")).isEqualTo("SENIOR");}
}
