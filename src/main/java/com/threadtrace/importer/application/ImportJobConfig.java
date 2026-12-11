package com.threadtrace.importer.application;

import com.threadtrace.importer.domain.RawRow;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemWriter;
import org.springframework.batch.item.support.ListItemReader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Spring Batch wiring (FR9): read rows, import each one, keep going past rejected rows. */
@Configuration
public class ImportJobConfig {

    @Bean
    @StepScope
    ListItemReader<RawRow> importReader(PendingImports pending, @Value("#{jobParameters['importJobId']}") Long jobId) {
        return new ListItemReader<>(pending.get(jobId).rows);
    }

    @Bean
    @StepScope
    ItemWriter<RawRow> importWriter(PendingImports pending, RowImporter importer,
                                    @Value("#{jobParameters['importJobId']}") Long jobId) {
        return chunk -> {
            for (RawRow row : chunk.getItems()) {
                importer.importRow(jobId, pending.get(jobId), row);
            }
        };
    }

    @Bean
    Step importStep(JobRepository repository, PlatformTransactionManager tm, ListItemReader<RawRow> importReader,
                    ItemWriter<RawRow> importWriter) {
        return new StepBuilder("importStep", repository)
                .<RawRow, RawRow>chunk(50, tm)
                .reader(importReader)
                .writer(importWriter)
                .build();
    }

    @Bean
    Job importJob(JobRepository repository, Step importStep) {
        return new JobBuilder("importJob", repository).start(importStep).build();
    }
}
