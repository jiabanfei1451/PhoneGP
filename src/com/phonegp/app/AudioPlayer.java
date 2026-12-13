package com.phonegp.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaFormat;
import android.util.Log;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;

/**
 * 声音：9013 出口先握手（PGA 模式 采样率 码率），再按模式走：
 *   pcm = 裸 f32 立体声（最低延迟）
 *   aac = ADTS 流，MediaCodec 解码（省带宽，多几十毫秒）
 * 投屏中电脑改模式/码率会把出口踢掉，这里重连后自动重建解码器和轨道。
 */
public final class AudioPlayer implements Runnable {

    private static final String TAG = "PhoneGP";

    /** 本机 AudioTrack 能用的最高采样率，由 ViewerActivity 启动时探测 */
    public static volatile int MaxRate = 48000;
    /** 当前实际格式 */
    public static volatile int CurrentRate = 0;
    public static volatile String Mode = "pcm";
    public static volatile int CurrentKbps = 0;

    public static int probeMaxRate(Context ctx) {
        int[] cand = new int[] { 192000, 96000, 88200, 48000, 44100 };
        for (int r : cand) {
            try {
                int min = AudioTrack.getMinBufferSize(r,
                        AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT);
                if (min > 0) {
                    Log.i(TAG, "audio max rate probe: " + r + "Hz ok (min buf " + min + ")");
                    return r;
                }
            } catch (Throwable ignored) {}
        }
        return 48000;
    }

    private final String host;
    private final int port;
    private final boolean raw;
    private volatile boolean running = true;
    private volatile boolean muted;
    private Socket sock;
    private AudioTrack track;
    private MediaCodec dec;
    private int rate = 48000;
    private boolean aac;
    private int kbps;
    private int fails;
    private volatile long rxBytes;
    private volatile long skipBytes;
    private volatile int peakLevel;
    private volatile int maxGap;
    private volatile long silenceMs;
    private volatile int bufSize;
    private volatile int queueMs;

    public AudioPlayer(String host, int port, boolean raw) {
        this.host = host;
        this.port = port;
        this.raw = raw;
    }

    public void setMuted(boolean m) {
        muted = m;
        AudioTrack t = track;
        if (t != null) {
            try { t.setVolume(m ? 0f : 1f); } catch (Exception ignored) {}
        }
    }

    public void start() {
        running = true;
        Thread t = new Thread(this, "gp-audio");
        t.setPriority(Thread.MAX_PRIORITY);
        t.start();
    }

    public void stop() {
        running = false;
        try { if (sock != null) sock.close(); } catch (Exception ignored) {}
        releaseAudio();
    }

    private void releaseAudio() {
        AudioTrack t = track;
        track = null;
        if (t != null) {
            try { t.stop(); } catch (Exception ignored) {}
            try { t.release(); } catch (Exception ignored) {}
        }
        MediaCodec d = dec;
        dec = null;
        if (d != null) {
            try { d.stop(); } catch (Exception ignored) {}
            try { d.release(); } catch (Exception ignored) {}
        }
    }

