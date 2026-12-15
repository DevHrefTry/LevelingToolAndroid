package com.levelingtool.android;

import android.app.AlertDialog;
import android.location.Location;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.levelingtool.android.Survey.Point;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

final class PointEditor {
    private final MainActivity a;
    private final Survey s;
    private final Units u;
    private final Point old;
    private final int id;
    private final boolean zero;
    private final Double x,y;
    private Point captured;
    private boolean manual, waiting, fixedAnchor;
    private TextView fix, gpsButton, manualButton, preview;
    private LinearLayout offsets;
    private EditText east, north, reading;
    private AlertDialog dialog;
    private String initialEast, initialNorth, initialReading;

    PointEditor(MainActivity a,int id,Double x,Double y) {
        this.a=a; this.id=id; this.x=x; this.y=y;
        s=a.project.current; u=a.u; old=s.points.get(id); zero=id==0;
        if(old!=null && old.gps()) captured=old;
        fixedAnchor=zero && old!=null && old.gps() && s.points.values().stream().anyMatch(q->q.id!=0 && q.gps());
        if(old==null && x==null && (zero || s.zero().gps())) {
            Location location=a.gps.fresh();
            if(location!=null) capture(location);
        }
        manual=captured==null;
    }

    void show() {
        LinearLayout form=a.col();
        a.add(form,a.text(a.str(R.string.staff)+" ("+u.rod+")",14,R.color.ink,true)); a.gap(form,6);
        initialReading=old==null?"":u.raw(old.staff,true);
        reading=a.add(form,a.input(initialReading,true,false)); reading.setHint(u.rod);
        a.gap(form,8);
        preview=a.add(form,a.text("",14,R.color.accent,true));
        reading.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence t,int start,int before,int count) { preview(); }
            @Override public void afterTextChanged(Editable e) {}
        });
        preview();
        a.gap(form,15);
        a.add(form,a.label(R.string.position)); a.gap(form,6);
        fix=a.add(form,a.text("",13,R.color.muted,false)); fix.setLineSpacing(a.dp(2),1);
        LinearLayout actions=a.add(form,a.row()); a.pad(actions,0,8);
        gpsButton=a.weight(actions,a.button(R.string.gps_fix,R.drawable.ic_gps,Ui.TINT,this::getGps));
        a.gap(actions,5);
        manualButton=a.weight(actions,a.button(R.string.manual,R.drawable.ic_ruler,Ui.QUIET,()->{
            waiting=false; manual=true; update();
        }));
        if(fixedAnchor) actions.setVisibility(View.GONE);
        offsets=a.add(form,a.col());
        LinearLayout pair=a.add(offsets,a.row());
        initialEast=x!=null?u.raw(x,false):old!=null?u.raw(old.x,false):"";
        initialNorth=y!=null?u.raw(y,false):old!=null?u.raw(old.y,false):"";
        east=field(a.weight(pair,a.col()),R.string.east,initialEast); a.gap(pair,9);
        north=field(a.weight(pair,a.col()),R.string.north,initialNorth);
        a.gap(offsets,6); a.add(offsets,a.hint(R.string.offset_hint));
        if(zero) {
            a.gap(form,6); a.add(form,a.hint(old!=null?R.string.zero_edit:R.string.zero_hint));
        }
        if(!zero && old!=null) {
            a.gap(form,7);
            a.add(form,a.button(R.string.delete,R.drawable.ic_trash,Ui.NEGATIVE,()->a.confirm(R.string.delete_point,()->{
                Survey next=s.copy(); next.remove(id);
                if(a.save(next,false)) dialog.dismiss();
            })));
        }
        dialog=a.form(zero?R.string.set_zero:old!=null?R.string.edit:R.string.add,form);
        if(!zero) dialog.setTitle(a.str(old!=null?R.string.edit:R.string.add)+" · P"+id);
        dialog.setOnDismissListener(d->a.editorClosed(this)); dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->submit());
        update(); reading.requestFocus();
    }
    private EditText field(LinearLayout parent,int label,String value) {
        a.add(parent,a.text(a.str(label)+" ("+u.distance+")",13,R.color.ink,true));
        a.gap(parent,5); return a.add(parent,a.input(value,true,true));
    }
    private double staffMetres() {
        double value=Units.parse(reading.getText());
        if (!Double.isFinite(value)) return Double.NaN;
        return s.feet?java.math.BigDecimal.valueOf(value).multiply(java.math.BigDecimal.valueOf(Survey.FOOT)).doubleValue():value/100.0;
    }
    private void preview() {
        if(zero) { preview.setText(a.getString(R.string.pair,a.str(R.string.zero),u.delta(0))); return; }
        double staff=staffMetres();
        preview.setText(a.getString(R.string.pair,a.str(R.string.height),
                Double.isFinite(staff)?u.delta(s.zero().staff-staff):"—"));
    }
    private void capture(Location location) {
        captured=Point.fromGps(id,s.zero(),location.getLatitude(),location.getLongitude(),
                location.getAccuracy(),location.getTime(),0);
        waiting=false; manual=false;
    }
    private void getGps() {
        if(!zero && !s.zero().gps()) { a.toast(R.string.gps_first); return; }
        Location location=a.gps.fresh();
        if(location!=null) capture(location);
        else { waiting=true; manual=false; a.gps.enable(); }
        update();
    }
    void update() {
        if(fix==null) return;
        Location live=a.gps.fresh();
        if(waiting && live!=null) capture(live);
        boolean useFix=!manual && captured!=null && !waiting;
        if(useFix) {
            String timestamp=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.MEDIUM,a.locale()).format(new Date(captured.time));
            fix.setText(a.getString(R.string.gps_readout,u.length(captured.accuracy),timestamp,
                    String.format(Locale.ROOT,"%.7f, %.7f",captured.lat,captured.lon),
                    a.str(R.string.east),u.length(captured.x),a.str(R.string.north),u.length(captured.y)));
        } else if(waiting) fix.setText(a.gps.caption(u));
        else if(!zero && !s.zero().gps()) fix.setText(a.str(R.string.gps_first));
        else fix.setText(a.getString(R.string.pair,a.str(R.string.manual),a.gps.caption(u)));
        gpsButton.setText(useFix?R.string.gps_new:R.string.gps_fix);
        gpsButton.setEnabled(zero || s.zero().gps());
        gpsButton.setAlpha(gpsButton.isEnabled()?1f:.45f);
        manualButton.setAlpha(manual?.6f:1f);
        offsets.setVisibility(!zero && manual?View.VISIBLE:View.GONE);
    }
    private void submit() {
        double staff=staffMetres();
        if(old!=null && reading.getText().toString().equals(initialReading)) staff=old.staff;
        if(!Double.isFinite(staff) || staff<0 || staff>1000) { reading.setError(a.str(R.string.invalid)); return; }
        if(waiting || (!manual && captured==null)) { a.toast(R.string.gps_missing); return; }
        Point point;
        if(manual) {
            double e=zero?0:Units.parse(east.getText())*s.horizontalUnit();
            double n=zero?0:Units.parse(north.getText())*s.horizontalUnit();
            if(!Double.isFinite(e) || Math.abs(e)>10000) { east.setError(a.str(R.string.invalid)); return; }
            if(!Double.isFinite(n) || Math.abs(n)>10000) { north.setError(a.str(R.string.invalid)); return; }
            if(old!=null && !old.gps() && initialEast.equals(east.getText().toString()) &&
                    initialNorth.equals(north.getText().toString())) point=old.reading(staff);
            else point=Point.manual(id,e,n,staff);
        } else point=captured.reading(staff);
        if(!ProjectCsv.validPoint(point)) { a.toast(R.string.invalid); return; }
        if(old!=null && old.same(point)) { dialog.dismiss();return; }
        Survey next=s.copy(); next.points.put(id,point);
        if(a.save(next,false)) dialog.dismiss();
    }
}
