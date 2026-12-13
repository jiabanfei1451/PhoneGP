package com.phonegp.app;

import android.util.Log;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ArrayBlockingQueue;

/* loaded from: classes.dex */
public final class TouchClient implements Runnable {
    public static final int DOWN = 1;
    public static final int KEY = 10;
    public static final int K_DOWN = 1;
    public static final int K_EXT = 4;
    public static final int K_UNICODE = 2;
    public static final int MABS = 14;
    public static final int MBTN = 12;
    public static final int MOVE = 2;
    public static final int MREL = 11;
    private static final String TAG = "PhoneGP";
    public static final int UP = 3;
    public static final int WHEEL = 13;
    private final String host;
    private OutputStream os;
    private final int port;
    private final ArrayBlockingQueue<byte[]> q = new ArrayBlockingQueue<>(256);
    private volatile boolean running = true;
    private Socket sock;

    public TouchClient(String str, int i) {
        this.host = str;
        this.port = i;
    }

    public void start() {
        Thread thread = new Thread(this, "gp-touch");
        thread.setPriority(10);
        thread.start();
    }

    public void stop() {
        this.running = false;
        try {
            if (this.sock != null) {
                this.sock.close();
            }
        } catch (Exception e) {
        }
    }

    public void send(int i, int i2, float f, float f2) {
        if (this.running) {
            int i3 = (int) ((f * 65535.0f) + 0.5f);
            int i4 = (int) ((f2 * 65535.0f) + 0.5f);
            if (i3 < 0) {
                i3 = 0;
            } else if (i3 > 65535) {
                i3 = 65535;
            }
            if (i4 < 0) {
                i4 = 0;
            } else if (i4 > 65535) {
                i4 = 65535;
            }
            post(new byte[]{(byte) i, (byte) (i2 & 15), (byte) (i3 >> 8), (byte) i3, (byte) (i4 >> 8), (byte) i4});
        }
    }

    public void key(int i, int i2) {
        if (this.running) {
            post(new byte[]{10, (byte) (i & 255), (byte) ((i >> 8) & 255), (byte) i2, 0, 0});
        }
    }

    public void ch(int i) {
        if (i <= 0) {
            return;
        }
        int i2 = i & 65535;
        key(i2, 3);
        key(i2, 2);
    }

    public void mrel(int i, int i2) {
        if (this.running) {
            if (i < -32768) {
                i = -32768;
            } else if (i > 32767) {
                i = 32767;
            }
            if (i2 < -32768) {
                i2 = -32768;
            } else if (i2 > 32767) {
                i2 = 32767;
            }
            post(new byte[]{11, 0, (byte) ((i >> 8) & 255), (byte) (i & 255), (byte) ((i2 >> 8) & 255), (byte) (i2 & 255)});
        }
    }

    public void mbtn(int i, boolean z) {
        if (this.running) {
            post(new byte[]{12, (byte) ((i & 15) | (z ? 128 : 0)), 0, 0, 0, 0});
        }
    }

    public void wheel(int i) {
        if (this.running) {
            post(new byte[]{13, 0, (byte) ((i >> 8) & 255), (byte) (i & 255), 0, 0});
        }
    }

    public void mabs(float f, float f2) {
        if (this.running) {
            int i = (int) ((f * 65535.0f) + 0.5f);
            int i2 = (int) ((f2 * 65535.0f) + 0.5f);
            if (i < 0) {
                i = 0;
            } else if (i > 65535) {
                i = 65535;
            }
            if (i2 < 0) {
                i2 = 0;
            } else if (i2 > 65535) {
                i2 = 65535;
            }
            post(new byte[]{14, 0, (byte) (i >> 8), (byte) i, (byte) (i2 >> 8), (byte) i2});
        }
    }

    private void post(byte[] bArr) {
        if (!this.q.offer(bArr)) {
            this.q.poll();
            this.q.offer(bArr);
        }
    }

    @Override // java.lang.Runnable
    public void run() {
        while (this.running) {
            try {
                this.sock = new Socket();
                this.sock.setTcpNoDelay(true);
                this.sock.connect(new InetSocketAddress(this.host, this.port), 2000);
                this.os = this.sock.getOutputStream();
                Log.i(TAG, "touch connected");
                while (this.running) {
                    this.os.write(this.q.take());
                }
                try {
                    if (this.sock != null) {
                        this.sock.close();
                    }
                } catch (Exception e) {
                }
            } catch (InterruptedException e2) {
                try {
                    if (this.sock != null) {
                        this.sock.close();
                    }
                } catch (Exception e3) {
                }
                this.sock = null;
                this.os = null;
                return;
            } catch (Exception e4) {
                try {
                    if (this.sock != null) {
                        this.sock.close();
                    }
                } catch (Exception e5) {
                }
            } catch (Throwable th) {
                try {
                    if (this.sock != null) {
                        this.sock.close();
                    }
                } catch (Exception e6) {
                }
                this.sock = null;
                this.os = null;
                throw th;
            }
            this.sock = null;
            this.os = null;
            if (this.running) {
                try {
                    Thread.sleep(500L);
                } catch (InterruptedException e7) {
                    return;
                }
            }
        }
    }
}
