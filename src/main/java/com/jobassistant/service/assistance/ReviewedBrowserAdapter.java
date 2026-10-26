package com.jobassistant.service.assistance;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Semaphore;

/** Static, explicitly contracted partner forms only. All browser networking is mediated. */
public final class ReviewedBrowserAdapter {
    private static final Semaphore capacity=new Semaphore(2);
    public ReviewedApplication.Result submit(ApplicationAdapterRegistry.Target target,ReviewedApplication application,String attemptId){
        if(!capacity.tryAcquire())return result("FAILED","Browser capacity is busy. No form was submitted.");
        Browser browser=null;BrowserContext context=null;boolean clicked=false;
        try(Playwright playwright=Playwright.create(new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD","1")))){
            browser=playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true).setTimeout(15000));
            context=browser.newContext(new Browser.NewContextOptions().setJavaScriptEnabled(false).setAcceptDownloads(false).setServiceWorkers(ServiceWorkerPolicy.BLOCK));
            context.setDefaultTimeout(15000);
            context.route("**/*",route->{
                try{
                    Request request=route.request();URI uri=target.http().validate(URI.create(request.url()));
                    if(!List.of("GET","POST").contains(request.method())){route.abort();return;}
                    // POST is allowed only for the exact reviewed application destination.
                    if(request.method().equals("POST")&&!uri.equals(URI.create(application.destination()))){route.abort();return;}
                    Map<String,String> headers=new HashMap<>();if(request.method().equals("POST"))headers.put("Idempotency-Key",attemptId);
                    if(target.config().getBearerToken()!=null&&!target.config().getBearerToken().isBlank())headers.put("Authorization","Bearer "+target.config().getBearerToken());
                    var response=target.http().execute(request.method(),uri,request.postDataBuffer(),request.headers().getOrDefault("content-type","application/octet-stream"),headers);
                    route.fulfill(new Route.FulfillOptions().setStatus(response.status()).setBodyBytes(response.body()).setHeaders(Map.of("Content-Type",response.contentType(),"Content-Security-Policy","default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; base-uri 'none'; frame-src 'none'; connect-src 'none';","Cache-Control","no-store")));
                }catch(Exception e){route.abort();}
            });
            Page page=context.newPage();page.navigate(application.destination(),new Page.NavigateOptions().setTimeout(20000));
            if(page.locator("iframe, input[type=password], [data-captcha], [class*=captcha], [id*=captcha]").count()>0)return result("USER_ACTION_REQUIRED","A protected or interactive step needs you. No submission was attempted.");
            Locator form=page.locator("form[data-pathwise-application]");
            if(form.count()!=1)return result("USER_ACTION_REQUIRED","The employer form does not match the authorized adapter contract.");
            URI action=URI.create(application.destination()).resolve(Objects.toString(form.getAttribute("action"),""));
            if(!action.equals(URI.create(application.destination()))||!"post".equalsIgnoreCase(form.getAttribute("method")))return result("USER_ACTION_REQUIRED","The form submission destination differs from the reviewed destination.");
            Map<String,String> values=new LinkedHashMap<>();values.put("full_name",application.name());values.put("email",application.email());values.put("phone",Objects.toString(application.phone(),""));values.put("cover_letter",Objects.toString(application.coverLetter(),""));
            if(application.answers().keySet().stream().anyMatch(key->!key.matches("[A-Za-z0-9_-]{1,80}")))return result("USER_ACTION_REQUIRED","Screening questions need a verified employer field mapping. Complete them manually.");
            application.answers().forEach((key,value)->values.put("answer_"+key,value));
            for(Locator field:form.locator("input,select,textarea").all()){
                String name=field.getAttribute("name"),type=Objects.toString(field.getAttribute("type"),"");
                if("hidden".equalsIgnoreCase(type)&&"_csrf".equals(name))continue;
                if("submit".equalsIgnoreCase(type))continue;
                if("file".equalsIgnoreCase(type)&&"resume".equals(name))continue;
                if(name==null||!values.containsKey(name))return result("USER_ACTION_REQUIRED","The employer asks for additional information. Complete it on the employer site; no answers were invented.");
                String value=values.get(name);
                if(field.getAttribute("required")!=null&&value.isBlank())return result("USER_ACTION_REQUIRED","A required reviewed answer is missing.");
                if(field.evaluate("el => el.tagName").equals("SELECT"))field.selectOption(value);else field.fill(value);
                if(!field.inputValue().equals(value))return result("USER_ACTION_REQUIRED","A field could not be verified against the approved application.");
            }
            if(form.locator("[name=full_name]").count()!=1||form.locator("[name=email]").count()!=1||form.locator("input[type=file][name=resume]").count()!=1)return result("USER_ACTION_REQUIRED","The form cannot accept all required application material.");
            if(!Objects.toString(application.coverLetter(),"").isBlank()&&form.locator("[name=cover_letter]").count()!=1)return result("USER_ACTION_REQUIRED","The selected cover letter cannot be attached by this adapter.");
            for(String key:application.answers().keySet())if(form.locator("[name=answer_"+key+"]").count()!=1)return result("USER_ACTION_REQUIRED","A reviewed screening answer is not supported by this form.");
            Locator upload=form.locator("input[type=file][name=resume]");String accept=Objects.toString(upload.getAttribute("accept"),"");
            String extension=application.resume().name().substring(application.resume().name().lastIndexOf('.'));
            if(!accept.isBlank()&&!accept.contains(application.resume().contentType())&&!accept.contains(extension))return result("USER_ACTION_REQUIRED","The selected resume format is not accepted by this form. Choose the requested format and review again.");
            upload.setInputFiles(new FilePayload(application.resume().name(),application.resume().contentType(),application.resume().bytes()));
            Locator submit=form.locator("button[type=submit],input[type=submit]");if(submit.count()!=1)return result("USER_ACTION_REQUIRED","The final submission control is ambiguous.");
            clicked=true;submit.click();
            Locator receipt=page.locator("[data-pathwise-receipt]");receipt.waitFor(new Locator.WaitForOptions().setTimeout(15000));
            String reference=receipt.getAttribute("data-pathwise-receipt");
            if(reference!=null&&reference.matches("[A-Za-z0-9._:/-]{1,500}"))return new ReviewedApplication.Result("SUBMITTED",reference,"Employer confirmation receipt verified.");
            return result("UNCERTAIN","The form did not provide a definitive receipt. Do not retry automatically.");
        }catch(Exception e){return result(clicked?"UNCERTAIN":"FAILED",clicked?"Submission outcome is uncertain. Check with the employer before retrying.":"The permitted form could not be prepared. No submit control was activated.");}
        finally{try{if(context!=null)context.close();}catch(Exception ignored){}try{if(browser!=null)browser.close();}catch(Exception ignored){}capacity.release();}
    }
    private ReviewedApplication.Result result(String status,String message){return new ReviewedApplication.Result(status,null,message);}
}
