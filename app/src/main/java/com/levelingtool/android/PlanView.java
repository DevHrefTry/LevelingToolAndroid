package com.levelingtool.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import com.levelingtool.android.Survey.Point;
import java.util.ArrayList;
import java.util.List;

// This view always requires a survey and a selection callback, and is never inflated.
@android.annotation.SuppressLint("ViewConstructor")
final class PlanView extends View {
    interface Tap { void select(Point hit, double east, double north); }
    static final class Camera {
        float zoom = 1, dx, dy;
        void reset() { zoom = 1; dx = dy = 0; }
    }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float d;
    private final Units u;
    private final Survey s;
    private final Terrain mesh;
    private final Camera camera;
    private final GestureDetector gestures;
    private final ScaleGestureDetector scale;
    private final Tap onHit;
    private final List<RectF> labels = new ArrayList<>();
    private final List<RectF> markerRects = new ArrayList<>();
    private final RectF candidate = new RectF();
    private final RectF northBox = new RectF(), fitBox = new RectF(), barBox = new RectF(), fixBox = new RectF();
    private final List<RectF> captionRects = new ArrayList<>();
    private int usedRects;
    private Point live;
    private double midX, midY, factor;
    private float cx, cy;
    private boolean pinched;

    PlanView(Context context, Units units, Terrain mesh, Camera camera, Tap tap) {
        super(context);
        d = getResources().getDisplayMetrics().density;
        u = units; s = u.s; this.mesh = mesh; this.camera = camera; onHit = tap;
        for(int i=0;i<s.points.size();i++) {
            markerRects.add(new RectF());
            captionRects.add(new RectF());
        }
        setBackgroundColor(color(R.color.map));
        setContentDescription(context.getString(R.string.map));
        setClickable(true);
        gestures = new GestureDetector(context,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (!pinched) { camera.dx -= dx; camera.dy -= dy; invalidate(); }
                return true;
            }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                if (pinched || factor == 0) return true;
                Point best = null;
                double min = 22*d;
                for (Point q : s.points.values()) {
                    if (mesh != null && q.id == 0) continue;
                    double dist = Math.hypot(x(q.x)-e.getX(), y(q.y)-e.getY());
                    if (dist <= min) { min = dist; best = q; }
                }
                if (mesh != null && best == null) return true;
                performClick();
                onHit.select(best, (e.getX() - cx) / factor + midX, (cy - e.getY()) / factor + midY);
                return true;
            }
        });
        scale = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector g) {
                float last = camera.zoom;
                camera.zoom = Math.max(.05f, Math.min(256, last*g.getScaleFactor()));
                float k = camera.zoom / last;
                camera.dx = camera.dx*k + (g.getFocusX()-getWidth()*.5f)*(1-k);
                camera.dy = camera.dy*k + (g.getFocusY()-getHeight()*.5f)*(1-k);
                invalidate(); return true;
            }
        });
    }
    private int color(int id) { return getContext().getColor(id); }
    // The gesture detector calls performClick exclusively for single taps.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) pinched = false;
        if (e.getPointerCount() > 1) pinched = true;
        getParent().requestDisallowInterceptTouchEvent(e.getActionMasked() != MotionEvent.ACTION_UP
            && e.getActionMasked() != MotionEvent.ACTION_CANCEL);
        scale.onTouchEvent(e); gestures.onTouchEvent(e);
        return true;
    }
    @Override public boolean performClick() { super.performClick(); return true; }
    void fit() { camera.reset(); invalidate(); }
    void live(Point point) { live = point; invalidate(); }
    private float x(double east) { return cx + (float)((east - midX)*factor); }
    private float y(double north) { return cy - (float)((north - midY)*factor); }
    private void brush(int color, float stroke) {
        p.setColor(color); p.setStyle(stroke == 0 ? Paint.Style.FILL : Paint.Style.STROKE);
        p.setStrokeWidth(stroke*d); p.setStrokeJoin(Paint.Join.ROUND);
    }
    private void label(Canvas c, String text, float x, float y, int color, float size) {
        brush(color,0); p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(size*d); c.drawText(text,x,y,p);
    }

    @Override protected void onDraw(Canvas c) {
        double left = 0, right = 0, bottom = 0, top = 0;
        for (Point q : s.points.values()) {
            left = Math.min(q.x, left); right = Math.max(q.x, right);
            bottom = Math.min(q.y, bottom); top = Math.max(q.y, top);
        }
        midX = (right + left)/2; midY = (top + bottom)/2;
        double min = s.size() == 0 ? 14 : 1;
        factor = Math.min(Math.max(60*d,getWidth()-110*d)/Math.max(min,right-left),
                Math.max(50*d,getHeight()-127*d)/Math.max(min,top-bottom))*camera.zoom;
        cx = getWidth()*.5f + camera.dx; cy = getHeight()*.5f + camera.dy;
        grid(c);
        if (mesh != null) {
            if (mesh.status == Terrain.Status.OK) {
                for (Terrain.Patch patch : mesh.patches) {
                    path.reset();
                    for (Terrain.Vertex v : patch.polygon) {
                        if (v == patch.polygon.get(0)) path.moveTo(x(v.x),y(v.y)); else path.lineTo(x(v.x),y(v.y));
                    }
                    path.close();
                    brush(patch.sign > 0 ? 0x60ed9154 : patch.sign < 0 ? 0x544e9ee9 : 0x4043ae91,0);
                    c.drawPath(path,p);
                }
                brush(color(R.color.accent),1); p.setAlpha(100);
                for (Terrain.Face t : mesh.faces) {
                    path.reset(); path.moveTo(x(t.a.x),y(t.a.y)); path.lineTo(x(t.b.x),y(t.b.y));
                    path.lineTo(x(t.c.x),y(t.c.y)); path.close(); c.drawPath(path,p);
                }
            }
            path.reset();
            for (int i=0;i<s.boundary.size();i++) {
                Point q = s.points.get(s.boundary.get(i));
                if (i==0) path.moveTo(x(q.x),y(q.y)); else path.lineTo(x(q.x),y(q.y));
            }
            if (s.boundary.size()>2) path.close();
            brush(color(mesh.status == Terrain.Status.OK || mesh.status == Terrain.Status.MORE ?
                    R.color.accent : R.color.orange),2.6f); c.drawPath(path,p);
        }
        if (live != null) {
            brush(0x302a84e5,0);
            c.drawCircle(x(live.x),y(live.y),(float)Math.min(3*getWidth(),live.accuracy*factor),p);
            brush(0xff267be0,0); c.drawCircle(x(live.x),y(live.y),5*d,p);
            brush(0xffffffff,1.7f); c.drawCircle(x(live.x),y(live.y),5*d,p);
        }
        labels.clear();
        // Keep every point and the floating map controls clear of annotation text.
        northBox.set(0,0,39*d,50*d);
        fitBox.set(getWidth()-57*d,getHeight()-57*d,getWidth(),getHeight());
        barBox.set(0,getHeight()-38*d,88*d,getHeight());
        fixBox.set(getWidth()-135*d,0,getWidth(),49*d);
        labels.add(northBox); labels.add(fitBox); labels.add(barBox);
        if(mesh==null) labels.add(fixBox);
        int index=0; usedRects=0;
        for (Point q : s.points.values()) {
            float px=x(q.x), py=y(q.y);
            RectF marker = markerRects.get(index++);
            marker.set(px-10*d,py-10*d,px+10*d,py+10*d);
            labels.add(marker);
        }
        for (Point q : s.points.values()) if (q.id != 0) marker(c,q);
        if (s.zero() != null) marker(c,s.zero());
    }

    private void grid(Canvas c) {
        int w = getWidth(), h = getHeight();
        double wish = 45*d / factor / s.horizontalUnit();
        double unit = Math.pow(10, Math.floor(Math.log10(wish)));
        double nice = wish/unit < 1.5 ? 1 : wish/unit < 3.5 ? 2 : wish/unit < 7 ? 5 : 10;
        double meters = nice * unit * s.horizontalUnit();
        float step = (float)(meters * factor);
        float ax = x(0), ay = y(0);
        brush(color(R.color.grid),.8f);
        for (float a = ax % step; a < w; a += step) c.drawLine(a,0,a,h,p);
        for (float a = ay % step; a < h; a += step) c.drawLine(0,a,w,a,p);
        brush(color(R.color.accent),1); p.setAlpha(100);
        c.drawLine(ax,0,ax,h,p); c.drawLine(0,ay,w,ay,p);
        int ink = color(R.color.ink);
        label(c,"N",23*d,22*d,ink,11);
        path.reset(); path.moveTo(23*d,26*d); path.lineTo(29*d,43*d); path.lineTo(23*d,39*d);
        path.lineTo(17*d,43*d); path.close(); c.drawPath(path,p);
        float l=17*d, b=h-14*d;
        brush(ink,1.5f); c.drawLine(l,b,l+step,b,p);
        c.drawLine(l,b-4*d,l,b,p); c.drawLine(l+step,b-4*d,l+step,b,p);
        label(c,u.num(nice*unit,5)+" "+u.distance,l+Math.max(19*d,step/2),b-7*d,ink,11);
    }
    private void marker(Canvas c, Point q) {
        float a = x(q.x), b = y(q.y);
        if (a < -30*d || b < -30*d || a > getWidth()+30*d || b > getHeight()+30*d) return;
        boolean zero = q.id == 0, selected = mesh != null && s.boundary.contains(q.id);
        int tone = color(zero ? R.color.yellow : selected ? R.color.accent :
            mesh != null ? R.color.panel : s.height(q)<-1e-8 ? R.color.blue : s.height(q)>1e-8 ? R.color.orange : R.color.accent);
        float r = d*(zero ? 9 : selected ? 8 : 6);
        if (zero) {
            path.reset(); path.moveTo(a,b-r); path.lineTo(a+r,b); path.lineTo(a,b+r); path.lineTo(a-r,b); path.close();
            brush(tone,0); c.drawPath(path,p); brush(0xff342806,1.6f); c.drawPath(path,p);
            brush(0xff342806,0); c.drawCircle(a,b,2*d,p);
        } else {
            brush(tone,0); c.drawCircle(a,b,r,p);
            brush(mesh != null && !selected ? color(R.color.accent) : color(R.color.panel),2f);
            c.drawCircle(a,b,r,p);
        }
        String text = zero ? "0 · "+getContext().getString(R.string.zero) : "P"+q.id;
        p.setTextSize(11*d); p.setTypeface(Typeface.DEFAULT_BOLD);
        float half = p.measureText(text)/2 + 5*d;
        for (int step = 0; step < 4; step++) {
            int k = zero ? (step + 1) % 4 : step;
            float lx = a + (k==2 ? half+11*d : k==3 ? -half-11*d : 0);
            float ly = b + (k==0 ? -21*d : k==1 ? 21*d : 0);
            RectF box = candidate;
            box.set(lx-half,ly-9*d,lx+half,ly+9*d);
            boolean valid = box.left>0 && box.right<getWidth() && box.top>0 && box.bottom<getHeight();
            for (RectF used : labels) if (RectF.intersects(used, box)) { valid = false; break; }
            if (!valid && (!zero || step<3)) continue;
            RectF saved = captionRects.get(usedRects++);
            saved.set(box);
            labels.add(saved);
            brush(zero ? 0xffffcc54 : color(R.color.panel),0);
            c.drawRoundRect(box,5*d,5*d,p);
            label(c,text,lx,ly+4*d,zero ? 0xff342806 : color(R.color.ink),11);
            break;
        }
    }
}
