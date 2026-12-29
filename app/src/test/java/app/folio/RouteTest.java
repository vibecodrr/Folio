package app.folio;

import org.junit.Test;
import static org.junit.Assert.*;

public class RouteTest {
    private static Route east(boolean loop) {
        return new Route(new double[]{0,0},new double[]{0,0.001},36,loop);
    }

    @Test public void constantPosition() {
        Route r = new Route(new double[]{-33},new double[]{155},5,true);
        Route.Fix p = r.at(Long.MAX_VALUE);
        assertTrue(p.arrived);
        assertEquals(-33, p.lat,0);
        assertEquals(155, p.lon,0);
        assertFalse(r.loop);
    }

    @Test public void speedAndDistance() {
        Route r = east(false);
        assertEquals(111.195,r.length,.01);
        Route.Fix p = r.at(5000);
        assertFalse(p.arrived);
        assertEquals(.00044966,p.lon,1e-7);
        assertEquals(90,p.bearing,.001);
        assertEquals(50 / r.length,p.progress,.0001);
        assertEquals(0,r.at(-1000).progress,0);
    }

    @Test public void holdsFinalPoint() {
        Route.Fix p = east(false).at(60000);
        assertTrue(p.arrived);
        assertEquals(.001,p.lon,0);
        assertEquals(1,p.progress,0);
    }

    @Test public void loopTraversesReturnLeg() {
        Route r = east(true);
        assertEquals(222.39,r.length,.01);
        Route.Fix p = r.at(16000);
        assertFalse(p.arrived);
        assertEquals(270,p.bearing,.01);
        assertEquals(.000561,p.lon,1e-6);
        assertEquals(90,r.at(23000).bearing,.01);
    }

    @Test public void passesDuplicateWaypointAndTurns() {
        Route r = new Route(new double[]{0,0,0,.001},new double[]{0,.001,.001,.001},36,false);
        Route.Fix p = r.at(17000);
        assertEquals(.001,p.lon,1e-8);
        assertTrue(p.lat>0 && p.lat<.001);
        assertEquals(0,p.bearing,.01);
    }

    @Test public void crossesDateLine() {
        Route r = new Route(new double[]{0,0},new double[]{179.999,-179.999},36,false);
        assertEquals(222.39,r.length,.01);
        assertEquals(-179.99956,r.at(16000).lon,.00001);
    }

    @Test public void rejectsInvalidInput() {
        for (double n : new double[]{-91,91,Double.NaN,Double.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class,()->new Route(new double[]{n},new double[]{0},1,false));
        assertThrows(IllegalArgumentException.class,()->new Route(new double[]{0},new double[]{181},5,false));
        assertThrows(IllegalArgumentException.class,()->new Route(new double[]{},new double[]{},5,false));
        assertThrows(IllegalArgumentException.class,()->new Route(new double[]{0},new double[]{1},0,false));
        assertThrows(IllegalArgumentException.class,()->new Route(new double[]{1,1},new double[]{1,1},5,false));
    }
}
