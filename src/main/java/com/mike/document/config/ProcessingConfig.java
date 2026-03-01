package com.mike.document.config;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Getter
@Component
public class ProcessingConfig {

    @Value("${app.processing.chunk-size:200}")
    private int chunkSize;
    @Value("${app.processing.parallelism:20}")
    private int parallelism;
    @Value("${app.processing.timeout-seconds:30}")
    private long timeoutSeconds;
}
