package com.jobassistant.service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

final class ResumePdfWorkerProtocol {
    record Input(String originalSource,String tailoredSource,String intended){}
    private ResumePdfWorkerProtocol(){}
    static void key(String secret){if(secret==null||secret.getBytes(StandardCharsets.UTF_8).length<48||secret.chars().distinct().count()<16||secret.toLowerCase(Locale.ROOT).matches(".*(example|change.?me|your.?secret).*"))throw new IllegalArgumentException("Use an independent random PDF worker secret of at least 48 bytes.");}
    static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(GeneralSecurityException impossible){throw new IllegalStateException(impossible);}}
    static String sign(String secret,String kind,String path,String timestamp,String nonce,String bodyHash){try{var mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));return HexFormat.of().formatHex(mac.doFinal((kind+"\n"+path+"\n"+timestamp+"\n"+nonce+"\n"+bodyHash).getBytes(StandardCharsets.UTF_8)));}catch(GeneralSecurityException impossible){throw new IllegalStateException(impossible);}}
    static boolean same(String expected,String actual){return actual!=null&&actual.matches("[a-f0-9]{64}")&&MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),actual.getBytes(StandardCharsets.US_ASCII));}
    static void checked(Input input){if(input==null||input.originalSource()==null||input.tailoredSource()==null||input.intended()==null||input.originalSource().length()>200000||input.tailoredSource().length()>200000||input.intended().length()>200000)throw new IllegalArgumentException("Provide the saved single-file source and intended resume text within the document limits.");}
}
