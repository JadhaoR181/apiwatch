package com.apiwatch.incident;

/** Consecutive completed check thresholds; interrupted checks do not affect state. */
public record IncidentPolicy(int failureThreshold, int recoveryThreshold) {
    public static final IncidentPolicy DEFAULT = new IncidentPolicy(3,2);
    public IncidentPolicy {
        if(failureThreshold<1 || failureThreshold>100 || recoveryThreshold<1 || recoveryThreshold>100)
            throw new IllegalArgumentException("Incident thresholds must be 1-100.");
    }
    public enum Transition { NONE, OPENED, RESOLVED }
    public record State(int failures,int successes,boolean open) { }
    public record Decision(State state,Transition transition) { }
    public Decision advance(State old,boolean passed) {
        if(passed) {
            int successes=old.open()?Math.min(100,old.successes()+1):0;
            if(old.open() && successes>=recoveryThreshold) return new Decision(new State(0,0,false),Transition.RESOLVED);
            return new Decision(new State(0,successes,old.open()),Transition.NONE);
        }
        int failures=Math.min(100,old.failures()+1);
        if(!old.open() && failures>=failureThreshold) return new Decision(new State(failures,0,true),Transition.OPENED);
        return new Decision(new State(failures,0,old.open()),Transition.NONE);
    }
}
