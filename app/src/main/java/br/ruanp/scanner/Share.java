package br.ruanp.scanner;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class Share {

    public static Uri uri(Context c, File f) {
        return FileProvider.getUriForFile(c, c.getPackageName() + ".files", f);
    }

    public static String safe(String name) {
        String s = name.replaceAll("[^\\p{L}\\p{N} ._-]", "").trim();
        return s.isEmpty() ? "Documento" : s;
    }

    /** Copia para o cache com o nome do documento, para o arquivo chegar com nome bonito. */
    static File named(Context c, File src, String fileName) throws IOException {
        File dir = new File(c.getCacheDir(), "share");
        dir.mkdirs();
        File o = new File(dir, fileName);
        DocStore.copy(src, o);
        return o;
    }

    public static void sharePdf(Activity a, DocStore.Doc d) throws IOException {
        File f = named(a, DocStore.pdf(d.dir), safe(d.name) + ".pdf");
        Uri u = uri(a, f);
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("application/pdf");
        i.putExtra(Intent.EXTRA_STREAM, u);
        i.putExtra(Intent.EXTRA_SUBJECT, d.name);
        i.setClipData(ClipData.newRawUri(d.name, u));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.startActivity(Intent.createChooser(i, "Compartilhar PDF"));
    }

    public static void shareImages(Activity a, DocStore.Doc d) throws IOException {
        ArrayList<Uri> us = new ArrayList<>();
        ClipData clip = null;
        int n = 1;
        for (File p : d.pages) {
            File f = named(a, p, safe(d.name) + (d.pages.size() > 1 ? " - pag " + n : "") + ".jpg");
            Uri u = uri(a, f);
            us.add(u);
            if (clip == null) clip = ClipData.newRawUri(d.name, u);
            else clip.addItem(new ClipData.Item(u));
            n++;
        }
        Intent i;
        if (us.size() == 1) {
            i = new Intent(Intent.ACTION_SEND);
            i.putExtra(Intent.EXTRA_STREAM, us.get(0));
        } else {
            i = new Intent(Intent.ACTION_SEND_MULTIPLE);
            i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, us);
        }
        i.setType("image/jpeg");
        i.setClipData(clip);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.startActivity(Intent.createChooser(i, "Compartilhar imagens"));
    }

    public static void shareText(Activity a, String title, String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, title);
        i.putExtra(Intent.EXTRA_TEXT, text);
        a.startActivity(Intent.createChooser(i, "Compartilhar texto"));
    }

    public static void openWith(Activity a, File f, String mime) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri(a, f), mime);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.startActivity(Intent.createChooser(i, "Abrir com"));
    }

    /** Salva o PDF em Downloads/Scanner Pro. Retorna o caminho mostrado ao usuario. */
    public static String savePdfToDownloads(Context c, DocStore.Doc d) throws IOException {
        String name = safe(d.name) + ".pdf";
        File src = DocStore.pdf(d.dir);
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = c.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Scanner Pro");
            Uri u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new IOException("sem acesso a Downloads");
            try (OutputStream o = cr.openOutputStream(u)) {
                if (o == null) throw new IOException("sem acesso a Downloads");
                try (java.io.InputStream in = new java.io.FileInputStream(src)) {
                    DocStore.copy(in, o);
                }
            }
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Scanner Pro");
            dir.mkdirs();
            DocStore.copy(src, new File(dir, name));
        }
        return "Downloads/Scanner Pro/" + name;
    }

    /** Salva as paginas na Galeria (Pictures/Scanner Pro). */
    public static int saveImagesToGallery(Context c, DocStore.Doc d) throws IOException {
        List<File> ps = d.pages;
        int n = 1;
        for (File p : ps) {
            String name = safe(d.name) + (ps.size() > 1 ? " - pag " + n : "") + ".jpg";
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver cr = c.getContentResolver();
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Scanner Pro");
                Uri u = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (u == null) throw new IOException("sem acesso a Galeria");
                try (OutputStream o = cr.openOutputStream(u)) {
                    if (o == null) throw new IOException("sem acesso a Galeria");
                    try (java.io.InputStream in = new java.io.FileInputStream(p)) {
                        DocStore.copy(in, o);
                    }
                }
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Scanner Pro");
                dir.mkdirs();
                DocStore.copy(p, new File(dir, name));
            }
            n++;
        }
        return ps.size();
    }

}
