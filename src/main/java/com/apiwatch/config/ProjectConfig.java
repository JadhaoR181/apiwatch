package com.apiwatch.config;

import com.apiwatch.monitoring.model.MonitorRequest;
import java.util.List;
import com.apiwatch.incident.IncidentPolicy;

public record ProjectConfig(String project, String environment, List<SavedMonitor> monitors, IncidentPolicy incidentPolicy, String webhookEnv) {
    public ProjectConfig(String project,String environment,List<SavedMonitor> monitors,IncidentPolicy policy) { this(project,environment,monitors,policy,null); }
    public ProjectConfig(String project,String environment,List<SavedMonitor> monitors) { this(project,environment,monitors,IncidentPolicy.DEFAULT); }
    public ProjectConfig { monitors = List.copyOf(monitors); }
    public record SavedMonitor(String name, MonitorRequest request, int intervalSeconds, boolean enabled) { }
}
