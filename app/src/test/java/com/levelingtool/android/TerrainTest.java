package com.levelingtool.android;

import com.levelingtool.android.Survey.Point;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class TerrainTest {
    private static final double E = 1e-8;
    private Survey polygon(double[][] pts) {
        Survey s = new Survey("Garden",false);
        // Deliberately put the reference in the footprint.
        s.points.put(0,Point.manual(0,0,0,1.65));
        for (double[] a:pts) {
            int id=s.nextId();
            s.points.put(id,Point.manual(id,a[0],a[1],1.65-a[2]));
            s.boundary.add(id);
        }
        return s;
    }
    private Survey square(double z) {
        return polygon(new double[][]{{-5,-5,z},{5,-5,z},{5,5,z},{-5,5,z}});
    }
    private void totals(Survey s,double area,double cut,double fill) {
        Terrain t=new Terrain(s);
        assertEquals(Terrain.Status.OK,t.status);
        assertEquals(area,t.area,E); assertEquals(cut,t.cut,E); assertEquals(fill,t.fill,E);
        for(Point p:t.samples) assertNotEquals(0,p.id);
    }
    @Test public void tripodSignAndDatumExclusion() {
        Survey s=square(.05);
        assertEquals(-.05,s.height(Point.manual(10,0,0,1.70)),E);
        assertEquals(.05,s.height(Point.manual(11,0,0,1.60)),E);
        totals(s,100,5,0);
        totals(square(-.05),100,0,5);
        totals(square(0),100,0,0);
    }
    @Test public void planeCutsLinearSlopeWithoutCancellation() {
        Survey s=polygon(new double[][]{{-5,-5,-1},{5,-5,1},{5,5,1},{-5,5,-1}});
        totals(s,100,25,25);
        s.plane=Survey.LOW; totals(s,100,100,0);
        s.plane=Survey.HIGH; totals(s,100,0,100);
        s.plane=2; totals(s,100,0,100);
        s.remove(2); assertEquals(0,s.plane);
    }
    @Test public void crossingTriangleWithKnownSimilarAreas() {
        // Positive triangle has area 1/2, height 1, volume 1/6. Signed total is -2/3.
        totals(polygon(new double[][]{{0,0,1},{2,0,-1},{0,2,-1}}),2,1.0/6,5.0/6);
    }
    @Test public void peakInsideAndSampleOutside() {
        Survey s=square(0);
        s.points.put(5,Point.manual(5,0,0,.65));
        s.points.put(6,Point.manual(6,20,20,.01));
        totals(s,100,100.0/3,0);
        Terrain t=new Terrain(s); assertEquals(5,t.samples.size()); assertEquals(1,t.high,E);
        s.plane=Survey.HIGH; totals(s,100,0,200.0/3);
    }
    @Test public void concaveLShapeAndReversedWinding() {
        Survey s=polygon(new double[][]{{0,0,.2},{4,0,.2},{4,2,.2},{2,2,.2},{2,4,.2},{0,4,.2}});
        s.points.put(7,Point.manual(7,3,3,.1));
        totals(s,12,2.4,0);
        Collections.reverse(s.boundary); totals(s,12,2.4,0);
    }
    @Test public void collinearEdgePointAndInternalEdgeSplit() {
        Survey s=square(0);
        s.points.put(5,Point.manual(5,0,-5,1.65));
        s.points.put(6,Point.manual(6,0,0,1.65));
        s.points.put(7,Point.manual(7,0,5,1.65));
        s.boundary.add(1,5);
        totals(s,100,0,0);
        assertEquals(6,new Terrain(s).faces.size());
    }
    @Test public void invalidBoundariesDoNotProduceResults() {
        Survey s=square(0);
        Collections.swap(s.boundary,1,2);
        assertEquals(Terrain.Status.CROSSED,new Terrain(s).status);
        Collections.swap(s.boundary,1,2);
        s.points.put(5,Point.manual(5,5,5,1.2));
        assertEquals(Terrain.Status.DUPLICATE,new Terrain(s).status);
        s.boundary.add(0); assertEquals(Terrain.Status.DEGENERATE,new Terrain(s).status);
        Survey line=polygon(new double[][]{{0,0,0},{1,1,0},{3,3,0}});
        assertEquals(Terrain.Status.DEGENERATE,new Terrain(line).status);
    }
    @Test public void hullOmitsZeroAndInterior() {
        Survey s=Survey.example("Example");
        assertEquals(6,Terrain.hull(s).size());
        assertFalse(Terrain.hull(s).contains(0)); assertFalse(Terrain.hull(s).contains(7));
    }
    @Test public void planarIntegralDoesNotDependOnTriangulation() {
        Random r=new Random(2401);
        for(int k=0;k<50;k++) {
            Survey s=polygon(new double[][]{{-5,-5,-.4},{5,-5,0},{5,5,.6},{-5,5,.2}});
            for(int i=5;i<60;i++) {
                double x=r.nextDouble()*9.98-4.99,y=r.nextDouble()*9.98-4.99;
                s.points.put(i,Point.manual(i,x,y,1.65-(.1+.04*x+.06*y)));
            }
            Terrain t=new Terrain(s);
            assertEquals(Terrain.Status.OK,t.status);
            assertEquals(100,t.area,E); assertEquals(10,t.cut-t.fill,E);
            assertEquals(112,t.faces.size());
        }
    }
    @Test public void gpsLocalAxesAndDateLine() {
        Point z=Point.fromGps(0,null,0,179.99999,2,100,1.65);
        Point p=Point.fromGps(1,z,.00001,-179.99999,2,101,1.70);
        assertEquals(2.22639,p.x,.0001); assertEquals(1.10574,p.y,.0001);
        assertEquals(z.lat,0,E);
    }
    @Test public void imperialAndDecimalComma() {
        Survey s=square(0); s.feet=true;
        Units u=new Units(s,Locale.US);
        assertEquals("1 ft",u.staff(.3048)); assertEquals("1 ft³",u.volume(Math.pow(.3048,3)));
        assertEquals("1 yd³",u.yards(Math.pow(.9144,3)));
        assertEquals(-3.4,Units.parse("-3,4"),E);
        assertTrue(Double.isNaN(Units.parse("1.2.3")));
        assertTrue(Double.isNaN(Units.parse("NaN")));
    }
}
