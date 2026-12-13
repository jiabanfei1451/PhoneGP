package com.phonegp.app;

import android.media.MediaCodec;
import android.media.MediaCrypto;
import android.media.MediaFormat;
import android.util.Log;
import android.view.Surface;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/* loaded from: classes.dex */
public final class StreamClient implements Runnable {
    private static final int SYNC_PORT = 9004;
    private static final int AUDIO_PORT = 9001;
    private static final String TAG = "PhoneGP";
    private AudioPlayer audio;
    private MediaCodec codec;
    private Surface codecSurface;
    public volatile int decMaxFps;
    public volatile int decMs;
    public volatile int decoded;
    private volatile boolean drainRun;
    private Thread drainThread;
    public volatile int dropped;
    public volatile int e2eMs;
    public volatile int fps;
    public volatile boolean hasAudio;
    private volatile boolean hevc;
    private final String host;
    private long inflightSince;
    public volatile int kbps;
    public volatile int linkMs;
    private final Listener listener;
    public volatile boolean muted;
    private volatile boolean needRestart;
    public volatile int netMs;
    public volatile float panelHz;
    private final int port;
    public volatile int queue;
    public volatile boolean rawAudio;
    public volatile int received;
    public volatile int rttMs;
    public volatile boolean running;
    public volatile int skipped;
    private Socket sock;
    public volatile int streamFps;
    private Surface surface;
    private volatile boolean syncRun;
    private Thread syncThread;
    public volatile int videoH;
    public volatile int videoW;
    private volatile String mime = "video/avc";
    public volatile String codecName = "";
    private boolean dropUntilIdr = false;
    private final ConcurrentHashMap<Long, Long> pendTs = new ConcurrentHashMap<>();
    private final AtomicInteger inflight = new AtomicInteger();
    private int inflightCap = 2;
    private final Object codecLock = new Object();
    private int restartDelay = 0;
    private long clockOffset = Long.MIN_VALUE;

    public interface Listener {
        void onStatus(String str);

        void onVideoSize(int i, int i2);
    }

    private boolean hasIdr(byte[] bArr) {
        int i = 0;
        while (true) {
            int i2 = i + 3;
            if (i2 >= bArr.length) {
                return false;
            }
            if (bArr[i] == 0 && bArr[i + 1] == 0) {
                int i3 = i + 2;
                if (bArr[i3] == 1 || (bArr[i3] == 0 && i + 4 < bArr.length && bArr[i2] == 1)) {
                    if (bArr[i3] != 1) {
                        i2 = i + 4;
                    }
                    if (i2 >= bArr.length) {
                        continue;
                    } else if (this.hevc) {
                        int i4 = (bArr[i2] >> 1) & 63;
                        if (i4 >= 16 && i4 <= 21) {
                            return true;
                        }
                    } else if ((bArr[i2] & 31) == 5) {
                        return true;
                    }
                }
            }
            i++;
        }
    }

    public void setPanelHz(float f) {
        if (f > 0.0f) {
            this.panelHz = f;
        }
    }

    public StreamClient(String str, int i, Listener listener) {
        this.host = str;
        this.port = i;
        this.listener = listener;
    }

    public void start() {
        this.running = true;
        Thread thread = new Thread(this, "gp-stream");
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
        synchronized (this.codecLock) {
            releaseCodec();
        }
        if (this.audio != null) {
            this.audio.stop();
            this.audio = null;
        }
    }

    public void setMuted(boolean z) {
        this.muted = z;
        AudioPlayer audioPlayer = this.audio;
        if (audioPlayer != null) {
            audioPlayer.setMuted(z);
        }
    }

    public void setSurface(Surface surface) {
        synchronized (this.codecLock) {
            this.surface = surface;
            if (surface != null && surface.isValid()) {
                if (this.videoW > 0) {
                    ensureCodec();
                }
                return;
            }
            releaseCodec();
        }
    }

