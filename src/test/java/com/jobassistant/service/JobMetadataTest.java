package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.Job;
import com.jobassistant.dto.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.time.*;
import static org.assertj.core.api.Assertions.*;

class JobMetadataTest {
    @Test void indianEmployerPayFormatsAreRetainedWithoutCurrencyOrPeriodConversion(){
        for(String text:new String[]{"Stipend: Rs. 20,000 per month.","Salary: 6–8 LPA.","CTC: 10 lakhs per annum.","Monthly stipend: rupees 15000."})
            assertThat(JobCompensation.description(text)).isEqualTo(text);
        assertThat(JobCompensation.description("We have 10 lakh users and offer competitive salary.")).isNull();
        assertThat(JobCompensation.description("Tell us your salary expectations: 8 LPA.")).isNull();
        assertThat(JobCompensation.description("Compensation includes an equipment allowance of Rs. 20,000.")).isNull();
    }
    @Test void adjacentPayHeadingAndRangeRetainPeriodGeographyEstimateAndOteContext(){
        assertThat(JobCompensation.description("The reasonably estimated yearly salary for this role is:\n\nUSD 50,000–USD 70,000\n\nAbout us")).isEqualTo("The reasonably estimated yearly salary for this role is: USD 50,000–USD 70,000");
        assertThat(JobCompensation.description("Base salary in Canada is:\nCAD 50,000–CAD 70,000")).contains("Canada","CAD 50,000");
        assertThat(JobCompensation.description("The base salary range is only applicable to candidates based in Canada.\n\nBase salary range:\nCAD 50,000–CAD 70,000")).contains("Employer note:","only applicable","Canada");
        assertThat(JobCompensation.description("For sales roles this range includes sales commissions and annual base salary (OTE).\n\nAnnual Salary:\nUSD 50,000–USD 70,000\n\nOther details")).contains("Annual Salary: USD 50,000–USD 70,000","Employer note:","sales commissions","OTE");
    }
    @Test void explicitDescriptionPayRetainsEmployerEstimatesAndGeographicQualifiers(){
        String sentence="For roles in London, the estimated base salary range is GBP 80,000–GBP 90,000 per year.";
        assertThat(JobCompensation.description("We hire carefully. "+sentence+" Benefits depend on location.")).isEqualTo(sentence);
        assertThat(JobCompensation.description("Intern stipend: INR 20,000 per month.")).isEqualTo("Intern stipend: INR 20,000 per month.");
        assertThat(JobCompensation.description("Discuss your salary expectations of USD 90,000 with us.")).isNull();
        assertThat(JobCompensation.description("Competitive compensation and USD 50 office supplies allowance. Our salary is not disclosed.")).isNull();
        assertThat(JobCompensation.description("We offer competitive compensation and strong benefits.")).isNull();
    }
    private final ObjectMapper mapper=new ObjectMapper();
    @Test void allZeroStructuredRangesAreUnavailableButExplicitEmployerWordingIsPreserved() throws Exception {
        assertThat(JobCompensation.lever(mapper.readTree("{\"salaryRange\":{\"min\":0,\"max\":0,\"currency\":\"INR\",\"interval\":\"per-year-salary\"}}"))).isNull();
        assertThat(JobCompensation.greenhouse(mapper.readTree("{\"pay_input_ranges\":[{\"min_cents\":0,\"max_cents\":0,\"currency_type\":\"INR\"}]}"))).isNull();
        assertThat(JobCompensation.lever(mapper.readTree("{\"salaryRange\":{\"min\":0,\"max\":15000,\"currency\":\"INR\",\"interval\":\"month\"}}"))).contains("15,000/month");
        assertThat(JobCompensation.description("Stipend: INR 0/month; this is an unpaid internship.")).contains("unpaid internship");
    }
    @Test void preservesOffsetsAndDistinguishesDateOnlyMalformedAndFuturePublication(){
        Job job=Job.builder().build();JobPublication.apply(job,"2026-10-20T00:15:00+05:30");
        assertThat(job.getPublishedAt()).isEqualTo(Instant.parse("2026-10-19T18:45:00Z"));assertThat(job.getPostedDate()).hasToString("2026-10-19");
        JobPublication.apply(job,"2026-10-20");assertThat(job.getPublishedAt()).isNull();assertThat(job.getPublicationBasis()).isEqualTo("DATE");
        for(String invalid:new String[]{"bad","2026-02-30","2026-10-20T12:00:00","2999-01-01T00:00:00Z"}){JobPublication.apply(job,invalid);assertThat(job.getPublishedAt()).isNull();assertThat(job.getPostedDate()).isNull();}
    }
    @ParameterizedTest @CsvSource({"15000,15000,INR,month,₹15#000/month","600000,1000000,INR,year,₹6#00#000–₹10#00#000/year","40000,60000,INR,month,₹40#000–₹60#000/month","25,40,USD,hour,USD 25–USD 40/hour",",25000,INR,month,Up to ₹25#000/month","20000,,INR,month,From ₹20#000/month"})
    void formatsActualRangesWithoutConversion(String min,String max,String currency,String period,String expected)throws Exception{
        var posting=mapper.readTree("{\"salaryRange\":{\"min\":"+(min==null?"null":min)+",\"max\":"+(max==null?"null":max)+",\"currency\":\""+currency+"\",\"interval\":\""+period+"\"}}");
        assertThat(JobCompensation.lever(posting)).isEqualTo(expected.replace('#',','));
    }
    @Test void malformedCompensationDoesNotInventAmountsOrPeriods()throws Exception{
        for(String value:new String[]{"{}","{\"salaryRange\":{\"min\":-1,\"max\":20,\"currency\":\"INR\"}}","{\"salaryRange\":{\"min\":\"100\",\"currency\":\"INR\"}}","{\"salaryRange\":{\"min\":20,\"max\":10,\"currency\":\"USD\"}}"})assertThat(JobCompensation.lever(mapper.readTree(value))).isNull();
        assertThat(JobCompensation.greenhouse(mapper.readTree("{\"pay_input_ranges\":[{\"min_cents\":5000000,\"max_cents\":7500000,\"currency_type\":\"USD\",\"title\":\"NYC base range\"}]}"))).isEqualTo("NYC base range: USD 50,000–USD 75,000 (period not specified)");
        assertThat(JobCompensation.ashby(mapper.readTree("{\"compensation\":{\"compensationTierSummary\":\"Estimated USD 80K–90K • equity • bonus\"}}"))).contains("Estimated","equity","bonus");
    }
    @Test void providerParsersKeepSourcePublicationAndCreationSeparate()throws Exception{
        var properties=new JobSourceProperties();var skills=new JobSkillNormalizer();
        var gh=new GreenhouseJobSource(properties,skills,mapper).toJob(mapper.readTree("{\"id\":1,\"title\":\"Engineer\",\"first_published\":\"2026-10-20T03:45:00Z\",\"updated_at\":\"2026-10-21T10:00:00Z\"}"),"example","Employer");
        assertThat(gh.getPublishedAt()).isEqualTo(Instant.parse("2026-10-20T03:45:00Z"));assertThat(gh.getSourceUpdatedAt()).hasToString("2026-10-21T10:00");
        var lever=new LeverJobSource(properties,skills,mapper).toJob(mapper.readTree("{\"id\":\"1\",\"text\":\"Intern\",\"createdAt\":1792454400000,\"salaryRange\":{\"min\":15000,\"max\":15000,\"currency\":\"INR\",\"interval\":\"per-month\"}}"),"example","Employer");
        assertThat(lever.getPublishedAt()).isNull();assertThat(lever.getSourceCreatedAt()).isNotNull();assertThat(lever.getPublicationBasis()).isEqualTo("CREATED");assertThat(lever.getSalaryDisplay()).isEqualTo("₹15,000/month");
        var factory=javax.xml.parsers.DocumentBuilderFactory.newInstance();var doc=factory.newDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader("<entry><title>Analyst</title><published>2026-10-20T00:15:00+05:30</published><updated>2026-10-21T10:00:00Z</updated></entry>")));
        var rss=new RssJobSource(properties,skills);var job=rss.toJob(doc.getDocumentElement(),"https://example.com/feed","Employer");assertThat(job.getPublishedAt()).isEqualTo(Instant.parse("2026-10-19T18:45:00Z"));
        doc.getDocumentElement().removeChild(doc.getElementsByTagName("published").item(0));assertThat(rss.toJob(doc.getDocumentElement(),"https://example.com/feed","Employer").getPostedDate()).isNull();
        var dto=JobResponse.from(gh);assertThat(dto.getPublishedAt()).isEqualTo(gh.getPublishedAt());assertThat(JobDiscoveryResponse.from(lever,null,"ALL").getSalaryDisplay()).isEqualTo(lever.getSalaryDisplay());
    }
}
