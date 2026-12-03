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

    @Test public void motionProgressIsClampedToTheStageLimits() {
        assertEquals(0f, IntroPacing.span(100f, 200f, 300f), 0f);
        assertEquals(0f, IntroPacing.span(200f, 200f, 300f), 0f);
        assertEquals(.5f, IntroPacing.span(250f, 200f, 300f), 0f);
        assertEquals(1f, IntroPacing.span(300f, 200f, 300f), 0f);
        assertEquals(1f, IntroPacing.span(400f, 200f, 300f), 0f);
    }
}
