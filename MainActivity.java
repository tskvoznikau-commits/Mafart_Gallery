package com.mafart.gallery;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class MainActivity extends Activity {
    static final int BLUE = 0xFF1A73E8, TXT = 0xFF202124, GRAY = 0xFF5F6368;
    static class Item { long id; boolean video; Uri uri; }
    static class Card { String key, name; Item cover; int n; }
    List<Item> all = new ArrayList<>(), shown = new ArrayList<>();
    List<Card> cards = new ArrayList<>();
    Set<Long> sel = new LinkedHashSet<>();
    String mode = "all"; boolean sub = false;
    GridView grid; TextView title, back, add, empty; LinearLayout actions;
    TextView[] tabv = new TextView[3];
    SharedPreferences sp;
    ExecutorService ex = Executors.newFixedThreadPool(3);
    LruCache<Long, Bitmap> cache = new LruCache<>(300);
    BaseAdapter adapter;

    static class Sq extends ImageView {
        Sq(Context c) { super(c); setScaleType(ScaleType.CENTER_CROP); }
        @Override protected void onMeasure(int w, int h) { super.onMeasure(w, w); setMeasuredDimension(getMeasuredWidth(), getMeasuredWidth()); }
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    TextView tv(String t, int sz, int col) { TextView v = new TextView(this); v.setText(t); v.setTextSize(sz); v.setTextColor(col); return v; }
    Button btn(String t, View.OnClickListener l) {
        Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setTextColor(BLUE); b.setBackgroundColor(0xFFFFFFFF);
        b.setOnClickListener(l); b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); return b;
    }
    String[] perms() {
        return Build.VERSION.SDK_INT >= 33
            ? new String[]{Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO}
            : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
    }
    boolean hasPerm() { return checkSelfPermission(perms()[0]) == PackageManager.PERMISSION_GRANTED; }
    Set<String> set(String k) { return new HashSet<>(sp.getStringSet(k, new HashSet<>())); }
    List<String> albumNames() { List<String> n = new ArrayList<>(set("albums")); Collections.sort(n); return n; }

    @Override protected void onCreate(Bundle st) {
        super.onCreate(st);
        sp = getSharedPreferences("m", 0);
        LinearLayout root = new LinearLayout(this); root.setOrientation(1); root.setBackgroundColor(0xFFFFFFFF);
        LinearLayout head = new LinearLayout(this); head.setGravity(16); head.setPadding(dp(16), dp(36), dp(16), dp(8));
        back = tv("←", 24, TXT); back.setPadding(0, 0, dp(16), 0); back.setOnClickListener(v -> goBack());
        title = tv("", 22, TXT); title.setTypeface(null, 1);
        add = tv("＋ Добавить", 15, BLUE);
        add.setOnClickListener(v -> { sel.clear(); mode = "pick:" + mode.substring(6); refresh(); });
        head.addView(back); head.addView(title, new LinearLayout.LayoutParams(0, -2, 1)); head.addView(add);
        root.addView(head);
        FrameLayout fr = new FrameLayout(this);
        grid = new GridView(this); grid.setHorizontalSpacing(dp(2)); grid.setVerticalSpacing(dp(2));
        empty = tv("", 16, GRAY); empty.setGravity(17);
        fr.addView(grid); fr.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        root.addView(fr, new LinearLayout.LayoutParams(-1, 0, 1));
        actions = new LinearLayout(this); actions.setVisibility(8); root.addView(actions);
        LinearLayout tabs = new LinearLayout(this); tabs.setBackgroundColor(0xFFF8F9FA);
        String[] tl = {"🖼\nФото", "📁\nАльбомы", "🗑\nКорзина"}, tm = {"all", "albums", "trash"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            TextView t = tv(tl[i], 12, GRAY); t.setGravity(17); t.setPadding(0, dp(8), 0, dp(10));
            t.setOnClickListener(v -> { mode = tm[k]; sub = false; sel.clear(); refresh(); });
            tabs.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); tabv[i] = t;
        }
        root.addView(tabs);
        setContentView(root);

        adapter = new BaseAdapter() {
            public int getCount() { return mode.equals("albums") ? cards.size() : shown.size(); }
            public Object getItem(int i) { return null; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup p) {
                if (mode.equals("albums")) {
                    Card c = cards.get(i);
                    LinearLayout l = new LinearLayout(MainActivity.this); l.setOrientation(1); l.setPadding(dp(8), dp(6), dp(8), dp(10));
                    Sq iv = new Sq(MainActivity.this); iv.setBackgroundColor(0xFFE8EAED); l.addView(iv);
                    if (c.cover != null) thumb(iv, c.cover);
                    TextView n = tv(c.name, 15, TXT); n.setTypeface(null, 1); l.addView(n);
                    if (!c.key.equals("new")) l.addView(tv("" + c.n, 13, GRAY));
                    return l;
                }
                Item it = shown.get(i);
                FrameLayout f = new FrameLayout(MainActivity.this);
                Sq iv = new Sq(MainActivity.this); iv.setBackgroundColor(0xFFE8EAED); f.addView(iv);
                thumb(iv, it);
                if (it.video) { TextView pl = tv("▶", 16, 0xFFFFFFFF); pl.setPadding(0, 0, dp(6), dp(2)); f.addView(pl, new FrameLayout.LayoutParams(-2, -2, 85)); }
                if (sel.contains(it.id)) {
                    iv.setAlpha(0.6f);
                    TextView ck = tv("✓", 14, 0xFFFFFFFF); ck.setBackgroundColor(BLUE); ck.setPadding(dp(5), dp(1), dp(5), dp(1));
                    f.addView(ck, new FrameLayout.LayoutParams(-2, -2, 51));
                }
                return f;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((a, v, i, id) -> {
            if (mode.equals("albums")) {
                Card c = cards.get(i);
                if (c.key.equals("new")) newAlbum(n -> { mode = "pick:" + n; sub = true; sel.clear(); refresh(); });
                else { mode = c.key; sub = true; sel.clear(); refresh(); }
                return;
            }
            Item it = shown.get(i);
            if (!sel.isEmpty() || mode.startsWith("pick:")) { toggle(it.id); return; }
            Intent in = new Intent(this, ViewActivity.class);
            in.putExtra("uri", it.uri.toString()).putExtra("video", it.video).putExtra("id", it.id);
            startActivity(in);
        });
        grid.setOnItemLongClickListener((a, v, i, id) -> {
            if (mode.equals("albums")) {
                Card c = cards.get(i);
                if (c.key.startsWith("album:")) { String n = c.key.substring(6);
                    new AlertDialog.Builder(this).setMessage("Удалить альбом «" + n + "»? Фото останутся.")
                        .setPositiveButton("Удалить", (d, w) -> { Set<String> s = set("albums"); s.remove(n);
                            sp.edit().putStringSet("albums", s).remove("a_" + n).apply(); refresh(); })
                        .setNegativeButton("Отмена", null).show(); }
            } else toggle(shown.get(i).id);
            return true;
        });
        if (!sp.getBoolean("imp", false) || !hasPerm()) step1(); else load();
    }

    void thumb(Sq iv, Item it) {
        Bitmap b = cache.get(it.id);
        if (b != null) { iv.setImageBitmap(b); return; }
        ex.execute(() -> { try {
            Bitmap tb = getContentResolver().loadThumbnail(it.uri, new Size(256, 256), null);
            cache.put(it.id, tb); runOnUiThread(() -> iv.setImageBitmap(tb));
        } catch (Exception e) { } });
    }

    void goBack() {
        sel.clear();
        if (mode.startsWith("pick:")) mode = "album:" + mode.substring(5); else { mode = "albums"; sub = false; }
        refresh();
    }
    @Override public void onBackPressed() {
        boolean pick = mode.startsWith("pick:");
        if (!sel.isEmpty() && !pick) { sel.clear(); refresh(); }
        else if (sub || pick) goBack();
        else super.onBackPressed();
    }

    @Override protected void onResume() { super.onResume(); if (sp.getBoolean("imp", false) && hasPerm()) load(); }

    void step1() {
        new AlertDialog.Builder(this).setCancelable(false).setTitle("Разрешение 1 из 2")
            .setMessage("Разрешить Mafart Gallery доступ к фото и видео на устройстве?")
            .setPositiveButton("Разрешить", (d, w) -> requestPermissions(perms(), 1))
            .setNegativeButton("Нет", (d, w) -> finish()).show();
    }
    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (hasPerm()) new AlertDialog.Builder(this).setCancelable(false).setTitle("Разрешение 2 из 2")
            .setMessage("Перенести все фото и видео из другой галереи в Mafart Gallery?")
            .setPositiveButton("Перенести", (d, w) -> { sp.edit().putBoolean("imp", true).apply(); load(); })
            .setNegativeButton("Нет", (d, w) -> finish()).show();
        else step1();
    }

    void load() {
        ex.execute(() -> {
            List<Item> l = new ArrayList<>();
            try (Cursor c = getContentResolver().query(MediaStore.Files.getContentUri("external"),
                    new String[]{"_id", "media_type"}, "media_type IN (1,3)", null, "date_added DESC")) {
                while (c != null && c.moveToNext()) {
                    Item it = new Item(); it.id = c.getLong(0); it.video = c.getInt(1) == 3;
                    it.uri = ContentUris.withAppendedId(it.video
                        ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it.id);
                    l.add(it);
                }
            } catch (Exception e) { }
            runOnUiThread(() -> { all = l; refresh(); });
        });
    }

    Card card(String k, String n, List<Item> l) {
        Card c = new Card(); c.key = k; c.name = n; c.n = l.size(); c.cover = l.isEmpty() ? null : l.get(0); return c;
    }

    void refresh() {
        Set<String> tr = set("trash");
        List<Item> vis = new ArrayList<>();
        for (Item it : all) if (!tr.contains("" + it.id)) vis.add(it);
        shown.clear(); cards.clear();
        boolean albums = mode.equals("albums"), pick = mode.startsWith("pick:");
        String an = mode.startsWith("album:") ? mode.substring(6) : pick ? mode.substring(5) : null;
        Set<String> al = an != null ? set("a_" + an) : null;
        if (albums) {
            List<Item> ph = new ArrayList<>(), vd = new ArrayList<>();
            for (Item it : vis) (it.video ? vd : ph).add(it);
            cards.add(card("all", "Все фото и видео", vis));
            cards.add(card("photo", "Фото", ph));
            cards.add(card("video", "Видео", vd));
            for (String n : albumNames()) {
                Set<String> s = set("a_" + n); List<Item> l = new ArrayList<>();
                for (Item it : vis) if (s.contains("" + it.id)) l.add(it);
                cards.add(card("album:" + n, n, l));
            }
            cards.add(card("new", "＋ Новый альбом", new ArrayList<>()));
        } else for (Item it : all) {
            boolean t = tr.contains("" + it.id), ok;
            if (mode.equals("trash")) ok = t;
            else if (t) ok = false;
            else if (mode.equals("photo")) ok = !it.video;
            else if (mode.equals("video")) ok = it.video;
            else if (mode.startsWith("album:")) ok = al.contains("" + it.id);
            else if (pick) ok = !al.contains("" + it.id);
            else ok = true;
            if (ok) shown.add(it);
        }
        grid.setNumColumns(albums ? 2 : 3);
        String tt = mode.equals("all") ? (sub ? "Все фото и видео" : "Mafart Gallery") : albums ? "Альбомы"
            : mode.equals("trash") ? "Корзина" : mode.equals("photo") ? "Фото" : mode.equals("video") ? "Видео"
            : pick ? "Выберите фото" : an;
        title.setText(sel.isEmpty() ? tt : "Выбрано: " + sel.size());
        back.setVisibility(sub || pick ? View.VISIBLE : View.GONE);
        add.setVisibility(mode.startsWith("album:") && sel.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(!albums && shown.isEmpty() ? (mode.startsWith("album:") ? "В альбоме пока пусто.\nНажмите «＋ Добавить»"
            : mode.equals("trash") ? "Корзина пуста" : "Ничего нет") : "");
        int act = mode.equals("trash") ? 2 : (albums || sub || an != null) ? 1 : 0;
        for (int i = 0; i < 3; i++) tabv[i].setTextColor(i == act ? BLUE : GRAY);
        actions.removeAllViews();
        if (pick) {
            if (!sel.isEmpty()) actions.addView(btn("Добавить (" + sel.size() + ")", v -> { put(an, false); mode = "album:" + an; refresh(); }));
            actions.addView(btn("Отмена", v -> goBack()));
            actions.setVisibility(View.VISIBLE);
        } else if (!sel.isEmpty()) {
            if (mode.equals("trash")) {
                actions.addView(btn("Восстановить", v -> { Set<String> s = set("trash"); for (long i : sel) s.remove("" + i);
                    sp.edit().putStringSet("trash", s).apply(); sel.clear(); refresh(); }));
                actions.addView(btn("Удалить навсегда", v -> wipe()));
            } else {
                actions.addView(btn("Копировать", v -> chooseAlbum(false)));
                actions.addView(btn("Переместить", v -> chooseAlbum(true)));
                actions.addView(btn("Удалить", v -> { Set<String> s = set("trash"); for (long i : sel) s.add("" + i);
                    sp.edit().putStringSet("trash", s).apply(); sel.clear(); refresh(); }));
            }
            actions.addView(btn("✕", v -> { sel.clear(); refresh(); }));
            actions.setVisibility(View.VISIBLE);
        } else actions.setVisibility(View.GONE);
        adapter.notifyDataSetChanged();
    }

    void toggle(long id) { if (!sel.remove(id)) sel.add(id); refresh(); }

    void wipe() {
        List<Uri> u = new ArrayList<>();
        for (Item it : all) if (sel.contains(it.id)) u.add(it.uri);
        try {
            startIntentSenderForResult(MediaStore.createDeleteRequest(getContentResolver(), u).getIntentSender(), 7, null, 0, 0, 0);
        } catch (Exception e) { Toast.makeText(this, "Не удалось удалить", Toast.LENGTH_SHORT).show(); }
    }
    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        if (rq == 7 && rs == RESULT_OK) {
            Set<String> s = set("trash"); for (long i : sel) s.remove("" + i);
            sp.edit().putStringSet("trash", s).apply(); sel.clear(); load();
        }
    }

    void newAlbum(Consumer<String> done) {
        EditText e = new EditText(this);
        new AlertDialog.Builder(this).setTitle("Новый альбом").setView(e)
            .setPositiveButton("Создать", (d, w) -> { String n = e.getText().toString().trim();
                if (!n.isEmpty()) { Set<String> s = set("albums"); s.add(n); sp.edit().putStringSet("albums", s).apply(); done.accept(n); } })
            .setNegativeButton("Отмена", null).show();
    }

    void chooseAlbum(boolean move) {
        List<String> n = albumNames(); n.add("＋ Новый альбом");
        new AlertDialog.Builder(this).setItems(n.toArray(new String[0]), (d, i) -> {
            if (i == n.size() - 1) newAlbum(x -> put(x, move)); else put(n.get(i), move);
        }).show();
    }

    void put(String name, boolean move) {
        Set<String> s = set("a_" + name);
        for (long i : sel) s.add("" + i);
        SharedPreferences.Editor e = sp.edit().putStringSet("a_" + name, s);
        if (move && mode.startsWith("album:")) { String src = mode.substring(6);
            if (!src.equals(name)) { Set<String> o = set("a_" + src); for (long i : sel) o.remove("" + i); e.putStringSet("a_" + src, o); } }
        e.apply(); sel.clear(); refresh();
        Toast.makeText(this, move ? "Перемещено" : "Добавлено", Toast.LENGTH_SHORT).show();
    }
}
