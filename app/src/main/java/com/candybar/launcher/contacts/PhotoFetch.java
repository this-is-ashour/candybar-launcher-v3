package com.candybar.launcher.contacts;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Downloads contact photos (contacts.google.com exports link them as https URLs). KitKat supports TLS 1.2
 * but doesn't enable it on client sockets by default; Google's servers need it, so we switch it on.
 */
public final class PhotoFetch {
    private static final int MAX = 240;   // stored photo size; the provider makes its own thumbnail

    private PhotoFetch() { }

    /** JPEG bytes scaled to at most MAX px, or null. */
    public static byte[] fetch(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            if (c instanceof HttpsURLConnection) ((HttpsURLConnection) c).setSSLSocketFactory(Tls12.get());
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setInstanceFollowRedirects(true);
            if (c.getResponseCode() != 200) return null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) bo.write(buf, 0, n);
            }
            return shrink(bo.toByteArray());
        } catch (Exception e) {
            Log.w("CANDYBAR", "photo download failed: " + e);
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Decodes, scales down to MAX px and re-encodes as JPEG; null if the bytes aren't an image. */
    public static byte[] shrink(byte[] data) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (o.outWidth <= 0) return null;
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= MAX) sample *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (b == null) return null;
        float k = Math.min(1f, MAX / (float) Math.max(b.getWidth(), b.getHeight()));
        if (k < 1f) b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 88, bo);
        return bo.toByteArray();
    }

    /** Socket factory that enables every supported protocol (TLS 1.1/1.2 included) on each socket. */
    static final class Tls12 extends SSLSocketFactory {
        private static Tls12 instance;
        private final SSLSocketFactory base;

        static synchronized Tls12 get() throws Exception {
            if (instance == null) {
                SSLContext ctx = SSLContext.getInstance("TLSv1.2");
                ctx.init(null, null, null);
                instance = new Tls12(ctx.getSocketFactory());
            }
            return instance;
        }

        private Tls12(SSLSocketFactory base) { this.base = base; }

        private Socket on(Socket s) {
            if (s instanceof SSLSocket) ((SSLSocket) s).setEnabledProtocols(((SSLSocket) s).getSupportedProtocols());
            return s;
        }

        @Override public String[] getDefaultCipherSuites() { return base.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return base.getSupportedCipherSuites(); }
        @Override public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws java.io.IOException {
            return on(base.createSocket(s, host, port, autoClose));
        }
        @Override public Socket createSocket(String host, int port) throws java.io.IOException { return on(base.createSocket(host, port)); }
        @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) throws java.io.IOException {
            return on(base.createSocket(host, port, local, localPort));
        }
        @Override public Socket createSocket(InetAddress host, int port) throws java.io.IOException { return on(base.createSocket(host, port)); }
        @Override public Socket createSocket(InetAddress a, int port, InetAddress local, int localPort) throws java.io.IOException {
            return on(base.createSocket(a, port, local, localPort));
        }
    }
}
