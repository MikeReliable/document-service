package com.mike.document.config;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Getter
@Component
public class BatchConfig {

    @Value("${app.batch.size:10}")
    private int batchSize;

}