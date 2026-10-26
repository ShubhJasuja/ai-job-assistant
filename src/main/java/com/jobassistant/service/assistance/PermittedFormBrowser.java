package com.jobassistant.service.assistance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.*;
import com.microsoft.playwright.options.*;
import java.net.URI;
import java.util.*;
import java.util.function.Consumer;

/** Static partner contract. Fill-only execution cannot issue a POST or click a submit control. */
public final class PermittedFormBrowser implements AutoCloseable {
    private final Playwright playwright;
    private final Browser browser;
    private final BrowserContext context;
    private final ApplicationAdapterRegistry.Target target;
    private final ReviewedApplication application;
    private final ObjectMapper json=new ObjectMapper();
    private Page page;
    private Locator finalForm;
    private boolean permitSubmission;
    private String attemptId;
    private boolean postDispatched;
    private SafeEmployerHttp.Response submissionResponse;
    private final List<String> networkFailures=new ArrayList<>();

    public PermittedFormBrowser(ApplicationAdapterRegistry.Target target,ReviewedApplication application){
        this(target,application,false);
    }
    public PermittedFormBrowser(ApplicationAdapterRegistry.Target target,ReviewedApplication application,boolean sandbox){
        this.target=target;this.application=application;
        playwright=Playwright.create(new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD","1")));
        Browser launched=null;BrowserContext opened=null;
        try {
            launched=playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true).setChromiumSandbox(sandbox).setTimeout(15000));
            opened=launched.newContext(new Browser.NewContextOptions().setJavaScriptEnabled(false).setAcceptDownloads(false).setServiceWorkers(ServiceWorkerPolicy.BLOCK));
            opened.setDefaultTimeout(5000);opened.route("**/*",this::route);
            browser=launched;context=opened;
        } catch(RuntimeException e){try{if(opened!=null)opened.close();}catch(Exception ignored){}try{if(launched!=null)launched.close();}catch(Exception ignored){}playwright.close();throw e;}
    }
    private void route(Route route){
        try {
            Request request=route.request();URI uri=target.http().validate(URI.create(request.url()));
            boolean post=request.method().equals("POST");
            if(!request.method().equals("GET")&&!(post&&permitSubmission&&uri.equals(URI.create(application.destination())))){networkFailures.add("Blocked unexpected form request");route.abort();return;}
            if(post&&postDispatched){networkFailures.add("Duplicate submission blocked");route.abort();return;}
            if(post)postDispatched=true;
            Map<String,String> headers=new HashMap<>();
            if(post)headers.put("Idempotency-Key",attemptId);
            String token=target.config().getBearerToken();if(token!=null&&!token.isBlank())headers.put("Authorization","Bearer "+token);
            var response=target.http().execute(request.method(),uri,request.postDataBuffer(),request.headers().getOrDefault("content-type","application/octet-stream"),headers);
            if(post)submissionResponse=response;else if(response.status()<200||response.status()>=300)networkFailures.add("The employer form is unavailable");
            route.fulfill(new Route.FulfillOptions().setStatus(response.status()).setBodyBytes(response.body()).setHeaders(Map.of("Content-Type",response.contentType(),"Cache-Control","no-store","Content-Security-Policy","default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; base-uri 'none'; frame-src 'none'; connect-src 'none'")));
        }catch(Exception e){networkFailures.add("Authorized destination could not be loaded");route.abort();}
    }
    public FormPreparation prepare(Consumer<String> progress,Consumer<Page> inspection){
        List<FormPreparation.Field> fields=new ArrayList<>();List<String> missing=new ArrayList<>();List<Object> schema=new ArrayList<>();Set<String> visited=new HashSet<>();
        var attachment=application.resume();
        if(attachment==null||attachment.bytes().length>8_000_000||!ApplicationPreparationService.hash(attachment.bytes()).equals(attachment.sha256()))return FormPreparation.stopped("The saved resume attachment failed its integrity check.");
        page=context.newPage();String next=application.destination();
        for(int step=1;step<=5;step++){
            progress.accept("OPENING_FORM");target.http().validate(URI.create(next));
            if(!visited.add(next))return FormPreparation.stopped("The employer form repeated a step. Continue manually.");
            page.navigate(next,new Page.NavigateOptions().setTimeout(20000));
            progress.accept("DETECTING_FIELDS");
            if(!networkFailures.isEmpty())return FormPreparation.stopped(networkFailures.getFirst());
            if(page.locator("iframe,input[type=password],[data-captcha],[class*=captcha],[id*=captcha]").count()>0)return FormPreparation.stopped("Authentication, CAPTCHA or an embedded form requires manual completion.");
            Locator form=page.locator("form[data-pathwise-application]");
            if(form.count()!=1)return FormPreparation.stopped("The page does not match the authorized static form contract.");
            Locator controls=form.locator("input,select,textarea");
            if(controls.count()>100)return FormPreparation.stopped("This form exceeds the supported field limit.");
            progress.accept("FILLING_DETAILS");Set<String> groups=new HashSet<>();Set<String> material=new HashSet<>();
            for(Locator field:controls.all()){
                String name=field.getAttribute("name"),type=Objects.toString(field.getAttribute("type"),"text").toLowerCase(Locale.ROOT);
                if(List.of("submit","button","reset").contains(type))continue;
                if("hidden".equals(type)&&"_csrf".equals(name))continue;
                if(name==null||!name.matches("[A-Za-z0-9_.:-]{1,120}")||field.isDisabled()){missing.add("An unsupported or disabled form field needs review");continue;}
                String label=(String)field.evaluate("el=>{const own=Array.from(el.labels||[]).map(l=>l.textContent.trim()).join(' ')||el.getAttribute('aria-label')||el.name;const legend=el.closest('fieldset')?.querySelector('legend')?.textContent.trim();return legend?legend+' — '+own:own;}");
                label=label.substring(0,Math.min(300,label.length()));
                String identity=ApplicationFieldMapping.identity(name,label),answer=ApplicationFieldMapping.answerKey(name);
                String value=ApplicationFieldMapping.value(application,identity,answer);boolean required=field.getAttribute("required")!=null||"true".equals(field.getAttribute("aria-required"));
                final String reviewedValue=value;List<FormPreparation.Choice> choices=new ArrayList<>();boolean filled=false;String observed="";
                try {
                    if("file".equals(type)){
                        if(!"resume".equals(identity)||field.getAttribute("multiple")!=null)throw new IllegalArgumentException();
                        if(!accepts(field,attachment))throw new IllegalArgumentException();
                        field.setInputFiles(new FilePayload(attachment.name(),attachment.contentType(),attachment.bytes()));
                        Number size=(Number)field.evaluate("el=>el.files.length===1?el.files[0].size:-1");
                        filled=size.intValue()==attachment.bytes().length;observed=attachment.name()+" · "+attachment.contentType()+" · "+size+" bytes";
                    } else if(List.of("checkbox","radio").contains(type)){
                        if(!groups.add(type+":"+name))continue;
                        Locator group=form.locator("input[type="+type+"][name=\""+name+"\"]");
                        for(Locator option:group.all()){choices.add(new FormPreparation.Choice(Objects.toString(option.getAttribute("value"),"on"),(String)option.evaluate("el=>Array.from(el.labels||[]).map(l=>l.textContent.trim()).join(' ')||el.value")));required|=option.getAttribute("required")!=null;}
                        if(value==null)throw new IllegalArgumentException();
                        if(choices.size()>100)throw new IllegalArgumentException();
                        if(type.equals("radio")){
                            if(choices.stream().noneMatch(c->c.value().equals(reviewedValue)))throw new IllegalArgumentException();
                            for(Locator option:group.all())if(value.equals(Objects.toString(option.getAttribute("value"),"on")))option.check();
                            observed=(String)group.evaluateAll("els=>els.find(e=>e.checked)?.value||''");filled=observed.equals(value);
                        }else if(group.count()==1){
                            if(!List.of("true","false").contains(value))throw new IllegalArgumentException();field.setChecked(Boolean.parseBoolean(value));observed=String.valueOf(field.isChecked());filled=observed.equals(value)&&(!required||field.isChecked());
                        }else{
                            var selected=json.readTree(value);if(!selected.isArray()||selected.size()>30)throw new IllegalArgumentException();Set<String> expected=new HashSet<>();for(var item:selected){if(!item.isTextual())throw new IllegalArgumentException();expected.add(item.asText());}
                            if(!choices.stream().map(FormPreparation.Choice::value).toList().containsAll(expected))throw new IllegalArgumentException();
                            for(Locator option:group.all())option.setChecked(expected.contains(Objects.toString(option.getAttribute("value"),"on")));
                            observed=json.writeValueAsString(expected.stream().sorted().toList());filled=!required||!expected.isEmpty();
                        }
                    }else if(field.evaluate("el=>el.tagName").equals("SELECT")){
                        type="select";if(field.getAttribute("multiple")!=null)throw new IllegalArgumentException();
                        if(field.locator("option").count()>100)throw new IllegalArgumentException();
                        for(Locator option:field.locator("option").all())choices.add(new FormPreparation.Choice(Objects.toString(option.getAttribute("value"),option.textContent()),option.textContent()));
                        if(value==null||choices.stream().noneMatch(c->c.value().equals(reviewedValue)))throw new IllegalArgumentException();field.selectOption(value);observed=field.inputValue();filled=observed.equals(value)&&Boolean.TRUE.equals(field.evaluate("el=>el.validity.valid"))&&(!required||!value.isBlank());
                    }else{
                        if(identity==null&&answer==null)throw new IllegalArgumentException();
                        if(value==null)value="";
                        if(type.equals("hidden"))field.evaluate("(el,value)=>el.value=value",value);else field.fill(value);
                        observed=field.inputValue();filled=observed.equals(value)&&Boolean.TRUE.equals(field.evaluate("el=>el.validity.valid"))&&(!required||!value.isBlank());
                    }
                }catch(Exception unsupported){filled=false;}
                if(filled&&identity!=null)material.add(identity);
                if(!filled)missing.add(label+" ("+name+")");
                fields.add(new FormPreparation.Field(step,name,label,type,required,observed,List.copyOf(choices),filled,answer));
                schema.add(List.of(step,name,label,type,required,choices));
            }
            inspection.accept(page);
            Locator nextLink=form.locator("a[data-pathwise-next]");
            if(nextLink.count()>1)return FormPreparation.stopped("The next form step is ambiguous.");
            if(nextLink.count()==1){next=URI.create(page.url()).resolve(Objects.toString(nextLink.getAttribute("href"),"")).toString();schema.add(next);continue;}
            URI action=URI.create(page.url()).resolve(Objects.toString(form.getAttribute("action"),""));
            if(!action.equals(URI.create(application.destination()))||!"post".equalsIgnoreCase(form.getAttribute("method")))missing.add("Final form destination differs from the reviewed application");
            for(String requiredMaterial:List.of("name","email","resume"))if(!material.contains(requiredMaterial))missing.add("Final form cannot accept "+requiredMaterial);
            if(application.coverLetter()!=null&&!application.coverLetter().isBlank()&&!material.contains("cover_letter"))missing.add("Final form cannot accept the selected cover letter");
            final int finalStep=step;
            for(String key:application.answers().keySet())if(fields.stream().noneMatch(f->f.step()==finalStep&&key.equals(f.answerKey())&&f.filled()))missing.add("Final form cannot accept reviewed answer: "+key);
            Locator submitControl=form.locator("button[type=submit],input[type=submit]");
            if(submitControl.count()!=1)missing.add("Final submit control is ambiguous");
            else {
                for(String override:List.of("formaction","formmethod","formenctype","formtarget","formnovalidate"))if(submitControl.getAttribute(override)!=null)missing.add("Submit-control overrides are outside the reviewed static form contract. Continue manually");
                String caption=Objects.toString(submitControl.textContent(),"").trim();if(caption.isBlank())caption=Objects.toString(submitControl.getAttribute("value"),"");
                String submitName=Objects.toString(submitControl.getAttribute("name"),"submit"),submitValue=Objects.toString(submitControl.getAttribute("value"),"");
                if(!caption.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]","").trim().matches("submit( application)?|send( application)?|apply( now)?")||submitName.length()>120||submitValue.length()>1000)missing.add("The final action is not an unambiguous application submission. Continue manually");
                schema.add(List.of("POST",caption,submitName,submitValue));fields.add(new FormPreparation.Field(step,submitName,caption,"submit",false,submitValue,List.of(),true,null));
            }
            schema.add(action.toString());finalForm=form;
            String hash;try{hash=ApplicationPreparationService.hash(json.writeValueAsBytes(schema));}catch(Exception e){throw new IllegalStateException("Form schema could not be verified");}
            return new FormPreparation(missing.isEmpty()?"READY_FOR_REVIEW":"USER_ACTION_REQUIRED",missing.isEmpty()?"Actual fields were filled and checked. No application was submitted.":"Some actual fields need your input. No application was submitted.",List.copyOf(fields),List.copyOf(new LinkedHashSet<>(missing)),hash,action.toString(),step);
        }
        return FormPreparation.stopped("This form exceeds the five-step limit. Continue manually.");
    }
    private boolean accepts(Locator upload,ReviewedApplication.Attachment attachment){
        String accept=Objects.toString(upload.getAttribute("accept"),"").toLowerCase(Locale.ROOT);if(accept.isBlank())return true;
        String extension=attachment.name().substring(attachment.name().lastIndexOf('.')).toLowerCase(Locale.ROOT);
        return Arrays.stream(accept.split(",")).map(String::trim).anyMatch(s->s.equals(extension)||s.equals(attachment.contentType())||s.equals("*/*")||s.equals(attachment.contentType().split("/")[0]+"/*"));
    }
    public ReviewedApplication.Result submit(String expectedSchema,String attempt,Consumer<String> progress,Consumer<Page> inspection){
        if(postDispatched)return new ReviewedApplication.Result("UNCERTAIN",null,"This browser already attempted a final request. Automatic retry is disabled.");
        if(attempt==null||!attempt.matches("[A-Za-z0-9-]{1,64}"))return new ReviewedApplication.Result("FAILED",null,"A valid single-use submission attempt is required.");
        try{
            var prepared=prepare(progress,page->{});
            if(!prepared.ready())return new ReviewedApplication.Result("USER_ACTION_REQUIRED",null,"The current employer form needs more input. Nothing was submitted. Prepare and review it again.");
            if(expectedSchema==null||!expectedSchema.equals(prepared.schemaHash()))return new ReviewedApplication.Result("USER_ACTION_REQUIRED",null,"The employer form changed after review. Nothing was submitted. Prepare and review its actual fields again.");
            if(!Boolean.TRUE.equals(finalForm.evaluate("el=>el.checkValidity()")))return new ReviewedApplication.Result("USER_ACTION_REQUIRED",null,"The employer form rejected a required value. Nothing was submitted.");
            target.http().validate(URI.create(application.destination()));
            attemptId=attempt;progress.accept("SUBMITTING");permitSubmission=true;
            finalForm.locator("button[type=submit],input[type=submit]").click();
            if(submissionResponse==null)return new ReviewedApplication.Result(postDispatched?"UNCERTAIN":"USER_ACTION_REQUIRED",null,postDispatched?"The employer response was not confirmed. Do not retry automatically.":"No final request was sent. Check the form validation and prepare again.");
            if(submissionResponse.status()==422&&page.locator("[data-pathwise-validation]").isVisible())return new ReviewedApplication.Result("FAILED",null,"The employer explicitly rejected a field. Review its requirements before a new approved attempt.");
            if(submissionResponse.status()<200||submissionResponse.status()>=300)return new ReviewedApplication.Result("UNCERTAIN",null,"The employer did not return a definitive confirmation. Automatic retry is disabled.");
            Locator receipt=page.locator("[data-pathwise-receipt]");receipt.waitFor(new Locator.WaitForOptions().setTimeout(10000));
            if(receipt.count()!=1||!receipt.isVisible())return new ReviewedApplication.Result("UNCERTAIN",null,"No unique visible employer receipt was found. Do not retry automatically.");
            String reference=receipt.getAttribute("data-pathwise-receipt");
            var returned=org.jsoup.Jsoup.parse(new String(submissionResponse.body(),java.nio.charset.StandardCharsets.UTF_8)).select("[data-pathwise-receipt]");
            if(reference==null||!reference.matches("[A-Za-z0-9._:/-]{1,500}")||returned.size()!=1||!reference.equals(returned.first().attr("data-pathwise-receipt")))return new ReviewedApplication.Result("UNCERTAIN",null,"The returned receipt could not be verified. Do not retry automatically.");
            inspection.accept(page);return new ReviewedApplication.Result("SUBMITTED",reference,"The employer's final POST response and visible receipt were verified.");
        }catch(Exception failure){return new ReviewedApplication.Result(postDispatched?"UNCERTAIN":"FAILED",null,postDispatched?"Submission outcome is uncertain. Confirm with the employer before any further action.":"The permitted form could not be prepared. No final request was sent.");}
    }
    @Override public void close(){try{context.close();}finally{try{browser.close();}finally{playwright.close();}}}
}
