package com.levelingtool.android;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.location.Location;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import com.levelingtool.android.Survey.Point;

public final class MainActivity extends Ui {
    private static final String[] LANG = {"","en","cs","pl","de","fr","es","it"};
    static final int EXPORT = 10, IMPORT = 11;
    private static final java.util.concurrent.ExecutorService FILES = Executors.newSingleThreadExecutor();
    private LinearLayout root;
    private ProjectStore store;
    ProjectStore.Project project;
    Units u;
    Gps gps;
    private boolean results, model;
    private boolean foreground;
    private ScrollView scroll;
    private PlanView plan;
    private TextView gpsText;
    private PointEditor editor;
    private final PlanView.Camera camera = new PlanView.Camera();

    @Override protected void attachBaseContext(Context base) {
        SharedPreferences pref = base.getSharedPreferences("appearance",MODE_PRIVATE);
        Configuration conf = new Configuration(base.getResources().getConfiguration());
        String lang = pref.getString("language","");
        if (!lang.isEmpty()) conf.setLocale(Locale.forLanguageTag(lang));
        int night = pref.getInt("theme",0);
        if (night!=0) conf.uiMode=(conf.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) |
                (night==2?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO);
        super.attachBaseContext(base.createConfigurationContext(conf));
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        root=findViewById(R.id.main);
        store=new ProjectStore(this);
        gps=new Gps(this);
        if (Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        if(state!=null && state.getLong("id",0)>0) {
            results=state.getBoolean("results"); model=state.getBoolean("model");
            project=store.open(state.getLong("id"));
        }
        render(false);
        if(state!=null && scroll!=null) scroll.post(()->scroll.scrollTo(0,state.getInt("scroll")));
    }
    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if(root!=null) render(true);
    }
    private boolean compact() { return getResources().getConfiguration().screenHeightDp < 510; }
    private void back() {
        if(project==null) finish();
        else if(results && model) { model=false; render(false); }
        else closeProject();
    }
    // API 33+ uses the dispatcher registered in onCreate. Older phones still call this method.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation") @Override public void onBackPressed() { back(); }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong("id",project==null?0:project.id);
        out.putBoolean("results",results); out.putBoolean("model",model);
        out.putInt("scroll",scroll==null?0:scroll.getScrollY());
    }
    @Override protected void onResume() { super.onResume(); foreground=true; updateTracking(); }
    @Override protected void onPause() { foreground=false; gps.stop(); super.onPause(); }
    @Override protected void onDestroy() { gps.stop(); store.close(); super.onDestroy(); }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==99) {
            if(!gps.permitted()) toast(R.string.gps_missing);
            updateTracking();
        }
    }
    private void updateTracking() {
        if(gps==null) return;
        if(project!=null && !results && foreground) gps.start(); else gps.stop();
        updateGps();
    }
    void updateGps() {
        if(gpsText==null || project==null || results) return;
        gpsText.setText(gps.caption(u));
        Location fix=gps.fresh(); Point z=project.current.zero();
        if(plan!=null) plan.live(fix==null || z==null || !z.gps() ? null :
                Point.fromGps(1,z,fix.getLatitude(),fix.getLongitude(),fix.getAccuracy(),fix.getTime(),0));
        if(editor!=null) editor.update();
    }
    void editorClosed(PointEditor old) { if(editor==old) editor=null; }
    private int sidePadding() {
        return Math.max(16,(getResources().getConfiguration().screenWidthDp-600)/2);
    }
    private LinearLayout page() {
        scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        weight(root,scroll);
        LinearLayout page=col();
        scroll.addView(page,new ScrollView.LayoutParams(MATCH,WRAP));
        page.setPadding(dp(sidePadding()),dp(10),dp(sidePadding()),dp(32));
        return page;
    }
    private void render(boolean keepScroll) {
        int y = keepScroll && scroll!=null ? scroll.getScrollY() : 0;
        root.removeAllViews(); plan=null; gpsText=null;
        if(project==null) home();
        else {
            u=new Units(project.current,locale());
            toolbar();
            if(results) showResults(); else showMeasure();
        }
        ScrollView view=scroll;
        if(y>0) view.post(()->view.scrollTo(0,y));
        updateTracking();
    }
    private void open(long id) {
        project=store.open(id); model=results=false; camera.reset(); render(false);
    }
    private void closeProject() { project=null; model=results=false; render(false); }
    private void create(Survey s) {
        try { open(store.create(s)); }
        catch(android.database.SQLException e) { toast(R.string.io_error); }
    }
    boolean save(Survey s,boolean keepScroll) {
        try { project.save(s); }
        catch(IllegalStateException e) { toast(R.string.locked); return false; }
        catch(android.database.SQLException e) { toast(R.string.io_error); return false; }
        if(!keepScroll && !results) camera.reset();
        render(keepScroll); return true;
    }
    private void toggleLock(int id) {
        if(id>=0 && project.current.frozen) { toast(R.string.locked); return; }
        try { project.toggle(id); render(true); }
        catch(android.database.SQLException e) { toast(R.string.io_error); }
    }
    private void history(int dir) {
        try {
            if(!project.move(dir)) { toast(R.string.locked); return; }
            camera.reset(); render(true);
        } catch(android.database.SQLException e) { toast(R.string.io_error); }
    }
    private void home() {
        LinearLayout content=page();
        LinearLayout header=add(content,row());
        ImageView logo=badge(R.drawable.logo); logo.setPadding(0,0,0,0);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP); logo.setImageResource(R.drawable.logo);
        logo.setClipToOutline(true); header.addView(logo,dp(41),dp(41));
        gap(header,12);
        TextView title=weight(header,text(str(R.string.brand),24,R.color.ink,true)); title.setLetterSpacing(-.035f);
        add(header,icon(R.drawable.ic_settings,R.string.settings,this::settings));
        gap(content,20);
        FrameLayout hero=add(content,new FrameLayout(this));
        hero.setBackground(rounded(0xff104439,22,0)); hero.setClipToOutline(true); hero.setMinimumHeight(dp(195));
        hero.addView(new SurveyBanner(this),MATCH,MATCH);
        LinearLayout intro=col(); pad(intro,20,23);
        TextView h=add(intro,text(str(R.string.hero),27,R.color.ink,true));
        h.setTextColor(0xffffffff); h.setLetterSpacing(-.035f);
        h.setMaxWidth(dp(Math.min(230,(int)(getResources().getConfiguration().screenWidthDp*.53f))));
        h.setMaxLines(2); h.setAutoSizeTextTypeUniformWithConfiguration(17,27,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        gap(intro,24);
        LinearLayout actions=add(intro,row());
        TextView start=add(actions,button(R.string.create,R.drawable.ic_plus,GOLD,()->projectDialog(false)));
        start.setMaxWidth(dp(Math.min(210,(int)(getResources().getConfiguration().screenWidthDp*.56))));
        hero.addView(intro,new FrameLayout.LayoutParams(MATCH,WRAP,Gravity.CENTER_VERTICAL));
        gap(content,12);
        LinearLayout files=add(content,row());
        weight(files,button(R.string.open,R.drawable.ic_folder,SECONDARY,this::chooseProject)); gap(files,10);
        weight(files,button(R.string.import_csv,R.drawable.ic_import_csv,SECONDARY,this::importCsv));
        gap(content,27);
        List<ProjectStore.Entry> list=store.all();
        LinearLayout section=add(content,row());
        weight(section,text(str(R.string.recent),19,R.color.ink,true));
        TextView count=add(section,text(String.valueOf(list.size()),13,R.color.accent,true));
        count.setBackground(rounded(color(R.color.tint),12,0)); pad(count,10,4);
        gap(content,12);
        if(list.isEmpty()) {
            LinearLayout empty=add(content,col()); surface(empty,17); pad(empty,16,24); empty.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView emptyIcon=badge(R.drawable.ic_layers); empty.addView(emptyIcon,dp(48),dp(48));
            gap(empty,12);
            TextView desc=add(empty,text(str(R.string.empty),16,R.color.ink,true)); desc.setGravity(Gravity.CENTER);
            gap(empty,6);
            add(empty,button(R.string.example,R.drawable.ic_map,QUIET,()->create(Survey.example(str(R.string.sample)))));
        } else {
            for(ProjectStore.Entry e:list) {
                LinearLayout item=add(content,row()); surface(item,16); pad(item,13,14);
                item.addView(badge(R.drawable.ic_layers),dp(44),dp(44)); gap(item,12);
                LinearLayout names=weight(item,col());
                TextView name=add(names,text(e.name,16,R.color.ink,true)); truncate(name);
                gap(names,5); add(names,text(subtitle(e),12,R.color.muted,false));
                ImageView arrow=add(item,icon(R.drawable.ic_chevron,R.string.open,null)); pad(arrow,3,7);
                arrow.setMinimumWidth(dp(25)); action(item,()->open(e.id)); gap(content,9);
            }
        }
        gap(content,15);
        add(content,button(R.string.how,R.drawable.ic_help,QUIET,this::help));
    }
    private String subtitle(ProjectStore.Entry e) {
        return str(R.string.points)+" "+e.count+"   ·   "+DateFormat.getDateInstance(DateFormat.MEDIUM,locale()).format(new Date(e.opened));
    }
    private void chooseProject() {
        List<ProjectStore.Entry> list=store.all();
        String[] names=new String[list.size()];
        for(int i=0;i<names.length;i++) names[i]=list.get(i).name+"\n"+subtitle(list.get(i));
        AlertDialog.Builder chooser=new AlertDialog.Builder(this).setTitle(R.string.open)
            .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.import_csv,(d,i)->importCsv());
        if(names.length==0) chooser.setMessage(R.string.empty);
        else chooser.setItems(names,(d,i)->open(list.get(i).id));
        chooser.show();
    }
    private void settings() {
        SharedPreferences pref=getSharedPreferences("appearance",MODE_PRIVATE);
        String[] languages={str(R.string.system),"English","Čeština","Polski","Deutsch","Français","Español","Italiano"};
        int selected=Math.max(0,java.util.Arrays.asList(LANG).indexOf(pref.getString("language","")));
        String[] modes={str(R.string.system),str(R.string.light),str(R.string.dark)};
        int mode=pref.getInt("theme",0);
        String[] entries={str(R.string.language)+"  ·  "+languages[selected],str(R.string.theme)+"  ·  "+modes[mode],str(R.string.how)};
        new AlertDialog.Builder(this).setTitle(R.string.settings).setItems(entries,(d,i)->{
            if(i==0) choice(R.string.language,languages,selected,n->{
                pref.edit().putString("language",LANG[n]).apply(); recreate();
            });
            else if(i==1) choice(R.string.theme,modes,mode,n->{
                pref.edit().putInt("theme",n).apply(); recreate();
            });
            else help();
        }).setNegativeButton(R.string.cancel,null).show();
    }
    private void help() {
        new AlertDialog.Builder(this).setTitle(R.string.how).setMessage(str(R.string.guide)+"\n\n"+str(R.string.estimate))
            .setPositiveButton(android.R.string.ok,null).show();
    }
    private void projectDialog(boolean edit) {
        Survey old=edit?project.current:null;
        if(edit && old.frozen) { toast(R.string.locked); return; }
        LinearLayout body=col();
        add(body,label(R.string.project_name)); gap(body,7);
        EditText name=add(body,input(edit?old.name:"",false,false)); name.setHint(str(R.string.project_name));
        gap(body,17); add(body,label(R.string.units)); gap(body,5);
        boolean[] feet={edit && old.feet};
        String[] names={str(R.string.metric),str(R.string.feet)};
        TextView select=add(body,button(feet[0]?R.string.feet:R.string.metric,R.drawable.ic_ruler,TINT,()->{}));
        select.setOnClickListener(v->choice(R.string.units,names,feet[0]?1:0,n->{ feet[0]=n==1; select.setText(names[n]); }));
        gap(body,14); add(body,hint(R.string.estimate));
        AlertDialog dialog=form(edit?R.string.details:R.string.create,body); dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(edit?R.string.save:R.string.create);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String txt=name.getText().toString().trim();
            if(!ProjectCsv.validName(txt)) { name.setError(str(R.string.invalid)); return; }
            if(edit) {
                Survey updated=old.copy(); updated.name=txt; updated.feet=feet[0];
                if(!save(updated,true)) return;
            } else create(new Survey(txt,feet[0]));
            dialog.dismiss();
        });
        if(!edit) name.requestFocus();
    }
    private void toolbar() {
        Survey s=project.current;
        LinearLayout head=add(root,row()); pad(head,Math.max(3,sidePadding()-12),5);
        add(head,icon(R.drawable.ic_back,R.string.back,this::closeProject));
        TextView title=weight(head,text(s.name,19,R.color.ink,true)); truncate(title);
        ImageView undo=add(head,icon(R.drawable.ic_undo,R.string.undo,()->history(-1)));
        ImageView redo=add(head,icon(R.drawable.ic_redo,R.string.redo,()->history(1)));
        undo.setEnabled(project.exists(-1)); redo.setEnabled(project.exists(1));
        undo.setAlpha(project.allowed(-1)?1:.38f); redo.setAlpha(project.allowed(1)?1:.38f);
        add(head,icon(R.drawable.ic_more,R.string.options,this::more));
        LinearLayout wrap=add(root,col()); pad(wrap,sidePadding(),3);
        add(wrap,tabs(R.string.measure,R.drawable.ic_ruler,R.string.results,R.drawable.ic_layers,results,i->{
            if(results==(i==1))return;
            results=i==1; model=false; camera.reset(); render(false);
        }));
    }
    private void more() {
        String[] labels={str(R.string.export_csv),str(R.string.details),str(R.string.settings),str(R.string.how),
            str(project.current.frozen?R.string.unlock_surface:R.string.lock_surface),str(R.string.delete)};
        new AlertDialog.Builder(this).setTitle(project.current.name).setItems(labels,(d,i)->{
            switch(i) {
                case 0: exportCsv(); break;
                case 1: projectDialog(true); break;
                case 2: settings(); break;
                case 3: help(); break;
                case 4: toggleLock(-1); break;
                case 5:
                    if(project.current.frozen || !project.current.locks.isEmpty()) { toast(R.string.locked); break; }
                    confirm(R.string.delete_project,()->{ store.delete(project.id); closeProject(); }); break;
            }
        }).show();
    }
    private void exportCsv() {
        Intent out=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/csv").putExtra(Intent.EXTRA_TITLE,project.current.name.replaceAll("[^\\p{L}\\p{N} _.-]","_")+".csv");
        startActivityForResult(out,EXPORT);
    }
    private void importCsv() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*"),IMPORT);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK || data==null || data.getData()==null || (request!=IMPORT && request!=EXPORT)) return;
        Uri uri=data.getData();
        if(request==EXPORT && project==null) return;
        Survey snapshot=request==EXPORT?project.current.copy():null;
        FILES.execute(()->{
            try {
                if(request==IMPORT) {
                    Survey loaded;
                    try(InputStream in=getContentResolver().openInputStream(uri)) {
                        if(in==null) throw new java.io.IOException();
                        loaded=ProjectCsv.read(new InputStreamReader(in,StandardCharsets.UTF_8.newDecoder()));
                    }
                    runOnUiThread(()->{ if(!isDestroyed() && !isFinishing()) create(loaded); });
                } else {
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                        if(out==null) throw new java.io.IOException();
                        out.write(ProjectCsv.write(snapshot).getBytes(StandardCharsets.UTF_8));
                    }
                    runOnUiThread(()->toast(R.string.saved));
                }
            } catch(java.io.IOException | RuntimeException e) {
                runOnUiThread(()->toast(request==IMPORT?R.string.bad_csv:R.string.io_error));
            }
        });
    }

    private void showMeasure() {
        Survey s=project.current;
        boolean zero=s.zero()!=null;
        if(zero && !compact()) {
            LinearLayout pinned=add(root,col()); pad(pinned,sidePadding(),6);
            add(pinned,pointRow(s.zero()));
        }
        LinearLayout body=page();
        if(zero && compact()) { add(body,pointRow(s.zero())); gap(body,8); }
        if(s.frozen) { add(body,hint(R.string.frozen)); gap(body,10); }
        FrameLayout map=mapFrame(body,zero?265:240);
        plan=new PlanView(this,u,null,camera,(hit,x,y)->{
            if(!zero) editPoint(0,null,null);
            else if(hit!=null) editPoint(hit.id,null,null);
            else editPoint(s.nextId(),x,y);
        });
        map.addView(plan,MATCH,MATCH);
        gpsText=button(R.string.gps_off,R.drawable.ic_gps,SECONDARY,gps::enable);
        gpsText.setTextSize(12); gpsText.setMinHeight(dp(38)); pad(gpsText,10,7);
        overlay(map,gpsText,Gravity.TOP|Gravity.END,9);
        fitButton(map,plan::fit);
        gap(body,10);
        if(!zero) {
            gap(body,8);
            add(body,text(str(R.string.set_zero),21,R.color.ink,true)); gap(body,8);
            add(body,hint(R.string.zero_hint)); gap(body,15);
            add(body,hint(R.string.estimate));
        } else {
            add(body,hint(R.string.map_hint)); gap(body,16);
            LinearLayout heading=add(body,row());
            weight(heading,text(str(R.string.points)+" · "+s.size(),18,R.color.ink,true));
            add(heading,text(str(R.string.height),12,R.color.muted,true)); gap(body,10);
            List<Point> pts=new java.util.ArrayList<>(s.points.values());
            java.util.Collections.reverse(pts);
            for(Point p:pts) if(p.id!=0) { add(body,pointRow(p)); gap(body,8); }
            gap(body,5); add(body,hint(R.string.estimate));
        }
        LinearLayout footer=add(root,col()); pad(footer,sidePadding(),9);
        TextView plus=add(footer,button(s.frozen?R.string.unlock_surface:zero?R.string.add:R.string.set_zero,
            s.frozen?R.drawable.ic_lock:zero?R.drawable.ic_plus:R.drawable.ic_zero,PRIMARY,()->{
                if(s.frozen) toggleLock(-1);
                else editPoint(zero?s.nextId():0,null,null);
            }));
        plus.setTextSize(16);
    }
    private LinearLayout pointRow(Point q) {
        Survey s=project.current;
        boolean zero=q.id==0, locked=s.locks.contains(q.id);
        LinearLayout item=row(); surface(item,15); item.setPadding(dp(11),dp(8),dp(2),dp(8));
        if(zero) {
            ImageView marker=badge(R.drawable.ic_zero);
            marker.setImageDrawable(graphic(R.drawable.ic_zero,0xff463612,22));
            marker.setBackground(rounded(color(R.color.yellow),11,0));
            item.addView(marker,dp(39),dp(39)); gap(item,10);
        }
        LinearLayout desc=weight(item,col());
        TextView title=add(desc,text(zero?str(R.string.zero)+" · "+u.staff(q.staff):
                "P"+q.id+"   ·   "+u.staff(q.staff),15,R.color.ink,true));
        title.setMaxLines(2); gap(desc,4);
        String meta = q.gps()?"GPS ±"+u.length(q.accuracy):str(R.string.manual);
        String offset = u.length(q.x)+" / "+u.length(q.y);
        add(desc,text(zero?str(R.string.datum)+" · "+meta:meta+(q.gps()?"":"  ·  "+offset),12,R.color.muted,false));
        if(!zero) {
            TextView value=add(item,text(u.delta(s.height(q)),15,s.height(q)>1e-8?R.color.orange:
                    s.height(q)<-1e-8?R.color.blue:R.color.accent,true));
            value.setMaxWidth(dp(113)); value.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        }
        ImageView lock=add(item,icon(locked||s.frozen?R.drawable.ic_lock:R.drawable.ic_unlock,
                locked?R.string.unlock:R.string.lock,()->toggleLock(q.id)));
        if(!locked && !s.frozen) lock.setAlpha(.56f);
        action(item,()->editPoint(q.id,null,null)); return item;
    }
    private void editPoint(int id, Double x, Double y) {
        Survey s=project.current;
        if(s.frozen || s.locks.contains(id)) { toast(R.string.locked); return; }
        if(!s.points.containsKey(id) && s.size()>=Survey.MAX_POINTS) { toast(R.string.limit); return; }
        editor=new PointEditor(this,id,x,y); editor.show();
    }
    private FrameLayout mapFrame(LinearLayout body,int height) {
        FrameLayout frame=new FrameLayout(this);
        frame.setBackground(rounded(color(R.color.map),17,0)); frame.setClipToOutline(true);
        body.addView(frame,MATCH,dp(compact()?Math.min(height,210):height)); return frame;
    }
    private void fitButton(FrameLayout map,Runnable click) {
        ImageView fit=icon(R.drawable.ic_fit,R.string.fit,click);
        fit.setBackground(rounded(color(R.color.panel),11,color(R.color.border)));
        fit.setMinimumWidth(dp(41)); fit.setMinimumHeight(dp(41)); pad(fit,9,9);
        overlay(map,fit,Gravity.END|Gravity.BOTTOM,10);
    }

    private void showResults() {
        Survey s=project.current;
        Terrain terrain=new Terrain(s);
        boolean valid=terrain.status==Terrain.Status.OK;
        if(!valid) model=false;
        LinearLayout body=page();
        LinearLayout switcher=add(body,row());
        weight(switcher,text(str(model?R.string.model:R.string.outline),18,R.color.ink,true));
        if(valid) {
            add(switcher,button(model?R.string.outline:R.string.model,
                model?R.drawable.ic_map:R.drawable.ic_cube,TINT,()->{model=!model; render(false);}));
            gap(switcher,6);
        }
        add(switcher,icon(s.frozen?R.drawable.ic_lock:R.drawable.ic_unlock,
            s.frozen?R.string.unlock_surface:R.string.lock_surface,()->toggleLock(-1)));
        gap(body,7);
        FrameLayout frame=mapFrame(body,model?284:255);
        if(model) {
            ModelView terrainView=new ModelView(this,terrain); frame.addView(terrainView,MATCH,MATCH);
            fitButton(frame,terrainView::reset);
            TextView benchmark=text(str(R.string.zero)+"  ·  "+u.staff(s.zero().staff),12,R.color.yellow,true);
            benchmark.setBackground(rounded(0xcf12332e,9,0));
            iconText(benchmark,R.drawable.ic_zero,15); pad(benchmark,9,7);
            overlay(frame,benchmark,Gravity.TOP|Gravity.START,8);
            gap(body,8);
            add(body,text(getString(R.string.rotate,u.num(terrainView.exaggeration,0)),13,R.color.muted,false));
        } else {
            plan=new PlanView(this,u,terrain,camera,(hit,x,y)->{if(hit!=null)boundary(hit.id);});
            frame.addView(plan,MATCH,MATCH); fitButton(frame,plan::fit);
            if(!s.frozen) {
                gap(body,8); LinearLayout tools=add(body,row());
                weight(tools,button(R.string.auto_outline,R.drawable.ic_outline,TINT,()->{
                    List<Integer> ids=Terrain.hull(s);
                    if(ids.size()<3) { toast(s.size()<3?R.string.need_three:R.string.degenerate); return; }
                    Survey next=s.copy(); next.boundary.clear(); next.boundary.addAll(ids); save(next,true);
                }));
                gap(tools,4);
                add(tools,button(R.string.clear,0,QUIET,()->{
                    if(s.boundary.isEmpty())return;
                    Survey next=s.copy(); next.boundary.clear(); save(next,true);
                }));
                gap(tools,3);
                add(tools,icon(R.drawable.ic_edit,R.string.outline,this::listBoundary));
            }
        }
        if(s.frozen) { gap(body,8); add(body,hint(R.string.frozen)); }
        if(!valid) {
            int msg=terrain.status==Terrain.Status.MORE?R.string.need_three:
                terrain.status==Terrain.Status.CROSSED?R.string.crossed:
                terrain.status==Terrain.Status.DUPLICATE?R.string.duplicate:R.string.degenerate;
            gap(body,13); TextView notice=add(body,text(str(msg),15,R.color.ink,true));
            notice.setBackground(rounded(color(R.color.warning),12,0)); pad(notice,13,13);
            if(s.size()<3) {
                gap(body,8); add(body,button(R.string.measure,R.drawable.ic_ruler,SECONDARY,()->{
                    results=false; render(false);
                }));
            }
        } else {
            gap(body,12);
            LinearLayout plane=add(body,row()); surface(plane,15); pad(plane,12,9);
            LinearLayout detail=weight(plane,col());
            add(detail,text(str(R.string.plane),12,R.color.muted,true));
            gap(detail,4);
            add(detail,text(planeName(s.plane)+"   ·   "+u.delta(terrain.level),16,R.color.ink,true));
            add(plane,icon(R.drawable.ic_down,R.string.plane,null)); action(plane,this::planePicker);
            gap(body,10);
            LinearLayout cards=add(body,row());
            weight(cards,volumeCard(true,terrain.cut)); gap(cards,9);
            weight(cards,volumeCard(false,terrain.fill));
            gap(body,12);
            LinearLayout line=add(body,row());
            weight(line,text(str(R.string.area)+"   "+u.area(terrain.area),14,R.color.ink,true));
            add(line,text(str(R.string.points)+"  "+terrain.samples.size()+" / "+s.size(),13,R.color.muted,true));
            if(terrain.weakGps) {
                gap(body,12); TextView warning=add(body,text(str(R.string.gps_warning),13,R.color.ink,true));
                pad(warning,12,10); warning.setBackground(rounded(color(R.color.warning),12,0));
            }
        }
        gap(body,14); add(body,hint(R.string.estimate));
        if(!model && !s.frozen) { gap(body,12); add(body,hint(R.string.connect)); }
        if(!s.boundary.isEmpty()) {
            gap(body,16); add(body,label(R.string.outline)); gap(body,6);
            StringBuilder seq=new StringBuilder();
            for(int id:s.boundary) {
                if(seq.length()>0) seq.append("  →  ");
                seq.append('P').append(id);
            }
            if(s.boundary.size()>2) seq.append("  →  P").append(s.boundary.get(0));
            add(body,text(seq.toString(),14,R.color.muted,false));
        }
        gap(body,12);
        add(body,button(R.string.export_csv,R.drawable.ic_export,SECONDARY,this::exportCsv));
    }
    private LinearLayout volumeCard(boolean cut,double value) {
        LinearLayout card=col(); surface(card,14); pad(card,12,13);
        int color=cut?R.color.orange:R.color.blue;
        TextView tag=add(card,text(str(cut?R.string.cut:R.string.fill),14,color,true));
        iconText(tag,cut?R.drawable.ic_down:R.drawable.ic_up,17); gap(card,7);
        TextView number=add(card,text(u.volume(value),20,R.color.ink,true));
        number.setAutoSizeTextTypeUniformWithConfiguration(12,21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        number.setMaxLines(1); number.setMinHeight(dp(27));
        if(u.s.feet) { gap(card,5); add(card,text(u.yards(value),13,R.color.muted,false)); }
        return card;
    }
    private void boundary(int id) {
        if(project.current.frozen) { toast(R.string.locked);return; }
        Survey s=project.current.copy();
        if(!s.boundary.remove(Integer.valueOf(id))) s.boundary.add(id);
        save(s,true);
    }
    private void listBoundary() {
        Survey s=project.current;
        if(s.size()<1) { toast(R.string.need_three); return; }
        List<Integer> ids=new java.util.ArrayList<>(s.points.keySet());
        ids.remove(Integer.valueOf(0));
        java.util.ArrayList<Integer> selected=new java.util.ArrayList<>(s.boundary);
        String[] list=new String[ids.size()]; boolean[] state=new boolean[ids.size()];
        for(int i=0;i<ids.size();i++) {
            int id=ids.get(i); Point q=s.points.get(id);
            list[i]="P"+id+"  ·  "+u.delta(s.height(q))+"   ("+u.length(q.x)+", "+u.length(q.y)+")";
            state[i]=selected.contains(id);
        }
        new AlertDialog.Builder(this).setTitle(R.string.outline).setMultiChoiceItems(list,state,(dlg,i,checked)->{
            if(checked) selected.add(ids.get(i)); else selected.remove(ids.get(i));
        }).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save,(dlg,i)->{
            Survey next=s.copy(); next.boundary.clear(); next.boundary.addAll(selected); save(next,true);
        }).show();
    }
    private String planeName(int id) {
        return id==0?str(R.string.zero):id==Survey.LOW?str(R.string.lowest):
                id==Survey.HIGH?str(R.string.highest):"P"+id;
    }
    private void planePicker() {
        Survey s=project.current;
        if(s.frozen) { toast(R.string.locked);return; }
        List<Integer> ids=new java.util.ArrayList<>(java.util.Arrays.asList(0,Survey.LOW,Survey.HIGH));
        for(int id:s.points.keySet()) if(id>0) ids.add(id);
        String[] names=new String[ids.size()];
        for(int i=0;i<names.length;i++) {
            int id=ids.get(i);
            names[i]=planeName(id)+(id>0?"  ·  "+u.delta(s.height(s.points.get(id))):"");
        }
        choice(R.string.plane,names,ids.indexOf(s.plane),i->{
            if(ids.get(i)==s.plane)return;
            Survey next=s.copy(); next.plane=ids.get(i); save(next,true);
        });
    }
}
