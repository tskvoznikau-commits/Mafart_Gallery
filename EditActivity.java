package com.mafart.gallery;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.OutputStream;

public class EditActivity extends Activity {
    class DV extends View {
        Bitmap bm, undo; Canvas c; Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Matrix m = new Matrix(), inv = new Matrix();
        String sticker; int color = Color.RED; float lx, ly;
        DV(Bitmap b) { super(EditActivity.this); bm = b; c = new Canvas(bm); }
        void fit() {
            float s = Math.min((float) getWidth() / bm.getWidth(), (float) getHeight() / bm.getHeight());
            m.reset(); m.postScale(s, s);
            m.postTranslate((getWidth() - bm.getWidth() * s) / 2, (getHeight() - bm.getHeight() * s) / 2);
            m.invert(inv);
        }
        @Override protected void onDraw(Canvas cv) { fit(); cv.drawBitmap(bm, m, null); }
        void saveUndo() { undo = bm.copy(Bitmap.Config.ARGB_8888, false); }
        void back() { if (undo != null) { c.drawBitmap(undo, 0, 0, null); invalidate(); } }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float[] pt = {e.getX(), e.getY()}; inv.mapPoints(pt);
            int a = e.getAction();
            if (a == MotionEvent.ACTION_DOWN) {
                saveUndo(); lx = pt[0]; ly = pt[1];
                if (sticker != null) {
                    Paint t = new Paint(Paint.ANTI_ALIAS_FLAG); t.setTextSize(bm.getWidth() / 6f); t.setTextAlign(Paint.Align.CENTER);
                    c.drawText(sticker, pt[0], pt[1] + t.getTextSize() / 3, t);
                }
            } else if (a == MotionEvent.ACTION_MOVE && sticker == null) {
                p.setColor(color); p.setStrokeWidth(bm.getWidth() / 100f); p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(lx, ly, pt[0], pt[1], p); lx = pt[0]; ly = pt[1];
            }
            invalidate(); return true;
        }
    }

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        Bitmap b;
        try {
            b = android.graphics.ImageDecoder.decodeBitmap(
                android.graphics.ImageDecoder.createSource(getContentResolver(), Uri.parse(getIntent().getStringExtra("uri"))),
                (d, i, src) -> { d.setMutableRequired(true);
                    int mx = Math.max(i.getSize().getWidth(), i.getSize().getHeight());
                    if (mx > 2048) d.setTargetSampleSize(mx / 2048 + 1); });
        } catch (Exception e) { finish(); return; }
        DV dv = new DV(b);
        LinearLayout r = new LinearLayout(this); r.setOrientation(1);
        r.addView(dv, new LinearLayout.LayoutParams(-1, 0, 1));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        LinearLayout bar = new LinearLayout(this); hs.addView(bar); r.addView(hs);
        int[] cols = {Color.RED, Color.BLUE, Color.GREEN, Color.YELLOW, Color.WHITE, Color.BLACK};
        bar.addView(btn("✏️", x -> dv.sticker = null));
        bar.addView(btn("🎨", x -> { dv.sticker = null; for (int i = 0; i < cols.length; i++) if (cols[i] == dv.color) { dv.color = cols[(i + 1) % cols.length]; break; } }));
        bar.addView(btn("↩", x -> dv.back()));
        for (String st : new String[]{"😎", "❤️", "⭐", "🔥", "🌈", "🐱", "👑", "🎉", "🦄", "💎"}) bar.addView(btn(st, x -> dv.sticker = st));
        bar.addView(btn("💾 Сохранить", x -> save(dv.bm)));
        setContentView(r);
    }
    Button btn(String t, View.OnClickListener l) {
        Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setOnClickListener(l); return b;
    }
    void save(Bitmap b) {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, "Mafart_" + System.currentTimeMillis() + ".jpg");
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MafartGallery");
            Uri o = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            try (OutputStream os = getContentResolver().openOutputStream(o)) { b.compress(Bitmap.CompressFormat.JPEG, 95, os); }
            Toast.makeText(this, "Сохранено как новое фото", Toast.LENGTH_SHORT).show(); finish();
        } catch (Exception e) { Toast.makeText(this, "Ошибка сохранения", Toast.LENGTH_SHORT).show(); }
    }
}
