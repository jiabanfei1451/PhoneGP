package com.phonegp.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaCrypto;
import android.media.MediaFormat;
import android.util.Log;
import android.view.Surface;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;

/* loaded from: classes.dex */
public final class AudioPlayer implements Runnable {
    private static final String TAG = "PhoneGP";
    private boolean aac;
    private volatile int bufSize;
    private MediaCodec dec;
    private int fails;
    private final String host;
    private int kbps;
    private volatile int maxGap;
    private volatile boolean muted;
    private volatile int peakLevel;
    private final int port;
    private final boolean raw;
    private volatile long rxBytes;
    private volatile long silenceMs;
    private volatile long skipBytes;
    private Socket sock;
    private Thread statsThread;
    private AudioTrack track;
    public static volatile int MaxRate = 48000;
    public static volatile int CurrentRate = 0;
    public static volatile String Mode = "pcm";
    public static volatile int CurrentKbps = 0;
    private volatile boolean running = true;
    private int rate = 48000;

    public static int probeMaxRate(Context context) {
        int minBufferSize;
        int[] iArr = {192000, 96000, 88200, 48000, 44100};
        for (int i = 0; i < 5; i++) {
            int i2 = iArr[i];
            try {
                minBufferSize = AudioTrack.getMinBufferSize(i2, 12, 4);
            } catch (Throwable th) {
            }
            if (minBufferSize <= 0) {
                continue;
            } else {
                Log.i(TAG, "audio max rate probe: " + i2 + "Hz ok (min buf " + minBufferSize + ")");
                return i2;
            }
        }
        return 48000;
    }

    public AudioPlayer(String str, int i, boolean z) {
        this.host = str;
        this.port = i;
        this.raw = z;
    }

    public void setMuted(boolean z) {
        this.muted = z;
        AudioTrack audioTrack = this.track;
        if (audioTrack != null) {
            try {
                audioTrack.setVolume(z ? 0.0f : 1.0f);
            } catch (Exception e) {
            }
        }
    }

    public void start() {
        this.running = true;
        Thread thread = new Thread(this, "gp-audio");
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
        releaseAudio();
    }

    private void releaseAudio() {
        AudioTrack audioTrack = this.track;
        this.track = null;
        if (audioTrack != null) {
            try {
                audioTrack.stop();
            } catch (Exception e) {
            }
            try {
                audioTrack.release();
            } catch (Exception e2) {
            }
        }
        MediaCodec mediaCodec = this.dec;
        this.dec = null;
        if (mediaCodec != null) {
            try {
                mediaCodec.stop();
            } catch (Exception e3) {
            }
            try {
                mediaCodec.release();
            } catch (Exception e4) {
            }
        }
    }

