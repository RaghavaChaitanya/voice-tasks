package com.raghava.voicetasks;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Downloads and keeps the offline speech models on the phone.
 * Kannada: AI4Bharat IndicConformer (MIT). English: NVIDIA NeMo Fast Conformer (CC-BY-4.0).
 * Both packaged for sherpa-onnx.
 */
public final class ModelManager {

    private static final String BASE =
            "https://huggingface.co/parismitaglobalsolutions/indicconformer-sherpa-onnx/resolve/main/";

    public static final class Model {
        public final String lang, label, sizeLabel, modelUrl, tokensUrl;
        Model(String lang, String label, String sizeLabel, String modelUrl, String tokensUrl) {
            this.lang = lang; this.label = label; this.sizeLabel = sizeLabel;
            this.modelUrl = modelUrl; this.tokensUrl = tokensUrl;
        }
    }

    public static final Model KANNADA = new Model("kn", "Kannada", "198 MB",
            BASE + "kn/model.int8.onnx", BASE + "tokens.txt");
    public static final Model ENGLISH = new Model("en", "English", "175 MB",
            BASE + "en/model.int8.onnx", BASE + "en/tokens.txt");

    public interface Progress {
        void onProgress(long done, long total);
    }

    private ModelManager() { }

    public static Model forLang(String lang) {
        return lang.startsWith("kn") ? KANNADA : ENGLISH;
    }

    public static File dir(Context c, Model m) {
        return new File(new File(c.getFilesDir(), "models"), m.lang);
    }

    public static File modelFile(Context c, Model m) { return new File(dir(c, m), "model.int8.onnx"); }

    public static File tokensFile(Context c, Model m) { return new File(dir(c, m), "tokens.txt"); }

    public static boolean isReady(Context c, Model m) {
        return modelFile(c, m).length() > 1_000_000 && tokensFile(c, m).length() > 0;
    }

    /** Blocking download. Call from a background thread. */
    public static void download(Context c, Model m, Progress p) throws Exception {
        File d = dir(c, m);
        if (!d.exists() && !d.mkdirs()) throw new Exception("Cannot create folder");
        fetch(m.tokensUrl, tokensFile(c, m), null);
        fetch(m.modelUrl, modelFile(c, m), p);
    }

    public static void delete(Context c, Model m) {
        modelFile(c, m).delete();
        tokensFile(c, m).delete();
    }

    private static void fetch(String url, File out, Progress p) throws Exception {
        File part = new File(out.getPath() + ".part");
        HttpURLConnection conn = null;
        try {
            String u = url;
            for (int hop = 0; hop < 6; hop++) { // follow redirects (Hugging Face uses a CDN)
                conn = (HttpURLConnection) new URL(u).openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(30000);
                int code = conn.getResponseCode();
                if (code >= 300 && code < 400) {
                    String loc = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (loc == null) throw new Exception("Bad redirect");
                    u = new URL(new URL(u), loc).toString();
                    continue;
                }
                if (code != 200) throw new Exception("Server replied " + code);
                break;
            }
            long total = conn.getContentLengthLong();
            long done = 0, lastReport = 0;
            try (InputStream in = conn.getInputStream(); FileOutputStream fo = new FileOutputStream(part)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    fo.write(buf, 0, n);
                    done += n;
                    if (p != null && done - lastReport > 512 * 1024) {
                        lastReport = done;
                        p.onProgress(done, total);
                    }
                }
            }
            if (total > 0 && done != total) throw new Exception("Download incomplete");
            if (out.exists()) out.delete();
            if (!part.renameTo(out)) throw new Exception("Could not save file");
            if (p != null) p.onProgress(done, total);
        } finally {
            if (conn != null) conn.disconnect();
            if (part.exists()) part.delete();
        }
    }
}
