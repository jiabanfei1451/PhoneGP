using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.IO.Pipes;
using System.Net;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Windows.Forms;
using static PhoneGP.Core.Diag;

// PhoneGP —— 手机实时看电脑画面 / 听电脑声音 / 当触摸屏操作电脑
// 视频：ddagrab 抓屏 → h264_amf 硬编 → 命名管道 → 逐帧切分 → TCP 9000 → 手机 MediaCodec
// 声音：WASAPI 回环 → ffmpeg 转 s16le → TCP 9012 → AudioHub → 9013 → 手机 AudioTrack
// 触控：TCP 9002 → WinRT InputInjector → Windows 原生触摸（多点）
namespace PhoneGP.Core
{
    public static class Cfg
    {
        public static int Port = 9000;
        public static int Fps = 60;
        public static int OutW = 1920, OutH = 1080;
        public static int Qp = 28, QpP = 30;
        public static string Codec = "hevc";   // 默认 H.265（同画质约为 H.264 的一半码率）；--codec h264 可回退
        public static bool Audio = true;
        public static string AudioMode = "pcm";   // pcm = 裸 PCM（最低延迟）/ aac = AAC 压缩（省带宽）
        public static int AudioMaxRate = 0;       // 0=自动；否则 44100/48000/96000/192000
        public static int AudioMaxKbps = 192;     // AAC 码率（128/192/256/320）
        public static string AudioDevice = "";   // 空 = 默认播放设备的回环；否则是某个端点 id（虚拟声卡就选 CABLE Output）
        public static volatile bool AudioDirty;  // 采集源改了，让看门狗把音频链重拉一遍
        public static bool Launch = false;
        public static bool InstallApk = false;          // 启动前安装 APK
        // 虚拟显示器策略：always = 不管有没有物理显示器都接一块（默认）；never = 不接；auto = 只在没有物理显示器时接
        public static string VdMode = "always";
        public static bool AutoVirtualDisplay
        {
            get { return VdMode != "never"; }
            set { VdMode = value ? "always" : "never"; }
        }
        public static string ApkPath = @"D:\PhoneGP\apk\PhoneGP.apk";
        public static bool SpeakerVirtual = false;      // 声音输出：虚拟声卡
        public static bool SettingsLoaded = false;
        public static bool FromArgs = false;            // 命令行显式传参后不再用存档覆盖
        public static string Apk = null;
        public static bool InstallOnly = false;
        public static bool NoAdb = false;
        public static bool Lan = false;
        public static string Ffmpeg = null;
        public static string Adb = null;
        public static bool Native = false;
        public static string NativeExe = null;
        public static int InputPort = 9002;
        public static int AudioSrcPort = 9012;
        public static int AudioSinkPort = 9013;
        public static int SyncPort = 9004;
        public static int LatencyPort = 9014;
        public static bool DrawMouse = true;
        public static bool ForceCpu = false;      // 直接以 CPU 编码启动
        public static bool IgpuAvailable = false; // 探测结果：有没有 Intel 核显可用
        public static string IgpuName = null;
        public static bool PreferIgpu = true;     // 兜底时优先用核显（QSV），没有就 CPU
        public static bool AutoEnc = true;        // 独显太忙时自动切 CPU 编码
        public static int GpuHot = 85;            // 超过这个占用就算忙
        public static int GpuCool = 45;           // 低于这个占用持续一会儿再切回硬编
        public static string AppDir;
        public static string PipeName = "phonegp_native";
        public static string Package = "com.phonegp.app";
        public static string Activity = "com.phonegp.app.MainActivity";
        // 连接方式：auto = USB 优先、没有 USB 再走无线；usb = 只走 USB；wireless = 只走无线
        public static string LinkMode = "auto";
        // 无线调试地址 host:port；空 = 没配无线
        public static string Wireless = "";

