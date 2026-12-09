package com.apiwatch.monitoring;

import com.apiwatch.monitoring.client.HttpMonitorClient;
import com.apiwatch.monitoring.service.MonitoringService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wire the plain Java monitoring engine into the Spring application context. */
@Configuration(proxyBeanMethods = false)
public class MonitoringConfiguration {
    @Bean(destroyMethod = "close")
    HttpMonitorClient httpMonitorClient() {
        return new HttpMonitorClient();
    }

    @Bean
    MonitoringService monitoringService(HttpMonitorClient client) {
        return new MonitoringService(client);
    }
}