    private void ensureCodec() {
        Surface surface = this.surface;
        if (surface == null || !surface.isValid() || this.videoW <= 0) {
            return;
        }
        if (this.codec == null || this.codecSurface != surface) {
            releaseCodec();
            try {
                MediaFormat createVideoFormat = MediaFormat.createVideoFormat(this.mime, this.videoW, this.videoH);
                createVideoFormat.setInteger("max-input-size", 2097152);
                try {
                    createVideoFormat.setInteger("low-latency", 1);
                } catch (Exception e) {
                }
                try {
                    createVideoFormat.setInteger("priority", 0);
                } catch (Exception e2) {
                }
                MediaCodec createDecoderByType = MediaCodec.createDecoderByType(this.mime);
                createDecoderByType.configure(createVideoFormat, surface, (MediaCrypto) null, 0);
                createDecoderByType.start();
                this.codec = createDecoderByType;
                this.codecSurface = surface;
                this.restartDelay = 0;
                startDrain(createDecoderByType);
                this.codecName = createDecoderByType.getName();
                try {
                    this.decMaxFps = (int) Math.floor(createDecoderByType.getCodecInfo().getCapabilitiesForType(this.mime).getVideoCapabilities().getSupportedFrameRatesFor(this.videoW, this.videoH).getUpper().doubleValue());
                } catch (Exception e3) {
                    this.decMaxFps = 0;
                }
                try {
                    surface.setFrameRate(this.streamFps > 0 ? this.streamFps : 60, 1);
                } catch (Exception e4) {
                }
                Log.i(TAG, "decoder " + this.codecName + " " + this.videoW + "x" + this.videoH + " srcFps=" + this.streamFps + " panelHz=" + this.panelHz + " decMaxFps=" + this.decMaxFps);
                if (this.listener != null) {
                    this.listener.onStatus("解码器 " + this.codecName);
                }
            } catch (Exception e5) {
                Log.e(TAG, "createDecoder failed: " + e5);
                releaseCodec();
            }
        }
    }

    private void startDrain(final MediaCodec mediaCodec) {
        this.drainRun = true;
        Thread thread = new Thread(new Runnable() { // from class: com.phonegp.app.StreamClient.1
            @Override // java.lang.Runnable
            public void run() {
                MediaCodec.BufferInfo bufferInfo = new MediaCodec.BufferInfo();
                while (StreamClient.this.drainRun && StreamClient.this.running) {
                    try {
                        int dequeueOutputBuffer = mediaCodec.dequeueOutputBuffer(bufferInfo, 10L);
                        if (dequeueOutputBuffer >= 0) {
                            mediaCodec.releaseOutputBuffer(dequeueOutputBuffer, true);
                            StreamClient.this.decoded++;
                            if (StreamClient.this.inflight.get() > 0) {
                                StreamClient.this.inflight.decrementAndGet();
                            }
                            Long l = (Long) StreamClient.this.pendTs.remove(Long.valueOf(bufferInfo.presentationTimeUs));
                            long j = StreamClient.this.clockOffset;
                            if (l != null && j != Long.MIN_VALUE) {
                                long currentTimeMillis = (System.currentTimeMillis() - j) - l.longValue();
                                if (currentTimeMillis >= 0 && currentTimeMillis < 5000) {
                                    StreamClient.this.e2eMs = (int) (((StreamClient.this.e2eMs * 3) + currentTimeMillis) / 4);
                                }
                            }
                            long nanoTime = (System.nanoTime() / 1000) - bufferInfo.presentationTimeUs;
                            if (nanoTime >= 0 && nanoTime < 2000000) {
                                StreamClient.this.decMs = (int) (((StreamClient.this.decMs * 3) + (nanoTime / 1000)) / 4);
                            }
                        } else if (dequeueOutputBuffer == -2) {
                            Log.i(StreamClient.TAG, "outfmt " + mediaCodec.getOutputFormat());
                        }
                    } catch (Exception e) {
                        return;
                    }
                }
            }
        }, "gp-drain");
        thread.setPriority(10);
        this.drainThread = thread;
        thread.start();
    }

    private void releaseCodec() {
        this.drainRun = false;
        this.drainThread = null;
        this.inflight.set(0);
        this.pendTs.clear();
        if (this.codec != null) {
            try {
                this.codec.stop();
            } catch (Exception e) {
            }
            try {
                this.codec.release();
            } catch (Exception e2) {
            }
            this.codec = null;
            this.codecSurface = null;
        }
    }

