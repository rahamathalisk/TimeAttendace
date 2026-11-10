package com.attendance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

@SpringBootApplication
@EnableScheduling
public class AttendanceApplication {

    public static void main(String[] args) {
        loadDotEnv();
        SpringApplication.run(AttendanceApplication.class, args);
    }

    private static void loadDotEnv() {
        String[] possiblePaths = {
            ".env",
            "../.env",
            "backend/.env"
        };

        for (String path : possiblePaths) {
            File envFile = new File(path);
            if (envFile.exists() && envFile.isFile()) {
                try (BufferedReader reader = new BufferedReader(new FileReader(envFile))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        line = line.trim();
                        if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) {
                            continue;
                        }
                        int eqIdx = line.indexOf('=');
                        String key = line.substring(0, eqIdx).trim();
                        String value = line.substring(eqIdx + 1).trim();

                        // Unquote if wrapped in single or double quotes
                        if ((value.startsWith("\"") && value.endsWith("\"")) ||
                            (value.startsWith("'") && value.endsWith("'"))) {
                            value = value.substring(1, value.length() - 1);
                        }

                        // Set as System property if not already defined in env or system properties
                        if (System.getProperty(key) == null && System.getenv(key) == null) {
                            System.setProperty(key, value);
                        }
                    }
                    System.out.println(">>> Loaded environment variables from: " + envFile.getCanonicalPath());
                    break;
                } catch (IOException e) {
                    System.err.println("Warning: Failed to read .env file from " + path + ": " + e.getMessage());
                }
            }
        }
    }
}
