package com.jobassistant.service.assistance;

import java.nio.file.*;
import java.util.Map;

/** Image-build operation: copy this pinned SDK's driver into the read-only runtime image. */
public final class ApplicationDriverInstaller {
    private ApplicationDriverInstaller() {}
    public static void install(Path destination) throws Exception {
        Path root = destination.toAbsolutePath().normalize();
        if (Files.exists(root)) throw new IllegalStateException("The application driver directory already exists");
        Path source = com.microsoft.playwright.impl.driver.Driver.createAndInstall(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"), false).driverDir();
        try (var files = Files.walk(source)) {
            for (Path file : files.toList()) {
                Path target = root.resolve(source.relativize(file)).normalize();
                if (!target.startsWith(root) || Files.isSymbolicLink(file)) throw new IllegalStateException("Invalid driver archive path");
                if (Files.isDirectory(file)) Files.createDirectories(target);
                else Files.copy(file, target, StandardCopyOption.COPY_ATTRIBUTES);
            }
        }
    }
}
