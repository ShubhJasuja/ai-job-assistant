package com.jobassistant.service;

import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Component
public class ResumeDeletionGuard {
    private final JdbcTemplate jdbc;
    public ResumeDeletionGuard(JdbcTemplate jdbc){this.jdbc=jdbc;}
    public void check(Long id){
        for(String table:new String[]{"workspace_items","application_drafts","cover_letters","interview_preparation"}){
            if(jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE resume_id=?",Long.class,id)>0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"This original is referenced by saved versions or application materials, including recoverable versions. Keep it to preserve those records. You can remove individual tailored versions from your library without changing saved applications.");
        }
        if(jdbc.queryForObject("SELECT COUNT(*) FROM resumes WHERE base_resume_id=?",Long.class,id)>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"This original has saved resume versions. Keep it to preserve those versions and their templates. Nothing was deleted.");
    }
}
