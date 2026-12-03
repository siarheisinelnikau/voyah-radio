package app.voyahradio.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IntroPacingTest {
    @Test public void theFirstStartAndEveryReturnFromOutsideTheAppAreArrivals() {
        IntroPacing.Arrivals arrivals = new IntroPacing.Arrivals();
        assertTrue(arrivals.onStart());
        arrivals.onStop(false);
        assertTrue(arrivals.onStart());
        arrivals.onStop(false);
        assertTrue(arrivals.onStart());
        assertFalse(arrivals.onStart());
    }

    @Test public void configurationChangesAndOwnScreensAreNotArrivals() {
        IntroPacing.Arrivals arrivals = new IntroPacing.Arrivals();
        assertTrue(arrivals.onStart());
        arrivals.onStop(true);
        assertFalse(arrivals.onStart());
        arrivals.handOff();
        arrivals.onStop(false);
        assertFalse(arrivals.onStart());
        arrivals.onStop(false);
        assertTrue(arrivals.onStart());
    }

    @Test public void easedMotionStartsAndSettlesAtTheStageLimits() {
        assertEquals(0f, IntroPacing.ease(100f, 200f, 300f), 0f);
        assertEquals(0f, IntroPacing.ease(200f, 200f, 300f), 0f);
        assertEquals(.5f, IntroPacing.ease(250f, 200f, 300f), 0f);
        assertEquals(1f, IntroPacing.ease(300f, 200f, 300f), 0f);
        assertEquals(1f, IntroPacing.ease(400f, 200f, 300f), 0f);
    }

    @Test public void theBroadcastHasTimeToTravelBeforeThePlayerAppears() {
        assertTrue(IntroPacing.SIGNAL_MS >= 600f);
        assertTrue(IntroPacing.HANDOFF_MS - IntroPacing.SIGNAL_MS >= 500f);
        assertTrue(IntroPacing.DURATION_MS - IntroPacing.HANDOFF_MS >= 400f);
        assertTrue(IntroPacing.DURATION_MS <= 2200f);
    }
}