    private static String readLine(InputStream in, int max) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < max; i++) {
            int b = in.read();
            if (b < 0 || b == '\n') break;
            sb.append((char) b);
        }
        return sb.toString().trim();
    }

    /** 先握一次手，拿到电脑决定的格式；连不上就等它起来 */
    private String[] probeFormat() {
        for (int i = 0; i < 40 && running; i++) {
            Socket s = null;
            try {
                s = new Socket();
                s.setTcpNoDelay(true);
                s.connect(new InetSocketAddress(host, port), 1500);
                s.setSoTimeout(1500);
                OutputStream o = s.getOutputStream();
                o.write(("PGA " + MaxRate + "\n").getBytes("US-ASCII"));
                o.flush();
                String ack = readLine(s.getInputStream(), 48);
                String[] p = ack.split(" ");
                if (p.length >= 4 && "PGA".equals(p[0])) {
                    String m = p[1].trim();
                    int r = Integer.parseInt(p[2].trim());
                    int k = Integer.parseInt(p[3].trim());
                    if (r >= 8000 && r <= 192000) return new String[] { m, String.valueOf(r), String.valueOf(k) };
                }
            } catch (Exception e) {
                if (i % 8 == 0) Log.w(TAG, "audio probe: " + e);
            } finally {
                try { if (s != null) s.close(); } catch (Exception ignored) {}
            }
            try { Thread.sleep(250); } catch (InterruptedException e) { break; }
        }
        return new String[] { "pcm", "48000", "0" };
    }

    private int sampleRateIndex(int r) {
        int[] tab = new int[] { 96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000 };
        for (int i = 0; i < tab.length; i++) if (tab[i] == r) return i;
        return 3;
    }

    private void applyFormat(String mode, int r, int k) {
        if (track != null && mode.equals(aac ? "aac" : "pcm") && r == rate) return;
        releaseAudio();
        aac = "aac".equals(mode);
        rate = r;
        kbps = k;
        Mode = aac ? "aac" : "pcm";
        CurrentRate = rate;
        CurrentKbps = kbps;
        if (aac) {
            try {
                MediaFormat f = MediaFormat.createAudioFormat("audio/mp4a-latm", rate, 2);
                f.setInteger(MediaFormat.KEY_AAC_PROFILE, 2);   // AACObjectLC
                f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
                int idx = sampleRateIndex(rate);
                int asc = (2 << 11) | (idx << 7) | (2 << 3);
                f.setByteBuffer("csd-0", ByteBuffer.wrap(new byte[] { (byte) (asc >> 8), (byte) (asc & 0xFF) }));

                dec = MediaCodec.createDecoderByType("audio/mp4a-latm");
                dec.configure(f, null, null, 0);
                dec.start();

                int buf = rate * 2 * 2 * 80 / 1000;   // 80ms s16
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(rate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                .build())
                        .setBufferSizeInBytes(buf)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                        .build();
                track.play();
                bufSize = buf;
                Log.i(TAG, "audio track AAC " + rate + "Hz " + kbps + "kbps buf=" + buf);
            } catch (Exception e) {
                Log.e(TAG, "aac init: " + e);
                releaseAudio();
                aac = false;
                Mode = "pcm";
            }
        }
        if (!aac) {
            int min = AudioTrack.getMinBufferSize(rate,
                    AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) min = rate * 4 / 10;
            AudioTrack.Builder b = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY);
            // 16bit 走 fast track；USB 上 30ms 仍偶发 underrun，40ms 起步更稳
            int[] trySizes = new int[] { rate * 4 * 40 / 1000, rate * 4 * 50 / 1000, rate * 4 * 60 / 1000, min };
            int bs = trySizes[0];
            for (int i = 0; i < trySizes.length; i++) {
                try {
                    b.setBufferSizeInBytes(trySizes[i]);
                    track = b.build();
                    bs = trySizes[i];
                    break;
                } catch (Exception e) {
                    track = null;
                }
            }
            if (track == null) {
                b.setBufferSizeInBytes(min);
                track = b.build();
                bs = min;
            }
            track.play();
            bufSize = bs;
            Log.i(TAG, "audio track PCM " + rate + "Hz buf=" + bs + " max=" + MaxRate);
        }
        setMuted(muted);
        startStatsOnce();
    }

    private Thread statsThread;

    private synchronized void startStatsOnce() {
        if (statsThread != null) return;
        statsThread = new Thread(new Runnable() {
            public void run() {
                long lastRxBytes = 0, lastAt = System.currentTimeMillis();
                while (running) {
                    try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
                    long now = System.currentTimeMillis();
                    AudioTrack tr = track;
                    int head = tr != null ? tr.getPlaybackHeadPosition() : -1;
                    int ur = -1;
                    try { if (tr != null) ur = tr.getUnderrunCount(); } catch (Throwable ignored) {}
                    Log.i(TAG, "audio rx " + ((rxBytes - lastRxBytes) * 8 / Math.max(1, now - lastAt))
                            + " kbps, mode=" + Mode + ", head=" + head + ", skip=" + skipBytes + ", sil=" + silenceMs
                            + ", gap=" + maxGap + ", ur=" + ur + ", peak=" + peakLevel + ", buf=" + bufSize
                            + ", qms=" + queueMs);
                    maxGap = 0;
                    lastRxBytes = rxBytes;
                    lastAt = now;
                }
            }
        }, "gp-audio-stat");
        statsThread.setDaemon(true);
        statsThread.start();
    }

    public void run() {
        try {
            String[] fmt = probeFormat();
            applyFormat(fmt[0], Integer.parseInt(fmt[1]), Integer.parseInt(fmt[2]));

            while (running) {
                try {
                    sock = new Socket();
                    sock.setTcpNoDelay(true);
                    sock.setSoTimeout(1000);
                    sock.connect(new InetSocketAddress(host, port), 2000);
                    OutputStream os = sock.getOutputStream();
                    os.write(("PGA " + MaxRate + "\n").getBytes("US-ASCII"));
                    os.flush();
                    PushbackInputStream in = new PushbackInputStream(sock.getInputStream(), 8);
                    String ack = readLine(in, 48);
                    String[] p = ack.split(" ");
                    if (p.length >= 4 && "PGA".equals(p[0])) {
                        int r = Integer.parseInt(p[2].trim());
                        int k = Integer.parseInt(p[3].trim());
                        if (r >= 8000 && r <= 192000) applyFormat(p[1].equals("aac") ? "aac" : "pcm", r, k);
                    }
                    Log.i(TAG, "audio connected " + Mode + " " + rate + "Hz " + kbps + "kbps buf=" + bufSize);
                    if (aac) aacLoop(in); else pcmLoop(in);
                } catch (Exception e) {
                    if (running && ++fails % 10 == 1) Log.w(TAG, "audio: " + e);
                } finally {
                    try { if (sock != null) sock.close(); } catch (Exception ignored) {}
                    sock = null;
                }
                if (running) {
                    try { Thread.sleep(600); } catch (InterruptedException e) { break; }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "audio init: " + e);
        }
    }

    private void pcmLoop(InputStream in) throws Exception {
        int chunk = rate * 8 / 100;
        byte[] buf = new byte[chunk];
        short[] pbuf = new short[rate / 100 * 2];
        short[] sil = new short[rate / 100 * 2];
        int wrLog = 0;
        long lastData = System.currentTimeMillis();
        long lastSilence = 0;
        long lastProbe = 0;
        long lastRecv = System.currentTimeMillis();
        boolean filledSilence = false;
        int bytesPerMs = Math.max(1, rate / 125);
        // 60ms 上限：超过就丢到 20ms，保证音画不被 socket 里越积越多的数据拖开
        int highWater = bytesPerMs * 100;
        int keepBytes = bytesPerMs * 30;

        while (running) {
            int availNow = 0;
            try { availNow = in.available(); } catch (Exception ignored) {}
            queueMs = availNow / bytesPerMs;
            if (availNow <= 0) {
                long ns = System.currentTimeMillis();
                if (ns - lastData >= 300 && ns - lastProbe >= 300) {
                    lastProbe = ns;
                    try {
                        sock.setSoTimeout(1);
                        int probe = in.read();
                        if (probe < 0) break;
                        ((PushbackInputStream) in).unread(probe);
                    } catch (java.net.SocketTimeoutException ste) {
                        // 没数据
                    } catch (Exception ioe) {
                        break;
                    } finally {
                        try { sock.setSoTimeout(1000); } catch (Exception ignored) {}
                    }
                }
                if (ns - lastData >= 90 && ns - lastSilence >= 10) {
                    AudioTrack st = track;
                    if (st != null) st.write(sil, 0, sil.length, AudioTrack.WRITE_BLOCKING);
                    silenceMs += 10;
                    filledSilence = true;
                    lastSilence = ns;
                } else {
                    Thread.sleep(2);
                }
                continue;
            }
            try {
                int avail = availNow;
                if (avail > highWater) {
                    int skip = (avail - keepBytes) & ~3;
                    while (skip > 0) {
                        int k = in.read(buf, 0, Math.min(skip, buf.length));
                        if (k <= 0) break;
                        skip -= k;
                        skipBytes += k;
                    }
                }
            } catch (Exception ignored) {}

            int off = 0;
            while (off < buf.length && running) {
                int n = in.read(buf, off, buf.length - off);
                if (n <= 0) break;
                off += n;
            }
            if (off <= 0) break;

            long recvAt = System.currentTimeMillis();
            if (!filledSilence) {
                int gap = (int) (recvAt - lastRecv);
                if (gap > maxGap && gap < 2000) maxGap = gap;
            }
            filledSilence = false;
            lastRecv = recvAt;
            lastData = recvAt;
            rxBytes += off;

            int peak = 0;
            int fl = off / 4;
            for (int i = 0; i < fl; i++) {
                int bits = (buf[i * 4] & 0xFF) | ((buf[i * 4 + 1] & 0xFF) << 8)
                         | ((buf[i * 4 + 2] & 0xFF) << 16) | ((int) buf[i * 4 + 3] << 24);
                float f = Float.intBitsToFloat(bits);
                int s = (int) (f * 32767f);
                if (s > 32767) s = 32767; else if (s < -32768) s = -32768;
                pbuf[i] = (short) s;
                int v = Math.abs(s);
                if (v > peak) peak = v;
            }
            peakLevel = peak;
            AudioTrack t = track;
            if (t != null) {
                int wr = t.write(pbuf, 0, fl, AudioTrack.WRITE_BLOCKING);
                if (wr < 0 && wrLog++ < 4) Log.w(TAG, "audio write " + wr);
            }
        }
    }

    private void aacLoop(InputStream in) throws Exception {
        MediaCodec d = dec;
        if (d == null) return;
        byte[] carry = new byte[8192];
        int carryLen = 0;
        byte[] tmp = new byte[4096];
        short[] pcm = new short[4096];
        short[] sil = new short[rate / 100 * 2];
        long lastOut = System.currentTimeMillis();
        long lastSilence = 0;
        long lastProbe = 0;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        long ptsUs = 0;

        while (running) {
            int avail = 0;
            try { avail = in.available(); } catch (Exception ignored) {}
            if (avail > 0) {
                int n = in.read(tmp, 0, Math.min(tmp.length, avail));
                if (n <= 0) break;
                rxBytes += n;
                if (carryLen + n > carry.length) {
                    byte[] bigger = new byte[Math.max(carry.length * 2, carryLen + n)];
                    System.arraycopy(carry, 0, bigger, 0, carryLen);
                    carry = bigger;
                }
                System.arraycopy(tmp, 0, carry, carryLen, n);
                carryLen += n;
            }

            boolean fed = false;
            while (carryLen >= 7) {
                if ((carry[0] & 0xFF) != 0xFF || (carry[1] & 0xF0) != 0xF0) {
                    int shift = 1;
                    while (shift + 1 < carryLen && ((carry[shift] & 0xFF) != 0xFF || (carry[shift + 1] & 0xF0) != 0xF0)) shift++;
                    if (shift + 1 >= carryLen) { carryLen = 0; break; }
                    System.arraycopy(carry, shift, carry, 0, carryLen - shift);
                    carryLen -= shift;
                    continue;
                }
                boolean noCrc = (carry[1] & 1) != 0;
                int headerLen = noCrc ? 7 : 9;
                int frameLen = ((carry[3] & 3) << 11) | ((carry[4] & 0xFF) << 3) | ((carry[5] >> 5) & 7);
                if (frameLen < headerLen || frameLen > 8192) { carryLen = 0; break; }
                if (carryLen < frameLen) break;

                int idx = d.dequeueInputBuffer(2000);
                if (idx >= 0) {
                    ByteBuffer ib = d.getInputBuffer(idx);
                    ib.clear();
                    ib.put(carry, headerLen, frameLen - headerLen);
                    d.queueInputBuffer(idx, 0, frameLen - headerLen, ptsUs, 0);
                    ptsUs += 1024L * 1000000L / rate;
                    fed = true;
                }
                int remain = carryLen - frameLen;
                if (remain > 0) System.arraycopy(carry, frameLen, carry, 0, remain);
                carryLen = remain;
            }

            boolean wrote = false;
            while (true) {
                int oi = d.dequeueOutputBuffer(info, fed ? 0 : 2000);
                if (oi >= 0) {
                    ByteBuffer ob = d.getOutputBuffer(oi);
                    if (ob != null && info.size > 0) {
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        int samples = info.size / 2;
                        if (pcm.length < samples) pcm = new short[samples];
                        ob.asShortBuffer().get(pcm, 0, samples);
                        AudioTrack t = track;
                        if (t != null) t.write(pcm, 0, samples, AudioTrack.WRITE_BLOCKING);
                        int pk = 0;
                        for (int i = 0; i < samples; i++) {
                            int v = Math.abs(pcm[i]);
                            if (v > pk) pk = v;
                        }
                        peakLevel = pk;
                        lastOut = System.currentTimeMillis();
                        wrote = true;
                    }
                    d.releaseOutputBuffer(oi, false);
                } else if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    Log.i(TAG, "aac out format: " + d.getOutputFormat());
                } else {
                    break;
                }
            }

            if (!wrote && avail <= 0) {
                long ns = System.currentTimeMillis();
                // 出口被踢（切换模式 / 重连）时 available() 一直是 0，必须主动探一次，
                // 否则会一直补静音、永远不重连，模式也切不过去。
                if (ns - lastOut >= 300 && ns - lastProbe >= 300) {
                    lastProbe = ns;
                    try {
                        sock.setSoTimeout(1);
                        int probe = in.read();
                        if (probe < 0) break;
                        ((PushbackInputStream) in).unread(probe);
                    } catch (java.net.SocketTimeoutException ste) {
                    } catch (Exception ioe) {
                        break;
                    } finally {
                        try { sock.setSoTimeout(1000); } catch (Exception ignored) {}
                    }
                }
                if (ns - lastOut >= 40 && ns - lastSilence >= 10) {
                    AudioTrack t = track;
                    if (t != null) t.write(sil, 0, sil.length, AudioTrack.WRITE_BLOCKING);
                    silenceMs += 10;
                    lastSilence = ns;
                } else {
                    Thread.sleep(2);
                }
            }
        }
    }
}

