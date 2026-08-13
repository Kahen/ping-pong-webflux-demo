package com.kahen.pingpong.ping.audit;

import com.kahen.pingpong.ping.config.AuditProperties;
import com.kahen.pingpong.ping.constant.AuditConstants;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
public class AuditConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = AuditConstants.CONFIGURATION_PREFIX,
            name = "enabled", havingValue = "false", matchIfMissing = true)
    AttemptAuditPublisher disabledAttemptAuditPublisher() {
        return new DisabledAttemptAuditPublisher();
    }

    @Bean
    @ConditionalOnProperty(prefix = AuditConstants.CONFIGURATION_PREFIX,
            name = "enabled", havingValue = "true")
    ThreadPoolTaskExecutor auditExecutor(AuditProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(properties.queueCapacity());
        executor.setThreadNamePrefix(AuditConstants.PUBLISHER_THREAD_PREFIX);
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
        return executor;
    }

    @Bean
    @ConditionalOnProperty(prefix = AuditConstants.CONFIGURATION_PREFIX,
            name = "enabled", havingValue = "true")
    AttemptAuditPublisher kafkaAttemptAuditPublisher(KafkaTemplate<String, String> kafkaTemplate,
                                                      ObjectMapper objectMapper,
                                                      AuditProperties properties,
                                                      ThreadPoolTaskExecutor auditExecutor,
                                                      MeterRegistry registry) {
        return new KafkaAttemptAuditPublisher(kafkaTemplate, objectMapper, properties, auditExecutor, registry);
    }
}