    private static String readLine(InputStream inputStream, int i) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i2 = 0; i2 < i; i2++) {
            int read = inputStream.read();
            if (read < 0 || read == 10) {
                break;
            }
            sb.append((char) read);
        }
        return sb.toString().trim();
    }

    private String[] probeFormat() {
        Socket socket;
        Exception e;
        int i = 0;
        for (int i2 = 0; i2 < 40 && this.running; i2++) {
            Socket socket2 = null;
            try {
                socket = new Socket();
                try {
                    try {
                        socket.setTcpNoDelay(true);
                        socket.connect(new InetSocketAddress(this.host, this.port), 1500);
                        socket.setSoTimeout(1500);
                        OutputStream outputStream = socket.getOutputStream();
                        outputStream.write(("PGA " + MaxRate + "\n").getBytes("US-ASCII"));
                        outputStream.flush();
                        String[] split = readLine(socket.getInputStream(), 48).split(" ");
                        if (split.length >= 3 && "PGA".equals(split[i])) {
                            int parseInt = Integer.parseInt(split[2].trim());
                            int parseInt2 = split.length >= 4 ? Integer.parseInt(split[3].trim()) : i;
                            if (parseInt >= 8000 && parseInt <= 192000) {
                                String[] strArr = {split[1], String.valueOf(parseInt), String.valueOf(parseInt2)};
                                try {
                                    socket.close();
                                } catch (Exception e2) {
                                }
                                return strArr;
                            }
                        }
                        try {
                            socket.close();
                        } catch (Exception e3) {
                        }
                    } catch (Throwable th) {
                        th = th;
                        socket2 = socket;
                        if (socket2 != null) {
                            try {
                                socket2.close();
                            } catch (Exception e4) {
                            }
                        }
                        throw th;
                    }
                } catch (Exception e5) {
                    e = e5;
                    if (i2 % 8 == 0) {
                        Log.w(TAG, "audio probe: " + e);
                    }
                    if (socket != null) {
                        socket.close();
                    }
                    Thread.sleep(250L);
                }
            } catch (Exception e6) {
                socket = null;
                e = e6;
            } catch (Throwable th2) {
                th = th2;
            }
            try {
                Thread.sleep(250L);
            } catch (InterruptedException e7) {
            }
        }
        return new String[]{"pcm", "48000", "0"};
    }

    private int sampleRateIndex(int i) {
        int[] iArr = {96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000};
        for (int i2 = 0; i2 < 12; i2++) {
            if (iArr[i2] == i) {
                return i2;
            }
        }
        return 3;
    }

    private void applyFormat(String str, int i, int i2) {
        if (this.track != null) {
            if (str.equals(this.aac ? "aac" : "pcm") && i == this.rate) {
                return;
            }
        }
        releaseAudio();
        this.aac = "aac".equals(str);
        this.rate = i;
        this.kbps = i2;
        Mode = this.aac ? "aac" : "pcm";
        CurrentRate = this.rate;
        CurrentKbps = this.kbps;
        if (this.aac) {
            try {
                MediaFormat createAudioFormat = MediaFormat.createAudioFormat("audio/mp4a-latm", this.rate, 2);
                createAudioFormat.setInteger("aac-profile", 2);
                createAudioFormat.setInteger("max-input-size", 16384);
                int sampleRateIndex = (sampleRateIndex(this.rate) << 7) | 4096 | 16;
                createAudioFormat.setByteBuffer("csd-0", ByteBuffer.wrap(new byte[]{(byte) (sampleRateIndex >> 8), (byte) (sampleRateIndex & 255)}));
                this.dec = MediaCodec.createDecoderByType("audio/mp4a-latm");
                this.dec.configure(createAudioFormat, (Surface) null, (MediaCrypto) null, 0);
                this.dec.start();
                int i3 = (((this.rate * 2) * 2) * 80) / 1000;
                this.track = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(1).setContentType(3).build()).setAudioFormat(new AudioFormat.Builder().setEncoding(2).setSampleRate(this.rate).setChannelMask(12).build()).setBufferSizeInBytes(i3).setTransferMode(1).build();
                this.track.play();
                this.bufSize = i3;
                Log.i(TAG, "audio track AAC " + this.rate + "Hz " + this.kbps + "kbps buf=" + i3);
            } catch (Exception e) {
                Log.e(TAG, "aac init: " + e);
                releaseAudio();
                this.aac = false;
                Mode = "pcm";
            }
        }
        if (!this.aac) {
            int minBufferSize = AudioTrack.getMinBufferSize(this.rate, 12, 4);
            if (minBufferSize <= 0) {
                minBufferSize = (this.rate * 8) / 10;
            }
            AudioTrack.Builder transferMode = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(1).setContentType(3).build()).setAudioFormat(new AudioFormat.Builder().setEncoding(4).setSampleRate(this.rate).setChannelMask(12).build()).setTransferMode(1);
            int[] iArr = {(this.rate * 32) / 100, (this.rate * 64) / 100, minBufferSize};
            int i4 = iArr[0];
            for (int i5 = 0; i5 < 3; i5++) {
                try {
                    transferMode.setBufferSizeInBytes(iArr[i5]);
                    this.track = transferMode.build();
                    i4 = iArr[i5];
                    break;
                } catch (Exception e2) {
                    this.track = null;
                }
            }
            if (this.track != null) {
                minBufferSize = i4;
            } else {
                transferMode.setBufferSizeInBytes(minBufferSize);
                this.track = transferMode.build();
            }
            this.track.play();
            this.bufSize = minBufferSize;
            Log.i(TAG, "audio track PCM " + this.rate + "Hz buf=" + minBufferSize + " max=" + MaxRate);
        }
        setMuted(this.muted);
        startStatsOnce();
    }

    private synchronized void startStatsOnce() {
        if (this.statsThread != null) {
            return;
        }
        this.statsThread = new Thread(new Runnable() { // from class: com.phonegp.app.AudioPlayer.1
            @Override // java.lang.Runnable
            public void run() {
                long currentTimeMillis = System.currentTimeMillis();
                long j = 0;
                while (AudioPlayer.this.running) {
                    try {
                        Thread.sleep(2000L);
                        long currentTimeMillis2 = System.currentTimeMillis();
                        AudioTrack audioTrack = AudioPlayer.this.track;
                        int i = -1;
                        int playbackHeadPosition = audioTrack != null ? audioTrack.getPlaybackHeadPosition() : -1;
                        if (audioTrack != null) {
                            try {
                                i = audioTrack.getUnderrunCount();
                            } catch (Throwable th) {
                            }
                        }
                        Log.i(AudioPlayer.TAG, "audio rx " + (((AudioPlayer.this.rxBytes - j) * 8) / Math.max(1L, currentTimeMillis2 - currentTimeMillis)) + " kbps, mode=" + AudioPlayer.Mode + ", head=" + playbackHeadPosition + ", skip=" + AudioPlayer.this.skipBytes + ", sil=" + AudioPlayer.this.silenceMs + ", gap=" + AudioPlayer.this.maxGap + ", ur=" + i + ", peak=" + AudioPlayer.this.peakLevel + ", buf=" + AudioPlayer.this.bufSize);
                        AudioPlayer.this.maxGap = 0;
                        j = AudioPlayer.this.rxBytes;
                        currentTimeMillis = currentTimeMillis2;
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, "gp-audio-stat");
        this.statsThread.setDaemon(true);
        this.statsThread.start();
    }

    @Override // java.lang.Runnable
    public void run() {
        try {
            String[] probeFormat = probeFormat();
            applyFormat(probeFormat[0], Integer.parseInt(probeFormat[1]), Integer.parseInt(probeFormat[2]));
            while (this.running) {
                try {
                    try {
                        this.sock = new Socket();
                        this.sock.setTcpNoDelay(true);
                        this.sock.setSoTimeout(1000);
                        this.sock.connect(new InetSocketAddress(this.host, this.port), 2000);
                        OutputStream outputStream = this.sock.getOutputStream();
                        outputStream.write(("PGA " + MaxRate + "\n").getBytes("US-ASCII"));
                        outputStream.flush();
                        PushbackInputStream pushbackInputStream = new PushbackInputStream(this.sock.getInputStream(), 8);
                        String[] split = readLine(pushbackInputStream, 48).split(" ");
                        if (split.length >= 3 && "PGA".equals(split[0])) {
                            String str = split[1];
                            int parseInt = Integer.parseInt(split[2].trim());
                            int parseInt2 = split.length >= 4 ? Integer.parseInt(split[3].trim()) : this.kbps;
                            if (parseInt >= 8000 && parseInt <= 192000) {
                                applyFormat(str, parseInt, parseInt2);
                            }
                        }
                        Log.i(TAG, "audio connected " + Mode + " " + this.rate + "Hz " + this.kbps + "kbps buf=" + this.bufSize);
                        if (this.aac) {
                            aacLoop(pushbackInputStream);
                        } else {
                            pcmLoop(pushbackInputStream);
                        }
                        try {
                            if (this.sock != null) {
                                this.sock.close();
                            }
                        } catch (Exception e) {
                        }
                    } catch (Throwable th) {
                        try {
                            if (this.sock != null) {
                                this.sock.close();
                            }
                        } catch (Exception e2) {
                        }
                        this.sock = null;
                        throw th;
                    }
                } catch (Exception e3) {
                    if (this.running) {
                        int i = this.fails + 1;
                        this.fails = i;
                        if (i % 10 == 1) {
                            Log.w(TAG, "audio: " + e3);
                        }
                    }
                    try {
                        if (this.sock != null) {
                            this.sock.close();
                        }
                    } catch (Exception e4) {
                    }
                }
                this.sock = null;
                if (this.running) {
                    try {
                        Thread.sleep(600L);
                    } catch (InterruptedException e5) {
                        return;
                    }
                }
            }
        } catch (Exception e6) {
            Log.e(TAG, "audio init: " + e6);
        }
    }

    private void pcmLoop(InputStream inputStream) throws Exception {
        int i;
        int read;
        int i2;
        boolean z;
        int i3;
        InputStream inputStream2 = inputStream;
        int i4 = (this.rate * 8) / 100;
        byte[] bArr = new byte[i4];
        float[] fArr = new float[(this.rate / 100) * 2];
        int i5 = (this.rate / 100) * 2;
        float[] fArr2 = new float[i5];
        long currentTimeMillis = System.currentTimeMillis();
        long currentTimeMillis2 = System.currentTimeMillis();
        int i6 = (this.rate * 8) / 5;
        int i7 = (this.rate * 8) / 100;
        long j = 0;
        long j2 = 0;
        boolean z2 = false;
        int i8 = 0;
        while (this.running) {
            try {
                i = inputStream2.available();
            } catch (Exception e) {
                i = 0;
            }
            if (i <= 0) {
                long currentTimeMillis3 = System.currentTimeMillis();
                long j3 = j;
                if (this.silenceMs >= 10000 && currentTimeMillis3 - j3 >= 10000) {
                    try {
                        this.sock.setSoTimeout(1);
                        read = inputStream2.read();
                    } catch (SocketTimeoutException e2) {
                        try {
                            this.sock.setSoTimeout(1000);
                        } catch (Exception e3) {
                        }
                    } catch (Exception e4) {
                        try {
                            this.sock.setSoTimeout(1000);
                            return;
                        } catch (Exception e5) {
                            return;
                        }
                    } catch (Throwable th) {
                        try {
                            this.sock.setSoTimeout(1000);
                            throw th;
                        } catch (Exception e6) {
                            throw th;
                        }
                    }
                    if (read < 0) {
                        try {
                            this.sock.setSoTimeout(1000);
                            return;
                        } catch (Exception e7) {
                            return;
                        }
                    } else {
                        ((PushbackInputStream) inputStream2).unread(read);
                        this.sock.setSoTimeout(1000);
                        j3 = currentTimeMillis3;
                    }
                }
                if (currentTimeMillis3 - currentTimeMillis < 30 || currentTimeMillis3 - j2 < 10) {
                    Thread.sleep(2L);
                    j = j3;
                } else {
                    AudioTrack audioTrack = this.track;
                    if (audioTrack != null) {
                        audioTrack.write(fArr2, 0, i5, 0);
                    }
                    this.silenceMs += 10;
                    j2 = currentTimeMillis3;
                    j = j3;
                    z2 = true;
                }
            } else {
                long j4 = j;
                if (i > i6) {
                    int i9 = (i - i7) & (-4);
                    while (i9 > 0) {
                        try {
                            int read2 = inputStream2.read(bArr, 0, Math.min(i9, i4));
                            if (read2 <= 0) {
                                break;
                            }
                            i9 -= read2;
                            this.skipBytes += read2;
                        } catch (Exception e8) {
                        }
                    }
                }
                int i10 = 0;
                while (i10 < i4 && this.running) {
                    int read3 = inputStream2.read(bArr, i10, i4 - i10);
                    if (read3 <= 0) {
                        break;
                    } else {
                        i10 += read3;
                    }
                }
                if (i10 <= 0) {
                    return;
                }
                currentTimeMillis = System.currentTimeMillis();
                if (!z2 && (i3 = (int) (currentTimeMillis - currentTimeMillis2)) > this.maxGap && i3 < 2000) {
                    this.maxGap = i3;
                }
                int i11 = i4;
                this.rxBytes += i10;
                int i12 = i10 / 4;
                int i13 = 0;
                for (int i14 = 0; i14 < i12; i14++) {
                    int i15 = i14 * 4;
                    float intBitsToFloat = Float.intBitsToFloat((bArr[i15 + 3] << 24) | (bArr[i15] & 255) | ((bArr[i15 + 1] & 255) << 8) | ((bArr[i15 + 2] & 255) << 16));
                    fArr[i14] = intBitsToFloat;
                    int abs = (int) (Math.abs(intBitsToFloat) * 32767.0f);
                    if (abs > i13) {
                        i13 = abs;
                    }
                }
                this.peakLevel = i13;
                AudioTrack audioTrack2 = this.track;
                if (audioTrack2 != null) {
                    z = false;
                    int write = audioTrack2.write(fArr, 0, i12, 0);
                    if (write < 0) {
                        int i16 = i8;
                        i8 = i16 + 1;
                        if (i16 < 4) {
                            Log.w(TAG, "audio write " + write);
                        }
                        z2 = z;
                        currentTimeMillis2 = currentTimeMillis;
                        i4 = i11;
                        j = j4;
                        inputStream2 = inputStream;
                    } else {
                        i2 = i8;
                    }
                } else {
                    i2 = i8;
                    z = false;
                }
                i8 = i2;
                z2 = z;
                currentTimeMillis2 = currentTimeMillis;
                i4 = i11;
                j = j4;
                inputStream2 = inputStream;
            }
        }
    }

    /* JADX WARN: Code restructure failed: missing block: B:103:0x0121, code lost:
    
        r4 = r11;
     */
    /* JADX WARN: Code restructure failed: missing block: B:47:0x0150, code lost:
    
        r4 = r10;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    private void aacLoop(java.io.InputStream r30) throws java.lang.Exception {
        /*
            Method dump skipped, instructions count: 552
            To view this dump add '--comments-level debug' option
        */
        throw new UnsupportedOperationException("Method not decompiled: com.phonegp.app.AudioPlayer.aacLoop(java.io.InputStream):void");
    }
}
