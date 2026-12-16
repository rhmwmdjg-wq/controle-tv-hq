package br.ruanp.scanner;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Visualizar, girar, reordenar e excluir paginas. O PDF e o texto sao refeitos a cada mudanca. */
public class PagesActivity extends Activity {

    final ExecutorService work = Executors.newSingleThreadExecutor();
    final ExecutorService imgPool = Executors.newFixedThreadPool(2);
    final Handler ui = new Handler(Looper.getMainLooper());
    File dir;
    LinearLayout list;
    TextView title;

    interface Change {
        void apply() throws Exception;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dir = new File(getIntent().getStringExtra("dir"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF2B323C);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Ui.BLUE);
        bar.setPadding(dp(6), dp(10), dp(12), dp(10));
        TextView back = Ui.text(this, "←", 24, 0xFFFFFFFF, true);
        back.setPadding(dp(12), dp(2), dp(14), dp(2));
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        title = Ui.text(this, "", 17, 0xFFFFFFFF, true);
        title.setSingleLine(true);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView share = Ui.button(this, "📤 PDF", 0xFFFFFFFF, Ui.BLUE);
        share.setOnClickListener(v -> {
            try {
                Share.sharePdf(this, DocStore.load(dir));
            } catch (Exception e) {
                toast("Erro: " + e.getMessage());
            }
        });
        bar.addView(share);
        TextView txt = Ui.button(this, "🔤", 0xFFFFFFFF, Ui.BLUE);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.leftMargin = dp(8);
        txt.setOnClickListener(v -> showText());
        bar.addView(txt, tl);
        root.addView(bar);

        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(8), dp(12), dp(24));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        getWindow().setStatusBarColor(Ui.BLUE_DARK);
        load();
    }

    int dp(float v) {
        return Ui.dp(this, v);
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    void load() {
        DocStore.Doc d = DocStore.load(dir);
        title.setText(d.name);
        list.removeAllViews();
        List<File> ps = d.pages;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        for (int i = 0; i < ps.size(); i++) {
            final File f = ps.get(i);
            final int idx = i;
            final int total = ps.size();

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.round(this, 0xFF3A424E, 12));
            card.setPadding(dp(8), dp(8), dp(8), dp(8));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.topMargin = dp(10);

            TextView label = Ui.text(this, "Página " + (i + 1) + " de " + total + "   (toque para ampliar)", 12, 0xFFB8C2CF, true);
            label.setPadding(dp(4), 0, 0, dp(6));
            card.addView(label);

            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setBackgroundColor(0xFFFFFFFF);
            iv.setMinimumHeight(dp(200));
            iv.setOnClickListener(v -> Share.openWith(this, f, "image/jpeg"));
            card.addView(iv, new LinearLayout.LayoutParams(-1, -2));
            imgPool.submit(() -> {
                Bitmap bm = Img.decode(f, Math.min(screenW, 1600));
                ui.post(() -> { if (bm != null) iv.setImageBitmap(bm); });
            });

            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER);
            row.setPadding(0, dp(8), 0, 0);
            addBtn(row, "↻ Girar", () -> Img.rotate(f, 90));
            if (idx > 0) addBtn(row, "▲ Subir", () -> DocStore.swap(f, ps.get(idx - 1)));
            if (idx < total - 1) addBtn(row, "▼ Descer", () -> DocStore.swap(f, ps.get(idx + 1)));
            TextView del = Ui.button(this, "🗑 Excluir", Ui.RED, 0xFFFFFFFF);
            del.setOnClickListener(v -> {
                if (total <= 1) {
                    toast("O documento precisa ter ao menos 1 página. Para apagar tudo, use Excluir na lista.");
                    return;
                }
                new AlertDialog.Builder(this)
                        .setTitle("Excluir página " + (idx + 1) + "?")
                        .setPositiveButton("Excluir", (x, y) -> change(() -> {
                            if (!f.delete()) throw new Exception("não foi possível apagar");
                            DocStore.renumber(dir);
                        }, true))
                        .setNegativeButton("Cancelar", null)
                        .show();
            });
            row.addView(del, btnLp());
            card.addView(row);
            list.addView(card, cp);
        }
    }

    LinearLayout.LayoutParams btnLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(4), 0, dp(4), 0);
        return lp;
    }

    void addBtn(LinearLayout row, String label, Change c) {
        TextView b = Ui.button(this, label, 0xFF55606E, 0xFFFFFFFF);
        b.setTextSize(13);
        b.setOnClickListener(v -> change(c, label.contains("Girar")));
        row.addView(b, btnLp());
    }

    /** Aplica a mudanca, refaz o PDF e (se preciso) o texto, depois recarrega a tela. */
    void change(Change c, boolean redoText) {
        final ProgressDialog pd = ProgressDialog.show(this, null, "Atualizando…", true, false);
        work.submit(() -> {
            try {
                c.apply();
                Img.buildPdf(DocStore.pages(dir), DocStore.pdf(dir));
                if (redoText) DocStore.textFile(dir).delete();
                ui.post(() -> {
                    pd.dismiss();
                    load();
                });
                if (redoText) {
                    try {
                        Ocr.runAndSave(this, dir);
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable e) {
                ui.post(() -> {
                    pd.dismiss();
                    toast("Erro: " + e.getMessage());
                    load();
                });
            }
        });
    }

    void showText() {
        DocStore.Doc d = DocStore.load(dir);
        if (!d.text.trim().isEmpty()) {
            MainActivity.textDialog(this, d.name, d.text);
            return;
        }
        final ProgressDialog pd = ProgressDialog.show(this, null, "Reconhecendo texto…", true, false);
        work.submit(() -> {
            try {
                String t = Ocr.runAndSave(this, dir);
                ui.post(() -> {
                    pd.dismiss();
                    if (t.trim().isEmpty()) toast("Nenhum texto encontrado.");
                    else MainActivity.textDialog(this, d.name, t);
                });
            } catch (Throwable e) {
                ui.post(() -> {
                    pd.dismiss();
                    toast("Falha no OCR: " + e.getMessage());
                });
            }
        });
    }
}
