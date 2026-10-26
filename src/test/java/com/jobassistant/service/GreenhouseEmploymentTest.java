package com.jobassistant.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class GreenhouseEmploymentTest {
    private final ObjectMapper mapper=new ObjectMapper();
    @Test void unrelatedInternshipAndContractorBoilerplateCannotClassifyASeniorJob() throws Exception {
        assertThat(GreenhouseJobSource.employmentType(mapper.readTree("""
            {"title":"Senior Product Designer", "content":"Our company offers an internship program and hires contractors."}
            """))).isNull();
    }
    @Test void explicitRoleOrEmploymentMetadataIsUsed() throws Exception {
        assertThat(GreenhouseJobSource.employmentType(mapper.readTree("""
            {"title":"Finance analyst", "metadata":[{"name":"Employment Type","value":"Full-time"}],"content":"We also hire interns."}
            """))).isEqualTo("FULL_TIME");
        assertThat(GreenhouseJobSource.employmentType(mapper.readTree("""
            {"title":"Marketing Intern", "metadata":[{"name":"Job Type","value":["Full-time"]}]}
            """))).isEqualTo("INTERNSHIP");
    }
}
