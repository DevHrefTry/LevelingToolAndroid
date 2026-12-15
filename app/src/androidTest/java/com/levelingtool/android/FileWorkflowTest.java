package com.levelingtool.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.*;

/** Exercises both Android result handlers with private files instead of a particular OEM file picker. */
@RunWith(AndroidJUnit4.class)
public class FileWorkflowTest {
    @Test public void importedCopyCanBeReopenedAndExported() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File in=File.createTempFile("measure", ".csv",context.getCacheDir());
        File out=File.createTempFile("export", ".csv",context.getCacheDir());
        Survey s=Survey.example("Příjezd, část 2");
        s.feet=true;
        s.plane=Survey.LOW;
        s.locks.add(3);
        String data=ProjectCsv.write(s);
        Files.write(in.toPath(),data.getBytes(StandardCharsets.UTF_8));
        AtomicLong id=new AtomicLong(0);
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a->a.onActivityResult(MainActivity.IMPORT,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(in))));
            for(int i=0;i<50 && id.get()==0;i++) {
                Thread.sleep(100);
                scenario.onActivity(a->{if(a.project!=null) id.set(a.project.id);});
            }
            assertTrue(id.get()>0);
            scenario.recreate();
            scenario.onActivity(a->{
                assertNotNull(a.project);
                assertEquals(id.get(),a.project.id);
                assertEquals(data,ProjectCsv.write(a.project.current));
                a.onActivityResult(MainActivity.EXPORT,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(out)));
            });
            for(int i=0;i<50 && out.length()<in.length();i++) Thread.sleep(100);
            assertEquals(data,new String(Files.readAllBytes(out.toPath()),StandardCharsets.UTF_8));
        } finally {
            if(id.get()!=0) {
                try(ProjectStore db=new ProjectStore(context)) { db.delete(id.get()); }
            }
            in.delete();
            out.delete();
        }
    }
}
