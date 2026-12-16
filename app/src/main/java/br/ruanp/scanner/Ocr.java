package br.ruanp.scanner;

import android.content.Context;
import android.net.Uri;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.File;
import java.util.List;

/** Reconhecimento de texto offline. Chamar fora da thread principal. */
public class Ocr {

    public static String run(Context c, List<File> pages) throws Exception {
        TextRecognizer r = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            StringBuilder sb = new StringBuilder();
            int i = 1;
            for (File f : pages) {
                InputImage img = InputImage.fromFilePath(c, Uri.fromFile(f));
                Text t = Tasks.await(r.process(img));
                if (pages.size() > 1) sb.append("— Página ").append(i).append(" —\n");
                sb.append(t.getText()).append("\n\n");
                i++;
            }
            return sb.toString().trim();
        } finally {
            r.close();
        }
    }

    /** Roda o OCR e grava text.txt na pasta do documento. */
    public static String runAndSave(Context c, File dir) throws Exception {
        String t = run(c, DocStore.pages(dir));
        DocStore.write(DocStore.textFile(dir), t);
        return t;
    }
}
