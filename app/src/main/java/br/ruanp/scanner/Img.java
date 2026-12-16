package br.ruanp.scanner;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;

public class Img {

    /** Decodifica a imagem com o maior lado perto de maxSide (economiza memoria). */
    public static Bitmap decode(File f, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int big = Math.max(o.outWidth, o.outHeight);
        int ss = 1;
        while (big / (ss * 2) >= maxSide) ss *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = ss;
        return BitmapFactory.decodeFile(f.getPath(), o2);
    }

    public static void rotate(File f, int degrees) throws IOException {
        Bitmap b = decode(f, 4000);
        if (b == null) throw new IOException("imagem invalida");
        Matrix m = new Matrix();
        m.postRotate(degrees);
        Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        if (r != b) b.recycle();
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            r.compress(Bitmap.CompressFormat.JPEG, 92, o);
        }
        r.recycle();
        if (!tmp.renameTo(f)) throw new IOException("falha ao salvar");
    }

    /** Monta o PDF a partir das imagens (folha A4, retrato ou paisagem conforme a pagina). */
    public static void buildPdf(List<File> pages, File out) throws IOException {
        PdfDocument doc = new PdfDocument();
        try {
            int i = 1;
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            for (File f : pages) {
                Bitmap b = decode(f, 1800);
                if (b == null) continue;
                boolean land = b.getWidth() > b.getHeight();
                int pw = land ? 842 : 595;
                int ph = land ? 595 : 842;
                PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(pw, ph, i++).create());
                Canvas c = page.getCanvas();
                c.drawColor(Color.WHITE);
                float s = Math.min(pw / (float) b.getWidth(), ph / (float) b.getHeight());
                float w = b.getWidth() * s, h = b.getHeight() * s;
                c.drawBitmap(b, null, new RectF((pw - w) / 2f, (ph - h) / 2f, (pw + w) / 2f, (ph + h) / 2f), p);
                doc.finishPage(page);
                b.recycle();
            }
            File tmp = new File(out.getPath() + ".tmp");
            try (FileOutputStream fo = new FileOutputStream(tmp)) {
                doc.writeTo(fo);
            }
            if (!tmp.renameTo(out)) throw new IOException("falha ao salvar PDF");
        } finally {
            doc.close();
        }
    }
}
