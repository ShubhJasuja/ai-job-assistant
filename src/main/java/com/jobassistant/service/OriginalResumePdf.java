package com.jobassistant.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Owner-scoped original bytes, usable only for content matching their extracted-text snapshot. */
@Service
public class OriginalResumePdf {
    private final JdbcTemplate db; private final CurrentUserService current;
    public OriginalResumePdf(JdbcTemplate db,CurrentUserService current){this.db=db;this.current=current;}
    public void store(Long id,byte[] bytes){
        if(db.update("insert into resume_original_pdfs(resume_id,bytes) select id,? from resumes where id=? and user_id=?",bytes,id,current.getCurrentUserId())!=1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Resume not found");
    }
    public byte[] read(Long id,String content){
        return db.query("select source.bytes,r.original_pdf_sha256 from resumes r left join resume_original_pdfs source on source.resume_id=r.id where r.id=? and r.user_id=? and r.original_pdf_content_hash=?",
            (org.springframework.jdbc.core.ResultSetExtractor<byte[]>)rows->{
                if(!rows.next())return null;
                byte[] bytes=rows.getBytes(1);
                if(bytes==null||bytes.length>1000000||!hash(bytes).equals(rows.getString(2)))throw new ResponseStatusException(HttpStatus.CONFLICT,"The retained PDF could not be verified. Reimport the original file before attaching it.");
                return bytes;
            },id,current.getCurrentUserId(),hash(content));
    }
    public static String hash(String text){return hash(text.getBytes(StandardCharsets.UTF_8));}
    public static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}}
}
