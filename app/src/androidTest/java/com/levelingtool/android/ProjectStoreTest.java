package com.levelingtool.android;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ProjectStoreTest {
    @Test public void sqlHistoryAndLocksSurviveReopen() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        ProjectStore db=new ProjectStore(context);
        long id=db.create(Survey.example("Temporary instrumentation test"));
        try {
            ProjectStore.Project p=db.open(id);
            Survey s=p.current.copy();
            s.points.put(1,s.points.get(1).reading(1.82));
            p.save(s);
            p.toggle(1);
            assertFalse(p.move(-1));
            db.close();
            db=new ProjectStore(context);
            p=db.open(id);
            assertTrue(p.current.locks.contains(1));
            assertEquals(1.82,p.current.points.get(1).staff,0);
            p.toggle(1);
            assertTrue(p.move(-1));
            assertEquals(1.7,p.current.points.get(1).staff,0);
            p=db.open(id);
            assertTrue(p.move(1));
            assertEquals(1.82,p.current.points.get(1).staff,0);
            p.toggle(-1);
            assertFalse(p.move(-1));
            p.toggle(-1);
            assertTrue(p.move(-1));
            Survey another=p.current.copy();
            another.boundary.clear();
            p.save(another);
            assertFalse(p.exists(1));
            assertTrue(db.open(id).current.boundary.isEmpty());
            assertTrue(p.move(-1));
            assertEquals(6,p.current.boundary.size());
        } finally { db.delete(id); db.close(); }
    }
}
