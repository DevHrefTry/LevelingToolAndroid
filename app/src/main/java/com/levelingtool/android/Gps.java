package com.levelingtool.android;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

/** Foreground GPS only. Never substitutes altitude or a stale last-known position. */
final class Gps implements LocationListener {
    private final MainActivity a;
    private final LocationManager manager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean running;
    private Location last;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (running) { a.updateGps(); handler.postDelayed(this, 2000); }
        }
    };
    Gps(MainActivity context) { a=context; manager=(LocationManager)a.getSystemService(Context.LOCATION_SERVICE); }
    boolean permitted() { return a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED; }
    boolean enabled() {
        try { return manager!=null && manager.isProviderEnabled(LocationManager.GPS_PROVIDER); }
        catch (RuntimeException e) { return false; }
    }
    void enable() {
        if (!permitted()) {
            if (a.getPreferences(Context.MODE_PRIVATE).getBoolean("asked",false)
                    && !a.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                Intent settings=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:"+a.getPackageName()));
                open(settings);
            } else {
                a.getPreferences(Context.MODE_PRIVATE).edit().putBoolean("asked",true).apply();
                a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 99);
            }
        } else if(!enabled()) {
            Intent settings=new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
            open(settings);
        } else { start(); a.updateGps(); }
    }
    private void open(Intent intent) {
        try { a.startActivity(intent); }
        catch(android.content.ActivityNotFoundException | SecurityException e) { a.toast(R.string.gps_missing); }
    }
    void start() {
        if (running || !permitted() || !enabled()) return;
        try {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0,this,Looper.getMainLooper());
            running=true;
            handler.post(tick);
        } catch (IllegalArgumentException | SecurityException ignored) { running=false; }
    }
    void stop() {
        handler.removeCallbacks(tick);
        if (running) {
            try { manager.removeUpdates(this); } catch (SecurityException ignored) { }
        }
        running=false; last=null;
    }
    Location fresh() {
        if (last == null || !running || !last.hasAccuracy() || !permitted() || !enabled()) return null;
        long age=SystemClock.elapsedRealtimeNanos()-last.getElapsedRealtimeNanos();
        return age>=0 && age<=15000000000L ? new Location(last) : null;
    }
    String caption(Units units) {
        Location loc=fresh();
        if(loc==null) return a.str(permitted() && enabled()?R.string.gps_wait:R.string.gps_off);
        return "GPS ±"+units.length(loc.getAccuracy());
    }
    @Override public void onLocationChanged(Location location) { last=location; a.updateGps(); }
    @Override public void onProviderDisabled(String provider) { last=null; a.updateGps(); }
    @Override public void onProviderEnabled(String provider) { a.updateGps(); }
    @Override public void onStatusChanged(String provider,int status,Bundle extras) { }
}
