package com.apiwatch.incident;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class IncidentPolicyTests {
    @Test void thresholdAndRecoveryRequireConsecutiveResults(){
        var p=IncidentPolicy.DEFAULT;var state=new IncidentPolicy.State(0,0,false);
        state=p.advance(state,false).state();state=p.advance(state,true).state();assertEquals(0,state.failures());
        state=p.advance(state,false).state();state=p.advance(state,false).state();var open=p.advance(state,false);assertEquals(IncidentPolicy.Transition.OPENED,open.transition());
        state=p.advance(open.state(),true).state();state=p.advance(state,false).state();state=p.advance(state,true).state();assertTrue(state.open());
        assertEquals(IncidentPolicy.Transition.RESOLVED,p.advance(state,true).transition());
    }
    @Test void customThresholdsAndInvalidPolicy(){var p=new IncidentPolicy(1,1);assertEquals(IncidentPolicy.Transition.OPENED,p.advance(new IncidentPolicy.State(0,0,false),false).transition());assertThrows(IllegalArgumentException.class,()->new IncidentPolicy(0,2));}
}
