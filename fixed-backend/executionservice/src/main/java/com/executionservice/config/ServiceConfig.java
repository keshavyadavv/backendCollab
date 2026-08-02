package com.executionservice.config;

import com.executionservice.repository.ExecutionRepository;
import com.executionservice.service.ExecutionService;
import com.executionservice.service.impl.DockerService;
import com.executionservice.service.impl.ExecutionServiceImpl;
import com.executionservice.service.impl.ExecutionResultCacheService;
import com.executionservice.service.impl.UserCreditWalletService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;

@Configuration
public class ServiceConfig {

    @Bean
    public ExecutionService executionService(
            ExecutionRepository executionRepository,
            DockerService dockerService,
            TaskExecutor taskExecutor,
            UserCreditWalletService walletService,
            ExecutionResultCacheService cacheService) {
        return new ExecutionServiceImpl(executionRepository, dockerService, taskExecutor, walletService, cacheService);
    }
}
