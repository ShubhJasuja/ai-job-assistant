package com.jobassistant.service.assistance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.*;

class ApplicationDriverInstallerTest {
    @TempDir Path temporary;
    @Test void imageDriverCopyRunsThePinnedCliWithoutTemporaryExecutableExtraction() throws Exception {
        Path destination=temporary.resolve("driver");ApplicationDriverInstaller.install(destination);
        Path node=destination.resolve(System.getProperty("os.name").startsWith("Windows")?"node.exe":"node");
        assertThat(Files.isRegularFile(node)).isTrue();assertThat(Files.isRegularFile(destination.resolve("package/cli.js"))).isTrue();
        Process process=new ProcessBuilder(node.toString(),destination.resolve("package/cli.js").toString(),"--version").redirectErrorStream(true).start();
        String bundledVersion=new com.fasterxml.jackson.databind.ObjectMapper().readTree(destination.resolve("package/package.json").toFile()).path("version").asText();
        try {assertThat(process.waitFor(30,TimeUnit.SECONDS)).isTrue();assertThat(process.exitValue()).isZero();try(var output=process.getInputStream()){assertThat(new String(output.readAllBytes(),StandardCharsets.UTF_8)).contains("Version "+bundledVersion);}}
        finally {process.destroyForcibly();}
        assertThatThrownBy(()->ApplicationDriverInstaller.install(destination)).isInstanceOf(IllegalStateException.class);
    }
}
