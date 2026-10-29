package com.jobassistant.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SavedJobSearchTest {
    private final ObjectMapper json=new ObjectMapper();
    @Test void retainsAllFiltersAndLegacyStringPostingWindows(){var result=SavedJobSearch.read(json,"""
        {"keyword":"Accountant","location":"India","company":"Employer","skill":"Excel","remote":true,"employmentType":"FULL_TIME","postedWithinDays":"14","source":"ashby","arrangement":"HYBRID","experience":"ENTRY_LEVEL","capability":"EXTERNAL_APPLY","pay":"DISCLOSED","sort":"RELEVANCE"}
        """);assertThat(result.postedWithinDays()).isEqualTo(14);assertThat(result.company()).isEqualTo("Employer");assertThat(result.feed().source()).isEqualTo("ashby");assertThat(result.feed().pay()).isEqualTo("DISCLOSED");assertThat(result.feed().relevance()).isTrue();}
    @Test void rejectsMalformedAndUnsupportedStoredFilters(){for(String content:new String[]{"[]","{\"remote\":\"true\"}","{\"postedWithinDays\":0}","{\"postedWithinDays\":1.5}","{\"sort\":\"FAKE\"}","{\"capability\":\"AUTOMATIC\"}","{\"keyword\":1}","{\"userId\":1}"})assertThatThrownBy(()->SavedJobSearch.read(json,content)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);}
}
