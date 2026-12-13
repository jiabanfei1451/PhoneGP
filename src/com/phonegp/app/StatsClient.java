package com.phonegp.app;

import android.util.Log;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/* loaded from: classes.dex */
public class StatsClient {
    private static final int PORT = 9014;
    private static final String TAG = "PGSTAT";
    private final String host;
    private OutputStream out;
    private volatile boolean running;
    private Socket sock;
    private final StreamClient stream;
    private Thread thread;

    public StatsClient(String str, StreamClient streamClient) {
        this.host = str;
        this.stream = streamClient;
    }

    public void start() {
        if (this.running) {
            return;
        }
        this.running = true;
        this.thread = new Thread(new Runnable() { // from class: com.phonegp.app.StatsClient.1
            @Override // java.lang.Runnable
            public void run() {
                StatsClient.this.loop();
            }
        }, "gp-stats");
        this.thread.setDaemon(true);
        this.thread.start();
    }

    public void stop() {
        this.running = false;
        close();
        Thread thread = this.thread;
        this.thread = null;
        if (thread != null) {
            thread.interrupt();
        }
    }

    private void close() {
        Socket socket = this.sock;
        this.sock = null;
        this.out = null;
        if (socket != null) {
            try {
                socket.close();
            } catch (Exception e) {
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void loop() {
        Socket socket;
        Throwable th;
        Exception e;
        String readLine;
        while (this.running) {
            try {
                socket = new Socket();
                try {
                    try {
                        socket.setTcpNoDelay(true);
                        socket.setSoTimeout(1000);
                        socket.connect(new InetSocketAddress(this.host, PORT), 800);
                        this.sock = socket;
                        this.out = socket.getOutputStream();
                        BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                        long j = 0;
                        readLine = null;
                        while (this.running && !socket.isClosed()) {
                            long currentTimeMillis = System.currentTimeMillis();
                            if (currentTimeMillis - j >= 1000) {
                                sendStats();
                                j = currentTimeMillis;
                            }
                            try {
                                readLine = bufferedReader.readLine();
                            } catch (SocketTimeoutException e2) {
                            }
                            if (readLine == null) {
                                break;
                            } else if (readLine.startsWith("P ")) {
                                write("A " + readLine.substring(2).trim() + "\n");
                            }
                        }
                        close();
                        try {
                            socket.close();
                        } catch (Exception e3) {
                        }
                    } catch (Throwable th2) {
                        th = th2;
                        close();
                        if (socket != null) {
                            try {
                                socket.close();
                            } catch (Exception e4) {
                            }
                        }
                        throw th;
                    }
                } catch (Exception e5) {
                    e = e5;
                    if (this.running) {
                        Log.w(TAG, "stats: " + e);
                    }
                    close();
                    if (socket != null) {
                        socket.close();
                    }
                    Thread.sleep(1500L);
                }
            } catch (Exception e6) {
                socket = null;
                e = e6;
            } catch (Throwable th3) {
                socket = null;
                th = th3;
            }
            try {
                Thread.sleep(1500L);
            } catch (InterruptedException e7) {
                return;
            }
        }
    }

    private void sendStats() {
        if (this.stream == null) {
            return;
        }
        write(String.format(Locale.US, "S e2e=%d net=%d dec=%d rtt=%d fps=%d drop=%d\n", Integer.valueOf(this.stream.e2eMs), Integer.valueOf(this.stream.netMs), Integer.valueOf(this.stream.decMs), Integer.valueOf(this.stream.rttMs), Integer.valueOf(this.stream.fps), Integer.valueOf(this.stream.dropped)));
    }

    private void write(String str) {
        OutputStream outputStream = this.out;
        if (outputStream == null) {
            return;
        }
        try {
            outputStream.write(str.getBytes(StandardCharsets.UTF_8));
            outputStream.flush();
        } catch (Exception e) {
            close();
        }
    }
}
