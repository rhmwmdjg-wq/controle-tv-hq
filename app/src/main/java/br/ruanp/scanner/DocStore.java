package br.ruanp.scanner;

import android.content.Context;

import java.io.File;
import java.io.FileFilter;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Guarda cada documento numa pasta: page_1.jpg, page_2.jpg..., documento.pdf, name.txt, text.txt */
public class DocStore {

    public static class Doc {
        public File dir;
        public String name;
        public long created;
        public List<File> pages;
        public String text;
        public long size;
    }

    public final File root;

    public DocStore(Context c) {
        root = new File(c.getFilesDir(), "docs");
        root.mkdirs();
    }

    public List<Doc> list() {
        File[] ds = root.listFiles((FileFilter) File::isDirectory);
        List<Doc> out = new ArrayList<>();
        if (ds != null) {
            for (File d : ds) {
                Doc x = load(d);
                if (!x.pages.isEmpty()) out.add(x);
            }
        }
        out.sort((a, b) -> Long.compare(b.created, a.created));
        return out;
    }

    public static Doc load(File d) {
        Doc x = new Doc();
        x.dir = d;
        String n = read(new File(d, "name.txt"));
        x.name = (n == null || n.trim().isEmpty()) ? "Documento" : n.trim();
        try {
            x.created = Long.parseLong(read(new File(d, "created.txt")).trim());
        } catch (Exception e) {
            x.created = d.lastModified();
        }
        x.pages = pages(d);
        String t = read(new File(d, "text.txt"));
        x.text = t == null ? "" : t;
        x.size = pdf(d).length();
        return x;
    }

    public static List<File> pages(File d) {
        File[] fs = d.listFiles((dir, name) -> name.matches("page_\\d+\\.jpg"));
        List<File> l = new ArrayList<>();
        if (fs != null) l.addAll(Arrays.asList(fs));
        l.sort(Comparator.comparingInt(DocStore::num));
        return l;
    }

    static int num(File f) {
        String n = f.getName();
        return Integer.parseInt(n.substring(5, n.length() - 4));
    }

    public static File pdf(File d) {
        return new File(d, "documento.pdf");
    }

    public static File textFile(File d) {
        return new File(d, "text.txt");
    }

    public File create(String name) {
        long now = System.currentTimeMillis();
        File d = new File(root, String.valueOf(now));
        d.mkdirs();
        write(new File(d, "name.txt"), name);
        write(new File(d, "created.txt"), String.valueOf(now));
        return d;
    }

    public static int nextNum(File d) {
        List<File> ps = pages(d);
        return ps.isEmpty() ? 1 : num(ps.get(ps.size() - 1)) + 1;
    }

    /** Renomeia as paginas para page_1..page_n sem buracos. */
    public static void renumber(File d) {
        List<File> ps = pages(d);
        List<File> tmp = new ArrayList<>();
        for (int i = 0; i < ps.size(); i++) {
            File t = new File(d, "tmp_" + i + ".jpg");
            ps.get(i).renameTo(t);
            tmp.add(t);
        }
        for (int i = 0; i < tmp.size(); i++) {
            tmp.get(i).renameTo(new File(d, "page_" + (i + 1) + ".jpg"));
        }
    }

    public static void swap(File a, File b) {
        File t = new File(a.getParentFile(), "swap_tmp.jpg");
        a.renameTo(t);
        b.renameTo(a);
        t.renameTo(b);
    }

    public static void deleteRec(File f) {
        File[] fs = f.listFiles();
        if (fs != null) for (File c : fs) deleteRec(c);
        f.delete();
    }

    public static String read(File f) {
        if (!f.exists()) return null;
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int off = 0;
            while (off < b.length) {
                int r = in.read(b, off, b.length - off);
                if (r < 0) break;
                off += r;
            }
            return new String(b, 0, off, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    public static void write(File f, String s) {
        try (OutputStream o = new FileOutputStream(f)) {
            o.write(s.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    public static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[64 * 1024];
        int r;
        while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
    }

    public static void copy(InputStream in, File out) throws IOException {
        try (OutputStream o = new FileOutputStream(out)) {
            copy(in, o);
        }
    }

    public static void copy(File src, File out) throws IOException {
        try (InputStream in = new FileInputStream(src)) {
            copy(in, out);
        }
    }
}
