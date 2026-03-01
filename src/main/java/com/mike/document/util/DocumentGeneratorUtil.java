package com.mike.document.util;

import org.springframework.web.client.RestTemplate;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

public class DocumentGeneratorUtil {

    private static final String BASE_URL = "http://localhost:8080/api/documents";

    public static void main(String[] args) {
        if (args.length < 1) {
            System.err.println("Usage: java DocumentGeneratorUtil <config-file>");
            System.exit(1);
        }

        Path path = Paths.get(args[0]);
        if (!path.toFile().exists()) {
            System.err.println("Config file not found: " + args[0]);
            System.exit(1);
        }

        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(path.toFile())) {
            props.load(fis);
        } catch (IOException e) {
            System.err.println("Error reading config file: " + e.getMessage());
            System.exit(1);
        }

        String countStr = props.getProperty("generator.count");
        if (countStr == null) {
            System.err.println("Missing property 'generator.count' in config file");
            System.exit(1);
        }

        int n;
        try {
            n = Integer.parseInt(countStr);
        } catch (NumberFormatException e) {
            System.err.println("Invalid number for generator.count: " + countStr);
            System.exit(1);
            return;
        }

        RestTemplate restTemplate = new RestTemplate();

        System.out.println("Starting generation of " + n + " documents...");
        long startTime = System.currentTimeMillis();

        for (int i = 1; i <= n; i++) {
            try {
                Map<String, String> request = new HashMap<>();
                request.put("author", "generator");
                request.put("title", "Generated doc " + i + " - " + UUID.randomUUID());

                restTemplate.postForEntity(BASE_URL, request, String.class);
                System.out.println("Progress: " + i + "/" + n + " documents created");
            } catch (Exception e) {
                System.err.println("Error creating document " + i + ": " + e.getMessage());
            }
        }

        long endTime = System.currentTimeMillis();
        System.out.println("Finished generating " + n + " documents in " + (endTime - startTime) + " ms");
    }
}