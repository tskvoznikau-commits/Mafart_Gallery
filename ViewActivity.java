package com.mafart.gallery;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.util.HashSet;
import java.util.Set;

public class ViewActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String us = getIntent().getStringExtra("uri");
        Uri u = Uri.parse(us);
        boolean v = getIntent().getBooleanExtra("video", false);
        long id = getIntent().getLongExtra("id", 0);
        LinearLayout r = new LinearLayout(this); r.setOrientation(1); r.setBackgroundColor(0xff000000);
        View m;
        if (v) { VideoView vv = new VideoView(this); vv.setVideoURI(u); vv.setMediaController(new MediaController(this)); vv.start(); m = vv; }
        else { ImageView iv = new ImageView(this); iv.setImageURI(u); iv.setScaleType(ImageView.ScaleType.FIT_CENTER); m = iv; }
        r.addView(m, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        if (!v) bar.addView(btn("✏️ Изменить", x -> startActivity(new Intent(this, EditActivity.class).putExtra("uri", us))));
        bar.addView(btn("🗑 Удалить", x -> {
            SharedPreferences sp = getSharedPreferences("m", 0);
            Set<String> s = new HashSet<>(sp.getStringSet("trash", new HashSet<>()));
            s.add("" + id); sp.edit().putStringSet("trash", s).apply(); finish();
        }));
        r.addView(bar);
        setContentView(r);
    }
    Button btn(String t, View.OnClickListener l) {
        Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); return b;
    }
}
