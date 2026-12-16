package br.ruanp.scanner;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions;
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning;
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult;

import java.io.File;
import java.io.InputStream;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    static final int REQ_SCAN = 10;
    static final Locale BR = new Locale("pt", "BR");

    final ExecutorService work = Executors.newSingleThreadExecutor();
    final ExecutorService thumbPool = Executors.newFixedThreadPool(2);
    final Handler ui = new Handler(Looper.getMainLooper());
    final Map<String, Bitmap> thumbs = new HashMap<>();

    DocStore store;
    List<DocStore.Doc> all = new ArrayList<>();
    List<DocStore.Doc> shown = new ArrayList<>();
    DocAdapter adapter;
    EditText search;
    TextView empty, counter;
    File appendTarget;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new DocStore(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        // Cabecalho
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackgroundColor(Ui.BLUE);
        head.setPadding(dp(20), dp(18), dp(20), dp(16));
        TextView title = Ui.text(this, "Scanner Pro", 24, 0xFFFFFFFF, true);
        head.addView(title);
        TextView sub = Ui.text(this, "Sem anúncios • Sem marca d'água • Funciona offline", 12, 0xCCFFFFFF, false);
        sub.setPadding(0, dp(2), 0, dp(12));
        head.addView(sub);

        search = new EditText(this);
        search.setHint("🔍  Buscar por nome ou texto do documento");
        search.setHintTextColor(Ui.MUTED);
        search.setTextColor(Ui.TEXT);
        search.setTextSize(14);
        search.setSingleLine(true);
        search.setBackground(Ui.round(this, 0xFFFFFFFF, 24));
        search.setPadding(dp(16), dp(10), dp(16), dp(10));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            public void afterTextChanged(Editable e) { filter(); }
        });
        head.addView(search);
        root.addView(head);

        counter = Ui.text(this, "", 12, Ui.MUTED, true);
        counter.setPadding(dp(20), dp(12), dp(20), dp(4));
        root.addView(counter);

        FrameLayout body = new FrameLayout(this);
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setClipToPadding(false);
        list.setPadding(dp(12), dp(4), dp(12), dp(110));
        adapter = new DocAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> openPages(shown.get(pos)));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            showActions(shown.get(pos));
            return true;
        });
        body.addView(list, new FrameLayout.LayoutParams(-1, -1));

        empty = Ui.text(this, "Nenhum documento ainda.\n\nToque em  📷 Digitalizar  para começar.\nAs bordas são detectadas sozinhas e você pode\ncortar, girar e aplicar filtros antes de salvar.", 15, Ui.MUTED, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(30), 0, dp(30), dp(80));
        body.addView(empty, new FrameLayout.LayoutParams(-1, -1));

        TextView scanBtn = Ui.button(this, "📷  Digitalizar", Ui.ORANGE, 0xFFFFFFFF);
        scanBtn.setTextSize(18);
        scanBtn.setPadding(dp(34), dp(16), dp(34), dp(16));
        scanBtn.setElevation(dp(8));
        scanBtn.setOnClickListener(v -> startScan(null));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(26);
        body.addView(scanBtn, lp);

        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    int dp(float v) {
        return Ui.dp(this, v);
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    void reload() {
        all = store.list();
        filter();
    }

    static String norm(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    void filter() {
        String q = norm(search.getText().toString().trim());
        shown = new ArrayList<>();
        for (DocStore.Doc d : all) {
            if (q.isEmpty() || norm(d.name).contains(q) || norm(d.text).contains(q)) shown.add(d);
        }
        adapter.notifyDataSetChanged();
        empty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        if (all.isEmpty()) counter.setText("");
        else if (q.isEmpty()) counter.setText(all.size() + (all.size() == 1 ? " DOCUMENTO" : " DOCUMENTOS"));
        else counter.setText(shown.size() + " ENCONTRADO(S) PARA \"" + search.getText().toString().trim().toUpperCase(BR) + "\"");
    }

    // ---------------- Digitalizacao ----------------

    void startScan(File appendTo) {
        appendTarget = appendTo;
        GmsDocumentScannerOptions opts = new GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(100)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                        GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build();
        GmsDocumentScanning.getClient(opts).getStartScanIntent(this)
                .addOnSuccessListener(sender -> {
                    try {
                        startIntentSenderForResult(sender, REQ_SCAN, null, 0, 0, 0);
                    } catch (IntentSender.SendIntentException e) {
                        toast("Não foi possível abrir o scanner: " + e.getMessage());
                    }
                })
                .addOnFailureListener(e -> toast("Não foi possível abrir o scanner. Verifique se o Google Play Services está atualizado.\n" + e.getMessage()));
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_SCAN) return;
        final File target = appendTarget;
        appendTarget = null;
        if (res != RESULT_OK || data == null) return;
        GmsDocumentScanningResult r = GmsDocumentScanningResult.fromActivityResultIntent(data);
        if (r == null || r.getPages() == null || r.getPages().isEmpty()) return;

        final List<Uri> uris = new ArrayList<>();
        for (GmsDocumentScanningResult.Page p : r.getPages()) uris.add(p.getImageUri());
        final Uri pdfUri = (target == null && r.getPdf() != null) ? r.getPdf().getUri() : null;

        final ProgressDialog pd = ProgressDialog.show(this, null, "Salvando documento…", true, false);
        work.submit(() -> {
            File d = null;
            try {
                d = target != null ? target : store.create(defaultName());
                int n = DocStore.nextNum(d);
                for (Uri u : uris) {
                    try (InputStream in = getContentResolver().openInputStream(u)) {
                        DocStore.copy(in, new File(d, "page_" + (n++) + ".jpg"));
                    }
                }
                boolean copied = false;
                if (pdfUri != null) {
                    try (InputStream in = getContentResolver().openInputStream(pdfUri)) {
                        DocStore.copy(in, DocStore.pdf(d));
                        copied = true;
                    } catch (Exception ignored) {
                    }
                }
                if (!copied) Img.buildPdf(DocStore.pages(d), DocStore.pdf(d));
                final File fd = d;
                ui.post(() -> {
                    pd.dismiss();
                    reload();
                    if (target == null) askRename(DocStore.load(fd), true);
                    else toast(uris.size() + " página(s) adicionada(s)");
                });
            } catch (Exception e) {
                if (target == null && d != null) DocStore.deleteRec(d);
                ui.post(() -> {
                    pd.dismiss();
                    toast("Erro ao salvar: " + e.getMessage());
                });
                return;
            }
            // OCR em segundo plano: deixa o texto pronto para a busca
            try {
                Ocr.runAndSave(this, d);
                ui.post(this::reload);
            } catch (Throwable ignored) {
            }
        });
    }

    String defaultName() {
        return "Documento " + new SimpleDateFormat("dd-MM-yyyy HH'h'mm", BR).format(new Date());
    }

    // ---------------- Acoes ----------------

    void openPages(DocStore.Doc d) {
        Intent i = new Intent(this, PagesActivity.class);
        i.putExtra("dir", d.dir.getPath());
        startActivity(i);
    }

    void showActions(DocStore.Doc d) {
        String[] items = {
                "👁  Ver e editar páginas",
                "📤  Compartilhar PDF",
                "🖼  Compartilhar como imagens",
                "🔤  Extrair texto (OCR)",
                "➕  Adicionar páginas",
                "✏️  Renomear",
                "⬇️  Salvar PDF em Downloads",
                "🗂  Salvar imagens na Galeria",
                "📂  Abrir PDF em outro app",
                "🗑  Excluir"
        };
        new AlertDialog.Builder(this)
                .setTitle(d.name)
                .setItems(items, (dlg, w) -> {
                    try {
                        switch (w) {
                            case 0: openPages(d); break;
                            case 1: Share.sharePdf(this, d); break;
                            case 2: Share.shareImages(this, d); break;
                            case 3: showText(d); break;
                            case 4: startScan(d.dir); break;
                            case 5: askRename(d, false); break;
                            case 6: toast("Salvo em " + Share.savePdfToDownloads(this, d)); break;
                            case 7: toast(Share.saveImagesToGallery(this, d) + " imagem(ns) salva(s) em Imagens/Scanner Pro"); break;
                            case 8: Share.openWith(this, DocStore.pdf(d.dir), "application/pdf"); break;
                            case 9: confirmDelete(d); break;
                        }
                    } catch (Exception e) {
                        toast("Erro: " + e.getMessage());
                    }
                })
                .show();
    }

    void askRename(DocStore.Doc d, boolean isNew) {
        EditText in = new EditText(this);
        in.setText(d.name);
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        in.selectAll();
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(in);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(isNew ? "Documento salvo! Dê um nome:" : "Renomear")
                .setView(wrap)
                .setPositiveButton("Salvar", (x, y) -> {
                    String n = in.getText().toString().trim();
                    if (!n.isEmpty()) DocStore.write(new File(d.dir, "name.txt"), n);
                    reload();
                })
                .setNegativeButton(isNew ? "Manter" : "Cancelar", null)
                .create();
        dlg.setOnShowListener(x -> {
            in.requestFocus();
            dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        });
        dlg.show();
    }

    void confirmDelete(DocStore.Doc d) {
        new AlertDialog.Builder(this)
                .setTitle("Excluir documento?")
                .setMessage("\"" + d.name + "\" e todas as suas páginas serão apagados.")
                .setPositiveButton("Excluir", (x, y) -> {
                    DocStore.deleteRec(d.dir);
                    reload();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    void showText(DocStore.Doc d) {
        if (d.text != null && !d.text.trim().isEmpty()) {
            textDialog(this, d.name, d.text);
            return;
        }
        final ProgressDialog pd = ProgressDialog.show(this, null, "Reconhecendo texto…", true, false);
        work.submit(() -> {
            try {
                String t = Ocr.runAndSave(this, d.dir);
                ui.post(() -> {
                    pd.dismiss();
                    reload();
                    if (t.trim().isEmpty()) toast("Nenhum texto encontrado nas páginas.");
                    else textDialog(this, d.name, t);
                });
            } catch (Throwable e) {
                ui.post(() -> {
                    pd.dismiss();
                    toast("Falha no OCR: " + e.getMessage());
                });
            }
        });
    }

    static void textDialog(Activity a, String name, String text) {
        EditText t = new EditText(a);
        t.setText(text);
        t.setTextSize(14);
        t.setTextIsSelectable(true);
        t.setGravity(Gravity.TOP);
        t.setBackground(null);
        int p = Ui.dp(a, 20);
        t.setPadding(p, Ui.dp(a, 8), p, p);
        ScrollView sv = new ScrollView(a);
        sv.addView(t);
        new AlertDialog.Builder(a)
                .setTitle("Texto de \"" + name + "\"")
                .setView(sv)
                .setPositiveButton("Copiar", (x, y) -> {
                    ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText(name, t.getText().toString()));
                    Toast.makeText(a, "Texto copiado", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Compartilhar", (x, y) -> Share.shareText(a, name, t.getText().toString()))
                .setNegativeButton("Fechar", null)
                .show();
    }

    // ---------------- Lista ----------------

    class Holder {
        ImageView img;
        TextView name, info, more;
    }

    class DocAdapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int i) { return shown.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int pos, View v, ViewGroup parent) {
            Holder h;
            if (v == null) {
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackground(Ui.round(MainActivity.this, 0xFFFFFFFF, 14));
                row.setElevation(dp(2));
                row.setPadding(dp(10), dp(10), dp(6), dp(10));
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                rp.setMargins(dp(4), dp(5), dp(4), dp(5));

                h = new Holder();
                h.img = new ImageView(MainActivity.this);
                h.img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                h.img.setBackground(Ui.round(MainActivity.this, 0xFFE3E8EF, 6));
                h.img.setClipToOutline(true);
                row.addView(h.img, new LinearLayout.LayoutParams(dp(58), dp(78)));

                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(dp(14), 0, dp(4), 0);
                h.name = Ui.text(MainActivity.this, "", 16, Ui.TEXT, true);
                h.name.setMaxLines(2);
                col.addView(h.name);
                h.info = Ui.text(MainActivity.this, "", 12, Ui.MUTED, false);
                h.info.setPadding(0, dp(4), 0, 0);
                col.addView(h.info);
                row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

                h.more = Ui.text(MainActivity.this, "⋮", 26, Ui.MUTED, true);
                h.more.setPadding(dp(14), dp(4), dp(14), dp(4));
                row.addView(h.more);

                LinearLayout wrap = new LinearLayout(MainActivity.this);
                wrap.addView(row, rp);
                v = wrap;
                v.setTag(h);
            } else {
                h = (Holder) v.getTag();
            }
            DocStore.Doc d = shown.get(pos);
            h.name.setText(d.name);
            String date = new SimpleDateFormat("dd/MM/yyyy HH:mm", BR).format(new Date(d.created));
            String hasText = (d.text != null && !d.text.trim().isEmpty()) ? "  •  🔤" : "";
            h.info.setText(d.pages.size() + (d.pages.size() == 1 ? " página" : " páginas") + "  •  " + size(d.size) + "\n" + date + hasText);
            h.more.setOnClickListener(x -> showActions(d));

            File first = d.pages.get(0);
            String key = first.getPath() + ":" + first.lastModified();
            h.img.setTag(key);
            Bitmap cached = thumbs.get(key);
            if (cached != null) {
                h.img.setImageBitmap(cached);
            } else {
                h.img.setImageDrawable(null);
                final ImageView iv = h.img;
                thumbPool.submit(() -> {
                    Bitmap bm = Img.decode(first, 240);
                    ui.post(() -> {
                        if (bm == null) return;
                        thumbs.put(key, bm);
                        if (key.equals(iv.getTag())) iv.setImageBitmap(bm);
                    });
                });
            }
            return v;
        }
    }

    static String size(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(BR, "%.0f KB", b / 1024.0);
        return String.format(BR, "%.1f MB", b / (1024.0 * 1024.0));
    }

}