    private void startSync() {
        stopSync();
        this.syncRun = true;
        this.syncThread = new Thread(new Runnable() { // from class: com.phonegp.app.StreamClient.2
            @Override // java.lang.Runnable
            public void run() {
                Throwable th;
                while (StreamClient.this.syncRun && StreamClient.this.running) {
                    Socket socket = null;
                    try {
                        Socket socket2 = new Socket();
                        try {
                            socket2.setTcpNoDelay(true);
                            socket2.connect(new InetSocketAddress(StreamClient.this.host, StreamClient.SYNC_PORT), 600);
                            DataOutputStream dataOutputStream = new DataOutputStream(socket2.getOutputStream());
                            DataInputStream dataInputStream = new DataInputStream(socket2.getInputStream());
                            long j = Long.MAX_VALUE;
                            long j2 = 0;
                            for (int i = 0; i < 7; i++) {
                                long currentTimeMillis = System.currentTimeMillis();
                                dataOutputStream.writeLong(currentTimeMillis);
                                dataOutputStream.flush();
                                dataInputStream.readLong();
                                long readLong = dataInputStream.readLong();
                                long currentTimeMillis2 = System.currentTimeMillis();
                                long j3 = currentTimeMillis2 - currentTimeMillis;
                                long j4 = currentTimeMillis2 - (readLong + (j3 / 2));
                                if (j3 < j) {
                                    j = j3;
                                    j2 = j4;
                                }
                            }
                            StreamClient.this.clockOffset = j2;
                            StreamClient.this.rttMs = (int) Math.min(j, 9999L);
                            try {
                                socket2.close();
                            } catch (Exception e) {
                            }
                        } catch (Exception e2) {
                            socket = socket2;
                            if (socket != null) {
                                socket.close();
                            }
                            Thread.sleep(1500L);
                        } catch (Throwable th2) {
                            th = th2;
                            socket = socket2;
                            if (socket != null) {
                                try {
                                    socket.close();
                                    throw th;
                                } catch (Exception e3) {
                                    throw th;
                                }
                            }
                            throw th;
                        }
                    } catch (Exception e4) {
                    } catch (Throwable th3) {
                        th = th3;
                    }
                    try {
                        Thread.sleep(1500L);
                    } catch (InterruptedException e5) {
                        return;
                    }
                }
            }
        });
        this.syncThread.setDaemon(true);
        this.syncThread.start();
    }

    private void stopSync() {
        this.syncRun = false;
        Thread thread = this.syncThread;
        this.syncThread = null;
        if (thread != null) {
            thread.interrupt();
        }
    }