        public static string SettingsFile
        {
            get
            {
                if (SettingsOverride != null) return SettingsOverride;
                return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData),
                    "PhoneGP", "settings.ini");
            }
        }

        /// <summary>SYSTEM 身份的登录界面采集进程用它去读某个用户的存档。</summary>
        public static string SettingsOverride = null;

        /// <summary>读取上次保存的全部开关/参数（先加载，再用命令行覆盖）。</summary>
        public static void LoadSettings()
        {
            try
            {
                SettingsLoaded = true;
                if (!File.Exists(SettingsFile)) return;
                foreach (string raw in File.ReadAllLines(SettingsFile))
                {
                    string l = raw.Trim();
                    int eq = l.IndexOf('=');
                    if (eq <= 0) continue;
                    string k = l.Substring(0, eq).Trim().ToLowerInvariant();
                    string v = l.Substring(eq + 1).Trim();
                    switch (k)
                    {
                        case "mode": if (v == "auto" || v == "usb" || v == "wireless") LinkMode = v; break;
                        case "wireless": Wireless = v; break;
                        case "fps": Fps = Math.Max(10, Math.Min(240, I(v, Fps))); break;
                        case "qp": Qp = Math.Max(1, Math.Min(51, I(v, Qp))); QpP = Math.Min(51, Qp + 2); break;
                        case "codec": if (v == "h264" || v == "hevc") Codec = v; break;
                        case "audio": Audio = B(v, Audio); break;
                        case "audio_mode": if (v == "pcm" || v == "aac") AudioMode = v; break;
                        case "audio_rate": AudioMaxRate = I(v, AudioMaxRate); break;
                        case "audio_kbps": AudioMaxKbps = I(v, AudioMaxKbps); break;
                        case "audio_device": AudioDevice = v; break;
                        case "native": Native = B(v, Native); break;
                        case "auto_enc": AutoEnc = B(v, AutoEnc); break;
                        case "prefer_igpu": PreferIgpu = B(v, PreferIgpu); break;
                        case "draw_mouse": DrawMouse = B(v, DrawMouse); break;
                        case "launch": Launch = B(v, Launch); break;
                        case "install": InstallApk = B(v, InstallApk); break;
                        case "virtual_display": VdMode = B(v, true) ? "always" : "never"; break;
                        case "virtual_display_mode": if (v == "always" || v == "never" || v == "auto") VdMode = v; break;
                        case "ffmpeg": Ffmpeg = v; break;
                        case "adb": Adb = v; break;
                        case "apk": ApkPath = v; break;
                        case "gpu_hot": GpuHot = Math.Max(10, Math.Min(99, I(v, GpuHot))); break;
                        case "gpu_cool": GpuCool = Math.Max(5, Math.Min(95, I(v, GpuCool))); break;
                        case "speaker_virtual": SpeakerVirtual = B(v, SpeakerVirtual); break;
                    }
                }
            }
            catch { }
        }

        static int I(string s, int def) { int x; return int.TryParse(s, out x) ? x : def; }
        static bool B(string s, bool def)
        {
            s = (s ?? "").Trim().ToLowerInvariant();
            if (s == "1" || s == "true" || s == "on") return true;
            if (s == "0" || s == "false" || s == "off") return false;
            return def;
        }

        public static void SaveSettings()
        {
            try
            {
                string dir = Path.GetDirectoryName(SettingsFile);
                if (!Directory.Exists(dir)) Directory.CreateDirectory(dir);
                var sb = new StringBuilder();
                void W(string k, string v) { sb.Append(k).Append('=').AppendLine(v ?? ""); }
                W("mode", LinkMode);
                W("wireless", Wireless);
                W("fps", Fps.ToString());
                W("qp", Qp.ToString());
                W("codec", Codec);
                W("audio", Audio ? "1" : "0");
                W("audio_mode", AudioMode);
                W("audio_rate", AudioMaxRate.ToString());
                W("audio_kbps", AudioMaxKbps.ToString());
                W("audio_device", AudioDevice);
                W("native", Native ? "1" : "0");
                W("auto_enc", AutoEnc ? "1" : "0");
                W("prefer_igpu", PreferIgpu ? "1" : "0");
                W("draw_mouse", DrawMouse ? "1" : "0");
                W("launch", Launch ? "1" : "0");
                W("install", InstallApk ? "1" : "0");
                W("virtual_display", VdMode == "never" ? "0" : "1");
                W("virtual_display_mode", VdMode);
                W("ffmpeg", Ffmpeg);
                W("adb", Adb);
                W("apk", ApkPath);
                W("gpu_hot", GpuHot.ToString());
                W("gpu_cool", GpuCool.ToString());
                W("speaker_virtual", SpeakerVirtual ? "1" : "0");
                File.WriteAllText(SettingsFile, sb.ToString());
            }
            catch { }
        }
    }

    public static class Engine
    {
        static FfmpegRunner runner;
        static NalRelay relay;
        static VideoServer server;
        static AudioHub hub;
        internal static AudioHub CurrentHub { get { return hub; } }
        static InputServer input;
        static SyncServer sync;
        static LatencyServer latency;
        static Thread supThread;
        static volatile bool supRun = true;
        static string _adbState = "";

        public static volatile bool Running;
        public static event Action<StatSnapshot> StatsChanged;
        public static StatSnapshot Stats = new StatSnapshot();

        /// <summary>探测显卡/核显，UI 启动前也该调一次。</summary>
        public static void ProbeHardware()
        {
            try
            {
                var ig = HardwareProbe.IntelIgpu;
                Cfg.IgpuAvailable = ig != null;
                Cfg.IgpuName = ig == null ? null : ig.Name;
            }
            catch { Cfg.IgpuAvailable = false; Cfg.IgpuName = null; }
        }

        public static double ReadGpu()
        {
            try { return GpuMonitor.Read(); } catch { return -1; }
        }

        public static string HardwareSummary()
        {
            try { return HardwareProbe.Summary(); } catch { return ""; }
        }

        public static void Start()
        {
            Running = true;
            Cfg.AppDir = AppDomain.CurrentDomain.BaseDirectory.TrimEnd('\\');
            if (!Cfg.FromArgs && !Cfg.SettingsLoaded) Cfg.LoadSettings();
            if (Cfg.Ffmpeg == null) Cfg.Ffmpeg = FindTool("ffmpeg.exe", "ffmpeg");
            if (Cfg.Adb == null) Cfg.Adb = FindTool("adb.exe", "adb");
            if (Cfg.Native && Cfg.NativeExe == null)
            {
                string p = Path.Combine(Cfg.AppDir, "PGEncoder.exe");
                if (File.Exists(p)) Cfg.NativeExe = p;
                else if (File.Exists(@"D:\PhoneGP\native\PGEncoder.exe")) Cfg.NativeExe = @"D:\PhoneGP\native\PGEncoder.exe";
            }
            if (Cfg.Native) Say("编码   : 原生 PGEncoder（DXGI 抓屏 + GPU NV12 + AMF 直通）" + (Cfg.NativeExe == null ? " [未找到 PGEncoder.exe]" : ""));

            Say("ffmpeg : " + (Cfg.Ffmpeg ?? "找不到"));
            Say("adb    : " + (Cfg.Adb ?? "找不到"));
            Say("连接   : " + (Cfg.LinkMode == "usb" ? "只走 USB" : Cfg.LinkMode == "wireless" ? "只走无线" : "自动（USB 优先）")
                + (Cfg.Wireless.Length > 0 ? "  无线 " + Cfg.Wireless : "  未配置无线"));
            try
            {
                ProbeHardware();
                var ig = HardwareProbe.IntelIgpu;
                Say("显卡   : " + HardwareProbe.Summary());
                Say(Cfg.IgpuAvailable
                    ? "核显   : 检测到 " + ig.Name + "（独显忙时可切 QSV 编码）"
                    : "核显   : 未检测到 Intel 核显（BIOS 未开启或没装驱动）→ 兜底只用 CPU");
            }
            catch (Exception ex) { Say("显卡探测失败: " + ex.Message); }

            if (Cfg.Ffmpeg == null && (Cfg.Audio || !Cfg.Native)) { Say("缺少 ffmpeg.exe，放到 tools\\ffmpeg\\ 下"); Running = false; return; }

            if (!Cfg.NoAdb)
            {
                if (Cfg.Apk != null && File.Exists(Cfg.Apk))
                {
                    string devState;
                    if (!Adb.EnsureDevice(Cfg.Adb, out devState))
                    {
                        Say("跳过安装 APK：设备未连接（" + devState + "）");
                    }
                    else
                    {
                        Say("安装 APK: " + Cfg.Apk);
                        // adb install 在这台机器/无线链路上会整段挂起；改成 push + pm install，并给足超时
                        string remote = "/data/local/tmp/phonegp_install.apk";
                        string push = Adb.RunDev(Cfg.Adb, "push \"" + Cfg.Apk + "\" " + remote, 120000);
                        Say("  push: " + (push.Length > 0 ? push.Replace("\r", " ").Replace("\n", " ") : "无输出"));
                        string ins = Adb.RunDev(Cfg.Adb, "shell pm install -r -t " + remote, 180000);
                        Say("  install: " + (ins.Length > 0 ? ins.Trim() : "无输出"));
                        Adb.RunDev(Cfg.Adb, "shell pm enable --user 0 " + Cfg.Package);
                    }
                }
                SetupReverse();
            }

            // 先清掉上次被强杀/异常退出留下的虚拟屏（叠了好几块的也一起收掉）
            if (Cfg.VdMode == "never" || DisplaySetup.VirtualMonitorDevices() > 1)
            {
                string cl = DisplaySetup.CleanupStale();
                if (!cl.StartsWith("没有")) Say("显示器 : " + cl);
            }

            // 虚拟显示器策略：always = 不管有没有物理显示器都接一块；auto = 只在没有物理显示器时接；never = 不接
            if (Cfg.VdMode == "always")
            {
                if (DisplaySetup.HasMonitorDevice())
                    Say("显示器 : 已有物理显示器，按设置仍接一块虚拟屏（虚拟显示器 = 总是创建）");
                else
                    Say("显示器 : 没检测到显示器，按设置接一块虚拟屏…");
                Say("显示器 : " + DisplaySetup.Ensure(12000, true));
            }
            else if (Cfg.VdMode == "auto" && !DisplaySetup.HasMonitorDevice())
            {
                Say("显示器 : 没检测到显示器，尝试接入虚拟显示器…");
                Say("显示器 : " + DisplaySetup.Ensure(12000));
            }
            Screen screen = Screen.PrimaryScreen;
            if (screen == null)
            {
                Say("显示器 : 仍然没有可用显示器，无法采集。插上显示器，或在 GameViewer / usbmmidd 里开一块虚拟屏再开始。");
                Running = false;
                return;
            }
            Say("采集   : 0,0 " + screen.Bounds.Width + "x" + screen.Bounds.Height);
            Say("输出   : " + Cfg.OutW + "x" + Cfg.OutH + " @ " + Cfg.Fps + "fps");
            if (Cfg.Audio) Say("音频   : WASAPI 回环 → 裸 PCM 48k 立体声");

            // 清理上次异常退出残留的编码器。每个 PGEncoder 独占一个 DXGI Duplication 会话，
            // 累计到 4 个后新实例会拿到 0x887A0022（NOT_CURRENTLY_AVAILABLE），画面掉到 30fps。
            try
            {
                var stale = Process.GetProcessesByName("PGEncoder");
                foreach (var sp in stale) { try { sp.Kill(true); } catch { } }
                if (stale.Length > 0) Say("清理残留编码器 " + stale.Length + " 个");
            }
            catch { }

            relay = new NalRelay(Cfg.PipeName, Cfg.Native);
            Program2.Relay = relay;
            relay.Start();
            server = new VideoServer(Cfg.Port, relay);
            server.Start();

            if (Cfg.Audio)
            {
                hub = new AudioHub(Cfg.AudioSrcPort, Cfg.AudioSinkPort);
                hub.Start();
            }

            input = new InputServer(Cfg.InputPort);
            input.Start();

            sync = new SyncServer(Cfg.SyncPort);
            sync.Start();

            latency = new LatencyServer(Cfg.LatencyPort);
            latency.Start();

            runner = new FfmpegRunner(screen);
            if (hub != null) hub.RateChanged += runner.OnAudioRateChanged;
            runner.Start();

            if (Cfg.AutoEnc)
            {
                Say("兜底   : 出帧率掉到目标值 55% 以下自动降档（GPU→QSV→CPU），恢复后再切回硬编");
                supThread = new Thread(delegate() { EncSupervisor(runner); });
                supThread.IsBackground = true;
                supThread.Name = "encsup";
                supThread.Start();
            }

            if (Cfg.Launch && !Cfg.NoAdb) LaunchApp();

            Say("");
            Say(">>> 手机端打开「手机看电脑」即可看到画面");
            Say("");

            StatusLoop();

            supRun = false;
            runner.Stop();
            if (hub != null) hub.Stop();
            if (input != null) input.Stop();
            if (sync != null) sync.Stop();
            if (latency != null) latency.Stop();
            server.Stop();
            relay.Stop();
            Thread.Sleep(200);
        }

        // 按"真实出帧率"兜底，而不是按独显 3D 占用（AMF 编码本身也会被算进 GPU 占用，按占用判断会误切到 CPU）
        static void EncSupervisor(FfmpegRunner runner)
        {
            int lastFrames = relay.FrameCount;
            DateTime last = DateTime.UtcNow;
            DateTime warm = DateTime.UtcNow;
            int lowTicks = 0, okTicks = 0;

            while (supRun && Running)
            {
                Thread.Sleep(1500);
                int frames = relay.FrameCount;
                DateTime now = DateTime.UtcNow;
                double sec = (now - last).TotalSeconds;
                last = now;
                if (sec < 0.5) continue;
                int fps = (int)Math.Round((frames - lastFrames) / sec);
                lastFrames = frames;
                if ((now - warm).TotalSeconds < 6) continue;     // 启动抖动期不管

                int target = Cfg.Fps;
                if (fps < target * 55 / 100)
                {
                    lowTicks++;
                    okTicks = 0;
                    if (lowTicks >= 3)
                    {
                        lowTicks = 0;
                        int next = runner.Mode == 0 ? (FfmpegRunner.QsvOk ? 1 : 2)
                                 : runner.Mode == 1 ? 2 : -1;
                        if (next >= 0)
                        {
                            Say("出帧 " + fps + "/" + target + " 不够 → 换" + (next == 1 ? "核显 QSV" : " CPU") + " 编码");
                            runner.SwitchTo(next);
                            warm = DateTime.UtcNow;
                        }
                    }
                }
                else
                {
                    lowTicks = 0;
                    if (++okTicks >= 40 && runner.Mode != 0 && FfmpegRunner.AmfOk)
                    {
                        okTicks = 0;
                        Say("出帧稳定 " + fps + "/" + target + " → 切回 GPU 硬编");
                        runner.SwitchTo(0);
                        warm = DateTime.UtcNow;
                    }
                }
            }
        }

        static void StatusLoop()
        {
            long lastBytes = 0;
            int lastFrames = 0;
            int noClientTicks = 0;
            int adbTicks = 0;
            bool vdTried = false;
            DateTime last = DateTime.UtcNow;
            Thread.Sleep(1200);

            while (Running)
            {
                Thread.Sleep(2000);
                DateTime now = DateTime.UtcNow;
                double sec = (now - last).TotalSeconds;
                last = now;
                if (sec < 0.3) sec = 0.3;

                long bytes = server.SentBytes;
                int frames = relay.FrameCount;
                int fpsNow = (int)Math.Round((frames - lastFrames) / sec);
                lastFrames = frames;
                long kbps = (long)((bytes - lastBytes) * 8 / sec / 1000);
                lastBytes = bytes;

                LatencyServer.Snapshot lat = LatencyServer.Current;
                Stats = new StatSnapshot
                {
                    Clients = server.ClientCount,
                    Fps = fpsNow,
                    Kbps = (int)kbps,
                    Dropped = server.DroppedCount,
                    Link = relay.Status,
                    AudioKbps = hub != null ? (int)hub.Kbps : 0,
                    AudioRate = hub != null ? hub.NegotiatedRate : 0,
                    AudioMode = hub != null ? hub.NegotiatedMode : "",
                    Stalled = relay.StalledSeconds,
                    TotalMb = bytes / 1048576.0,
                    PhoneE2eMs = lat.E2eMs,
                    PhoneNetMs = lat.NetMs,
                    PhoneDecMs = lat.DecMs,
                    PhoneRttMs = lat.PhoneRttMs,
                    PhoneFps = lat.Fps,
                    PhoneDrop = lat.Drop,
                    LatRttMs = lat.PcRttMs,
                    QueueMs = server.QueueMs,
                    PhoneAlive = LatencyServer.PhoneAlive
                };
                var sh = StatsChanged;
                if (sh != null) { try { sh(Stats); } catch { } }
                string latTxt = LatencyServer.PhoneAlive
                    ? "  延迟 端到端 " + lat.E2eMs + "ms(网" + lat.NetMs + " 解" + lat.DecMs + ")  手机RTT " + lat.PhoneRttMs + "ms  PC-RTT " + lat.PcRttMs + "ms  队列 " + server.QueueMs + "ms"
                    : "  延迟 队列 " + server.QueueMs + "ms  PC-RTT " + (lat.PcRttMs > 0 ? lat.PcRttMs + "ms" : "—");
                Say("[" + now.ToLocalTime().ToString("HH:mm:ss") + "] 客户端 " + server.ClientCount +
                    "  发送 " + (bytes / 1048576.0).ToString("F2") + " MB  " + fpsNow + " fps  " +
                    relay.Status + "  丢帧 " + server.DroppedCount + "  " + kbps + "kbps" +
                    (hub != null ? "  ♪ " + hub.Kbps + "kbps" : "") + latTxt);

                // 手机连上了但机器上没有显示器（headless）→ 这时候才接虚拟显示器，接上后重绑采集
                if (Cfg.VdMode != "never" && !vdTried && server.ClientCount > 0 && DisplaySetup.MonitorCount() == 0)
                {
                    vdTried = true;
                    Say("显示器 : 手机已连接但一块屏都看不到，尝试接入虚拟显示器…");
                    string vdMsg = DisplaySetup.Ensure(15000, Cfg.VdMode == "always");
                    Say("显示器 : " + vdMsg);
                    if (DisplaySetup.MonitorCount() > 0)
                    {
                        Screen ns = Screen.PrimaryScreen;
                        if (ns != null && runner != null)
                        {
                            Say("采集   : 重新绑定到 0,0 " + ns.Bounds.Width + "x" + ns.Bounds.Height);
                            runner.Restart(ns);
                        }
                    }
                }

                // adb 掉线/USB 抽风时自动重启 adb 服务并补 reverse；没客户端时也顺手补
                if (!Cfg.NoAdb)
                {
                    if (++adbTicks >= 5)
                    {
                        adbTicks = 0;
                        if (!Adb.HasDevice(Cfg.Adb) || !ReverseIntact()) SetupReverse();
                    }
                    if (server.ClientCount == 0)
                    {
                        if (++noClientTicks >= 2)
                        {
                            noClientTicks = 0;
                            if (!ReverseIntact()) SetupReverse();
                        }
                    }
                    else noClientTicks = 0;
                }

                // 看门狗：手机在看、管道却 3 秒没出帧 → 编码器大概率挂了（AMF 会话丢失 / 独占全屏切走 / 进程崩了）
                // 重启它；连续多次没画面会逐级降级（原生 → ffmpeg AMF → CPU）
                if (server.ClientCount > 0 && relay.StalledSeconds > 5.0 && runner != null)
                {
                    runner.Kick("管道 " + relay.StalledSeconds.ToString("F1") + " 秒没有新帧");
                }
                else if (runner != null && runner.VideoDead)
                {
                    runner.Kick("编码器进程不在了");
                }
                else if (runner != null && relay.StalledSeconds < 1.0)
                {
                    runner.MarkHealthy();
                }
                runner.EnsureAudio();
            }
        }

        static bool BadAdb(string s)
        {
            return s.Contains("error") || s.Contains("超时") || s.Contains("失败") || s.Contains("not found");
        }

        static bool ReverseIntact()
        {
            if (Cfg.Adb == null) return false;
            string o = Adb.RunDev(Cfg.Adb, "reverse --list", 4000);
            if (BadAdb(o)) return false;
            var need = new List<string>();
            need.Add("tcp:" + Cfg.Port + " tcp:" + Cfg.Port);
            if (Cfg.Audio) need.Add("tcp:9001 tcp:" + Cfg.AudioSinkPort);
            need.Add("tcp:" + Cfg.InputPort + " tcp:" + Cfg.InputPort);
            need.Add("tcp:" + Cfg.SyncPort + " tcp:" + Cfg.SyncPort);
            need.Add("tcp:" + Cfg.LatencyPort + " tcp:" + Cfg.LatencyPort);
            foreach (string s in need) if (!o.Contains(s)) return false;
            return true;
        }

        static bool SetupReverse()
        {
            if (Cfg.Adb == null) return false;
            if (!Adb.EnsureDevice(Cfg.Adb, out string st))
            {
                if (_adbState != st) { Say("adb  : " + st + "，稍后自动重试"); _adbState = st; }
                return false;
            }
            if (_adbState != "ready") { Say("adb  : 设备已连接，重建端口转发"); _adbState = "ready"; }

            string[] rs = new string[5];
            int n = 0;
            rs[n++] = Adb.RunDev(Cfg.Adb, "reverse tcp:" + Cfg.Port + " tcp:" + Cfg.Port).Trim();
            if (Cfg.Audio)
                rs[n++] = Adb.RunDev(Cfg.Adb, "reverse tcp:9001 tcp:" + Cfg.AudioSinkPort).Trim();
            rs[n++] = Adb.RunDev(Cfg.Adb, "reverse tcp:" + Cfg.InputPort + " tcp:" + Cfg.InputPort).Trim();
            rs[n++] = Adb.RunDev(Cfg.Adb, "reverse tcp:" + Cfg.SyncPort + " tcp:" + Cfg.SyncPort).Trim();
            rs[n++] = Adb.RunDev(Cfg.Adb, "reverse tcp:" + Cfg.LatencyPort + " tcp:" + Cfg.LatencyPort).Trim();

            bool ok = true;
            for (int i = 0; i < n; i++) if (BadAdb(rs[i])) ok = false;
            if (!ok)
            {
                Say("adb  : 端口转发失败 → " + string.Join(" | ", rs));
                _adbState = "reverse-fail";
            }
            else
            {
                Say("adb  : 端口转发就绪 (" + Cfg.Port + "/9001/" + Cfg.InputPort + "/" + Cfg.SyncPort + "/" + Cfg.LatencyPort + ")");
            }
            return ok;
        }

        static void LaunchApp()
        {
            // 必须带 -S（先 force-stop 再启动）：安卓上对已存在的 ViewerActivity
            // 只做「intent 直达」不会 resume，会卡在“顶上是它、实际显示 MainActivity”
            // 的鬼状态，表现就是手机不进画面、PC 侧 0fps。
            string cmd = "shell am start -S -n " + Cfg.Package + "/.ViewerActivity"
                + " --es host 127.0.0.1 --ei port " + Cfg.Port
                + " --ei fps " + Cfg.Fps + " --ei qp " + Cfg.Qp
                + " --ez touch true --ez audio " + (Cfg.Audio ? "true" : "false");
            Say("启动 App: " + Adb.RunDev(Cfg.Adb, cmd).Trim());
        }

        static void PrintHelp()
        {
            Say("用法: PhoneGP.exe [选项]");
            Say("  --port 9000       视频端口");
            Say("  --fps 60          帧率");
            Say("  --size 1920x1080  输出分辨率");
            Say("  --qp 22           I 帧 QP（P 帧自动 +2）");
            Say("  --codec h264      h264 / hevc");
            Say("  --apk 路径        启动前安装 APK");
            Say("  --launch          自动打开手机 App");
            Say("  --no-adb          不执行 adb reverse");
            Say("  --no-audio        关声音");
            Say("  --ffmpeg 路径     指定 ffmpeg.exe");
            Say("  --adb 路径        指定 adb.exe");
            Say("  --wireless IP:端口 无线调试地址（自动 connect 重连）");
            Say("  --link auto|usb|wireless  连接方式（默认 auto：USB 优先）");
            Say("  --install 路径    只安装 APK 后退出");
        }

        static void ParseArgs(string[] args)
        {
            Cfg.FromArgs = true;
            for (int i = 0; i < args.Length; i++)
            {
                string a = args[i];
                switch (a)
                {
                    case "--port": Cfg.Port = int.Parse(args[++i]); break;
                    case "--fps": Cfg.Fps = int.Parse(args[++i]); break;
                    case "--size":
                        {
                            string[] wh = args[++i].Split('x');
                            Cfg.OutW = int.Parse(wh[0]); Cfg.OutH = int.Parse(wh[1]);
                        }
                        break;
                    case "--qp": Cfg.Qp = Math.Max(1, int.Parse(args[++i])); Cfg.QpP = Cfg.Qp + 2; break;
                    case "--codec": Cfg.Codec = args[++i].ToLower(); break;
                    case "--apk": Cfg.Apk = args[++i]; break;
                    case "--launch": Cfg.Launch = true; break;
                    case "--no-adb": Cfg.NoAdb = true; break;
                    case "--lan": Cfg.Lan = true; break;
                    case "--no-audio": Cfg.Audio = false; break;
                    case "--audio-mode": Cfg.AudioMode = args[++i].ToLower(); break;
                    case "--audio-kbps": Cfg.AudioMaxKbps = int.Parse(args[++i]); break;
                    case "--audio-rate": Cfg.AudioMaxRate = int.Parse(args[++i]); break;
                    case "--ffmpeg": Cfg.Ffmpeg = args[++i]; break;
                    case "--native": Cfg.Native = true; break;
                    case "--encoder": Cfg.NativeExe = args[++i]; break;
                    case "--adb": Cfg.Adb = args[++i]; break;
                    case "--wireless": Cfg.Wireless = args[++i].Trim(); break;
                    case "--link": Cfg.LinkMode = args[++i].Trim().ToLowerInvariant(); break;
                    case "--install": Cfg.Apk = args[++i]; Cfg.InstallOnly = true; break;
                    case "--no-mouse": Cfg.DrawMouse = false; break;
                    default: throw new Exception("未知参数 " + a);
                }
            }
        }

        /// <summary>运行中热切换音频：模式 / 最大采样率 / 最大码率</summary>
        public static void ApplyAudio()
        {
            FfmpegRunner r = runner;
            if (r != null) r.ApplyAudioSettings();
        }

        static string FindTool(string exeName, string bareName)
        {
            List<string> cands = new List<string>();
            string dir = Cfg.AppDir;
            for (int i = 0; i < 4 && dir != null; i++)
            {
                cands.Add(Path.Combine(dir, "tools\\" + bareName + "\\" + exeName));
                cands.Add(Path.Combine(dir, exeName));
                DirectoryInfo parent = Directory.GetParent(dir);
                dir = parent == null ? null : parent.FullName;
            }
            if (bareName == "adb")
            {
                cands.Add(@"D:\Tool\AndroidSDK\SDK\platform-tools\adb.exe");
                cands.Add(@"C:\Android\platform-tools\adb.exe");
            }
            foreach (string c in cands)
                if (File.Exists(c)) return Path.GetFullPath(c);
            return null;
        }
    }

    // ==================== ffmpeg 采集 ====================
    internal class FfmpegRunner
    {
        readonly Screen _screen;
        Process _video;
        Process _audio;
        WasapiLoopback _cap;
        volatile bool _run = true;
        readonly object _lock = new object();
        public volatile int Mode = 0;   // 0=GPU硬编 1=核显QSV 2=CPU
        public bool CpuMode { get { return Mode != 0; } }
        public volatile string SrcKind = "ddagrab";   // 抓屏源：ddagrab（桌面复制）/ gdigrab（GDI，核显或无头时兜底）
        bool _amd = true;

        // 编码器真实可用性（不是猜的：拿 ffmpeg 编 6 帧看返回码）
        public static bool AmfOk, QsvOk;
        static bool _probed;
        static readonly object _probeLock = new object();

        public static void ProbeEncoders()
        {
            lock (_probeLock)
            {
                if (_probed) return;
                _probed = true;
                AmfOk = ProbeEnc("hevc_amf");
                QsvOk = ProbeEnc("hevc_qsv");
            }
        }

        static bool ProbeEnc(string enc)
        {
            try
            {
                if (Cfg.Ffmpeg == null) return false;
                var psi = new ProcessStartInfo(Cfg.Ffmpeg,
                    "-hide_banner -loglevel error -f lavfi -i color=c=black:s=256x144:r=30:d=0.2 -c:v " + enc + " -f null -")
                {
                    UseShellExecute = false, CreateNoWindow = true,
                    RedirectStandardError = true, RedirectStandardOutput = true
                };
                using (var p = Process.Start(psi))
                {
                    p.StandardError.ReadToEnd();
                    p.WaitForExit(8000);
                    return p.HasExited && p.ExitCode == 0;
                }
            }
            catch { return false; }
        }

        public FfmpegRunner(Screen screen)
        {
            _screen = screen;
            try
            {
                _amd = false;
                foreach (var a in HardwareProbe.Adapters) if (a.IsAmd) { _amd = true; break; }
            }
            catch { _amd = true; }
        }

        /// <summary>抓一帧 ddagrab，看是不是全黑（核显/没有真实输出的机器上 ddagrab 会返回黑屏）。</summary>
        string DetectSource()
        {
            try
            {
                if (Cfg.Ffmpeg == null) return "ddagrab";
                var psi = new ProcessStartInfo(Cfg.Ffmpeg,
                    "-hide_banner -loglevel error -f lavfi -i \"ddagrab=0:framerate=30\" -frames:v 1 " +
                    "-vf \"hwdownload,format=bgra,scale=32:18,format=gray\" -f rawvideo pipe:1")
                {
                    UseShellExecute = false, CreateNoWindow = true,
                    RedirectStandardOutput = true, RedirectStandardError = true
                };
                using (var p = Process.Start(psi))
                {
                    var buf = new byte[576];
                    int read = 0;
                    var l = new Thread(delegate ()
                    {
                        try { while (p.StandardError.ReadLine() != null) { } } catch { }
                    });
                    l.IsBackground = true; l.Start();
                    while (read < 576)
                    {
                        int n = p.StandardOutput.BaseStream.Read(buf, read, 576 - read);
                        if (n <= 0) break;
                        read += n;
                    }
                    try { p.WaitForExit(8000); } catch { }
                    if (read < 576) return "ddagrab";
                    long sum = 0;
                    for (int i = 0; i < 576; i++) sum += buf[i];
                    double avg = sum / 576.0;
                    return avg < 3.0 ? "gdigrab" : "ddagrab";
                }
            }
            catch { return "ddagrab"; }
        }

        public void Start()
        {
            SrcKind = DetectSource();
            if (SrcKind == "gdigrab")
                Say("采集源 : ddagrab 抓到全黑（核显/无头机器常见）→ 自动改用 GDI 抓屏兜底");
            if (Cfg.ForceCpu) Mode = 2;
            else { ProbeEncoders(); if (AmfOk) Mode = 0; else if (QsvOk) Mode = 1; else Mode = 2; }
            if (Mode == 2) CpuCodecFallback();
            Say("编码能力: AMF=" + (AmfOk ? "可用" : "不可用") + " QSV=" + (QsvOk ? "可用" : "不可用")
                + " → " + (Mode == 0 ? "GPU 硬编" : Mode == 1 ? "核显 QSV" : "CPU 软编（已降为 H.264）"));
            Video();
            if (Cfg.Audio) Audio();
        }

        /// <summary>热切换编码器：0=GPU硬编 1=核显QSV 2=CPU。</summary>
        public void SwitchTo(int mode)
        {
            if (mode == 0 && !AmfOk) mode = QsvOk ? 1 : 2;
            if (mode == 1 && !QsvOk) mode = AmfOk ? 0 : 2;
            if (mode == 2) CpuCodecFallback();
            if (Mode == mode) return;
            lock (_lock)
            {
                try { if (_video != null && !_video.HasExited) _video.Kill(); } catch { }
                try { if (_video != null) _video.Dispose(); } catch { }
                _video = null;
                Mode = mode;
                Thread.Sleep(300);
                VideoCore(mode);
                Say("编码切换: " + (mode == 1 ? "核显 QSV —— 独显太忙，改走 Intel 核显"
                     : mode == 2 ? "CPU (libx264) —— 独显太忙，先保证不卡"
                     : "GPU (硬件编码) —— 独显空闲，切回硬编"));
            }
        }

        /// <summary>退到 CPU 时把编码格式降成 H.264，否则 4 核跑 1080p60 x265 会拖死整机。</summary>
        void CpuCodecFallback()
        {
            if (Cfg.Codec == "hevc")
            {
                Cfg.Codec = "h264";
                Say("编码   : CPU 软编下 H.265 带不动 1080p60 → 本次改用 H.264");
            }
        }

        /// <summary>抓屏输入段：桌面复制（ddagrab）或 GDI 抓屏（无真实输出时兜底）。</summary>
        string SrcArgs(Screen s)
        {
            if (SrcKind == "gdigrab")
            {
                var b = s == null ? Screen.PrimaryScreen.Bounds : s.Bounds;
                return "-f gdigrab -framerate " + Cfg.Fps
                     + " -offset_x " + b.X + " -offset_y " + b.Y + " -video_size " + b.Width + "x" + b.Height
                     + " -draw_mouse " + (Cfg.DrawMouse ? "1" : "0") + " -i desktop";
            }
            return "-f lavfi -i ddagrab=0:framerate=" + Cfg.Fps + ":draw_mouse=" + (Cfg.DrawMouse ? "1" : "0");
        }

        /// <summary>颜色转换段：ddagrab 是 D3D11 帧要先 hwdownload；gdigrab 已经是内存帧。</summary>
        string VfArgs(bool nv12)
        {
            if (SrcKind == "gdigrab") return nv12 ? "-vf \"format=nv12\"" : "";
            return nv12 ? "-vf \"hwdownload,format=bgra,format=nv12\"" : "-vf \"hwdownload,format=bgra\"";
        }

        string QsvArgs(Screen s)
        {
            bool hevc = Cfg.Codec == "hevc";
            StringBuilder sb = new StringBuilder();
            sb.Append("-hide_banner -loglevel warning -nostats -nostdin ");
            sb.Append(SrcArgs(s));
            sb.Append(" ");
            sb.Append(VfArgs(true));
            sb.Append(" -c:v " + (hevc ? "hevc_qsv" : "h264_qsv") + " -preset veryfast -async_depth 1 -global_quality " + Cfg.Qp);
            sb.Append(" -g " + (Cfg.Fps * 3));
            sb.Append(" -pix_fmt nv12");
            sb.Append(" -bsf:v " + (hevc ? "hevc_metadata=aud=insert" : "h264_metadata=aud=insert"));
            sb.Append(" -f " + (hevc ? "hevc" : "h264") + " -y");
            sb.Append(" \\\\.\\pipe\\" + Cfg.PipeName);
            return sb.ToString();
        }

        string CpuArgs(Screen s)
        {
            // CPU 软编固定用 H.264 ultrafast：同样 4 核，x264 比 x265 快 2~3 倍，
            // i5-6500 上 1080p60 x265 会把整机 CPU 吃满（表现为全局莫名卡顿）
            bool hevc = false;
            StringBuilder sb = new StringBuilder();
            sb.Append("-hide_banner -loglevel warning -nostats -nostdin ");
            sb.Append(SrcArgs(s));
            sb.Append(" ");
            sb.Append(VfArgs(false));
            sb.Append(" -c:v libx264 -preset ultrafast -tune zerolatency -threads 4 -qp " + Cfg.Qp);
            sb.Append(" -g " + (Cfg.Fps * 2));
            sb.Append(" -pix_fmt yuv420p");
            sb.Append(" -bsf:v " + (hevc ? "hevc_metadata=aud=insert" : "h264_metadata=aud=insert"));
            sb.Append(" -f " + (hevc ? "hevc" : "h264") + " -y");
            sb.Append(" \\\\.\\pipe\\" + Cfg.PipeName);
            return sb.ToString();
        }

        string VideoArgs(Screen s)
        {
            string enc = Cfg.Codec == "hevc" ? "hevc_amf" : "h264_amf";
            StringBuilder sb = new StringBuilder();
            sb.Append("-hide_banner -loglevel warning -nostats -nostdin ");
            sb.Append(SrcArgs(s));
            sb.Append(" ");
            sb.Append(VfArgs(true));
            sb.Append(" -c:v " + enc);
            sb.Append(" -usage ultralowlatency -quality balanced -vbaq 1");
            sb.Append(" -rc cqp -qp_i " + Cfg.Qp + " -qp_p " + Cfg.QpP);
            sb.Append(" -g " + Cfg.Fps);
            sb.Append(" -pix_fmt nv12");
            sb.Append(" -bsf:v " + (Cfg.Codec == "hevc" ? "hevc_metadata=aud=insert" : "h264_metadata=aud=insert"));
            sb.Append(" -f " + (Cfg.Codec == "hevc" ? "hevc" : "h264") + " -y");
            sb.Append(" \\\\.\\pipe\\" + Cfg.PipeName);
            return sb.ToString();
        }

        void Video() { lock (_lock) { VideoCore(Mode); } }

        void VideoCore(int mode)
        {
            lock (_lock)
            {
                try
                {
                    if (mode == 0 && Cfg.Native && Cfg.NativeExe != null && SrcKind != "gdigrab" && AmfOk)
                    {
                        if (Program2.Relay != null) Program2.Relay.Native = true;    // PGEncoder：长度前缀分帧
                        string nargs = "--pipe \"" + Cfg.PipeName + "\" --fps " + Cfg.Fps + " --qp " + Cfg.Qp + " --qpp " + Cfg.QpP
                                     + (Cfg.Codec == "hevc" ? " --hevc" : "");
                        ProcessStartInfo npsi = new ProcessStartInfo(Cfg.NativeExe, nargs);
                        npsi.UseShellExecute = false;
                        npsi.CreateNoWindow = true;
                        npsi.RedirectStandardError = true;
                        _video = Process.Start(npsi);
                        _video.ErrorDataReceived += delegate(object o, DataReceivedEventArgs e)
                        {
                            if (e.Data != null && e.Data.Length > 0) Say("  [n] " + e.Data);
                        };
                        _video.BeginErrorReadLine();
                        Say("采集   : PGEncoder 原生直通 QP" + Cfg.Qp + "/" + Cfg.QpP + " GOP" + Cfg.Fps);
                        return;
                    }

                    ProcessStartInfo psi = new ProcessStartInfo(Cfg.Ffmpeg, mode == 2 ? CpuArgs(_screen) : mode == 1 ? QsvArgs(_screen) : VideoArgs(_screen));
                    if (Program2.Relay != null) Program2.Relay.Native = false;   // ffmpeg：连续 Annex-B，按 AUD 切帧
                    psi.UseShellExecute = false;
                    psi.CreateNoWindow = true;
                    psi.RedirectStandardError = true;
                    psi.RedirectStandardInput = false;
                    _video = Process.Start(psi);
                    _video.ErrorDataReceived += delegate(object o, DataReceivedEventArgs e)
                    {
                        if (e.Data != null && e.Data.Length > 0) Say("  [v] " + e.Data);
                    };
                    _video.BeginErrorReadLine();
                    Say("采集   : ffmpeg " + (mode == 2 ? "CPU libx264" : mode == 1 ? "核显 h264_qsv" : Cfg.Codec) + " QP" + Cfg.Qp + "/" + Cfg.QpP + " GOP" + (Cfg.Fps * 4));
                }
                catch (Exception ex)
                {
                    Say("启动采集失败: " + ex.Message);
                }
            }
        }

        readonly object _audioLock = new object();
        volatile int _audioRate;
        volatile string _audioMode = "pcm";

        public void OnAudioRateChanged(int rate)
        {
            try
            {
                if (!Cfg.Audio) return;
                if (rate == _audioRate) return;
                Process a = _audio;
                if (a == null || a.HasExited) return;   // 还没拉起来，Audio() 自己会读 NegotiatedRate
                Say("[音频采样率 " + _audioRate + " → " + rate + "Hz，重拉]");
                Audio();
            }
            catch { }
        }

        void Audio()
        {
          AudioHub hub = Engine.CurrentHub;
          if (hub == null) return;
          lock (_audioLock)
          {
            // 先清掉可能残留的旧音频进程：两个 ffmpeg 同时往 9012 写，会有一个把 AudioHub 占住，
            // 表现就是"H.265 下没声音"（切换编码时最容易触发）
            try { if (_audio != null && !_audio.HasExited) _audio.Kill(); } catch { }
            try { if (_audio != null) _audio.Dispose(); } catch { }
            _audio = null;
            try
            {
                if (_cap == null || _cap.Picked != Cfg.AudioDevice)
                {
                    if (_cap != null) { try { _cap.Stop(); } catch { } }
                    _cap = new WasapiLoopback();
                    if (!_cap.Init(Cfg.AudioDevice))
                    {
                        Say("音频   : 回环初始化失败，跳过声音");
                        _cap = null;
                        Cfg.Audio = false;
                        return;
                    }
                }
                _cap.Start();

                // 采样率跟随两端能用的最大值：手机握手报价 → 这里等它一下，再取不超过采集率的最高值
                hub.MaxOutRate = _cap.SampleRate;
                int rate = hub.NegotiatedRate;
                for (int i = 0; i < 12 && rate <= 0; i++)
                {
                    Thread.Sleep(50);
                    rate = hub.NegotiatedRate;
                }
                if (rate <= 0) rate = _cap.SampleRate;
                if (_cap.SampleRate > 0 && rate > _cap.SampleRate) rate = _cap.SampleRate;
                if (rate < 8000) rate = 48000;
                _audioRate = rate;
                string mode = Cfg.AudioMode == "aac" ? "aac" : "pcm";
                _audioMode = mode;

                string args;
                if (mode == "aac")
                {
                    // AAC-ADTS：手机 MediaCodec 直接解，码率可按设置压到 128–320k
                    args = "-hide_banner -loglevel error -blocksize " + (rate * 8 / 100) + " -f f32le -ar " + _cap.SampleRate + " -ac " + _cap.Channels +
                           " -i pipe:0 -c:a aac -b:a " + Cfg.AudioMaxKbps + "k -ar " + rate + " -ac 2 -f adts -flush_packets 1 tcp://127.0.0.1:" + Cfg.AudioSrcPort + "?tcp_nodelay=1";
                }
                else
                {
                    // 全程 f32 直通：不做 16bit 量化、不做 async 硬补偿（那会周期性丢/补样本，听着发毛）
                    // 每包 10ms（帧数随采样率变），手机端按同尺寸整包读
                    args = "-hide_banner -loglevel error -blocksize " + (rate * 8 / 100) + " -f f32le -ar " + _cap.SampleRate + " -ac " + _cap.Channels +
                           " -i pipe:0 -af asetnsamples=n=" + (rate / 100) + " -f f32le -ar " + rate + " -ac 2 -flush_packets 1 tcp://127.0.0.1:" + Cfg.AudioSrcPort + "?tcp_nodelay=1";
                }
                ProcessStartInfo psi = new ProcessStartInfo(Cfg.Ffmpeg, args);
                psi.UseShellExecute = false;
                psi.CreateNoWindow = true;
                psi.RedirectStandardInput = true;
                psi.RedirectStandardError = true;
                _audio = Process.Start(psi);
                _audio.ErrorDataReceived += delegate(object o, DataReceivedEventArgs e)
                {
                    if (e.Data != null && e.Data.Length > 0) Say("  [a] " + e.Data);
                };
                _audio.BeginErrorReadLine();
                _cap.Attach(_audio.StandardInput.BaseStream);
                Say("音频   : 采集 " + _cap.SampleRate + "Hz " + _cap.Channels + "ch " + _cap.Bits + "bit " + _cap.FormatName
                    + " → " + (mode == "aac" ? "AAC " + Cfg.AudioMaxKbps + "kbps" : "PCM f32")
                    + " " + rate + "Hz " + (mode == "aac" ? "" : (rate * 64 / 1000) + "kbps"));
            }
            catch (Exception ex)
            {
                Say("启动音频失败: " + ex.Message);
            }
          }
        }

        /// <summary>切换音频模式/码率/采样率：踢手机出口 + 重拉 ffmpeg，手机自动重连重新握手</summary>
        public void ApplyAudioSettings()
        {
            Cfg.AudioDirty = false;
            AudioHub h = Engine.CurrentHub;
            if (h != null) h.DropSinks();
            Audio();
        }

        public void EnsureAudio()
        {
            if (!Cfg.Audio) return;
            lock (_audioLock)
            {
                if (!Cfg.AudioDirty && _audio != null && !_audio.HasExited) return;
            }
            if (Cfg.AudioDirty)
            {
                Cfg.AudioDirty = false;
                Say("[音频源变了，重拉]");
                try { if (_cap != null) { _cap.Stop(); _cap.Detach(); _cap = null; } } catch { }
                Audio();
                return;
            }
            Say("[音频链断了，重拉]");
            try { if (_cap != null) _cap.Detach(); } catch { }
            Audio();
        }

        public void Restart(Screen s)
        {
            lock (_lock)
            {
                try { if (_video != null) { if (!_video.HasExited) _video.Kill(); _video.Dispose(); } } catch { }
                _video = null;
                Video();
            }
        }

        int _kicks;
        DateTime _lastKick = DateTime.MinValue;

        /// <summary>出帧恢复了就把失败计数清零，避免偶发抖动累积成降级。</summary>
        public void MarkHealthy()
        {
            if (_kicks != 0 && DateTime.UtcNow - _lastKick > TimeSpan.FromSeconds(10)) _kicks = 0;
        }

        /// <summary>编码器进程已经不在（崩了/被杀）——没人看的时候也要拉起来，别等手机连上才发现没画面。</summary>
        public bool VideoDead
        {
            get
            {
                try { return _video == null || _video.HasExited; }
                catch { return true; }
            }
        }

        /// <summary>编码器没输出（进程崩了 / AMF 会话丢了 / 独占全屏切走导致 DXGI 断流）：重启，必要时降级。</summary>
        public void Kick(string why)
        {
            if (DateTime.UtcNow - _lastKick < TimeSpan.FromSeconds(4)) return;
            _lastKick = DateTime.UtcNow;
            _kicks++;

            string extra = "";
            try
            {
                if (_video != null && _video.HasExited) extra = "（编码器已退出 code=" + _video.ExitCode + "）";
            }
            catch { }

            if (_kicks >= 6 && Mode != 2)
            {
                Say("采集   : " + why + extra + " → 连续没画面，降级到 CPU 编码");
                SwitchTo(2);
                try { if (Program2.Relay != null) Program2.Relay.ResetStream(); } catch { }
                return;
            }
            if (_kicks >= 3 && Mode == 0 && Cfg.Native)
            {
                Cfg.Native = false;   // 原生编码器反复无输出，换 ffmpeg 的 AMF 硬编
                Say("采集   : " + why + extra + " → 原生编码器反复没输出，改用 ffmpeg "
                    + (Cfg.Codec == "hevc" ? "hevc_amf" : "h264_amf"));
            }
            else
            {
                Say("采集   : " + why + extra + "，重启编码器（第 " + _kicks + " 次）");
            }

            lock (_lock)
            {
                try { if (_video != null && !_video.HasExited) _video.Kill(); } catch { }
                try { if (_video != null) _video.Dispose(); } catch { }
                _video = null;
            }
            try { if (Program2.Relay != null) Program2.Relay.ResetStream(); } catch { }
            Thread.Sleep(150);
            VideoCore(Mode);
        }

        public void Stop()
        {
            _run = false;
            lock (_lock)
            {
                try { if (_video != null && !_video.HasExited) _video.Kill(); } catch { }
                try { if (_audio != null && !_audio.HasExited) _audio.Kill(); } catch { }
            }
            try { if (_cap != null) _cap.Stop(); } catch { }
        }
    }

    // ==================== 命名管道 → 逐帧切分 ====================
    internal class NalRelay
    {
        readonly string _pipeName;
        public volatile bool Native;    // 编码器写的是不是 [4B 长度][AU]（PGEncoder）；ffmpeg 是连续 Annex-B
        NamedPipeServerStream _pipe;
        Thread _thread;
        volatile bool _run = true;

        byte[] _buf = new byte[1 << 20];
        int _len;

        byte[] _spsPps;                 // 最近一次见到的 SPS+PPS（含起始码），IDR 前补发
        public volatile int FrameCount;
        public volatile string Status = "等待画面";
        DateTime _lastFrame = DateTime.UtcNow;

        public double StalledSeconds
        {
            get { return (DateTime.UtcNow - _lastFrame).TotalSeconds; }
        }

        public NalRelay(string pipeName, bool native = false) { _pipeName = pipeName; Native = native; }

        public void Start()
        {
            _thread = new Thread(Loop);
            _thread.IsBackground = true;
            _thread.Name = "nalrelay";
            _thread.Start();
        }

        public void Stop() { _run = false; try { if (_pipe != null) _pipe.Dispose(); } catch { } }

        public void ResetStream()
        {
            lock (this) { _len = 0; _spsPps = null; }
            Status = "重启中";
            _lastFrame = DateTime.UtcNow;
        }

        void Loop()
        {
            while (_run)
            {
                try
                {
                    // 消息模式：ffmpeg 每次 WriteFile 是一整块（32768 字节分片）
                    // 原生编码器用字节模式 + [4B 长度][AU] 显式分帧
                    using (NamedPipeServerStream ps = new NamedPipeServerStream(
                        _pipeName, PipeDirection.In, 1,
                        PipeTransmissionMode.Byte, PipeOptions.None))
                    {
                        _pipe = ps;
                        Status = "等待手机";
                        ps.WaitForConnection();
                        Status = "已连接";
                        _len = 0;

                        byte[] chunk = new byte[65536];
                        while (_run)
                        {
                            int n = ps.Read(chunk, 0, chunk.Length);
                            if (n <= 0) break;
                            if (Native) FeedNative(chunk, n);
                            else Feed(chunk, n);
                        }
                    }
                }
                catch { }
                Status = "等待手机";
                _lastFrame = DateTime.UtcNow;
                if (_run) Thread.Sleep(300);
            }
        }

        void Feed(byte[] chunk, int n)
        {
            if (_len + n > _buf.Length)
            {
                byte[] bigger = new byte[Math.Max(_buf.Length * 2, _len + n + 65536)];
                Buffer.BlockCopy(_buf, 0, bigger, 0, _len);
                _buf = bigger;
            }
            Buffer.BlockCopy(chunk, 0, _buf, _len, n);
            _len += n;

            while (true)
            {
                int first = FindStartCode(_buf, 0, _len);
                if (first < 0) { _len = 0; return; }

                int audType = Cfg.Codec == "hevc" ? 35 : 9;         // HEVC 的 AUD 是 35，H.264 是 9
                bool firstIsAud = NalTypeIs(_buf, first, _len, audType);
                int aud2 = FindNalType(_buf, first + 3, _len, audType);
                if (aud2 > first)
                {
                    Emit(_buf, first, aud2 - first);
                    int rest = _len - aud2;
                    Buffer.BlockCopy(_buf, aud2, _buf, 0, rest);
                    _len = rest;
                    continue;
                }

                // 有 AUD 的流：等下一个 AUD 到了再切（+1 帧延迟，但绝不会切碎）
                // 完全没有 AUD 的流（老编码器）才按“缓冲区写满”的老办法兜底
                if (!firstIsAud && _len - first > 200000)
                {
                    Emit(_buf, first, _len - first);
                    _len = 0;
                }
                return;
            }
        }

        static bool NalTypeIs(byte[] b, int startCode, int len, int type)
        {
            int hdr = startCode + ((b[startCode + 2] == 1) ? 3 : 4);
            if (hdr >= len) return false;
            int t = Cfg.Codec == "hevc" ? ((b[hdr] >> 1) & 0x3F) : (b[hdr] & 0x1F);
            return t == type;
        }

        // 原生编码器分帧：[4B BE 长度][Annex-B 访问单元]
        void FeedNative(byte[] chunk, int n)
        {
            if (_len + n > _buf.Length)
            {
                byte[] bigger = new byte[Math.Max(_buf.Length * 2, _len + n + 65536)];
                Buffer.BlockCopy(_buf, 0, bigger, 0, _len);
                _buf = bigger;
            }
            Buffer.BlockCopy(chunk, 0, _buf, _len, n);
            _len += n;

            while (_len >= 4)
            {
                int size = (_buf[0] << 24) | (_buf[1] << 16) | (_buf[2] << 8) | _buf[3];
                if (size <= 0 || size > (16 << 20)) { _len = 0; return; }
                if (_len < 4 + size) return;

                Emit(_buf, 4, size);
                int rest = _len - 4 - size;
                Buffer.BlockCopy(_buf, 4 + size, _buf, 0, rest);
                _len = rest;
            }
        }

        static int FindStartCode(byte[] b, int from, int len)
        {
            for (int i = from; i + 3 < len; i++)
            {
                if (b[i] == 0 && b[i + 1] == 0 && b[i + 2] == 1) return i;
                if (i + 4 < len && b[i] == 0 && b[i + 1] == 0 && b[i + 2] == 0 && b[i + 3] == 1) return i;
            }
            return -1;
        }

        static int FindNalType(byte[] b, int from, int len, int type)
        {
            int i = from;
            while (i + 3 < len)
            {
                int sc = FindStartCode(b, i, len);
                if (sc < 0) return -1;
                int hdr = sc + ((b[sc + 2] == 1) ? 3 : 4);
                if (hdr >= len) return -1;
                int t = Cfg.Codec == "hevc" ? ((b[hdr] >> 1) & 0x3F) : (b[hdr] & 0x1F);
                if (t == type) return sc;
                i = hdr + 1;
            }
            return -1;
        }

        void Emit(byte[] b, int off, int len)
        {
            if (len <= 0) return;
            byte[] frame = new byte[len];
            Buffer.BlockCopy(b, off, frame, 0, len);

            bool hevc = Cfg.Codec == "hevc";
            bool hasSps = ContainsNalType(frame, hevc ? 33 : 7);
            bool hasPps = ContainsNalType(frame, hevc ? 34 : 8);
            bool isIdr = IsKeyFrame(frame, hevc);

            if (hasSps && hasPps)
            {
                _spsPps = ExtractSpsPps(frame, hevc);
            }
            else if (isIdr && _spsPps != null)
            {
                byte[] merged = new byte[_spsPps.Length + frame.Length];
                Buffer.BlockCopy(_spsPps, 0, merged, 0, _spsPps.Length);
                Buffer.BlockCopy(frame, 0, merged, _spsPps.Length, frame.Length);
                frame = merged;
            }
            else if (isIdr && _spsPps == null)
            {
                Status = "等关键帧";
            }

            FrameCount++;
            _lastFrame = DateTime.UtcNow;
            if (Program2.Server != null) Program2.Server.Broadcast(frame);
        }

        // HEVC：NAL 头 2 字节，type=(b0>>1)&0x3F；关键帧 16..21(BLA/IDR/CRA)
        internal static int NalType(byte[] b, int hdr, bool hevc)
        {
            if (hdr >= b.Length) return -1;
            return hevc ? ((b[hdr] >> 1) & 0x3F) : (b[hdr] & 0x1F);
        }

        internal static bool IsKeyFrame(byte[] b, bool hevc)
        {
            if (b == null) return false;
            for (int i = 0; i + 3 < b.Length; i++)
            {
                if (b[i] != 0 || b[i + 1] != 0) continue;
                int h;
                if (b[i + 2] == 1) h = i + 3;
                else if (b[i + 2] == 0 && i + 3 < b.Length && b[i + 3] == 1) h = i + 4;
                else continue;
                int t = NalType(b, h, hevc);
                if (hevc ? (t >= 16 && t <= 21) : (t == 5)) return true;
            }
            return false;
        }

        static bool ContainsNalType(byte[] b, int type)
        {
            bool hevc = Cfg.Codec == "hevc";
            int i = 0;
            while (i + 3 < b.Length)
            {
                int sc = FindStartCode(b, i, b.Length);
                if (sc < 0) return false;
                int hdr = sc + ((b[sc + 2] == 1) ? 3 : 4);
                if (hdr >= b.Length) return false;
                if (NalType(b, hdr, hevc) == type) return true;
                i = hdr + 1;
            }
            return false;
        }

        static byte[] ExtractSpsPps(byte[] frame, bool hevc)
        {
            List<byte> outp = new List<byte>(256);
            int i = 0;
            while (i + 3 < frame.Length)
            {
                int sc = FindStartCode(frame, i, frame.Length);
                if (sc < 0) break;
                int hdrLen = (frame[sc + 2] == 1) ? 3 : 4;
                int hdr = sc + hdrLen;
                if (hdr >= frame.Length) break;
                int type = NalType(frame, hdr, hevc);
                bool want = hevc ? (type == 32 || type == 33 || type == 34) : (type == 7 || type == 8);
                if (!want) { i = hdr + 1; continue; }

                int next = FindStartCode(frame, hdr + 1, frame.Length);
                int end = next < 0 ? frame.Length : next;
                for (int k = sc; k < end; k++) outp.Add(frame[k]);
                i = end;
            }
            return outp.Count > 0 ? outp.ToArray() : null;
        }
    }

    // 给 NalRelay 用的简易全局桥（C# 5 没有静态事件方便，直接引用）
    internal static class Program2
    {
        public static VideoServer Server;
        public static NalRelay Relay;
    }

    // ==================== 视频 TCP 服务 ====================
    internal class VideoServer
    {
        readonly int _port;
        TcpListener _l;
        Thread _accept;
        volatile bool _run = true;
        readonly List<VideoClient> _clients = new List<VideoClient>();
        readonly object _lock = new object();
        public volatile int ClientCount;
        public long DroppedCount;
        public long SentBytes;
        public volatile int QueueMs;   // 最近一帧在发送队列里等待的时间

        public VideoServer(int port, NalRelay relay) { _port = port; Program2.Server = this; }

        public void Start()
        {
            try
            {
                _l = NetUtil.Listen(IPAddress.Any, _port);
                _accept = new Thread(AcceptLoop);
                _accept.IsBackground = true;
                _accept.Name = "videoserver";
                _accept.Start();
                var reap = new Thread(ReapLoop);
                reap.IsBackground = true;
                reap.Name = "vclient-reaper";
                reap.Start();
                Say("视频   : 端口 " + _port + " 已监听");
            }
            catch (Exception ex) { Say("视频端口开不起来: " + ex.Message); }
        }

        void AcceptLoop()
        {
            while (_run)
            {
                TcpClient c;
                try { c = _l.AcceptTcpClient(); }
                catch { Thread.Sleep(200); continue; }

                VideoClient vc = new VideoClient(this, c);
                lock (_lock) { _clients.Add(vc); ClientCount = _clients.Count; }
                Say("[" + DateTime.Now.ToString("HH:mm:ss") + "] 手机已连上");
                try { vc.Start(); }
                catch (Exception ex) { Say("[" + DateTime.Now.ToString("HH:mm:ss") + "] 连上即断: " + ex.Message); vc.Alive = false; Remove(vc); try { c.Close(); } catch { } }
            }
        }

        /// <summary>清掉假死的客户端：插拔/断网时 TCP 写入可能长时间不报错，计数就只增不减。</summary>
        void ReapLoop()
        {
            while (_run)
            {
                Thread.Sleep(3000);
                VideoClient[] arr;
                lock (_lock) { arr = _clients.ToArray(); }
                foreach (VideoClient vc in arr)
                {
                    bool dead = !vc.Alive
                        || (Environment.TickCount64 - vc.LastMs) > 8000;   // 8 秒没写成功一帧 = 死了
                    if (dead) Remove(vc);
                }
            }
        }

        public void Broadcast(byte[] frame)
        {            VideoClient[] arr;
            lock (_lock) { arr = _clients.ToArray(); }
            for (int i = 0; i < arr.Length; i++) arr[i].Push(frame);
        }

        public void Remove(VideoClient c)
        {
            lock (_lock) { _clients.Remove(c); ClientCount = _clients.Count; }
            Say("[" + DateTime.Now.ToString("HH:mm:ss") + "] 手机断开");
        }

        public void Stop()
        {
            _run = false;
            try { if (_l != null) _l.Stop(); } catch { }
            lock (_lock)
            {
                foreach (VideoClient c in _clients) c.Stop();
                _clients.Clear();
                ClientCount = 0;
            }
        }

        internal void AddDropped() { Interlocked.Increment(ref DroppedCount); }
        internal void AddSent(long n) { Interlocked.Add(ref SentBytes, n); }
    }

    internal class VideoClient
    {
        readonly VideoServer _owner;
        readonly TcpClient _c;
        NetworkStream _ns;
        Thread _t;
        volatile bool _run = true;
        readonly Queue<byte[]> _q = new Queue<byte[]>(8);
        readonly Queue<long> _qts = new Queue<long>(8);
        readonly object _qlock = new object();
        bool _dropUntilKey = false;
        const int MaxQueue = 3;   // 队列越深延迟越大；配合 IDR 对齐丢帧，3 帧足够吸收抖动

        // H.264 不能随便丢中间帧，否则手机端参考帧错位 -> 花屏/重影。只丢到下一个关键帧。
        internal static bool IsIdr(byte[] b)
        {
            if (b == null) return false;
            bool hevc = Cfg.Codec == "hevc";
            for (int i = 0; i + 3 < b.Length; i++)
            {
                if (b[i] != 0 || b[i + 1] != 0) continue;
                int h;
                if (b[i + 2] == 1) h = i + 3;
                else if (b[i + 2] == 0 && i + 3 < b.Length && b[i + 3] == 1) h = i + 4;
                else continue;
                if (h >= b.Length) continue;
                int t = hevc ? ((b[h] >> 1) & 0x3F) : (b[h] & 0x1F);
                if (hevc ? (t >= 16 && t <= 21) : (t == 5)) return true;
            }
            return false;
        }

        public VideoClient(VideoServer owner, TcpClient c) { _owner = owner; _c = c; }

        public long LastMs;          // 最近一次写成功的时刻（强杀手机端时靠它判死）
        public volatile bool Alive = true;

        public void Start()
        {
            _c.NoDelay = true;
            try { _c.SendTimeout = 5000; } catch { }
            _ns = _c.GetStream();
            try { _ns.WriteTimeout = 5000; } catch { }
            LastMs = Environment.TickCount64;
            SendHeader();
            _t = new Thread(Loop);
            _t.IsBackground = true;
            _t.Name = "vclient";
            _t.Start();
        }

        void SendHeader()
        {
            byte[] h = new byte[22];
            h[0] = (byte)'P'; h[1] = (byte)'G'; h[2] = (byte)'P'; h[3] = (byte)'1';
            h[4] = (byte)(Cfg.Codec == "hevc" ? 1 : 0);
            byte flags = 1;                                  // bit0 逐帧 UDP 式协议
            if (Cfg.Audio) flags |= 2;                       // bit1 有音频
            flags |= 4;                                      // bit2 音频是裸 PCM
            h[5] = flags;
            h[6] = (byte)(Cfg.OutW >> 8); h[7] = (byte)Cfg.OutW;
            h[8] = (byte)(Cfg.OutH >> 8); h[9] = (byte)Cfg.OutH;
            h[10] = (byte)(Cfg.Fps >> 24); h[11] = (byte)(Cfg.Fps >> 16); h[12] = (byte)(Cfg.Fps >> 8); h[13] = (byte)Cfg.Fps;
            long ms = (long)(DateTime.UtcNow - new DateTime(1970, 1, 1)).TotalMilliseconds;
            for (int i = 0; i < 8; i++) h[14 + i] = (byte)(ms >> (56 - i * 8));
            _ns.Write(h, 0, h.Length);
            _ns.Flush();
        }

        public void Push(byte[] frame)
        {
            bool key = IsIdr(frame);
            lock (_qlock)
            {
                if (_q.Count >= MaxQueue) { _q.Clear(); _qts.Clear(); _dropUntilKey = true; _owner.AddDropped(); }
                if (_dropUntilKey)
                {
                    if (!key) { _owner.AddDropped(); return; }
                    _dropUntilKey = false;
                    _q.Clear();
                    _qts.Clear();
                }
                _q.Enqueue(frame);
                _qts.Enqueue(Environment.TickCount64);
            }
        }

        void Loop()
        {
            byte[] lenBuf = new byte[4];
            try
            {
                while (_run)
                {
                    byte[] frame = null;
                    long pushed = 0;
                    lock (_qlock)
                    {
                        if (_q.Count > 0)
                        {
                            frame = _q.Dequeue();
                            pushed = _qts.Count > 0 ? _qts.Dequeue() : 0;
                        }
                    }
                    if (frame == null) { Thread.Sleep(1); continue; }
                    if (pushed > 0)
                    {
                        int wait = (int)(Environment.TickCount64 - pushed);
                        if (wait >= 0 && wait < 500) _owner.QueueMs = wait;
                    }

                    lenBuf[0] = (byte)(frame.Length >> 24);
                    lenBuf[1] = (byte)(frame.Length >> 16);
                    lenBuf[2] = (byte)(frame.Length >> 8);
                    lenBuf[3] = (byte)frame.Length;
                    _ns.Write(lenBuf, 0, 4);

                    // 每帧带一个服务端时间戳，手机端算出"采集→显示"的链路延迟
                    long ms = (long)(DateTime.UtcNow - new DateTime(1970, 1, 1)).TotalMilliseconds;
                    byte[] tsb = new byte[8];
                    for (int i = 0; i < 8; i++) tsb[i] = (byte)(ms >> (56 - i * 8));
                    _ns.Write(tsb, 0, 8);

                    _ns.Write(frame, 0, frame.Length);
                    _owner.AddSent(frame.Length + 12);
                    LastMs = Environment.TickCount64;
                }
            }
            catch { }
            Alive = false;
            try { _c.Close(); } catch { }
            _owner.Remove(this);
        }

        public void Stop()
        {
            _run = false;
            try { _c.Close(); } catch { }
        }
    }

    // ==================== 音频：WASAPI 回环 → ffmpeg → AudioHub ====================
    internal class WasapiLoopback
    {
        [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
        class MMDeviceEnumeratorComObject { }

        [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IMMDeviceEnumerator
        {
            int EnumAudioEndpoints(int dataFlow, int stateMask, out IntPtr devices);
            int GetDefaultAudioEndpoint(int dataFlow, int role, out IMMDevice device);
            int GetDevice([MarshalAs(UnmanagedType.LPWStr)] string id, out IMMDevice device);
        }

        [ComImport, Guid("0BD7A1BE-7A1A-44DB-8397-CC5392387B5E"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IMMDeviceCollection
        {
            int GetCount(out int count);
            int Item(int index, out IMMDevice device);
        }

        [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IMMDevice
        {
            int Activate(ref Guid iid, int clsCtx, IntPtr activationParams, [MarshalAs(UnmanagedType.IUnknown)] out object iface);
        }

        [ComImport, Guid("1CB9AD4C-DBFA-4C32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IAudioClient
        {
            int Initialize(int shareMode, int streamFlags, long bufferDuration, long periodicity, IntPtr format, IntPtr sessionGuid);
            int GetBufferSize(out uint frames);
            int GetStreamLatency(out long latency);
            int GetCurrentPadding(out uint padding);
            int IsFormatSupported(int shareMode, IntPtr format, out IntPtr closest);
            int GetMixFormat(out IntPtr format);
            int GetDevicePeriod(out long def, out long min);
            int Start();
            int Stop();
            int Reset();
            int SetEventHandle(IntPtr h);
            int GetService(ref Guid iid, out IntPtr service);
        }

        [ComImport, Guid("C8ADBD64-E71E-48A0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IAudioCaptureClient
        {
            int GetBuffer(out IntPtr data, out uint frames, out uint flags, out ulong devPos, out ulong qpcPos);
            int ReleaseBuffer(uint frames);
            int GetNextPacketSize(out uint frames);
        }

        [DllImport("ole32.dll")] static extern int CoCreateInstance(ref Guid clsid, IntPtr outer, int clsCtx, ref Guid iid, out IntPtr obj);
        [DllImport("ole32.dll")] static extern int CoInitializeEx(IntPtr reserved, int coInit);

        IMMDeviceEnumerator _enum;
        IMMDevice _dev;
        IAudioClient _client;
        IAudioCaptureClient _cap;

        public int SampleRate = 48000;
        public int Channels = 2;
        public int Bits = 32;
        public string FormatName = "";
        bool _isFloat = true;

        Stream _out;
        Thread _t;
        volatile bool _run;
        volatile bool _alive;

        public string Picked = "";   // 实际选中的端点 id（空 = 默认设备回环）

        public bool Init(string wantId)
        {
            try
            {
                CoInitializeEx(IntPtr.Zero, 0);
                Guid clsid = new Guid("BCDE0395-E52F-467C-8E3D-C4579291692E");
                Guid iidEnum = new Guid("A95664D2-9614-4F35-A746-DE8DB63617E6");
                IntPtr pEnum;
                int hr = CoCreateInstance(ref clsid, IntPtr.Zero, 1, ref iidEnum, out pEnum);
                if (hr != 0) { Say("MMDeviceEnumerator 失败 " + hr); return false; }
                _enum = (IMMDeviceEnumerator)Marshal.GetObjectForIUnknown(pEnum);
                Marshal.Release(pEnum);

                // 指定了端点：直接打开它。录音端点（虚拟声卡的 CABLE Output）不用 LOOPBACK 标志
                if (!string.IsNullOrEmpty(wantId))
                {
                    try
                    {
                        IMMDevice dev;
                        if (_enum.GetDevice(wantId, out dev) == 0 && TryDevice(dev, false))
                        {
                            Picked = wantId;
                            Say("  采集端点: " + wantId);
                            return true;
                        }
                        Say("  指定端点点不开，回退默认设备");
                    }
                    catch (Exception ex) { Say("  指定端点异常: " + ex.Message); }
                }

                // 优先用系统默认播放设备（声音从哪出就从哪回环），
                // 之前是枚举到的第一个"活动端点"，很容易抓到 HDMI/虚拟声卡 → 全静音
                IMMDevice def;
                if (_enum.GetDefaultAudioEndpoint(0, 0, out def) == 0 && TryDevice(def, true)) return true;

                // 默认设备不行再逐个试其他端点
                try
                {
                    IntPtr pCol;
                    if (_enum.EnumAudioEndpoints(0, 1, out pCol) == 0)
                    {
                        IMMDeviceCollection col = (IMMDeviceCollection)Marshal.GetObjectForIUnknown(pCol);
                        Marshal.Release(pCol);
                        int count;
                        col.GetCount(out count);
                        for (int i = 0; i < count; i++)
                        {
                            IMMDevice dev;
                            col.Item(i, out dev);
                            if (TryDevice(dev, true)) return true;
                        }
                    }
                }
                catch (Exception ex) { Say("枚举端点失败: " + ex.Message); }

                Say("没有可回环捕获的播放设备");
                return false;
            }
            catch (Exception ex)
            {
                Say("WASAPI 异常: " + ex.GetType().FullName + " :: " + ex.Message);
                Say(ex.StackTrace);
                return false;
            }
        }

        bool TryDevice(IMMDevice dev, bool loopback)
        {
            try
            {
                Guid iidClient = new Guid("1CB9AD4C-DBFA-4C32-B178-C2F568A703B2");
                object o;
                dev.Activate(ref iidClient, 23, IntPtr.Zero, out o);
                var client = (IAudioClient)o;

                IntPtr fmt;
                client.GetMixFormat(out fmt);
                ParseFormat(fmt);

                // 共享模式 0；播放设备回环要 0x20000，录音端点（虚拟声卡 CABLE Output）传 0
                int ihr = client.Initialize(0, loopback ? 0x20000 : 0, 200000, 0, fmt, IntPtr.Zero);
                if (ihr != 0) { Say("  端点不可用(hr=0x" + ihr.ToString("X8") + ")"); return false; }

                Guid iidCap = new Guid("C8ADBD64-E71E-48A0-A4DE-185C395CD317");
                IntPtr pCap = IntPtr.Zero;
                IntPtr punk = Marshal.GetIUnknownForObject(client);
                int hr = Marshal.QueryInterface(punk, ref iidCap, out pCap);
                Marshal.Release(punk);
                if (hr != 0 || pCap == IntPtr.Zero)
                {
                    client.GetService(ref iidCap, out pCap);   // 退回到 GetService
                }
                _cap = (IAudioCaptureClient)Marshal.GetObjectForIUnknown(pCap);
                Marshal.Release(pCap);
                _client = client;
                _dev = dev;
                Say("  音频端点: " + SampleRate + "Hz " + Channels + "ch " + FormatName);
                return true;
            }
            catch (Exception ex)
            {
                Say("  端点跳过(" + ex.GetType().Name + "): " + ex.Message);
                return false;
            }
        }

        void ParseFormat(IntPtr fmt)
        {
            byte[] b = new byte[64];
            Marshal.Copy(fmt, b, 0, 64);
            int tag = BitConverter.ToUInt16(b, 0);
            Channels = BitConverter.ToUInt16(b, 2);
            SampleRate = BitConverter.ToInt32(b, 4);
            Bits = BitConverter.ToUInt16(b, 14);
            int cbSize = BitConverter.ToUInt16(b, 16);

            int realTag = tag;
            if (tag == 0xFFFE && cbSize >= 22)
            {
                // WAVE_FORMAT_EXTENSIBLE：真实格式在 SubFormat GUID 前两字节（偏移 24）
                realTag = BitConverter.ToUInt16(b, 24);
            }
            _isFloat = (realTag == 3);
            FormatName = _isFloat ? "float" : ("pcm" + Bits);
        }

        public void Attach(Stream s) { _out = s; }

        public void Detach() { _out = null; }

        public void Start()
        {
            if (_run) return;
            _run = true;
            _alive = true;
            _client.Start();
            _t = new Thread(Loop);
            _t.IsBackground = true;
            _t.Name = "wasapi";
            _t.Start();
        }

        public void Stop()
        {
            _run = false;
            try { _client.Stop(); } catch { }
        }

        public bool Alive { get { return _alive && _out != null; } }

        void Loop()
        {
            byte[] conv = new byte[48000 * 8];
            long total = 0, lastF = 0;
            long lastT = Environment.TickCount64;
            while (_run)
            {
                bool got = false;
                try
                {
                    uint packet;
                    while (_cap.GetNextPacketSize(out packet) == 0 && packet > 0)
                    {
                        IntPtr data;
                        uint frames, flags;
                        ulong a, b;
                        if (_cap.GetBuffer(out data, out frames, out flags, out a, out b) != 0) break;
                        got = true;
                        total += frames;
                        if (frames > 0 && (flags & 2) == 0)
                        {
                            int bytes = (int)frames * Channels * (Bits / 8);
                            if (conv.Length < bytes) conv = new byte[bytes];
                            Marshal.Copy(data, conv, 0, bytes);
                            if (_isFloat) SanitizeF32(conv, bytes);
                            Stream o = _out;
                            if (o != null)
                            {
                                try { o.Write(conv, 0, bytes); o.Flush(); }
                                catch { _out = null; }
                            }
                        }
                        _cap.ReleaseBuffer(frames);
                    }
                }
                catch (Exception ex) { Say("回环读失败: " + ex.Message); _alive = false; }
                if (!got) Thread.Sleep(5);

                long t = Environment.TickCount64;
                if (t - lastT >= 2000)
                {
                    Say("[cap] " + (total - lastF) * 1000 / (t - lastT) + " frames/s");
                    lastF = total;
                    lastT = t;
                }
            }
        }

        // 回环缓冲头部可能是未初始化内存（NaN/Inf），直接进编码器会把它打死
        static void SanitizeF32(byte[] b, int len)
        {
            for (int i = 0; i + 4 <= len; i += 4)
            {
                float v = BitConverter.ToSingle(b, i);
                if (float.IsNaN(v) || float.IsInfinity(v)) v = 0f;
                else if (v > 1f) v = 1f;
                else if (v < -1f) v = -1f;
                if (v != BitConverter.ToSingle(b, i)) Buffer.BlockCopy(BitConverter.GetBytes(v), 0, b, i, 4);
            }
        }
    }

    // 9012 收 ffmpeg 的 PCM，9013 发给手机（adb reverse 9001 → 9013）
    internal class AudioHub
    {
        readonly int _srcPort, _sinkPort;
        TcpListener _src, _sink;
        Thread _srcThread;
        readonly List<TcpClient> _sinks = new List<TcpClient>();
        readonly object _lock = new object();
        volatile bool _run = true;
        long _bytes;
        long _lastBytes;
        // 抖动缓冲：ffmpeg 往 9012 的写是突发式（实测 30-150ms 一波），
        // 直接转发会让手机端 43ms 一个空洞；这里先攒起来，再按 4ms 小包匀速发。
        readonly Queue<byte[]> _q = new Queue<byte[]>();
        readonly object _qlock = new object();
        int _qbytes;
        byte[] _cur;
        int _curOff;
        Thread _sendThread;
        const int PacketMs = 4;
        const int QueueCapMs = 400;
        [DllImport("winmm.dll")] static extern int timeBeginPeriod(int ms);
        [DllImport("winmm.dll")] static extern int timeEndPeriod(int ms);
        public int Kbps;
        public volatile int Peak;   // 最近一包 PCM 峰值，0 = 全是静音
        public volatile int MaxOutRate = 48000;   // 电脑采集端能给出的最高采样率
        public volatile int NegotiatedRate;       // 和手机握手后的实际输出率
        public volatile string NegotiatedMode = "pcm";
        public volatile int NegotiatedKbps;
        public event Action<int> RateChanged;

        /// <summary>踢掉现有手机出口，让它重连并重新握手（切换音频模式用）</summary>
        public void DropSinks()
        {
            lock (_lock)
            {
                for (int i = 0; i < _sinks.Count; i++) { try { _sinks[i].Close(); } catch { } }
                _sinks.Clear();
            }
        }

        public AudioHub(int srcPort, int sinkPort) { _srcPort = srcPort; _sinkPort = sinkPort; }

        public void Start()
        {
            try
            {
                _src = NetUtil.Listen(IPAddress.Loopback, _srcPort);
                _sink = NetUtil.Listen(IPAddress.Any, _sinkPort);

                _srcThread = new Thread(SrcLoop);
                _srcThread.IsBackground = true;
                _srcThread.Start();

                _sendThread = new Thread(SendLoop);
                _sendThread.IsBackground = true;
                _sendThread.Priority = ThreadPriority.Highest;
                _sendThread.Start();

                Thread acc = new Thread(SinkAccept);
                acc.IsBackground = true;
                acc.Start();

                Thread stat = new Thread(StatLoop);
                stat.IsBackground = true;
                stat.Start();
                Say("音频   : 源 " + _srcPort + " → 出口 " + _sinkPort);
            }
            catch (Exception ex) { Say("音频端口失败: " + ex.Message); }
        }

        void SinkAccept()
        {
            while (_run)
            {
                try
                {
                    TcpClient c = _sink.AcceptTcpClient();
                    c.NoDelay = true;
                    int rate = SinkHandshake(c);
                    bool first;
                    lock (_lock)
                    {
                        first = _sinks.Count == 0;
                        _sinks.Add(c);
                    }
                    if (first)
                    {
                        // 新出口不接旧数据，避免开场先播几百毫秒陈旧声音
                        lock (_qlock) { _q.Clear(); _qbytes = 0; _cur = null; _curOff = 0; }
                    }
                    string m = NegotiatedMode == "aac" ? ("AAC " + NegotiatedKbps + "kbps") : ("f32 立体声 " + (rate * 64 / 1000) + "kbps");
                    Say("音频   : 手机接上了 " + rate + "Hz " + m);
                }
                catch { Thread.Sleep(200); }
            }
        }

        /// <summary>
        /// 出口握手：手机先发 "PGA &lt;它能用的最高采样率&gt;\n"，这里取
        /// min(手机最高, 电脑采集率) 回 "PGA &lt;最终采样率&gt;\n"，之后才灌 PCM。
        /// 老客户端不发握手，1.5 秒超时后按电脑采集率直接放行。
        /// </summary>
        int SinkHandshake(TcpClient c)
        {
            int cap = MaxOutRate > 0 ? MaxOutRate : 48000;
            int rate = cap;
            try
            {
                c.ReceiveTimeout = 1500;
                NetworkStream ns = c.GetStream();
                var sb = new System.Text.StringBuilder();
                for (int i = 0; i < 32; i++)
                {
                    int b;
                    try { b = ns.ReadByte(); } catch (IOException) { break; }
                    if (b < 0 || b == '\n') break;
                    sb.Append((char)b);
                }
                int phoneMax = 0;
                string hello = sb.ToString().Trim();
                if (hello.StartsWith("PGA ")) int.TryParse(hello.Substring(4), out phoneMax);
                if (phoneMax >= 8000) rate = Math.Min(phoneMax, cap);
                if (Cfg.AudioMaxRate > 0) rate = Math.Min(rate, Cfg.AudioMaxRate);
                string mode = Cfg.AudioMode == "aac" ? "aac" : "pcm";
                if (mode == "aac" && rate > 48000) rate = 48000;   // AAC 解码器统一走 48k，稳
                if (rate < 8000 || rate > 192000) rate = cap;
                int kbps = mode == "aac" ? Cfg.AudioMaxKbps : rate * 64 / 1000;
                byte[] r = System.Text.Encoding.ASCII.GetBytes("PGA " + mode + " " + rate + " " + kbps + "\n");
                ns.Write(r, 0, r.Length);
                ns.Flush();
                c.ReceiveTimeout = 3000;
                if (PhoneMaxRate != phoneMax)
                {
                    PhoneMaxRate = phoneMax;
                    Say("音频   : 手机最高 " + (phoneMax > 0 ? phoneMax + "Hz" : "未知") + "，电脑 " + cap + "Hz → 输出 " + rate + "Hz");
                }
                NegotiatedMode = mode;
                NegotiatedKbps = kbps;
                if (NegotiatedRate != rate)
                {
                    NegotiatedRate = rate;
                    Action<int> h = RateChanged;
                    if (h != null) { try { h(rate); } catch { } }
                }
            }
            catch { }
            finally { try { c.ReceiveTimeout = 3000; } catch { } }
            return rate;
        }

        public volatile int PhoneMaxRate;
        public volatile int SrcGapMs;   // 源端(ffmpeg→9012)相邻两包最大间隔，排查突发用
        long _srcLast;

        void SrcLoop()
        {
            while (_run)
            {
                TcpClient c;
                try { c = _src.AcceptTcpClient(); }
                catch { Thread.Sleep(200); continue; }
                try
                {
                    c.NoDelay = true;
                    // 3 秒收不到字节就换下一个生产者：旧 ffmpeg 残留连接不会把音频出口堵死
                    c.ReceiveTimeout = 3000;
                    NetworkStream ns = c.GetStream();
                    byte[] buf = new byte[8192];
                    while (_run)
                    {
                        int n = ns.Read(buf, 0, buf.Length);
                        if (n <= 0) break;
                        long rt = Environment.TickCount64;
                        if (_srcLast > 0)
                        {
                            int g = (int)(rt - _srcLast);
                            if (g > SrcGapMs && g < 2000) SrcGapMs = g;
                        }
                        _srcLast = rt;
                        Enqueue(buf, n);
                    }
                }
                catch { }
                try { c.Close(); } catch { }
            }
        }

        int BytesPerMs()
        {
            if (NegotiatedMode == "aac")
            {
                int k = NegotiatedKbps > 0 ? NegotiatedKbps : 192;
                return Math.Max(4, k / 8);
            }
            int rate = NegotiatedRate > 0 ? NegotiatedRate : 48000;
            return Math.Max(8, rate * 8 / 1000);
        }

        void Enqueue(byte[] b, int n)
        {
            if (n <= 0) return;
            int pk = 0;
            for (int i = 0; i + 1 < n; i += 32)
            {
                int v = (short)(b[i] | (b[i + 1] << 8));
                if (v < 0) v = -v;
                if (v > pk) pk = v;
            }
            Peak = pk;
            Interlocked.Add(ref _bytes, n);
            byte[] copy = new byte[n];
            Buffer.BlockCopy(b, 0, copy, 0, n);
            lock (_qlock)
            {
                _q.Enqueue(copy);
                _qbytes += n;
                int cap = BytesPerMs() * QueueCapMs;
                while (_qbytes > cap && _q.Count > 1)
                {
                    _qbytes -= _q.Dequeue().Length;
                }
            }
        }

        void SendLoop()
        {
            timeBeginPeriod(1);
            try
            {
                long last = Environment.TickCount64;
                bool playing = false;
                while (_run)
                {
                    long now = Environment.TickCount64;
                    int elapsed = (int)(now - last);
                    if (elapsed < 2) { Thread.Sleep(1); continue; }

                    int bpm = BytesPerMs();
                    int pkt = Math.Max(1, bpm * 10);
                    int qb;
                    lock (_qlock) qb = _qbytes;
                    if (!playing)
                    {
                        // 先攒 30ms 再开闸，把源端 30-150ms 突发摊平
                        if (qb < bpm * 15) { last = now; continue; }
                        playing = true;
                    }
                    if (qb <= 0) { playing = false; last = now; continue; }

                    if (elapsed > 40) elapsed = 40;
                    last = now;
                    // 只按真实流逝时间补量。之前这里用了 Math.Max(pkt, ...)，每 2ms 都强发 10ms，
                    // 相当于 5 倍速灌进手机，socket 里堆 20-60ms 再被丢，音画越放越偏。
                    int budget = bpm * elapsed;
                    while (budget > 0 && _run)
                    {
                        if (_cur == null)
                        {
                            lock (_qlock)
                            {
                                if (_q.Count == 0) break;
                                _cur = _q.Dequeue();
                                _qbytes -= _cur.Length;
                                _curOff = 0;
                            }
                        }
                        int n = Math.Min(budget, _cur.Length - _curOff);
                        Broadcast(_cur, _curOff, n);
                        _curOff += n;
                        budget -= n;
                        if (_curOff >= _cur.Length) _cur = null;
                    }
                    lock (_qlock) qb = _qbytes;
                    if (qb < pkt) playing = false;
                }
            }
            finally { timeEndPeriod(1); }
        }

        void Broadcast(byte[] b, int off, int n)
        {
            lock (_lock)
            {
                for (int i = _sinks.Count - 1; i >= 0; i--)
                {
                    try { _sinks[i].GetStream().Write(b, off, n); }
                    catch { try { _sinks[i].Close(); } catch { } _sinks.RemoveAt(i); }
                }
            }
        }

        void StatLoop()
        {
            while (_run)
            {
                Thread.Sleep(2000);
                long now = Interlocked.Read(ref _bytes);
                Kbps = (int)((now - _lastBytes) * 8 / 2 / 1000);
                _lastBytes = now;
                Say("[audio] kbps=" + Kbps + " peak=" + Peak + " srcgap=" + SrcGapMs + "ms rate=" + NegotiatedRate + "Hz");
                SrcGapMs = 0;
            }
        }

        public void Stop()
        {
            _run = false;
            try { if (_src != null) _src.Stop(); } catch { }
            try { if (_sink != null) _sink.Stop(); } catch { }
            lock (_lock)
            {
                foreach (TcpClient c in _sinks) { try { c.Close(); } catch { } }
                _sinks.Clear();
            }
        }
    }

    // ==================== 触摸注入（手机 = Windows 触摸屏） ====================
    internal class InputServer
    {
        [DllImport("user32.dll")] static extern int GetSystemMetrics(int idx);

        const int P_DOWN = 1, P_MOVE = 2, P_UP = 3, P_KEY = 10;
        const int P_MREL = 11, P_MBTN = 12, P_WHEEL = 13, P_MABS = 14;

        // ---- 键盘注入 ----
        [StructLayout(LayoutKind.Sequential)]
        struct KEYBDINPUT
        {
            public ushort wVk;
            public ushort wScan;
            public uint dwFlags;
            public uint time;
            public IntPtr dwExtraInfo;
        }

        [StructLayout(LayoutKind.Explicit, Size = 40)]
        struct INPUT
        {
            [FieldOffset(0)] public uint type;
            [FieldOffset(8)] public KEYBDINPUT ki;
        }

        [DllImport("user32.dll", SetLastError = true)]
        static extern uint SendInput(uint n, INPUT[] p, int cb);

        [DllImport("user32.dll")]
        static extern uint MapVirtualKey(uint code, uint mapType);

        readonly HashSet<int> _keysDown = new HashSet<int>();
        readonly Dictionary<int, long> _keyDownAt = new Dictionary<int, long>();

        const int MIN_HOLD_MS = 32;      // 太短的 down+up 会被按帧轮询的游戏整个漏掉

        void InjectKey(int code, int flags)
        {
            bool down = (flags & 1) != 0;
            bool uni = (flags & 2) != 0;
            bool ext = (flags & 4) != 0;

            int kkey = code | (ext ? 0x10000 : 0);
            if (!uni && !down && _keyDownAt.TryGetValue(kkey, out long t0))
            {
                long dt = Environment.TickCount64 - t0;
                if (dt < MIN_HOLD_MS) { try { Thread.Sleep((int)(MIN_HOLD_MS - dt)); } catch { } }
            }

            uint f = 0;
            if (!down) f |= 0x0002;          // KEYEVENTF_KEYUP
            if (uni) f |= 0x0004;            // KEYEVENTF_UNICODE
            if (ext && !uni) f |= 0x0001;    // KEYEVENTF_EXTENDEDKEY

            INPUT inp = new INPUT();
            inp.type = 1;                    // INPUT_KEYBOARD
            inp.ki.wVk = uni ? (ushort)0 : (ushort)code;
            // unicode 时放字符；否则放真实扫描码（ESC 等键 vk 与扫描码并不相等）
            inp.ki.wScan = uni ? (ushort)(code & 0xFFFF) : (ushort)(MapVirtualKey((uint)code, 0) & 0xFF);
            inp.ki.dwFlags = f;

            try
            {
                uint ret = SendInput(1, new INPUT[] { inp }, Marshal.SizeOf(typeof(INPUT)));
                Diag.Key((down ? "down " : "up   ") + "vk=" + code + " sc=" + inp.ki.wScan
                         + (ext ? " ext" : "") + (uni ? " uni" : "") + " ret=" + ret
                         + (ret == 0 ? " err=" + Marshal.GetLastWin32Error() : ""));
                if (ret == 0) Say("SendInput 失败 vk=" + code + " flags=" + flags + " err=" + Marshal.GetLastWin32Error());
            }
            catch (Exception ex) { Say("按键注入失败: " + ex.Message); }

            if (!uni)
            {
                if (down) { _keysDown.Add(kkey); _keyDownAt[kkey] = Environment.TickCount64; }
                else { _keysDown.Remove(kkey); _keyDownAt.Remove(kkey); }
            }
        }

        readonly int _port;
        TcpListener _l;
        volatile bool _run = true;
        int _sw = 1920, _sh = 1080;

        class Ptr { public int X, Y, Flag; }
        readonly Dictionary<int, Ptr> _active = new Dictionary<int, Ptr>();
        bool _touchMode;
        int _primaryId = -1;

        public InputServer(int port) { _port = port; }

        public void Start()
        {
            try
            {
                _sw = GetSystemMetrics(0);
                _sh = GetSystemMetrics(1);
                _l = NetUtil.Listen(Cfg.Lan ? IPAddress.Any : IPAddress.Loopback, _port);
                Thread t = new Thread(Loop);
                t.IsBackground = true;
                t.Name = "input";
                t.Start();
            }
            catch (Exception ex) { Say("触控端口开不起来: " + ex.Message); }
        }

        void Loop()
        {
            _touchMode = TouchInjector.Init();
            Say(_touchMode
                ? "触控   : Windows 原生触摸（多点，端口 " + _port + "  " + _sw + "x" + _sh + "）"
                : "触控   : 退回鼠标模拟（端口 " + _port + "）");

            while (_run)
            {
                TcpClient c;
                try { c = _l.AcceptTcpClient(); }
                catch { Thread.Sleep(200); continue; }
                try
                {
                    c.NoDelay = true;
                    NetworkStream ns = c.GetStream();
                    byte[] b = new byte[6];
                    int got = 0;
                    while (_run)
                    {
                        int r = ns.Read(b, got, 6 - got);
                        if (r <= 0) break;
                        got += r;
                        if (got == 6) { Apply(b); got = 0; }
                    }
                }
                catch { }
                try { c.Close(); } catch { }
                ReleaseAll();
            }
        }

        static int ToPx(int norm, int max) { return (int)((long)norm * (max - 1) / 65535); }

        void Apply(byte[] b)
        {
            int type = b[0];

            if (type == P_KEY)
            {
                // 手机发的是小端：[type][vkLo][vkHi][flags][0][0]，byte 是有符号的，必须 &0xFF
                int vk = (b[1] & 0xFF) | ((b[2] & 0xFF) << 8);
                if (Environment.GetEnvironmentVariable("PG_KEYS") == "1") Say("kb vk=" + vk + " f=" + b[3]);
                InjectKey(vk, b[3]);
                return;
            }

            // 相对鼠标移动（视角摇杆）：[11][0][dxH][dxL][dyH][dyL]，有符号 16 位
            if (type == P_MREL)
            {
                int dx = (short)((b[2] << 8) | b[3]);
                int dy = (short)((b[4] << 8) | b[5]);
                TouchInjector.MoveRelative(dx, dy);
                return;
            }

            // 鼠标绝对定位（指针触控/老式触摸屏）：[14][0][xH][xL][yH][yL]
            if (type == P_MABS)
            {
                int nx = (b[2] << 8) | b[3];
                int ny = (b[4] << 8) | b[5];
                TouchInjector.SetCursor(ToPx(nx, _sw), ToPx(ny, _sh));
                return;
            }

            // 鼠标键：[12][btn|0x80 按下][0][0][0][0]
            if (type == P_MBTN)
            {
                int btn = b[1] & 0x0F;
                bool down = (b[1] & 0x80) != 0;
                if (Environment.GetEnvironmentVariable("PG_KEYS") == "1") Say("mbtn " + btn + (down ? " down" : " up"));
                TouchInjector.MouseButton(btn, down);
                return;
            }

            // 滚轮：[13][0][dH][dL][0][0]
            if (type == P_WHEEL)
            {
                int d = (short)((b[2] << 8) | b[3]);
                if (Environment.GetEnvironmentVariable("PG_KEYS") == "1") Say("wheel " + d);
                TouchInjector.Wheel(d);
                return;
            }

            int id = b[1] & 0x0F;
            int px = ToPx((b[2] << 8) | b[3], _sw);
            int py = ToPx((b[4] << 8) | b[5], _sh);

            try
            {
                if (!_touchMode) { ApplyMouse(type, px, py); return; }

                Ptr p;
                switch (type)
                {
                    case P_DOWN:
                        if (_active.TryGetValue(id, out p)) { p.X = px; p.Y = py; p.Flag = 1; }
                        else
                        {
                            p = new Ptr(); p.X = px; p.Y = py; p.Flag = 0;
                            _active[id] = p;
                            if (_primaryId < 0) _primaryId = id;
                        }
                        break;
                    case P_MOVE:
                        if (_active.TryGetValue(id, out p)) { p.X = px; p.Y = py; p.Flag = 1; }
                        else
                        {
                            p = new Ptr(); p.X = px; p.Y = py; p.Flag = 0;
                            _active[id] = p;
                            if (_primaryId < 0) _primaryId = id;
                        }
                        break;
                    case P_UP:
                        if (_active.TryGetValue(id, out p)) p.Flag = 2;
                        else return;
                        break;
                    default:
                        return;
                }

                SendFrame();

                List<int> done = null;
                foreach (KeyValuePair<int, Ptr> kv in _active)
                {
                    if (kv.Value.Flag == 2) { if (done == null) done = new List<int>(); done.Add(kv.Key); }
                    else kv.Value.Flag = 1;
                }
                if (done != null)
                {
                    foreach (int k in done)
                    {
                        _active.Remove(k);
                        if (k == _primaryId) _primaryId = -1;
                    }
                }
            }
            catch (Exception ex) { Say("触控注入失败: " + ex.Message); }
        }

        void SendFrame()
        {
            int n = _active.Count;
            if (n == 0) return;
            int[] ids = new int[n];
            int[] xs = new int[n];
            int[] ys = new int[n];
            int[] fs = new int[n];

            int k = 0;
            if (_primaryId >= 0 && _active.ContainsKey(_primaryId))
            {
                Ptr pp = _active[_primaryId];
                ids[0] = _primaryId; xs[0] = pp.X; ys[0] = pp.Y; fs[0] = pp.Flag; k = 1;
            }
            foreach (KeyValuePair<int, Ptr> kv in _active)
            {
                if (kv.Key == _primaryId) continue;
                ids[k] = kv.Key; xs[k] = kv.Value.X; ys[k] = kv.Value.Y; fs[k] = kv.Value.Flag;
                k++;
            }
            TouchInjector.Send(ids, xs, ys, fs, _primaryId);
        }

        void ApplyMouse(int type, int px, int py)
        {
            switch (type)
            {
                case P_DOWN:
                    TouchInjector.SetCursor(px, py);
                    TouchInjector.Mouse(0x0002);
                    break;
                case P_MOVE:
                    TouchInjector.SetCursor(px, py);
                    break;
                case P_UP:
                    TouchInjector.SetCursor(px, py);
                    TouchInjector.Mouse(0x0004);
                    break;
            }
        }

        void ReleaseAll()
        {
            // 键盘：断线时把还按着的键松开，否则电脑上会"卡键"（比如 Ctrl 一直按着）
            if (_keysDown.Count > 0)
            {
                var stuck = new List<int>(_keysDown);
                foreach (int k in stuck)
                {
                    int code = k & 0xFFFF;
                    bool ext = (k & 0x10000) != 0;
                    InjectKey(code, ext ? 4 : 0);
                }
                _keysDown.Clear();
            }

            if (!_touchMode || _active.Count == 0) return;
            try
            {
                foreach (KeyValuePair<int, Ptr> kv in _active) kv.Value.Flag = 2;
                SendFrame();
            }
            catch { }
            _active.Clear();
            _primaryId = -1;
        }

        public void Stop()
        {
            _run = false;
            ReleaseAll();
            try { if (_l != null) _l.Stop(); } catch { }
        }

        // ---------- WinRT 触摸注入 ----------
        static class TouchInjector
        {
            [DllImport("user32.dll")] static extern bool SetCursorPos(int x, int y);
            [DllImport("user32.dll")] static extern void mouse_event(uint flags, int dx, int dy, int data, IntPtr extra);

            static Windows.UI.Input.Preview.Injection.InputInjector _inj;
            static readonly List<Windows.UI.Input.Preview.Injection.InjectedInputTouchInfo> _frame
                = new List<Windows.UI.Input.Preview.Injection.InjectedInputTouchInfo>(10);

            public static bool Init()
            {
                try
                {
                    _inj = Windows.UI.Input.Preview.Injection.InputInjector.TryCreate();
                    return _inj != null;
                }
                catch { return false; }
            }

            public static void SetCursor(int x, int y) { SetCursorPos(x, y); }
            public static void Mouse(uint f) { mouse_event(f, 0, 0, 0, IntPtr.Zero); }
            public static void MoveRelative(int dx, int dy) { mouse_event(0x0001, dx, dy, 0, IntPtr.Zero); }
            public static void Wheel(int delta) { mouse_event(0x0800, 0, 0, delta, IntPtr.Zero); }

            public static void MouseButton(int btn, bool down)
            {
                uint f;
                switch (btn)
                {
                    case 0: f = down ? 0x0002u : 0x0004u; break;   // 左
                    case 1: f = down ? 0x0008u : 0x0010u; break;   // 右
                    case 2: f = down ? 0x0020u : 0x0040u; break;   // 中
                    case 3: f = down ? 0x0080u : 0x0100u; break;   // 上侧
                    default: f = down ? 0x0200u : 0x0400u; break;  // 下侧
                }
                mouse_event(f, 0, 0, 0, IntPtr.Zero);
            }

            public static void Send(int[] ids, int[] xs, int[] ys, int[] fs, int primaryId)
            {
                if (_inj == null) return;
                _frame.Clear();
                for (int i = 0; i < ids.Length; i++)
                {
                    Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions o;
                    if (fs[i] == 0)
                        o = Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions.New
                          | Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions.InRange
                          | Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions.InContact
                          | Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions.PointerDown;
                    else if (fs[i] == 1)
                        o = Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions.InRange
                          | Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions.InContact
                          | Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions.Update;
                    else
                        o = Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions.InRange
                          | Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions.PointerUp;

                    if (ids[i] == primaryId)
                        o |= Windows.UI.Input.Preview.Injection.InjectedInputPointerOptions.Primary;

                    Windows.UI.Input.Preview.Injection.InjectedInputPoint pt
                        = new Windows.UI.Input.Preview.Injection.InjectedInputPoint();
                    pt.PositionX = xs[i];
                    pt.PositionY = ys[i];

                    Windows.UI.Input.Preview.Injection.InjectedInputPointerInfo pi
                        = new Windows.UI.Input.Preview.Injection.InjectedInputPointerInfo();
                    pi.PointerId = (uint)ids[i];
                    pi.PointerOptions = o;
                    pi.PixelLocation = pt;

                    Windows.UI.Input.Preview.Injection.InjectedInputTouchInfo ti
                        = new Windows.UI.Input.Preview.Injection.InjectedInputTouchInfo();
                    ti.PointerInfo = pi;

                    _frame.Add(ti);
                }
                _inj.InjectTouchInput(_frame);
            }
        }
    }

    // ==================== adb ====================
    public static class Adb
    {
        public static string Run(string adb, string args) { return Run(adb, args, 8000); }

        /// <summary>当前实际使用的设备序列号；auto 模式下会在 USB/无线之间切换。</summary>
        public static volatile string CurrentSerial = null;

        /// <summary>是否会走无线：只用于日志展示，实际以 CurrentSerial 为准。</summary>
        public static bool WirelessMode
        {
            get
            {
                if (Cfg.LinkMode == "wireless") return true;
                if (Cfg.LinkMode == "usb") return false;
                return !string.IsNullOrEmpty(CurrentSerial) && CurrentSerial.Contains(":");
            }
        }

        /// <summary>所有针对设备的命令统一带上 -s，避免 USB 与无线设备同时在线时选错。</summary>
        public static string RunDev(string adb, string args) { return RunDev(adb, args, 8000); }

        public static string RunDev(string adb, string args, int timeoutMs)
        {
            string s = CurrentSerial;
            if (string.IsNullOrEmpty(s)) return Run(adb, args, timeoutMs);
            return Run(adb, "-s " + s + " " + args, timeoutMs);
        }

        public static string Run(string adb, string args, int timeoutMs)
        {
            if (adb == null) return "";
            try
            {
                ProcessStartInfo psi = new ProcessStartInfo(adb, args);
                psi.UseShellExecute = false;
                psi.CreateNoWindow = true;
                psi.RedirectStandardOutput = true;
                psi.RedirectStandardError = true;
                psi.StandardOutputEncoding = Encoding.UTF8;
                psi.StandardErrorEncoding = Encoding.UTF8;
                using (Process p = Process.Start(psi))
                {
                    // 必须并行读 stdout/stderr：串行 ReadToEnd 时 adb 往 stderr 写满管道就会双双卡死
                    var tOut = p.StandardOutput.ReadToEndAsync();
                    var tErr = p.StandardError.ReadToEndAsync();
                    if (!p.WaitForExit(timeoutMs))
                    {
                        try { p.Kill(true); } catch { }
                        return "adb 超时: " + args;
                    }
                    string o = tOut.GetAwaiter().GetResult();
                    string e = tErr.GetAwaiter().GetResult();
                    return (o + e).Trim();
                }
            }
            catch (Exception ex) { return "adb 失败: " + ex.Message; }
        }

        static DateTime _lastRestart = DateTime.MinValue;
        static DateTime _lastConnect = DateTime.MinValue;

        public static bool HasDevice(string adb)
        {
            if (adb == null) return false;
            string o = Run(adb, "devices", 4000);
            string s = PickSerial(o);
            if (s != null && DeviceState(o, s) == "device")
            {
                CurrentSerial = s;
                return true;
            }
            return false;
        }

        /// <summary>USB 设备（序列号不带冒号）优先。</summary>
        static string UsbSerial(string o)
        {
            foreach (string raw in o.Split('\n'))
            {
                string l = raw.Trim().TrimEnd('\r');
                if (!l.EndsWith("\tdevice")) continue;
                int tab = l.IndexOf('\t');
                if (tab <= 0) continue;
                string s = l.Substring(0, tab);
                if (!s.Contains(":")) return s;
            }
            return null;
        }

        /// <summary>按连接方式从 devices 输出里挑本次要用的设备。</summary>
        static string PickSerial(string o)
        {
            string usb = UsbSerial(o);
            if (Cfg.LinkMode == "usb") return usb;
            string wl = null;
            if (!string.IsNullOrWhiteSpace(Cfg.Wireless) && DeviceState(o, Cfg.Wireless) == "device")
                wl = Cfg.Wireless;
            if (Cfg.LinkMode == "wireless") return wl;
            // auto：有 USB 调试设备就 USB 优先，没有再用无线
            return usb ?? wl;
        }

        static bool HasDeviceLine(string o, string serial)
        {
            return serial != null && DeviceState(o, serial) == "device";
        }

        static string DeviceState(string o, string serial)
        {
            if (string.IsNullOrEmpty(serial)) return null;
            foreach (string raw in o.Split('\n'))
            {
                string l = raw.Trim().TrimEnd('\r');
                if (!l.StartsWith(serial + "\t")) continue;
                if (l.EndsWith("\tdevice")) return "device";
                if (l.EndsWith("\toffline")) return "offline";
                if (l.EndsWith("\tunauthorized")) return "unauthorized";
            }
            return null;
        }

        /// <summary>UI/CLI 手动连接无线调试地址，返回给用户看的结果。</summary>
        public static string ConnectWireless(string adb, string addr)
        {
            addr = (addr ?? "").Trim();
            if (adb == null) return "未找到 adb.exe";
            if (addr.Length == 0)
            {
                Cfg.Wireless = "";
                return "已清空无线地址（USB 模式不受影响）";
            }
            if (!addr.Contains(":")) return "地址要带端口，例如 192.168.1.99:38029";
            Cfg.Wireless = addr;
            string c = Run(adb, "connect " + addr, 8000);
            Thread.Sleep(400);
            string d = Run(adb, "devices", 4000);
            if (DeviceState(d, addr) == "device")
            {
                if (Cfg.LinkMode != "usb") CurrentSerial = addr;
                return "已连接 " + addr;
            }
            return "连接失败 " + addr + " → " + (c.Length > 0 ? c : "未出现在 adb devices");
        }

        /// <summary>设备掉线/服务卡死时自动重启 adb 服务并重试；无线模式改为自动 adb connect。</summary>
        public static bool EnsureDevice(string adb, out string state)
        {
            state = "";
            if (adb == null) { state = "未找到 adb.exe"; return false; }

            string o = Run(adb, "devices", 4000);
            string usb = UsbSerial(o);
            // 换线/切 USB 模式时设备会短暂消失（重新枚举），先多等两次再判定掉线，
            // 否则一上来就 kill-server 会把 adb reverse 全清掉，手机端直接没画面
            for (int i = 0; usb == null && i < 2; i++)
            {
                Thread.Sleep(900);
                o = Run(adb, "devices", 4000);
                usb = UsbSerial(o);
            }
            if (Cfg.LinkMode != "wireless" && usb != null)
            {
                CurrentSerial = usb;
                state = "ready";
                return true;
            }

            if (Cfg.LinkMode != "usb")
            {
                string w = (Cfg.Wireless ?? "").Trim();
                if (w.Length > 0)
                {
                    string st = DeviceState(o, w);
                    if (st == "device") { CurrentSerial = w; state = "ready"; return true; }
                    if (st == "unauthorized") { state = "无线设备未授权，请在手机上允许调试"; return false; }
                    if ((DateTime.UtcNow - _lastConnect).TotalSeconds >= 8)
                    {
                        _lastConnect = DateTime.UtcNow;
                        if (st == "offline") Run(adb, "disconnect " + w, 4000);
                        string c = Run(adb, "connect " + w, 6000);
                        Thread.Sleep(500);
                        o = Run(adb, "devices", 4000);
                        if (DeviceState(o, w) == "device") { CurrentSerial = w; state = "ready"; return true; }
                        state = "无线未连接 " + w + (c.Contains("failed") || c.Contains("cannot") ? "（connect 失败）" : "");
                    }
                    else state = "无线设备未连接，" + w + " 等待重试";
                    if (Cfg.LinkMode == "wireless") return false;
                }
                else if (Cfg.LinkMode == "wireless")
                {
                    state = "无线模式未填 IP/端口";
                    return false;
                }
            }

            // USB：掉线/服务卡死时重启 adb 服务再试（1 分钟内只重启一次，别反复把转发清空）
            if ((DateTime.UtcNow - _lastRestart).TotalSeconds < 60)
            {
                state = state.Length > 0 ? state : "无设备，等待重试";
                return false;
            }
            _lastRestart = DateTime.UtcNow;
            Run(adb, "kill-server", 3000);
            Thread.Sleep(300);
            Run(adb, "start-server", 6000);
            Thread.Sleep(900);
            o = Run(adb, "devices", 4000);
            usb = UsbSerial(o);
            if (Cfg.LinkMode != "wireless" && usb != null) { CurrentSerial = usb; state = "ready"; return true; }
            if (Cfg.LinkMode != "usb" && !string.IsNullOrWhiteSpace(Cfg.Wireless))
            {
                string w = Cfg.Wireless.Trim();
                string c = Run(adb, "connect " + w, 6000);
                Thread.Sleep(500);
                o = Run(adb, "devices", 4000);
                if (DeviceState(o, w) == "device") { CurrentSerial = w; state = "ready"; return true; }
            }
            CurrentSerial = null;
            state = o.Contains("unauthorized") ? "未经授权，请在手机上允许调试" : "无设备（已重启 adb 服务）";
            return false;
        }
    }
}

