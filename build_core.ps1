$ErrorActionPreference = 'Stop'
$path = 'D:\PhoneGP\server\PhoneGP.cs'
$src = Get-Content $path -Raw -Encoding UTF8

# 1) Console.WriteLine -> Say(
$src = $src.Replace('Console.WriteLine(', 'Say(')

# 2) namespace + class names
$src = $src.Replace('namespace PhoneGP', 'namespace PhoneGP.Core')
$src = $src.Replace('    static class Cfg', '    public static class Cfg')
$src = $src.Replace('    static class Program', '    public static class Engine')

# 3) replace Main header with Start()
$oldHead = @'
        static void Main(string[] args)
        {
            Console.OutputEncoding = Encoding.UTF8;
            Cfg.AppDir = AppDomain.CurrentDomain.BaseDirectory.TrimEnd('\\');

            try { ParseArgs(args); }
            catch (Exception ex)
            {
                Say("参数错误: " + ex.Message);
                PrintHelp();
                return;
            }
            if (Cfg.Ffmpeg == null) Cfg.Ffmpeg = FindTool("ffmpeg.exe", "ffmpeg");
            if (Cfg.Adb == null) Cfg.Adb = FindTool("adb.exe", "adb");

            if (Cfg.InstallOnly)
            {
                if (Cfg.Apk == null) { Say("--install 需要 --apk 路径"); return; }
                Say("安装 APK: " + Cfg.Apk);
                Say(Adb.Run(Cfg.Adb, "install -r -t \"" + Cfg.Apk + "\""));
                Adb.Run(Cfg.Adb, "shell pm enable --user 0 " + Cfg.Package);
                return;
            }

            Say("ffmpeg : " + (Cfg.Ffmpeg ?? "找不到"));
            Say("adb    : " + (Cfg.Adb ?? "找不到"));
            if (Cfg.Ffmpeg == null) { Say("缺少 ffmpeg.exe，放到 tools\\ffmpeg\\ 下"); return; }

            if (!Cfg.NoAdb)
            {
                if (Cfg.Apk != null && File.Exists(Cfg.Apk))
                {
                    Say("安装 APK: " + Cfg.Apk);
                    Say(Adb.Run(Cfg.Adb, "install -r -t \"" + Cfg.Apk + "\""));
                    Adb.Run(Cfg.Adb, "shell pm enable --user 0 " + Cfg.Package);
                }
                SetupReverse();
            }

            Screen screen = Screen.PrimaryScreen;
            Say("采集   : 0,0 " + screen.Bounds.Width + "x" + screen.Bounds.Height);
            Say("输出   : " + Cfg.OutW + "x" + Cfg.OutH + " @ " + Cfg.Fps + "fps");
            if (Cfg.Audio) Say("音频   : WASAPI 回环 → 裸 PCM 48k 立体声");
'@

$newHead = @'
        public static volatile bool Running;
        public static event Action<string> Logged;
        public static event Action<StatSnapshot> StatsChanged;
        public static StatSnapshot Stats = new StatSnapshot();

        static void Say(string s)
        {
            try { Console.Out.WriteLine(s); } catch { }
            var h = Logged;
            if (h != null) { try { h(s); } catch { } }
        }

        public static void Start()
        {
            Running = true;
            Cfg.AppDir = AppDomain.CurrentDomain.BaseDirectory.TrimEnd('\\');
            if (Cfg.Ffmpeg == null) Cfg.Ffmpeg = FindTool("ffmpeg.exe", "ffmpeg");
            if (Cfg.Adb == null) Cfg.Adb = FindTool("adb.exe", "adb");

            Say("ffmpeg : " + (Cfg.Ffmpeg ?? "找不到"));
            Say("adb    : " + (Cfg.Adb ?? "找不到"));
            if (Cfg.Ffmpeg == null) { Say("缺少 ffmpeg.exe，放到 tools\\ffmpeg\\ 下"); Running = false; return; }

            if (!Cfg.NoAdb)
            {
                if (Cfg.Apk != null && File.Exists(Cfg.Apk))
                {
                    Say("安装 APK: " + Cfg.Apk);
                    Say(Adb.Run(Cfg.Adb, "install -r -t \"" + Cfg.Apk + "\""));
                    Adb.Run(Cfg.Adb, "shell pm enable --user 0 " + Cfg.Package);
                }
                SetupReverse();
            }

            Screen screen = Screen.PrimaryScreen;
            Say("采集   : 0,0 " + screen.Bounds.Width + "x" + screen.Bounds.Height);
            Say("输出   : " + Cfg.OutW + "x" + Cfg.OutH + " @ " + Cfg.Fps + "fps");
            if (Cfg.Audio) Say("音频   : WASAPI 回环 → 裸 PCM 48k 立体声");
'@

if (-not $src.Contains($oldHead)) { throw 'head not found' }
$src = $src.Replace($oldHead, $newHead)

# 4) StatusLoop -> while (Running)
$rx = [regex]'while \(true\)(\s*)\{([\s]*)Thread\.Sleep\(2000\);'
if (-not $rx.IsMatch($src)) { throw 'loop not found' }
$src = $rx.Replace($src, 'while (Running)$1{$2Thread.Sleep(2000);', 1)

# 5) status line -> stats snapshot
$oldStatus = 'Say("[" + now.ToLocalTime().ToString("HH:mm:ss") + "] 客户端 " + server.ClientCount +'
$newStatus = @'
Stats = new StatSnapshot
                {
                    Clients = server.ClientCount,
                    Fps = fpsNow,
                    Kbps = (int)kbps,
                    Dropped = server.DroppedCount,
                    Link = relay.Status,
                    AudioKbps = hub != null ? (int)hub.Kbps : 0,
                    Stalled = relay.StalledSeconds,
                    TotalMb = bytes / 1048576.0
                };
                var sh = StatsChanged;
                if (sh != null) { try { sh(Stats); } catch { } }
                Say("[" + now.ToLocalTime().ToString("HH:mm:ss") + "] 客户端 " + server.ClientCount +
'@
if (-not $src.Contains($oldStatus)) { throw 'status not found' }
$src = $src.Replace($oldStatus, $newStatus)

New-Item -ItemType Directory -Force -Path D:\PhoneGP\desktop\PhoneGp.Core | Out-Null
Set-Content -Path D:\PhoneGP\desktop\PhoneGp.Core\Engine.cs -Value $src -Encoding UTF8 -NoNewline
Write-Output ('written bytes: ' + (Get-Item D:\PhoneGP\desktop\PhoneGp.Core\Engine.cs).Length)
