package com.levelingtool.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** Scalable illustration drawn behind the project action. */
final class SurveyBanner extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private LinearGradient sky, fade;
    SurveyBanner(Context context) { super(context); }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        sky=new LinearGradient(0,0,w,0,0xff0c4239,0xff217363,Shader.TileMode.CLAMP);
        fade=new LinearGradient(0,0,w*.64f,0,new int[]{0xff0c4239,0xe90c4239,0x000c4239},
                new float[]{0,.53f,1},Shader.TileMode.CLAMP);
    }
    @Override protected void onMeasure(int width, int height) {
        setMeasuredDimension(MeasureSpec.getSize(width),
            resolveSize(Math.round(195*getResources().getDisplayMetrics().density),height));
    }
    private void shape(Canvas c, int color, float... xy) {
        p.setColor(color); p.setStyle(Paint.Style.FILL);
        path.reset(); path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i+1]);
        path.close(); c.drawPath(path,p);
    }
    private void box(Canvas c, int color, float x, float y, float w, float h, float radius) {
        p.setColor(color); p.setStyle(Paint.Style.FILL);
        c.drawRoundRect(x, y, x + w, y + h, radius, radius, p);
    }
    private void line(Canvas c, int color, float w, float x, float y, float x2, float y2) {
        p.setColor(color); p.setStrokeWidth(w); c.drawLine(x,y,x2,y2,p);
    }
    private void tree(Canvas c, float x, float y, float h, int color) {
        shape(c,color, x,y-h, x-h*.18f,y-h*.46f, x-h*.09f,y-h*.5f, x-h*.26f,y,
                x+h*.26f,y, x+h*.09f,y-h*.5f, x+h*.18f,y-h*.46f);
    }
    @Override protected void onDraw(Canvas c) {
        int dark = 0xff0a2e2c, ink = 0xff102f32, gold = 0xffffc338;
        float scale = Math.min(getWidth()/332f, getHeight()/184f);
        c.drawColor(0xff104439);
        p.setShader(sky);
        c.drawRect(0,0,getWidth(),getHeight(),p); p.setShader(null);
        c.save(); c.translate(getWidth() - 352*scale, getHeight() - 192*scale); c.scale(scale,scale);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(.8f); p.setColor(0x3371e4b7);
        for (int i = 0; i < 38; i++) {
            path.reset();
            path.moveTo(46+i*10,-60);
            path.cubicTo(289+i*7,4,50+i*10,48,184+i*7,81);
            path.cubicTo(220+i*6,100,198+i*8,117,158+i*9,169);
            c.drawPath(path,p);
        }
        p.setStyle(Paint.Style.FILL); p.setColor(0xff99d6ac); c.drawCircle(299,57,23,p);
        shape(c,0xff60ae8b, 130,128, 206,92, 238,94, 287,53, 302,67, 335,41, 360,63,360,200,130,200);
        shape(c,0xff3d9076, 116,141, 206,82,231,96,264,83,279,90,314,66,331,84,360,71,360,200,114,200);
        shape(c,0xff246854, 100,146,189,99,220,116,261,100,296,115,360,80,360,210,100,210);
        for (int i=0;i<17;i++) tree(c, 295+i*4,121-i*1.6f,12+(i*19%14),0xff145648);
        for (int i=0;i<14;i++) tree(c, 156+i*6,130-i*.6f,15+(i*23%17),0xff185949);
        shape(c,0xff144c40,0,180,167,122,212,137,264,119,305,129,356,103,360,200,0,200);
        tree(c,329,139,47,0xff0c4038); tree(c,347,140,66,dark);
        shape(c,dark,-10,197,158,158,225,164,335,131,360,134,360,199);
        for (int i=0;i<6;i++) line(c,0x4467bea0,.8f, 170,168+i*6,360,133+i*6);
        for (int i=0;i<5;i++) line(c,0xffe6ee9a,1.3f, 191+i*8,53,196+i*8,53);
        p.setColor(gold); c.drawCircle(191,53,2.7f,p);
        // Tripod with telescoping legs, platform, focusing wheel and eyepiece.
        line(c,ink,9,260,78,264,163); line(c,0xffc7d9ca,4,260,81,264,157);
        line(c,0xffd69719,6,260,82,262,123);
        for (int sign=-1;sign<=1;sign+=2) {
            float x=262+sign*10, x1=262+sign*43;
            line(c,ink,10,x,79,x1,174);
            line(c,0xffa6c4bd,5.6f,x,81,x1,170);
            line(c,0xffffffff,1.6f,x-1,84,x1-1,168);
            line(c,0xffc7770d,9,x,84,262+sign*27,132);
            line(c,gold,5.5f,x-1,84,261+sign*27,130);
            line(c,ink,11,262+sign*25.4f,125,262+sign*28.2f,133);
        }
        box(c,ink,242,73,40,9,3); box(c,gold,244,72,36,6,1);
        box(c,ink,249,61,26,12,2); box(c,0xffe69216,247,60,30,9,2);
        box(c,ink,230,46,16,14,2); box(c,0xff163d39,226,43,9,20,2);
        box(c,0xffabc8ba,226,45,2,16,1);
        box(c,ink,252,34,21,10,3); box(c,gold,239,40,48,24,4);
        box(c,0xffffe2a1,240,41,43,3,1); box(c,0xffe79312,239,58,47,6,3);
        box(c,ink,279,39,19,26,4); box(c,0xff224843,292,40,5,24,1);
        p.setColor(0xffe69416); c.drawCircle(260,51,10,p);
        p.setColor(ink); c.drawCircle(260,51,7,p); p.setColor(0xff4a6660); c.drawCircle(260,51,4,p);
        c.restore();
        p.setShader(fade);
        c.drawRect(0,0,getWidth(),getHeight(),p); p.setShader(null);
    }
}
