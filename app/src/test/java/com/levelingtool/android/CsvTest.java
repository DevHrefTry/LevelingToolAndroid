package com.levelingtool.android;

import com.levelingtool.android.Survey.Point;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class CsvTest {
    @Test public void everythingSurvivesRoundTrip() {
        for(String name : Arrays.asList("Dvůr, Łódź \"A\"","=2+2","'test","Vallée","-formula")) {
            Survey s=Survey.example(name); s.feet=true; s.plane=Survey.HIGH;
            s.locks.add(0); s.locks.add(4); s.frozen=true;
            s.points.put(0,Point.fromGps(0,null,50,15,2.1,100,1.65));
            s.points.put(1,Point.fromGps(1,s.zero(),50.000025,15.00003,1.5,102,1.7));
            String csv=ProjectCsv.write(s);
            Survey back=ProjectCsv.read("\ufeff"+csv);
            assertEquals(s.name,back.name); assertEquals(s.feet,back.feet);
            assertEquals(s.boundary,back.boundary); assertEquals(s.locks,back.locks);
            assertEquals(s.frozen,back.frozen); assertEquals(s.plane,back.plane);
            for(Point p:s.points.values()) assertTrue(p.same(back.points.get(p.id)));
            assertEquals(csv,ProjectCsv.write(back));
        }
    }
    @Test public void emptyProjectIsPortable() {
        Survey s=ProjectCsv.read(ProjectCsv.write(new Survey("New",false)));
        assertNull(s.zero()); assertEquals(0,s.size());
    }
    @Test public void rejectDamagedProjects() {
        String csv=ProjectCsv.write(Survey.example("Test"));
        for(String bad:Arrays.asList("","not a leveling project",csv.replace("ZERO","POINT"),
               csv.replace("LEVELING_1","LEVELING_2"),csv.replace("POINT,,,,,1,","POINT,,,,,2,"),
               csv.replace("1.65","NaN"),csv.replace("ZERO,,,,,0,0,0","ZERO,,,,,0,0,4"),
               csv.replace(",cm,0,",",cm,9900,"),csv.replace(",cm,0,",",m,0,"))) {
            assertThrows(IllegalArgumentException.class,()->ProjectCsv.read(bad));
        }
    }
    @Test public void protectedRecordsCannotBeRestoredOver() {
        Survey s=Survey.example("Example"); s.locks.add(1);
        Survey next=s.copy(); next.points.put(1,next.points.get(1).reading(2.4));
        assertFalse(s.canRestore(next));
        next=s.copy(); next.points.remove(1); assertFalse(s.canRestore(next));
        next=s.copy(); next.points.remove(2); assertTrue(s.canRestore(next));
        s.frozen=true; assertFalse(s.canRestore(next));
    }
}
