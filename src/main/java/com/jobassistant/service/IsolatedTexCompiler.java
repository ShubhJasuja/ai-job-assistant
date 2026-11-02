package com.jobassistant.service;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Each native compiler sees only public runtime files and its own temporary document. */
final class IsolatedTexCompiler {
    static List<String> sandbox(Path work,List<String> command){
        try{Files.createDirectories(work.resolve("tmp"));}catch(IOException unavailable){throw new IllegalStateException("Cannot create the private compiler workspace.",unavailable);}
        var args=new ArrayList<>(List.of("/usr/bin/bwrap","--unshare-user","--unshare-ipc","--unshare-pid","--unshare-net","--unshare-uts","--die-with-parent","--new-session","--cap-drop","ALL","--clearenv","--ro-bind","/usr","/usr","--symlink","usr/bin","/bin","--symlink","usr/lib","/lib","--symlink","usr/lib64","/lib64","--dir","/etc","--dir","/var","--dir","/var/lib","--dir","/var/cache"));
        for(String path:List.of("/etc/texmf","/etc/fonts","/etc/ld.so.cache","/var/lib/texmf","/var/cache/fontconfig"))if(Files.exists(Path.of(path)))args.addAll(List.of("--ro-bind",path,path));
        args.addAll(List.of("--proc","/proc","--dev","/dev","--bind",work.toString(),"/work","--bind",work.resolve("tmp").toString(),"/tmp","--remount-ro","/proc","--remount-ro","/dev","--remount-ro","/","--chdir","/work","--setenv","PATH","/usr/bin:/bin","--setenv","HOME","/tmp","--setenv","LC_ALL","C.UTF-8","--setenv","TEXMFOUTPUT","/work","--setenv","TEXMFVAR","/tmp/texmf","--setenv","TEXMFCONFIG","/tmp/texmf-config","--setenv","openin_any","p","--setenv","openout_any","p","--"));args.addAll(command);return args;
    }
    static byte[] compile(String source){
        if(source==null||source.length()>200000)throw error(400,"LaTeX source is too large.");
        Path work=null;
        try{
            work=Files.createTempDirectory("pathwise-pdf-");Files.writeString(work.resolve("main.tex"),source,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
            String engine=source.contains("\\usepackage{fontspec}")||source.contains("\\setmainfont")?"xelatex":"pdflatex";
            for(int pass=0;pass<2;pass++){
                var result=run(sandbox(work,List.of("/usr/bin/"+engine,"-no-shell-escape","-interaction=nonstopmode","-halt-on-error","main.tex")),20);
                if(result.exit()!=0)throw error(422,"LaTeX compilation failed. Check the source, supported packages and fonts; no replacement document was generated.");
            }
            String log=new String(read(work.resolve("main.log"),2_000_000),StandardCharsets.UTF_8);
            if(log.contains("Overfull \\hbox")||log.contains("Overfull \\vbox"))throw error(422,"The original or tailored source overflows its layout. Shorten wording; no fonts or margins were changed.");
            byte[] output=read(work.resolve("main.pdf"),8_000_000);if(output.length<5||!new String(output,0,5,StandardCharsets.US_ASCII).equals("%PDF-"))throw error(422,"The compiler did not return a PDF.");return output;
        }catch(ResponseStatusException known){throw known;}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw error(503,"PDF compilation was interrupted. Your saved source is intact.");}catch(Exception failure){throw error(503,"The isolated PDF compiler is unavailable or exceeded its file limits.");}
        finally{remove(work);}
    }
    record Result(int exit,String output){}
    static Result run(List<String> command,int seconds)throws Exception{
        var builder=new ProcessBuilder(command).redirectErrorStream(true);builder.environment().clear();Process process=builder.start();process.getOutputStream().close();
        try(var reader=Executors.newVirtualThreadPerTaskExecutor()){
            var output=reader.submit(()->{try(var input=process.getInputStream()){byte[] bytes=input.readNBytes(2_000_001);if(bytes.length>2_000_000)throw new IOException("Compiler log limit");return new String(bytes,StandardCharsets.UTF_8);}});
            try{
                if(!process.waitFor(seconds,TimeUnit.SECONDS))throw error(504,"The isolated PDF compiler exceeded its time limit. Your saved source was not changed.");
                return new Result(process.exitValue(),output.get(2,TimeUnit.SECONDS));
            }finally{if(process.isAlive()){process.descendants().forEach(ProcessHandle::destroyForcibly);process.destroyForcibly();}process.getInputStream().close();process.waitFor(5,TimeUnit.SECONDS);}
        }
    }
    static byte[] read(Path path,int limit)throws IOException{
        var attributes=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);if(!attributes.isRegularFile()||attributes.size()>limit)throw new IOException("Invalid compiler output");
        try(var channel=Files.newByteChannel(path,Set.of(StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS));var output=new ByteArrayOutputStream()){
            var buffer=ByteBuffer.allocate(8192);while(channel.read(buffer)>0){buffer.flip();if(output.size()+buffer.remaining()>limit)throw new IOException("Compiler output limit");output.write(buffer.array(),0,buffer.remaining());buffer.clear();}return output.toByteArray();
        }
    }
    static void remove(Path path){if(path==null)return;Path root=Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();if(!path.toAbsolutePath().normalize().startsWith(root)||!path.getFileName().toString().startsWith("pathwise-pdf-"))throw new IllegalStateException("Refusing unexpected compiler cleanup path.");try(var entries=Files.walk(path)){for(var entry:entries.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(entry);}catch(IOException ignored){/* Container tmpfs has a fixed bound and is discarded on restart. */}}
    private static ResponseStatusException error(int status,String message){return new ResponseStatusException(HttpStatus.valueOf(status),message);}
}
