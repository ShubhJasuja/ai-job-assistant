package com.jobassistant.service.assistance;

import jakarta.validation.constraints.*;
import java.util.*;

/** Immutable exact submission snapshot; serialized content is never logged. */
public record ReviewedApplication(Long jobId,String employer,String jobTitle,String source,String destination,String adapterId,String capability,
        String name,String email,String phone,Attachment resume,String coverLetter,Map<String,String> answers,Long resumeId,Long versionId,Long coverLetterId,Map<String,String> details) {
    public ReviewedApplication { answers=answers==null?Map.of():Collections.unmodifiableMap(new TreeMap<>(answers));details=details==null?Map.of():Collections.unmodifiableMap(new TreeMap<>(details)); }
    public ReviewedApplication(Long jobId,String employer,String jobTitle,String source,String destination,String adapterId,String capability,String name,String email,String phone,Attachment resume,String coverLetter,Map<String,String> answers,Long resumeId,Long versionId,Long coverLetterId){this(jobId,employer,jobTitle,source,destination,adapterId,capability,name,email,phone,resume,coverLetter,answers,resumeId,versionId,coverLetterId,Map.of());}
    public record Attachment(String name,String contentType,String base64,String sha256,String preview){public byte[] bytes(){return Base64.getDecoder().decode(base64);}}
    public record Input(@NotNull Long jobId,Long resumeId,Long versionId,Long coverLetterId,
                        @NotNull @Size(max=200) String name,@NotNull @Size(max=254) String email,@Size(max=80) String phone,
                        @Size(max=30) Map<@NotBlank @Size(max=160) String,@Size(max=3000) String> answers,
                        @Pattern(regexp="TEXT|PDF") String format,Long revision,
                        @Size(max=12) Map<@NotBlank @Size(max=30) String,@Size(max=5000) String> details){
        public Input(Long jobId,Long resumeId,Long versionId,Long coverLetterId,String name,String email,String phone,Map<String,String> answers,String format,Long revision){this(jobId,resumeId,versionId,coverLetterId,name,email,phone,answers,format,revision,Map.of());}
    }
    public record Approval(@NotNull Long revision,@NotBlank @Pattern(regexp="[a-f0-9]{64}") String hash,boolean approve,@Pattern(regexp="[a-f0-9]{64}") String formHash){
        public Approval(Long revision,String hash,boolean approve){this(revision,hash,approve,null);}
    }
    public record Result(String status,String receipt,String message){}
}
