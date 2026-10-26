package com.jobassistant.service.assistance;

import com.sun.net.httpserver.HttpServer;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.*;
import java.net.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;

class FormPreparationTest {
    HttpServer server;String origin;AtomicInteger posts=new AtomicInteger(),escaped=new AtomicInteger();
    String body;boolean redirect;String postBody="<main data-pathwise-receipt='owned-confirmation-001'>Application received</main>";int postStatus=200;
    final java.util.concurrent.atomic.AtomicReference<byte[]> received=new java.util.concurrent.atomic.AtomicReference<>();
    final String controls="""
        <label>Full name<input name="full_name" required></label><label>Email address<input name="email" type=email required></label>
        <label>Resume<input name=resume type=file accept=".pdf" required></label>
        <label>Notice period<select name=answer_notice required><option value="">Choose</option><option value=30>30 days</option></select></label>
        <label><input name=answer_authorized type=checkbox required>My verified answer</label>
        <label><input name=answer_sponsor type=radio value=yes required>Yes</label><label><input name=answer_sponsor type=radio value=no>No</label>
        <button type=submit>Send application</button>
        """;
    @BeforeEach void start()throws Exception{
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);origin="http://127.0.0.1:"+server.getAddress().getPort();body=form(controls);
        server.createContext("/apply/application",e->{boolean post=e.getRequestMethod().equals("POST");if(post){posts.incrementAndGet();received.set(e.getRequestBody().readAllBytes());}if(redirect)e.getResponseHeaders().set("Location",origin+"/private");String html=post?postBody:e.getRequestURI().getQuery()==null?body:form(controls);byte[] data=html.getBytes(StandardCharsets.UTF_8);e.getResponseHeaders().set("Content-Type","text/html");e.sendResponseHeaders(redirect?302:post?postStatus:200,data.length);e.getResponseBody().write(data);e.close();});
        server.createContext("/private",e->{escaped.incrementAndGet();e.sendResponseHeaders(200,-1);e.close();});server.start();
    }
    @AfterEach void stop(){server.stop(0);}
    String form(String fields){return "<html><form data-pathwise-application method=post action='/apply/application' enctype='multipart/form-data'>"+fields+"</form></html>";}
    ApplicationAdapterRegistry.Target target(){var c=new ApplicationAssistanceProperties.Target();c.setId("owned");c.setOrigin(origin);c.setPathPrefix("/apply/");return new ApplicationAdapterRegistry.Target(c,new SafeEmployerHttp(origin,"/apply/",true));}
    ReviewedApplication app(Map<String,String> answers){
        byte[] pdf;try(var document=new org.apache.pdfbox.pdmodel.PDDocument();var out=new java.io.ByteArrayOutputStream()){document.addPage(new org.apache.pdfbox.pdmodel.PDPage());document.save(out);pdf=out.toByteArray();}catch(Exception e){throw new IllegalStateException(e);}
        return new ReviewedApplication(1L,"Owned employer","Analyst","fixture",origin+"/apply/application","owned","ASSISTED_APPLY","Candidate","candidate@example.test","",new ReviewedApplication.Attachment("resume.pdf","application/pdf",Base64.getEncoder().encodeToString(pdf),ApplicationPreparationService.hash(pdf),"Candidate"),null,answers,1L,null,null);
    }
    Map<String,String> answers(){return Map.of("notice","30","authorized","true","sponsor","no");}
    @Test void realFieldsPdfDropdownCheckboxAndRadioAreFilledButNeverSubmitted()throws Exception{
        List<String> progress=new ArrayList<>();try(var browser=new PermittedFormBrowser(target(),app(answers()))){var result=browser.prepare(progress::add,page->{assertThat(page.locator("[name=full_name]").inputValue()).isEqualTo("Candidate");assertThat(page.locator("[name=answer_authorized]").isChecked()).isTrue();assertThat(page.locator("[name=answer_sponsor][value=no]").isChecked()).isTrue();try{Files.createDirectories(Path.of("target/application-stage1"));page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("target/application-stage1/actual-filled-form.png")));}catch(Exception e){throw new IllegalStateException(e);}});assertThat(result.ready()).as(result.message()+result.missing()).isTrue();assertThat(result.fields()).anySatisfy(f->{assertThat(f.type()).isEqualTo("file");assertThat(f.value()).contains("resume.pdf","application/pdf");});assertThat(result.schemaHash()).hasSize(64);}
        assertThat(posts).hasValue(0);assertThat(progress).containsExactly("OPENING_FORM","DETECTING_FIELDS","FILLING_DETAILS");
    }
    @Test void unknownAndMissingScreeningAnswersAreReportedWithoutInventingValues(){body=form(controls+"<label>Expected salary<input name=answer_salary required></label><input name=unexpected required>");try(var browser=new PermittedFormBrowser(target(),app(Map.of()))){var r=browser.prepare(s->{},p->{});assertThat(r.ready()).isFalse();assertThat(r.missing()).anyMatch(s->s.contains("salary")).anyMatch(s->s.contains("unexpected"));assertThat(r.fields()).filteredOn(f->"salary".equals(f.answerKey())).allSatisfy(f->assertThat(f.value()).isEmpty());}assertThat(posts).hasValue(0);}
    @Test void multiPageGetStepsAreActuallyVisitedAndFinalFieldsVerified(){body=form("<label>Full name<input name=full_name></label><a data-pathwise-next href='/apply/application?step=2'>Next</a>");try(var browser=new PermittedFormBrowser(target(),app(answers()))){var r=browser.prepare(s->{},p->{});assertThat(r.ready()).as(r.missing().toString()).isTrue();assertThat(r.steps()).isEqualTo(2);assertThat(r.fields()).anyMatch(f->f.step()==1).anyMatch(f->f.step()==2);}assertThat(posts).hasValue(0);}
    @Test void invalidValuesAndUnacceptedAttachmentsPause(){body=form(controls.replace("accept=\".pdf\"","accept=\".docx\"").replace("type=email required","type=email pattern='.+@company.test' required"));try(var browser=new PermittedFormBrowser(target(),app(answers()))){var r=browser.prepare(s->{},p->{});assertThat(r.ready()).isFalse();assertThat(r.missing()).anyMatch(s->s.contains("Email")).anyMatch(s->s.contains("Resume"));}assertThat(posts).hasValue(0);}
    @Test void redirectsAndProtectedFormsDoNotEscapeOrSubmit(){redirect=true;try(var browser=new PermittedFormBrowser(target(),app(answers()))){assertThatThrownBy(()->browser.prepare(s->{},p->{})).isInstanceOf(RuntimeException.class);}assertThat(escaped).hasValue(0);redirect=false;body=form("<input type=password>");try(var browser=new PermittedFormBrowser(target(),app(answers()))){assertThat(browser.prepare(s->{},p->{}).ready()).isFalse();}assertThat(posts).hasValue(0);}
    @Test void mappingNeverGuessesLegalAnswersFromOrdinaryLabels(){assertThat(ApplicationFieldMapping.identity("question_1","Do you require sponsorship?")).isNull();assertThat(ApplicationFieldMapping.answerKey("answer_sponsorship")).isEqualTo("sponsorship");assertThat(ApplicationFieldMapping.identity("field_2","Email address")).isEqualTo("email");}
    @Test void unknownPostWizardActionsCannotBeMistakenForFinalSubmission(){body=body.replace("Send application","Next step");try(var browser=new PermittedFormBrowser(target(),app(answers()))){assertThat(browser.prepare(s->{},p->{}).ready()).isFalse();}assertThat(posts).hasValue(0);}
    @Test void submitButtonCannotOverrideTheReviewedPostContract(){body=body.replace("type=submit","type=submit formmethod=get formaction='/apply/application?unreviewed=1'");try(var browser=new PermittedFormBrowser(target(),app(answers()))){var report=browser.prepare(s->{},p->{});assertThat(report.ready()).isFalse();assertThat(report.missing()).anyMatch(s->s.contains("overrides"));assertThat(browser.submit(report.schemaHash(),"blocked-override",s->{},p->{}).status()).isEqualTo("USER_ACTION_REQUIRED");}assertThat(posts).hasValue(0);assertThat(escaped).hasValue(0);}
    @Test void reviewedSubmissionReusesActualFillChecksExactPdfBytesAndVerifiesFinalReceipt()throws Exception{
        var application=app(answers());try(var browser=new PermittedFormBrowser(target(),application)){var prepared=browser.prepare(s->{},p->{});assertThat(posts).hasValue(0);var result=browser.submit(prepared.schemaHash(),"owned-once",s->{},page->{try{Files.createDirectories(Path.of("target/application-stage2"));page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("target/application-stage2/employer-confirmation.png")));}catch(Exception e){throw new IllegalStateException(e);}});assertThat(result.status()).as(result.message()).isEqualTo("SUBMITTED");assertThat(result.receipt()).isEqualTo("owned-confirmation-001");assertThat(new String(received.get(),StandardCharsets.ISO_8859_1)).contains(new String(application.resume().bytes(),StandardCharsets.ISO_8859_1));assertThat(browser.submit(prepared.schemaHash(),"owned-again",s->{},p->{}).status()).isEqualTo("UNCERTAIN");}assertThat(posts).hasValue(1);
    }
    @Test void changedFormInvalidatesReviewWithoutSubmitting(){try(var browser=new PermittedFormBrowser(target(),app(answers()))){var prepared=browser.prepare(s->{},p->{});body=body.replace("Full name","Applicant name");var result=browser.submit(prepared.schemaHash(),"changed-form",s->{},p->{});assertThat(result.status()).isEqualTo("USER_ACTION_REQUIRED");}assertThat(posts).hasValue(0);}
    @Test void missingPostReceiptCannotReuseAReceiptAlreadyPresentOnTheOriginalPage(){body=body+"<main data-pathwise-receipt='old-receipt'>Earlier application</main>";postBody="<main>Processing</main>";try(var browser=new PermittedFormBrowser(target(),app(answers()))){var prepared=browser.prepare(s->{},p->{});assertThat(browser.submit(prepared.schemaHash(),"uncertain",s->{},p->{}).status()).isEqualTo("UNCERTAIN");}assertThat(posts).hasValue(1);}
    @Test void explicitEmployerValidationFailureIsNotAConfirmedApplication(){postStatus=422;postBody="<main data-pathwise-validation>Check the supplied field.</main>";try(var browser=new PermittedFormBrowser(target(),app(answers()))){var prepared=browser.prepare(s->{},p->{});assertThat(browser.submit(prepared.schemaHash(),"rejected",s->{},p->{}).status()).isEqualTo("FAILED");}assertThat(posts).hasValue(1);}
}
