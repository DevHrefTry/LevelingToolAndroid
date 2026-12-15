package com.levelingtool.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.GestureDetector;
import android.view.ScaleGestureDetector;
import android.view.View;
import com.levelingtool.android.Survey.Point;
import com.levelingtool.android.Terrain.Vertex;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Orthographic, interactive rendering of the clipped surface, target and perimeter walls. */
@android.annotation.SuppressLint("ViewConstructor")
final class ModelView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Terrain terrain;
    private final float d;
    private final List<Polygon> polygons = new ArrayList<>();
    private final List<Vertex> grid = new ArrayList<>(), flat = new ArrayList<>(), samples = new ArrayList<>();
    private final DashPathEffect dash;
    private final GestureDetector taps;
    private final ScaleGestureDetector pinch;
    private double midX, midY, span, zSpan, midZ;
    final double exaggeration;
    private double yaw = -.55, tilt = .68, zoom = 1;
    private double sin, cos, sv, cv, factor;
    private float lastX, lastY;
    private boolean scaling;
    private static final class Polygon {
        final List<Vertex> pts;
        final boolean side;
        final int sign;
        double depth;
        Polygon(List<Vertex> pts, int sign, boolean side) { this.pts = pts; this.sign = sign; this.side = side; }
    }

    ModelView(Context context, Terrain t) {
        super(context);
        terrain = t;
        d = getResources().getDisplayMetrics().density;
        dash=new DashPathEffect(new float[]{6*d,3*d},0);
        taps=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) { performClick(); return true; }
        });
        setBackgroundColor(0xff102f2c);
        setContentDescription(context.getString(R.string.model));
        double x0 = Double.POSITIVE_INFINITY, y0 = x0, x1 = -x0, y1 = -x0;
        for (Point q : t.samples) {
            x0 = Math.min(x0, q.x); y0 = Math.min(y0, q.y);
            x1 = Math.max(x1, q.x); y1 = Math.max(y1, q.y);
        }
        midX = (x0+x1)/2; midY = (y0+y1)/2;
        span = Math.max(.001, Math.hypot(x1-x0,y1-y0));
        double min = Math.min(0,t.low-t.level), max = Math.max(0,t.high-t.level);
        midZ = (min+max)/2;
        zSpan = max-min;
        exaggeration = zSpan < 1e-10 ? 1 : Math.max(1, Math.min(100, Math.rint(span*.22/zSpan)));
        double h=span/10;
        for(int i=-7;i<=7;i++) {
            grid.add(new Vertex(midX+i*h, midY-7*h, 0)); grid.add(new Vertex(midX+i*h, midY+7*h,0));
            grid.add(new Vertex(midX-7*h, midY+i*h,0)); grid.add(new Vertex(midX+7*h,midY+i*h,0));
        }
        for(Point q:t.outline) flat.add(new Vertex(q.x,q.y,0));
        for(Point q:t.samples) samples.add(t.vertex(q));
        for (Terrain.Patch patch : t.patches) polygons.add(new Polygon(patch.polygon, patch.sign, false));
        // Split each vertical wall at the target, including intermediate boundary samples.
        java.util.HashMap<Long,Point[]> edges = new java.util.HashMap<>();
        for (Terrain.Face f : t.faces) {
            Point[] tri = {f.a, f.b, f.c};
            for (int j=0;j<3;j++) {
                Point a=tri[j], b=tri[(j+1)%3];
                long key = ((long)Math.min(a.id,b.id)<<32) | Math.max(a.id,b.id);
                if (edges.remove(key)==null) edges.put(key,new Point[]{a,b});
            }
        }
        for (Point[] edge : edges.values()) {
            Vertex a = t.vertex(edge[0]), b = t.vertex(edge[1]);
            if (a.z*b.z < 0) { Vertex v = a.intersect(b); wall(a,v); wall(v,b); }
            else wall(a,b);
        }
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector g) {
                zoom = Math.max(.5,Math.min(5, zoom*g.getScaleFactor())); invalidate(); return true;
            }
        });
    }
    private void wall(Vertex a, Vertex b) {
        if (a.z == 0 && b.z == 0) return;
        polygons.add(new Polygon(Arrays.asList(a,b,new Vertex(b.x,b.y,0),new Vertex(a.x,a.y,0)),a.z+b.z>0?1:-1,true));
    }
    private double away(Vertex v) { return (v.x-midX)*sin+(v.y-midY)*cos; }
    private double z(Vertex v) { return (v.z-midZ)*exaggeration; }
    private float x(Vertex v) { return (float)(getWidth()*.5+factor*((v.x-midX)*cos-(v.y-midY)*sin)); }
    private float y(Vertex v) { return (float)(getHeight()*.5-factor*(away(v)*sv+z(v)*cv)); }

    @Override protected void onDraw(Canvas c) {
        sin=Math.sin(yaw); cos=Math.cos(yaw); sv=Math.sin(tilt); cv=Math.cos(tilt);
        factor=zoom*Math.min((getWidth()-22*d)/span,(getHeight()-38*d)/(span*sv+zSpan*exaggeration*cv));
        p.setStrokeWidth(d*.75f); p.setStyle(Paint.Style.STROKE); p.setColor(0x282ddbaa);
        for(int i=0;i<grid.size();i+=2) {
            Vertex a=grid.get(i), b=grid.get(i+1);
            c.drawLine(x(a),y(a),x(b),y(b),p);
        }
        for(Polygon poly : polygons) {
            poly.depth=0;
            for(Vertex v : poly.pts) poly.depth += away(v)*cv-z(v)*sv;
            poly.depth /= poly.pts.size();
        }
        polygons.sort(Comparator.comparingDouble(a -> -a.depth));
        for(Polygon poly : polygons) {
            path.reset(); double z=0;
            for(int i=0;i<poly.pts.size();i++) {
                Vertex v=poly.pts.get(i); z+=v.z;
                if(i==0) path.moveTo(x(v),y(v)); else path.lineTo(x(v),y(v));
            }
            path.close();
            double a = Math.abs(z)/poly.pts.size()/Math.max(.0000001,zSpan);
            int color = poly.sign>0?0xffffa258:poly.sign<0?0xff61b6fd:0xff69c8ae;
            float b = (float)((poly.side?.57:.83)+a*.17);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.rgb((int)(Color.red(color)*b),(int)(Color.green(color)*b),(int)(Color.blue(color)*b)));
            c.drawPath(path,p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d); p.setColor(0x9fffffff); c.drawPath(path,p);
        }
        // The translucent working plane is always drawn at the chosen elevation.
        path.reset();
        for(int i=0;i<terrain.outline.size();i++) {
            Vertex v=flat.get(i);
            if(i==0) path.moveTo(x(v),y(v)); else path.lineTo(x(v),y(v));
        }
        path.close(); p.setStyle(Paint.Style.FILL); p.setColor(0x224cf9c2); c.drawPath(path,p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d*1.6f); p.setColor(0xff92feda);
        p.setPathEffect(dash); c.drawPath(path,p); p.setPathEffect(null);
        p.setStyle(Paint.Style.FILL); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(11*d); p.setTypeface(Typeface.DEFAULT_BOLD);
        for(int i=0;i<samples.size();i++) {
            Point q=terrain.samples.get(i);
            Vertex v=samples.get(i);
            p.setColor(0xff12312e); c.drawCircle(x(v),y(v),4*d,p);
            p.setColor(0xffffffff); c.drawCircle(x(v),y(v),2.3f*d,p);
            if(terrain.samples.size()<=30) {
                String label="P"+q.id;
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3*d); p.setColor(0xff12312e);
                c.drawText(label,x(v),y(v)-7*d,p);
                p.setStyle(Paint.Style.FILL); p.setColor(0xffffffff); c.drawText(label,x(v),y(v)-7*d,p);
            }
        }
    }
    void reset() { yaw=-.55; tilt=.68; zoom=1; invalidate(); }
    @Override public boolean performClick() {
        super.performClick();
        return true;
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        taps.onTouchEvent(e);
        getParent().requestDisallowInterceptTouchEvent(e.getActionMasked()!=MotionEvent.ACTION_UP
            && e.getActionMasked()!=MotionEvent.ACTION_CANCEL);
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN) scaling=false;
        if(e.getPointerCount()>1) scaling=true;
        pinch.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE && !scaling) {
            yaw-=(e.getX()-lastX)*.012/d;
            tilt=Math.max(.15,Math.min(1.48,tilt+(e.getY()-lastY)*.008/d));
            invalidate();
        }
        lastX=e.getX(); lastY=e.getY(); return true;
    }
}
