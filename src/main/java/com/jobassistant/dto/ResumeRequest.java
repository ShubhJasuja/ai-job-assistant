package com.jobassistant.dto;

public class ResumeRequest {
    private com.jobassistant.service.ResumeDesign design;
    public com.jobassistant.service.ResumeDesign getDesign(){return design;}
    public void setDesign(com.jobassistant.service.ResumeDesign design){this.design=design;}
    @jakarta.validation.constraints.NotBlank
    @jakarta.validation.constraints.Size(max=255)
    private String title;
    @jakarta.validation.constraints.NotBlank
    @jakarta.validation.constraints.Size(max=100000)
    private String content;

    @jakarta.validation.constraints.Pattern(regexp="TEXT|LATEX") private String format = "TEXT";
    @jakarta.validation.constraints.Size(max=200000) private String latexSource;
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format=format; }
    public String getLatexSource() { return latexSource; }
    public void setLatexSource(String source) { this.latexSource=source; }
    private Long revision;
    public Long getRevision() { return revision; }
    public void setRevision(Long revision) { this.revision=revision; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
}
