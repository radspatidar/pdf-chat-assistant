package com.pdfchat;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

@SpringBootApplication
@EnableAsync
public class PdfChatApplication {

    public static void main(String[] args) {
        loadDotEnv();
        SpringApplication.run(PdfChatApplication.class, args);
    }

    private static void loadDotEnv() {
        List<Path> candidatePaths = List.of(
                Paths.get(".env"),
                Paths.get("backend", ".env"),
                Paths.get("..", "backend", ".env"),
                Paths.get("..", ".env")
        );

        for (Path path : candidatePaths) {
            if (Files.isRegularFile(path)) {
                try {
                    Files.lines(path)
                            .map(String::trim)
                            .filter(line -> !line.isEmpty() && !line.startsWith("#") && line.contains("="))
                            .forEach(line -> {
                                int idx = line.indexOf('=');
                                String key = line.substring(0, idx).trim();
                                String value = line.substring(idx + 1).trim();
                                if ((value.startsWith("\"") && value.endsWith("\"")) ||
                                    (value.startsWith("'") && value.endsWith("'"))) {
                                    value = value.substring(1, value.length() - 1);
                                }
                                if (System.getProperty(key) == null && System.getenv(key) == null) {
                                    System.setProperty(key, value);
                                }
                            });
                    System.out.println("Loaded environment variables from: " + path.toAbsolutePath());
                    break;
                } catch (IOException e) {
                    System.err.println("Could not read .env at " + path + ": " + e.getMessage());
                }
            }
        }
    }
}
