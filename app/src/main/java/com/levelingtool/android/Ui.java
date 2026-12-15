package com.levelingtool.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;
import java.util.function.IntConsumer;

/** Small, resource-driven platform widgets shared by the two workspaces and dialogs. */
abstract class Ui extends Activity {
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int PRIMARY=1, SECONDARY=2, QUIET=3, GOLD=4, TINT=5, NEGATIVE=6;
    int dp(float v) { return Math.round(v*getResources().getDisplayMetrics().density); }
    int color(int id) { return getColor(id); }
    String str(int id) { return getString(id); }
    Locale locale() { return getResources().getConfiguration().getLocales().get(0); }
    void toast(int id) { Toast.makeText(this, id, Toast.LENGTH_LONG).show(); }
    void pad(View v, int x, int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    LinearLayout box(boolean horizontal) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.START);
        return l;
    }
    LinearLayout col() { return box(false); }
    LinearLayout row() { return box(true); }
    <T extends View> T add(LinearLayout parent, T v) {
        parent.addView(v, new LinearLayout.LayoutParams(
            parent.getOrientation()==LinearLayout.HORIZONTAL ? WRAP : MATCH,WRAP)); return v;
    }
    <T extends View> T weight(LinearLayout parent,T v) {
        boolean horizontal=parent.getOrientation()==LinearLayout.HORIZONTAL;
        parent.addView(v,new LinearLayout.LayoutParams(horizontal?0:MATCH,horizontal?WRAP:0,1)); return v;
    }
    void gap(LinearLayout parent,int n) {
        boolean h=parent.getOrientation()==LinearLayout.HORIZONTAL;
        parent.addView(new View(this),h?dp(n):1,h?1:dp(n));
    }
    void line(LinearLayout parent) {
        View v=new View(this); v.setBackgroundColor(color(R.color.border)); parent.addView(v,MATCH,Math.max(1,dp(.65f)));
    }
    GradientDrawable rounded(int fill,float radius,int border) {
        GradientDrawable bg = new GradientDrawable(); bg.setColor(fill); bg.setCornerRadius(dp(radius));
        if(border!=0) bg.setStroke(Math.max(1,dp(1)),border);
        return bg;
    }
    void surface(View v,int radius) {
        v.setBackground(rounded(color(R.color.panel), radius,color(R.color.border)));
    }
    void action(View v,Runnable onClick) {
        Drawable original=v.getBackground();
        if(original==null) original=rounded(Color.TRANSPARENT,12,0);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33159f7b),original,rounded(Color.WHITE,12,0)));
        v.setFocusable(true); v.setOnClickListener(ignore->onClick.run());
    }
    TextView text(CharSequence body, float sp,int colorId,boolean bold) {
        TextView t = new TextView(this);
        t.setText(body); t.setTextSize(sp); t.setTextColor(color(colorId));
        t.setIncludeFontPadding(false); t.setGravity(Gravity.CENTER_VERTICAL);
        if(bold) t.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        return t;
    }
    TextView label(int id) { return text(str(id),14,R.color.ink,true); }
    TextView hint(int id) {
        TextView t=text(str(id),13,R.color.muted,false); t.setLineSpacing(dp(2),1); return t;
    }
    void truncate(TextView t) { t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END); }
    Drawable graphic(int res,int tint,int size) {
        Drawable g=getDrawable(res).mutate(); g.setTint(tint); g.setBounds(0,0,dp(size),dp(size)); return g;
    }
    void iconText(TextView t, int res, int size) {
        t.setCompoundDrawablesRelative(graphic(res,t.getCurrentTextColor(),size),null,null,null);
        t.setCompoundDrawablePadding(dp(7));
    }
    ImageView icon(int res, int description, Runnable runnable) {
        ImageView v = new ImageView(this);
        v.setImageDrawable(graphic(res,color(R.color.ink),23)); v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        v.setMinimumHeight(dp(46)); v.setMinimumWidth(dp(46)); pad(v,11,11);
        v.setContentDescription(str(description)); v.setTooltipText(str(description));
        if(runnable!=null) action(v,runnable);
        return v;
    }
    ImageView badge(int res) {
        ImageView v=new ImageView(this);
        v.setImageDrawable(graphic(res,color(R.color.accent),22));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE); pad(v,10,10);
        v.setBackground(rounded(color(R.color.tint),12,0)); return v;
    }
    TextView button(int caption, int image, int style, Runnable click) {
        TextView t=text(str(caption),14,R.color.ink,true);
        int bg=color(R.color.panel), border=0;
        if(style==PRIMARY){ bg=color(R.color.accent); t.setTextColor(color(R.color.on_accent)); }
        if(style==GOLD){ bg=color(R.color.yellow); t.setTextColor(0xff14352d); }
        if(style==SECONDARY) border=color(R.color.border);
        if(style==QUIET){ bg=Color.TRANSPARENT; t.setTextColor(color(R.color.accent)); }
        if(style==TINT){ bg=color(R.color.tint); t.setTextColor(color(R.color.accent)); }
        if(style==NEGATIVE){ bg=Color.TRANSPARENT; t.setTextColor(color(R.color.orange)); }
        t.setBackground(rounded(bg,13,border));
        if(image!=0) iconText(t,image,19);
        if (image!=0) {
            // TextView normally pins its drawable to the far edge of a full-width button.
            // Move the icon beside the centred label, including when a translation wraps.
            t.addOnLayoutChangeListener((v,l,top,r,b,ol,ot,or,ob)->{
                Drawable icon=t.getCompoundDrawablesRelative()[0];
                if(icon==null || t.getLayout()==null)return;
                float labelWidth=0;
                for(int line=0;line<t.getLayout().getLineCount();line++)
                    labelWidth=Math.max(labelWidth,t.getLayout().getLineWidth(line));
                int inset=Math.max(0,Math.round((t.getLayout().getWidth()-labelWidth)*.5f));
                if(t.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL) inset=-inset;
                icon.setBounds(inset,0,inset+icon.getBounds().width(),icon.getBounds().height());
            });
        }
        t.setGravity(Gravity.CENTER); t.setMinHeight(dp(style==QUIET||style==TINT?42:50));
        pad(t,style==GOLD?15:10,10); action(t,click); return t;
    }
    EditText input(String value, boolean numeric, boolean signed) {
        EditText field=new EditText(this);
        field.setTextSize(17); field.setTextColor(color(R.color.ink)); field.setHintTextColor(color(R.color.muted));
        field.setBackground(rounded(color(R.color.background),11,color(R.color.border)));
        pad(field,12,12); field.setSingleLine();
        if(numeric) {
            field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                    | (signed?InputType.TYPE_NUMBER_FLAG_SIGNED:0));
            field.setKeyListener(android.text.method.DigitsKeyListener.getInstance(signed?"0123456789.,-+":"0123456789.,"));
            field.setRawInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                    | (signed?InputType.TYPE_NUMBER_FLAG_SIGNED:0));
        } else field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(numeric?18:80)});
        field.setText(value); field.setSelectAllOnFocus(true); return field;
    }
    void choice(int title,String[] names,int selected,IntConsumer select) {
        new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(names,selected,(d,i)->{
            d.dismiss(); select.accept(i);
        }).setNegativeButton(R.string.cancel,null).show();
    }
    AlertDialog form(int title, LinearLayout body) {
        ScrollView scroll=new ScrollView(this); scroll.addView(body); body.setPadding(dp(22),dp(14),dp(22),dp(2));
        return new AlertDialog.Builder(this).setTitle(title).setView(scroll).setPositiveButton(R.string.save,null)
                .setNegativeButton(R.string.cancel,null).create();
    }
    void confirm(int message,Runnable accept) {
        new AlertDialog.Builder(this).setMessage(message).setNegativeButton(R.string.cancel,null)
                .setPositiveButton(R.string.delete,(d,i)->accept.run()).show();
    }
    void overlay(FrameLayout frame, View child, int gravity, int margin) {
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(WRAP,WRAP,gravity);
        lp.setMargins(dp(margin),dp(margin),dp(margin),dp(margin));
        frame.addView(child,lp);
    }
    LinearLayout tabs(int first, int icon1, int second, int icon2, boolean right, IntConsumer changed) {
        LinearLayout r=row();
        r.setBackground(rounded(color(R.color.border),15,0)); pad(r,4,4);
        for(int i=0;i<2;i++) {
            boolean on=(i==1)==right;
            int idx=i;
            TextView t=button(i==0?first:second,i==0?icon1:icon2,on?PRIMARY:QUIET,()->changed.accept(idx));
            if(!on) {
                t.setTextColor(color(R.color.muted));
                if(icon1!=0) iconText(t,i==0?icon1:icon2,18);
            }
            t.setSelected(on); t.setMinHeight(dp(41)); weight(r,t);
        }
        return r;
    }
}
