package com.vezir.kible.data.map;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Simple bounded disk cache for OSM PNG tiles under app cacheDir.
 */
public final class DiskTileCache {

    private static final long MAX_CACHE_BYTES = 24L * 1024L * 1024L; // 24 MB
    private final File cacheDir;
    private final Object lock = new Object();

    public DiskTileCache(Context context) {
        this.cacheDir = new File(context.getCacheDir(), "osm_tiles");
        if (!cacheDir.exists()) {
            cacheDir.mkdirs();
        }
    }

    public byte[] get(String key) {
        File file = new File(cacheDir, key + ".png");
        if (!file.exists()) {
            return null;
        }
        synchronized (lock) {
            FileInputStream in = null;
            try {
                file.setLastModified(System.currentTimeMillis());
                in = new FileInputStream(file);
                ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(file.length(), 32768));
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            } catch (IOException ignored) {
                return null;
            } finally {
                if (in != null) {
                    try {
                        in.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        }
    }

    public void put(String key, byte[] data) {
        if (data == null || data.length == 0) {
            return;
        }
        synchronized (lock) {
            if (!cacheDir.exists()) {
                cacheDir.mkdirs();
            }
            File file = new File(cacheDir, key + ".png");
            FileOutputStream out = null;
            try {
                out = new FileOutputStream(file);
                out.write(data);
                out.flush();
            } catch (IOException ignored) {
                return;
            } finally {
                if (out != null) {
                    try {
                        out.close();
                    } catch (IOException ignored) {
                    }
                }
            }
            trimIfNeeded();
        }
    }

    private void trimIfNeeded() {
        File[] files = cacheDir.listFiles();
        if (files == null || files.length == 0) {
            return;
        }
        long total = 0L;
        for (File f : files) {
            total += f.length();
        }
        if (total <= MAX_CACHE_BYTES) {
            return;
        }
        sortByLastModified(files);
        long target = (MAX_CACHE_BYTES * 3L) / 4L;
        for (File f : files) {
            if (total <= target) {
                break;
            }
            long len = f.length();
            if (f.delete()) {
                total -= len;
            }
        }
    }

    private static void sortByLastModified(File[] files) {
        for (int i = 1; i < files.length; i++) {
            File key = files[i];
            long keyTime = key.lastModified();
            int j = i - 1;
            while (j >= 0 && files[j].lastModified() > keyTime) {
                files[j + 1] = files[j];
                j--;
            }
            files[j + 1] = key;
        }
    }
}
