package com.jobassistant.dto;

public class ResumeResponse {
    private com.jobassistant.service.ResumeDesign design;
    public com.jobassistant.service.ResumeDesign getDesign(){return design;}
    public void setDesign(com.jobassistant.service.ResumeDesign design){this.design=design;}
    private Long id;
    private String title;
    private String content;
    private Boolean isBase;

    public ResumeResponse(Long id, String title, String content, Boolean isBase) {
        this.id = id; this.title = title; this.content = content; this.isBase = isBase;
    }

    private String format;
    private String latexSource;
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format=format; }
    public String getLatexSource() { return latexSource; }
    public void setLatexSource(String source) { this.latexSource=source; }
    private Long revision;
    private boolean originalPdfAvailable;
    private Integer originalPdfPages;
    public boolean isOriginalPdfAvailable(){return originalPdfAvailable;}
    public void setOriginalPdfAvailable(boolean value){originalPdfAvailable=value;}
    public Integer getOriginalPdfPages(){return originalPdfPages;}
    public void setOriginalPdfPages(Integer value){originalPdfPages=value;}
    public Long getRevision() { return revision; }
    public void setRevision(Long revision) { this.revision=revision; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public Boolean getIsBase() { return isBase; }
    public void setIsBase(Boolean isBase) { this.isBase = isBase; }
}
