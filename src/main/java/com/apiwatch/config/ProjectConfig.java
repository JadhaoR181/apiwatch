package com.apiwatch.config;

import com.apiwatch.monitoring.model.MonitorRequest;
import java.util.List;

public record ProjectConfig(String project, String environment, List<SavedMonitor> monitors) {
    public ProjectConfig { monitors = List.copyOf(monitors); }
    public record SavedMonitor(String name, MonitorRequest request, int intervalSeconds, boolean enabled) { }
}