    /* JADX WARN: Code restructure failed: missing block: B:100:0x022b, code lost:
    
        releaseCodec();
     */
    /* JADX WARN: Code restructure failed: missing block: B:101:0x022e, code lost:
    
        monitor-exit(r7);
     */
    /* JADX WARN: Code restructure failed: missing block: B:103:0x0231, code lost:
    
        if (r29.audio == null) goto L186;
     */
    /* JADX WARN: Code restructure failed: missing block: B:104:0x0233, code lost:
    
        r29.audio.stop();
        r29.audio = null;
     */
    /* JADX WARN: Code restructure failed: missing block: B:107:0x023c, code lost:
    
        if (r29.sock == null) goto L103;
     */
    /* JADX WARN: Code restructure failed: missing block: B:108:0x023e, code lost:
    
        r29.sock.close();
     */
    /* JADX WARN: Code restructure failed: missing block: B:112:0x025f, code lost:
    
        if (r29.running != false) goto L138;
     */
    /* JADX WARN: Code restructure failed: missing block: B:113:0x02cc, code lost:
    
        r29.listener.onStatus("重连中…");
     */
    /* JADX WARN: Code restructure failed: missing block: B:194:0x02ca, code lost:
    
        if (r29.running != false) goto L138;
     */
    /* JADX WARN: Code restructure failed: missing block: B:72:0x01c1, code lost:
    
        r8 = java.lang.System.currentTimeMillis();
        feed(r15, r13);
     */
    /* JADX WARN: Code restructure failed: missing block: B:73:0x01ca, code lost:
    
        if (r29.needRestart == false) goto L85;
     */
    /* JADX WARN: Code restructure failed: missing block: B:74:0x01cc, code lost:
    
        r29.needRestart = false;
        r13 = r29.codecLock;
     */
    /* JADX WARN: Code restructure failed: missing block: B:75:0x01d0, code lost:
    
        monitor-enter(r13);
     */
    /* JADX WARN: Code restructure failed: missing block: B:77:0x01d1, code lost:
    
        ensureCodec();
     */
    /* JADX WARN: Code restructure failed: missing block: B:78:0x01d4, code lost:
    
        monitor-exit(r13);
     */
    /* JADX WARN: Code restructure failed: missing block: B:85:0x01d9, code lost:
    
        r13 = r8 - r11;
     */
    /* JADX WARN: Code restructure failed: missing block: B:86:0x01df, code lost:
    
        if (r13 < 1000) goto L203;
     */
    /* JADX WARN: Code restructure failed: missing block: B:87:0x01e1, code lost:
    
        r11 = java.lang.Math.max(1L, r13);
        r29.fps = (int) (((r29.decoded - r18) * 1000) / r11);
        r29.kbps = (int) (((r16 - r19) * 8) / r11);
        r18 = r29.decoded;
        r19 = r16;
        r11 = r8;
     */
    /* JADX WARN: Code restructure failed: missing block: B:94:0x0224, code lost:
    
        throw new java.lang.Exception("bad frame len " + r8);
     */
    /* JADX WARN: Code restructure failed: missing block: B:97:0x0225, code lost:
    
        stopSync();
        r7 = r29.codecLock;
     */
    /* JADX WARN: Code restructure failed: missing block: B:98:0x022a, code lost:
    
        monitor-enter(r7);
     */
    /* JADX WARN: Removed duplicated region for block: B:116:0x02d7 A[SYNTHETIC] */
    /* JADX WARN: Removed duplicated region for block: B:125:0x0006 A[SYNTHETIC] */
    @Override // java.lang.Runnable
    public void run() {
        byte[] lenBuf = new byte[4];
        byte[] tsBuf = new byte[8];
        byte[] hdr = new byte[22];
        long lastAt = System.currentTimeMillis();
        long lastBytes = 0;
        int lastDecoded = 0;
        while (this.running) {
            try {
                Socket s = new Socket();
                s.setTcpNoDelay(true);
                s.connect(new InetSocketAddress(this.host, this.port), 1500);
                s.setSoTimeout(5000);   // adb 半开连接时 read 会永远卡住，超时后强制重连
                this.sock = s;
                DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(s.getInputStream(), 262144));
                in.readFully(hdr);
                if (hdr[0] != 'P' || hdr[1] != 'G' || hdr[2] != 'P' || hdr[3] != '1') {
                    throw new Exception("bad header");
                }
                boolean zHevc = hdr[4] != 0;
                int flags = hdr[5] & 255;
                int w = ((hdr[6] & 255) << 8) | (hdr[7] & 255);
                int h = ((hdr[8] & 255) << 8) | (hdr[9] & 255);
                int sfps = ((hdr[10] & 255) << 24) | ((hdr[11] & 255) << 16) | ((hdr[12] & 255) << 8) | (hdr[13] & 255);
                long serverMs = 0;
                for (int i = 0; i < 8; i++) serverMs = (serverMs << 8) | (hdr[14 + i] & 255L);

                this.hevc = zHevc;
                this.mime = zHevc ? "video/hevc" : "video/avc";
                this.hasAudio = (flags & 2) != 0;
                this.rawAudio = (flags & 4) != 0;
                this.streamFps = sfps;
                this.videoW = w;
                this.videoH = h;
                if (this.listener != null) this.listener.onVideoSize(w, h);

                if (this.hasAudio && this.audio == null) {
                    AudioPlayer ap = new AudioPlayer(this.host, AUDIO_PORT, this.rawAudio);
                    this.audio = ap;
                    ap.start();
                    ap.setMuted(this.muted);
                }

                synchronized (this.codecLock) {
                    ensureCodec();
                }
                startSync();
                if (this.listener != null) this.listener.onStatus("已连接");

                lastAt = System.currentTimeMillis();
                lastBytes = this.received;
                lastDecoded = this.decoded;
                while (this.running) {
                    in.readFully(lenBuf);
                    int len = ((lenBuf[0] & 255) << 24) | ((lenBuf[1] & 255) << 16) | ((lenBuf[2] & 255) << 8) | (lenBuf[3] & 255);
                    if (len <= 0 || len > 16777216) {
                        throw new Exception("bad frame len " + len);
                    }
                    in.readFully(tsBuf);
                    long ts = 0;
                    for (int i = 0; i < 8; i++) ts = (ts << 8) | (tsBuf[i] & 255L);
                    byte[] frame = new byte[len];
                    in.readFully(frame);
                    this.received++;
                    long now = System.currentTimeMillis();
                    long off = this.clockOffset;
                    if (off != Long.MIN_VALUE) {
                        long v = (now - off) - ts;
                        if (v >= 0 && v < 5000) this.netMs = (int) (((this.netMs * 7) + v) / 8);
                    }
                    if (this.needRestart) {
                        this.needRestart = false;
                        synchronized (this.codecLock) {
                            ensureCodec();
                        }
                    }
                    if (this.dropUntilIdr) {
                        if (hasIdr(frame)) {
                            this.dropUntilIdr = false;
                        } else {
                            this.skipped++;
                            continue;
                        }
                    }
                    feed(frame, ts);
                    if (now - lastAt >= 1000) {
                        long dt = Math.max(1L, now - lastAt);
                        this.fps = (int) (((this.decoded - lastDecoded) * 1000) / dt);
                        this.kbps = (int) (((this.received - lastBytes) * 8) / dt);
                        lastDecoded = this.decoded;
                        lastBytes = this.received;
                        lastAt = now;
                    }
                }
            } catch (Throwable th) {
                if (!this.running) break;
                Log.w(TAG, "stream: " + th);
                stopSync();
                synchronized (this.codecLock) {
                    releaseCodec();
                }
                if (this.audio != null) {
                    this.audio.stop();
                    this.audio = null;
                }
                try {
                    if (this.sock != null) this.sock.close();
                } catch (Exception e) {
                }
                this.sock = null;
                if (!this.running) break;
                if (this.listener != null) this.listener.onStatus("重连中…");
                try {
                    Thread.sleep(800L);
                } catch (InterruptedException e2) {
                    break;
                }
            }
        }
        stopSync();
        synchronized (this.codecLock) {
            releaseCodec();
        }
        if (this.audio != null) {
            this.audio.stop();
            this.audio = null;
        }
        try {
            if (this.sock != null) this.sock.close();
        } catch (Exception e3) {
        }
        this.sock = null;
    }

    private void feed(byte[] bArr, long j) {
        synchronized (this.codecLock) {
            MediaCodec mediaCodec = this.codec;
            if (mediaCodec == null) {
                this.dropped++;
                return;
            }
            try {
                long currentTimeMillis = System.currentTimeMillis();
                while (this.inflight.get() >= this.inflightCap && this.running && this.codec == mediaCodec) {
                    if (System.currentTimeMillis() - currentTimeMillis > 20) {
                        this.dropped++;
                        this.dropUntilIdr = true;
                        this.inflight.set(0);
                        return;
                    }
                    Thread.sleep(0L, 300000);
                }
            } catch (Exception e) {
                Log.w(TAG, "feed: " + e);
                releaseCodec();
                this.needRestart = true;
            }
            if (this.codec != mediaCodec) {
                this.dropped++;
                return;
            }
            int dequeueInputBuffer = mediaCodec.dequeueInputBuffer(1000L);
            if (dequeueInputBuffer < 0) {
                this.queue = 1;
                this.dropped++;
                this.dropUntilIdr = true;
                return;
            }
            this.queue = 0;
            ByteBuffer inputBuffer = mediaCodec.getInputBuffer(dequeueInputBuffer);
            if (inputBuffer == null) {
                this.dropped++;
                return;
            }
            inputBuffer.clear();
            inputBuffer.put(bArr);
            long nanoTime = System.nanoTime() / 1000;
            mediaCodec.queueInputBuffer(dequeueInputBuffer, 0, bArr.length, nanoTime, 0);
            if (this.inflight.incrementAndGet() >= 2) {
                this.inflightSince = System.currentTimeMillis();
            }
            if (this.pendTs.size() > 32) {
                this.pendTs.clear();
            }
            this.pendTs.put(Long.valueOf(nanoTime), Long.valueOf(j));
        }
    }
}
